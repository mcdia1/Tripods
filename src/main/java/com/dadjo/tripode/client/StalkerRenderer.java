package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.dadjo.tripode.stalker.StalkerLamps;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class StalkerRenderer extends EntityRenderer<StalkerEntity> {
    private static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/stalker.png");
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/stalker_glow.png");
    private static final float S = 0.0625F;
    private final MeshModel.Part hull;
    private final MeshModel.Part lamp;
    private final MeshModel.Part lens;
    private final MeshModel.Part thigh;
    private final MeshModel.Part shin;
    private final MeshModel.Part[] masts;

    public StalkerRenderer(Context ctx) {
        super(ctx);
        MeshModel m = MeshModel.load("/assets/tripode/mesh/stalker_mesh.json");
        this.hull = m.parts.get("hull");
        this.masts = new MeshModel.Part[]{m.parts.get("mast0"), m.parts.get("mast1")};
        this.lamp = m.parts.get("lamp");
        this.lens = m.parts.get("lens");
        this.thigh = m.parts.get("thigh");
        this.shin = m.parts.get("shin");
        this.shadowRadius = 0.6F;
    }

    public void render(StalkerEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!VisionClient.alone()) {
            if (!(e.legs instanceof StalkerAnim)) {
                e.legs = new StalkerAnim();
            }

            StalkerAnim a = (StalkerAnim)e.legs;
            a.update(e, pt);
            if (InView.of(e)) {
                Vec3 o = e.getPosition(pt);
                int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);
                VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
                ps.pushPose();
                TripodRenderer.place(ps, o, a.shell, a.left, a.up, a.fwd);
                ps.scale(0.0625F, 0.0625F, 0.0625F);
                this.hull.drawShaded(ps.last(), vc, light, overlay);
                ps.popPose();

                for (int k = 0; k < 2; k++) {
                    Vec3 y = a.mastUp[k];
                    Vec3 z = TripodRenderer.perp(a.fwd, y);
                    Vec3 x = y.cross(z);
                    ps.pushPose();
                    TripodRenderer.place(ps, o, a.mastFoot[k], x, y, z);
                    ps.scale(0.0625F, 0.0625F, 0.0625F);
                    this.masts[k].drawShaded(ps.last(), vc, light, overlay);
                    ps.popPose();
                }

                for (int i = 0; i < 3; i++) {
                    Vec3 out = new Vec3(a.hip[i].x - a.shell.x, 0.0, a.hip[i].z - a.shell.z).normalize();
                    bone(ps, vc, this.thigh, o, a.hip[i], a.knee[i], new Vec3(0.0, 1.0, 0.0), 20.0, light, overlay);
                    bone(ps, vc, this.shin, o, a.knee[i], a.footNow[i], out, 50.0, light, overlay);
                }

                double power = StalkerLight.power(e, pt);
                Vec3[] pivots = new Vec3[2];

                for (int k = 0; k < 2; k++) {
                    pivots[k] = StalkerLamps.at(a.shell, a.fwd, a.up, a.left, StalkerLamps.PIVOT[k]);
                    Vec3 z = a.aim[k];
                    Vec3 y = TripodRenderer.perp(a.up, z);
                    Vec3 x = y.cross(z);
                    ps.pushPose();
                    TripodRenderer.place(ps, o, pivots[k], x, y, z);
                    ps.scale(0.0625F, 0.0625F, 0.0625F);
                    this.lamp.drawShaded(ps.last(), vc, light, overlay);
                    this.lens.drawShaded(ps.last(), vc, light, overlay);
                    ps.popPose();
                }

                VertexConsumer glow = Late.glow(buffers, RenderType.eyes(GLOW));
                int g = (int)(255.0 * Math.min(1.0, power));

                for (int k = 0; k < 2; k++) {
                    Vec3 z = a.aim[k];
                    Vec3 y = TripodRenderer.perp(a.up, z);
                    Vec3 x = y.cross(z);
                    ps.pushPose();
                    TripodRenderer.place(ps, o, pivots[k], x, y, z);
                    ps.scale(0.0625F, 0.0625F, 0.0625F);
                    this.lens.draw(ps.last(), glow, 15728880, OverlayTexture.NO_OVERLAY, 0xFF000000 | g << 16 | g << 8 | g);
                    ps.popPose();
                }

                Vec3[] glass = new Vec3[2];

                for (int k = 0; k < 2; k++) {
                    glass[k] = StalkerLamps.glass(pivots[k], a.aim[k]);
                }

                if (TripodeConfig.classicLight()) {
                    ClassicLight.Lamp[] lamps = new ClassicLight.Lamp[2];

                    for (int k = 0; k < 2; k++) {
                        Vec3 aim = a.aim[k];
                        Vec3 eye = glass[k];
                        BlockHitResult hit = e.level().clip(new ClipContext(eye, eye.add(aim.scale(30.0)), Block.VISUAL, Fluid.NONE, e));
                        boolean lands = hit.getType() == Type.BLOCK;
                        double len = lands ? eye.distanceTo(hit.getLocation()) : 30.0;
                        Vec3 u = TripodRenderer.perp(new Vec3(0.0, 1.0, 0.0), aim);
                        Vec3 v = aim.cross(u);
                        if (power > 0.01) {
                            a.light[k].update(e.level(), eye, aim, u, v, 30.0, e);
                        }

                        lamps[k] = new ClassicLight.Lamp(eye, aim, len, lands, a.light[k]);
                    }

                    ClassicLight.render(e, pt, ps, buffers, o, lamps, power, this.entityRenderDispatcher);
                } else {
                    StalkerLight.offer(e, glass, a.aim, a.up, power);

                    for (int k = 0; k < 2; k++) {
                        if (OwnBeams.on() && power > 0.01) {
                            double[] reach = OwnBeams.reach(e, glass[k], a.aim[k], 30.0);
                            OwnBeams.draw(
                                ps, buffers, o, e, pt, glass[k], a.aim[k], reach[0], reach[1] > 0.0, 0.2, 0.09375, 1.0, 1.0, false, power, 0.92F, 0.96F, 1.0F
                            );
                        }

                        LampFlare.draw(ps, buffers, o, e, glass[k], a.aim[k], 0.2, 1.0, power, 0.92F, 0.96F, 1.0F);
                    }
                }

                super.render(e, entityYaw, pt, ps, buffers, light);
            }
        }
    }

    private static void bone(PoseStack ps, VertexConsumer vc, MeshModel.Part part, Vec3 o, Vec3 a, Vec3 b, Vec3 side, double modelled, int light, int overlay) {
        Vec3 d = b.subtract(a);
        double l = d.length();
        if (!(l < 1.0E-4)) {
            Vec3 y = d.scale(1.0 / l);
            Vec3 z = TripodRenderer.perp(side, y);
            ps.pushPose();
            TripodRenderer.place(ps, o, a, y.cross(z), y, z);
            ps.scale(0.0625F, (float)(l / modelled), 0.0625F);
            part.drawShaded(ps.last(), vc, light, overlay);
            ps.popPose();
        }
    }

    public boolean shouldRender(StalkerEntity e, Frustum frustum, double x, double y, double z) {
        if (!e.shouldRenderAtSqrDistance(e.distanceToSqr(x, y, z))) {
            return false;
        } else {
            Vec3 spot = e.legs instanceof StalkerAnim a && a.aim[0] != null ? a.shell.add(a.aim[0].scale(18.0)) : null;
            InView.check(e, frustum, e.getBoundingBoxForCulling().inflate(6.0), spot, 13.5);
            return true;
        }
    }

    public ResourceLocation getTextureLocation(StalkerEntity e) {
        return TEXTURE;
    }
}
