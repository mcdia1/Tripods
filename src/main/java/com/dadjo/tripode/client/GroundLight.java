package com.dadjo.tripode.client;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard.TransparencyStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;

final class GroundLight extends RenderType {
    private static final TransparencyStateShard BRIGHTEN = new TransparencyStateShard("tripode_brighten", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(SourceFactor.DST_COLOR, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });
    static final RenderType LIGHT = create(
        "tripode_ground_light",
        DefaultVertexFormat.POSITION_COLOR,
        Mode.QUADS,
        65536,
        false,
        false,
        CompositeState.builder()
            .setShaderState(POSITION_COLOR_SHADER)
            .setTransparencyState(BRIGHTEN)
            .setCullState(NO_CULL)
            .setWriteMaskState(COLOR_WRITE)
            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
            .createCompositeState(false)
    );

    private GroundLight(String name, VertexFormat format, Mode mode, int size, boolean crumbling, boolean sort, Runnable on, Runnable off) {
        super(name, format, mode, size, crumbling, sort, on, off);
    }

    static void vertex(VertexConsumer vc, Pose pose, float x, float y, float z, float r, float g, float b) {
        Vtx.written++;
        vc.addVertex(pose, x, y, z).setColor(r, g, b, 1.0F);
    }
}
