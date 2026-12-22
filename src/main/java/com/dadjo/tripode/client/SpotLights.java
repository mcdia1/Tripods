package com.dadjo.tripode.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class SpotLights {
    static ShaderInstance shader;
    private static TextureTarget depth;
    private static final float GAIN = 3.2F;
    private static final int PASSES = 3;
    private static final List<double[]> LAMPS = new ArrayList<>();
    private static TextureTarget blocks;

    private SpotLights() {
    }

    static void add(ClassicLight.Lamp l, double strength, float r, float g, float b) {
        if (!(strength < 0.01)) {
            if (LAMPS.size() > 64) {
                LAMPS.clear();
            }

            double reach = l.lands() ? Math.max(l.len() * 4.0, l.len() + 60.0 * l.scale()) : l.len();
            double k = Math.max(1.0, Math.min(2.4, 0.95 / (0.21 * r + 0.72 * g + 0.07 * b)));
            LAMPS.add(
                new double[]{
                    l.eye().x,
                    l.eye().y,
                    l.eye().z,
                    l.aim().x,
                    l.aim().y,
                    l.aim().z,
                    l.cone(),
                    l.mouth(),
                    l.scale(),
                    reach,
                    strength * l.bright() * 1.7,
                    r * k,
                    g * k,
                    b * k
                }
            );
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_TRANSLUCENT_BLOCKS) {
            if (!LAMPS.isEmpty()) {
                try {
                    if (shader != null) {
                        draw(event);
                    }
                } finally {
                    LAMPS.clear();
                }
            }
        }
    }

    static int blocksNow(RenderTarget main) {
        int into = Shaders.active() ? GL11.glGetInteger(36006) : -1;
        if (blocks == null) {
            blocks = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (blocks.width != main.width || blocks.height != main.height) {
            blocks.resize(main.width, main.height, Minecraft.ON_OSX);
        }

        blocks.copyDepthFrom(main);
        if (into >= 0) {
            GlStateManager._glBindFramebuffer(36160, into);
        } else {
            main.bindWrite(false);
        }

        return blocks.getDepthTextureId();
    }

    static int depthNow(RenderTarget main) {
        if (depth == null) {
            depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (depth.width != main.width || depth.height != main.height) {
            depth.resize(main.width, main.height, Minecraft.ON_OSX);
        }

        depth.copyDepthFrom(main);
        main.bindWrite(false);
        return depth.getDepthTextureId();
    }

    private static void draw(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int depthNow = depthNow(main);
        Vec3 cam = event.getCamera().getPosition();
        Matrix4f view = new Matrix4f(event.getModelViewMatrix());
        Matrix4f viewProj = new Matrix4f(event.getProjectionMatrix()).mul(view);
        Matrix4f inv = new Matrix4f(viewProj).invert();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        shader.setSampler("DepthSampler", depthNow);
        shader.safeGetUniform("InvViewProj").set(inv);
        shader.safeGetUniform("ViewProj").set(viewProj);
        shader.safeGetUniform("ScreenSize").set((float)main.width, (float)main.height);

        for (double[] l : LAMPS) {
            shader.safeGetUniform("LampPos").set((float)(l[0] - cam.x), (float)(l[1] - cam.y), (float)(l[2] - cam.z));
            shader.safeGetUniform("LampAim").set((float)l[3], (float)l[4], (float)l[5]);
            shader.safeGetUniform("LampShape").set((float)l[6], (float)l[7], (float)l[8], (float)l[9]);
            shader.safeGetUniform("LampColor").set((float)l[11] * 3.2F, (float)l[12] * 3.2F, (float)l[13] * 3.2F);
            shader.safeGetUniform("LightParams").set((float)l[10], 3.0F, RenderSystem.getShaderFogEnd(), (float)Math.min(24.0, 6.0 * Math.sqrt(l[8])));

            for (int pass = 0; pass < 3; pass++) {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(SourceFactor.DST_COLOR, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
                screen();
            }
        }

        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    static void screen() {
        BufferBuilder bb = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION);
        bb.addVertex(-1.0F, -1.0F, 0.0F);
        bb.addVertex(1.0F, -1.0F, 0.0F);
        bb.addVertex(1.0F, 1.0F, 0.0F);
        bb.addVertex(-1.0F, 1.0F, 0.0F);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }
}
