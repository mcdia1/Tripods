package com.dadjo.tripode.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
final class Late {
    private static boolean world;
    private static final Map<RenderType, Late.Kept> KEPT = new LinkedHashMap<>();
    private static final Matrix4f view = new Matrix4f();
    private static final Matrix4f projection = new Matrix4f();
    private static float fogStart;
    private static float fogEnd;
    private static float[] fogColour;
    private static final Map<RenderType, ByteBufferBuilder> BYTES = new HashMap<>();

    private Late() {
    }

    static VertexConsumer glow(MultiBufferSource buffers, RenderType type) {
        if (!Shaders.active()) {
            return buffers.getBuffer(type);
        } else if (Shaders.shadowPass()) {
            return Late.Nothing.IT;
        } else {
            return world ? keep(type) : buffers.getBuffer(type);
        }
    }

    static VertexConsumer inWorld(MultiBufferSource buffers, RenderType type) {
        return Shaders.active() ? keep(type) : buffers.getBuffer(type);
    }

    static void asInWorld(Runnable draw) {
        boolean before = world;
        world = true;

        try {
            draw.run();
        } finally {
            world = before;
        }
    }

    private static VertexConsumer keep(RenderType type) {
        Late.Kept k = KEPT.get(type);
        if (k != null) {
            return k.builder;
        } else {
            if (KEPT.isEmpty()) {
                fogStart = RenderSystem.getShaderFogStart();
                fogEnd = RenderSystem.getShaderFogEnd();
                fogColour = (float[])RenderSystem.getShaderFogColor().clone();
            }

            ByteBufferBuilder bytes = BYTES.computeIfAbsent(type, t -> new ByteBufferBuilder(16384));
            k = new Late.Kept(bytes, new BufferBuilder(bytes, type.mode(), type.format()));
            KEPT.put(type, k);
            return k.builder;
        }
    }

    @SubscribeEvent(
        priority = EventPriority.HIGH
    )
    public static void onRender(RenderLevelStageEvent event) {
        Stage stage = event.getStage();
        if (stage != Stage.AFTER_LEVEL) {
            if (stage == Stage.AFTER_ENTITIES) {
                view.set(event.getModelViewMatrix());
                projection.set(event.getProjectionMatrix());
            }

            if (stage == Stage.AFTER_BLOCK_ENTITIES) {
                world = false;
            } else if (stage == Stage.AFTER_SKY || stage == Stage.AFTER_SOLID_BLOCKS || stage == Stage.AFTER_CUTOUT_BLOCKS) {
                world = true;
            }
        } else {
            world = false;
            boolean pack = Shaders.active();
            if (pack || !KEPT.isEmpty()) {
                Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
                RenderSystem.backupProjectionMatrix();
                RenderSystem.setProjectionMatrix(new Matrix4f(projection), VertexSorting.DISTANCE_TO_ORIGIN);
                Matrix4fStack stack = RenderSystem.getModelViewStack();
                stack.pushMatrix();
                stack.set(view);
                RenderSystem.applyModelViewMatrix();

                try {
                    flush();
                    if (pack) {
                        ScanLight.draw(event, view, projection);
                    }
                } finally {
                    stack.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                    RenderSystem.restoreProjectionMatrix();
                }
            }
        }
    }

    private static void flush() {
        if (!KEPT.isEmpty()) {
            float start = RenderSystem.getShaderFogStart();
            float end = RenderSystem.getShaderFogEnd();
            float[] colour = (float[])RenderSystem.getShaderFogColor().clone();
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fogColour[0], fogColour[1], fogColour[2], fogColour[3]);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-1.5F, -8.0F);

            try {
                for (Entry<RenderType, Late.Kept> k : KEPT.entrySet()) {
                    MeshData mesh = k.getValue().builder.build();
                    if (mesh != null) {
                        k.getKey().draw(mesh);
                    }
                }
            } finally {
                KEPT.clear();
                RenderSystem.polygonOffset(0.0F, 0.0F);
                RenderSystem.disablePolygonOffset();
                RenderSystem.setShaderFogStart(start);
                RenderSystem.setShaderFogEnd(end);
                RenderSystem.setShaderFogColor(colour[0], colour[1], colour[2], colour[3]);
            }
        }
    }

    private record Kept(ByteBufferBuilder bytes, BufferBuilder builder) {
    }

    private static final class Nothing implements VertexConsumer {
        static final Late.Nothing IT = new Late.Nothing();

        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
