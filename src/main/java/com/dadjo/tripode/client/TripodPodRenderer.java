package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.entity.TripodPod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

public class TripodPodRenderer extends EntityRenderer<TripodPod> {
    private static final ResourceLocation TEXTURE = Ids.of(
        "tripode", TripodRenderer.ALIEN ? "textures/entity/tripode_capsule.png" : "textures/entity/tripode.png"
    );
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_glow.png");
    private static final int INNER_GLOW = -9539986;
    private final MeshModel.Part pod;
    private final MeshModel.Part core;
    private final MeshModel.Part petal;
    private final MeshModel.Part podMetal;
    private final MeshModel.Part coreMetal;
    private final MeshModel.Part petalMetal;
    private static final Map<TripodPod, Vec3> LEFT = new WeakHashMap<>();
    private static final double MEETS = 9.0;
    private static MeshModel.Part[] shut;

    private static MeshModel.Part metal(MeshModel.Part p) {
        return TripodRenderer.ALIEN ? p.onSheet(1, 34.0, false) : p;
    }

    private static Vec3 muzzle(TripodPod e, float pt) {
        double t = e.tickCount + pt;
        if (t >= 9.0) {
            return Vec3.ZERO;
        } else {
            Vec3 off = LEFT.get(e);
            if (off == null) {
                off = Vec3.ZERO;
                Vec3 at = e.getPosition(pt);
                double best = 40.0;
                if (t < 3.0 && e.level() instanceof ClientLevel level) {
                    for (Entity x : level.entitiesForRendering()) {
                        if (x instanceof TripodEntity m && m.rig != null) {
                            for (TripodRig.Leg l : m.rig.legs) {
                                Vec3 nose = LegGun.nose(l);
                                if (nose != null && !(nose.distanceTo(at) >= best)) {
                                    best = nose.distanceTo(at);
                                    off = nose.subtract(at);
                                }
                            }
                        }
                    }
                }

                LEFT.put(e, off);
            }

            double u = 1.0 - t / 9.0;
            return off.scale(u * u * (3.0 - 2.0 * u));
        }
    }

    static void closed(PoseStack ps, MultiBufferSource buffers, int light, int metal) {
        if (shut == null) {
            MeshModel m = MeshModel.load();
            shut = new MeshModel.Part[]{m.parts.get("pod"), m.parts.get("pod_core"), m.parts.get("pod_petal"), null, null, null};

            for (int i = 0; i < 3; i++) {
                shut[i + 3] = metal(shut[i]);
            }
        }

        ps.pushPose();
        ps.scale(1.15F, 1.15F, 1.15F);

        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = pass == 0 ? buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)) : Late.glow(buffers, RenderType.eyes(GLOW));
            int l = pass == 0 ? light : 15728880;
            int c = pass == 0 ? metal : -1;
            shut[pass == 0 ? 3 : 0].draw(ps.last(), vc, l, OverlayTexture.NO_OVERLAY, c);
            if (pass == 0) {
                shut[4].draw(ps.last(), vc, l, OverlayTexture.NO_OVERLAY, c);
            }

            for (int k = 0; k < 3; k++) {
                ps.pushPose();
                ps.mulPose(new Quaternionf().rotationY(k * (float) Math.PI * 2.0F / 3.0F));
                ps.translate(0.0F, 0.6F, 1.3F);
                shut[pass == 0 ? 5 : 2].draw(ps.last(), vc, l, OverlayTexture.NO_OVERLAY, c);
                ps.popPose();
            }
        }

        ps.popPose();
    }

    public TripodPodRenderer(Context ctx) {
        super(ctx);
        MeshModel model = MeshModel.load();
        this.pod = model.parts.get("pod");
        this.core = model.parts.get("pod_core");
        this.petal = model.parts.get("pod_petal");
        this.podMetal = metal(this.pod);
        this.coreMetal = metal(this.core);
        this.petalMetal = metal(this.petal);
    }

    public void render(TripodPod e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!VisionClient.alone()) {
            Vec3 up = e.direction().normalize().scale(-1.0);
            Vec3 side = Math.abs(up.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
            Vec3 z = side.subtract(up.scale(side.dot(up))).normalize();
            Vec3 x = up.cross(z);
            ps.pushPose();
            Vec3 off = muzzle(e, pt);
            ps.translate(off.x, off.y, off.z);
            float s = 1.15F;
            double middle = 4.35 * s;
            ps.translate(up.x * middle, up.y * middle, up.z * middle);
            ps.mulPose(
                new Quaternionf()
                    .setFromNormalized(
                        new Matrix3f((float)x.x, (float)x.y, (float)x.z, (float)up.x, (float)up.y, (float)up.z, (float)z.x, (float)z.y, (float)z.z)
                    )
            );
            ps.scale(s, s, s);
            float t = e.openTicks(pt);
            ps.translate(0.0, t < 0.0F ? 0.0 : TripodPod.shudder(t), 0.0);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            this.podMetal.draw(ps.last(), vc, light, OverlayTexture.NO_OVERLAY);
            this.coreMetal.draw(ps.last(), vc, light, OverlayTexture.NO_OVERLAY);

            for (int k = 0; k < 3; k++) {
                ps.pushPose();
                ps.mulPose(new Quaternionf().rotationY(k * (float) Math.PI * 2.0F / 3.0F));
                ps.translate(0.0F, 0.6F, 1.3F);
                ps.mulPose(new Quaternionf().rotationX((float)TripodPod.petalAngle(t, k)));
                this.petalMetal.draw(ps.last(), vc, light, OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }

            VertexConsumer glow = Late.glow(buffers, RenderType.eyes(GLOW));
            this.pod.draw(ps.last(), glow, 15728880, OverlayTexture.NO_OVERLAY);
            this.core.draw(ps.last(), glow, 15728880, OverlayTexture.NO_OVERLAY, -9539986);

            for (int k = 0; k < 3; k++) {
                ps.pushPose();
                ps.mulPose(new Quaternionf().rotationY(k * (float) Math.PI * 2.0F / 3.0F));
                ps.translate(0.0F, 0.6F, 1.3F);
                ps.mulPose(new Quaternionf().rotationX((float)TripodPod.petalAngle(t, k)));
                this.petal.draw(ps.last(), glow, 15728880, OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }

            ps.popPose();
            super.render(e, entityYaw, pt, ps, buffers, light);
        }
    }

    public ResourceLocation getTextureLocation(TripodPod e) {
        return TEXTURE;
    }
}
