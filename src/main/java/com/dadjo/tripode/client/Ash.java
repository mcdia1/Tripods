package com.dadjo.tripode.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.RenderStateShard.ShaderStateShard;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

final class Ash extends RenderType {
    static ShaderInstance shader;
    private static final Map<ResourceLocation, RenderType> TYPES = new HashMap<>();

    private Ash(String name, VertexFormat format, Mode mode, int size, boolean crumbling, boolean sort, Runnable on, Runnable off) {
        super(name, format, mode, size, crumbling, sort, on, off);
    }

    static RenderType of(ResourceLocation texture) {
        return TYPES.computeIfAbsent(
            texture,
            t -> create(
                "tripode_ash",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                Mode.QUADS,
                65536,
                false,
                true,
                CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> shader))
                    .setTextureState(new TextureStateShard(t, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
            )
        );
    }

    static void vertex(VertexConsumer vc, Pose pose, Vec3 at, float u, float v, int argb) {
        Vtx.written++;
        vc.addVertex(pose, (float)at.x, (float)at.y, (float)at.z).setUv(u, v).setColor(argb);
    }
}
