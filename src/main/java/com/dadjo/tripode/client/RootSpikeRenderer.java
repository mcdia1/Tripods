package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.weed.RootSpikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public class RootSpikeRenderer extends EntityRenderer<RootSpikeEntity> {
    private static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/block/racine_rouge.png");
    private static final int ALONG = 16;
    private static final int ROUND = 7;
    private static final double BASE_R = 0.26;
    private static final double TIP_R = 0.015;

    public RootSpikeRenderer(Context ctx) {
        super(ctx);
    }

    public ResourceLocation getTextureLocation(RootSpikeEntity e) {
        return TEXTURE;
    }

    public void render(RootSpikeEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        double out = e.out(pt);
        if (!(out <= 0.01)) {
            Vec3 base = e.position();
            Vec3 tip = e.tip().subtract(base);
            Vec3 through = e.through().subtract(base);
            Vec3 mid = through.scale(2.0).subtract(tip.scale(0.5));
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            Pose pose = ps.last();
            Vec3[] ring = null;
            Vec3[] ringN = null;
            float[] vs = new float[17];
            Vec3[][] rings = new Vec3[17][];
            Vec3[][] norms = new Vec3[17][];

            for (int i = 0; i <= 16; i++) {
                double s = out * i / 16.0;
                double u = 1.0 - out + s;
                Vec3 at = bez(Vec3.ZERO, mid, tip, s);
                Vec3 ahead = bez(Vec3.ZERO, mid, tip, Math.min(1.0, s + 0.02)).subtract(bez(Vec3.ZERO, mid, tip, Math.max(0.0, s - 0.02))).normalize();
                double r = 0.015 + 0.245 * Math.pow(1.0 - u, 0.9);
                if (i == 16) {
                    r = 0.004;
                }

                Vec3 a = Math.abs(ahead.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0).cross(ahead).normalize() : new Vec3(0.0, 1.0, 0.0).cross(ahead).normalize();
                Vec3 b = ahead.cross(a);
                rings[i] = new Vec3[8];
                norms[i] = new Vec3[8];

                for (int k = 0; k <= 7; k++) {
                    double ang = (Math.PI * 2) * k / 7.0 + i * 0.35;
                    double lump = 1.0 + 0.12 * Math.sin(i * 1.7 + k * 2.3);
                    Vec3 n = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
                    rings[i][k] = at.add(n.scale(r * lump));
                    norms[i][k] = n;
                }

                vs[i] = (float)(u * 0.98);
            }

            int argb = -1;

            for (int i = 0; i < 16; i++) {
                for (int k = 0; k < 7; k++) {
                    float u0 = k / 7.0F;
                    float u1 = (k + 1) / 7.0F;
                    put(vc, pose, rings[i][k], norms[i][k], u0, vs[i], argb, light);
                    put(vc, pose, rings[i + 1][k], norms[i + 1][k], u0, vs[i + 1], argb, light);
                    put(vc, pose, rings[i + 1][k + 1], norms[i + 1][k + 1], u1, vs[i + 1], argb, light);
                    put(vc, pose, rings[i][k + 1], norms[i][k + 1], u1, vs[i], argb, light);
                }
            }

            super.render(e, entityYaw, pt, ps, buffers, light);
        }
    }

    private static Vec3 bez(Vec3 a, Vec3 b, Vec3 c, double t) {
        double m = 1.0 - t;
        return a.scale(m * m).add(b.scale(2.0 * m * t)).add(c.scale(t * t));
    }

    private static void put(VertexConsumer vc, Pose pose, Vec3 p, Vec3 n, float u, float v, int argb, int light) {
        Vtx.put(vc, pose, (float)p.x, (float)p.y, (float)p.z, argb, u, v, OverlayTexture.NO_OVERLAY, light, (float)n.x, (float)n.y, (float)n.z);
    }
}
