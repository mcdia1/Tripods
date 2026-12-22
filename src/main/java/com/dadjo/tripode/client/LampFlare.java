package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class LampFlare {
    static final ResourceLocation BLOOM = Ids.of("tripode", "textures/entity/stalker_bloom.png");

    private LampFlare() {
    }

    static void draw(
        PoseStack ps, MultiBufferSource buffers, Vec3 o, Entity e, Vec3 eye, Vec3 aim, double cone, double scale, double power, float r, float g, float b
    ) {
        if (!(power <= 0.01) && e != PilotClient.piloted()) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 toCam = cam.subtract(eye);
            double dist = toCam.length();
            if (!(dist < 0.3)) {
                Vec3 dir = toCam.scale(1.0 / dist);
                double cos = aim.dot(dir);
                if (!(cos <= 0.0)) {
                    double angle = Math.acos(Mth.clamp(cos, -1.0, 1.0));
                    double inBeam = Math.exp(-Math.pow(angle / (Math.atan(cone) * 1.3), 2.0));
                    double surge = Math.max(0.0, power - 1.2) / 3.3;
                    inBeam = Math.max(inBeam, surge * cos * cos);
                    double side = Math.sqrt(cos) * 0.18;
                    double c = 255.0 * power * Math.min(1.0, side + 0.9 * inBeam);
                    double size = (0.16 * scale + inBeam * (0.55 * scale + dist * 0.06)) * (1.0 + 0.6 * surge);
                    Vec3 at = eye.add(dir.scale(Math.min(0.35 * scale, dist * 0.5)));
                    Quaternionf q = toCamera(mc.getEntityRenderDispatcher());
                    VertexConsumer vc = Late.glow(buffers, RenderType.eyes(BLOOM));
                    ps.pushPose();
                    ps.translate(at.x - o.x, at.y - o.y, at.z - o.z);
                    ps.mulPose(q);
                    ps.scale((float)size, (float)size, (float)size);
                    square(vc, ps.last(), c, r, g, b);
                    ps.popPose();
                    if (inBeam > 0.04) {
                        ps.pushPose();
                        ps.translate(at.x - o.x, at.y - o.y, at.z - o.z);
                        ps.mulPose(q);
                        ps.scale((float)(size * 2.3), (float)(size * 0.045), 1.0F);
                        square(vc, ps.last(), 170.0 * power * inBeam * inBeam, r, g, b);
                        ps.popPose();
                    }
                }
            }
        }
    }

    static Quaternionf toCamera(EntityRenderDispatcher dispatcher) {
        return new Quaternionf(dispatcher.cameraOrientation());
    }

    private static void square(VertexConsumer vc, Pose pose, double c, float r, float g, float b) {
        int k = (int)Mth.clamp(c, 0.0, 255.0);
        int argb = 0xFF000000 | (int)(k * r) << 16 | (int)(k * g) << 8 | (int)(k * b);
        Vtx.put(vc, pose, -1.0F, -1.0F, 0.0F, argb, 0.0F, 1.0F, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
        Vtx.put(vc, pose, 1.0F, -1.0F, 0.0F, argb, 1.0F, 1.0F, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
        Vtx.put(vc, pose, 1.0F, 1.0F, 0.0F, argb, 1.0F, 0.0F, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
        Vtx.put(vc, pose, -1.0F, 1.0F, 0.0F, argb, 0.0F, 0.0F, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
    }
}
