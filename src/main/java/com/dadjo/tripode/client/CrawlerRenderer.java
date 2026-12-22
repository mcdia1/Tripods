package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.crawler.CrawlerRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

public class CrawlerRenderer extends EntityRenderer<CrawlerEntity> {
    private static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/tripode.png");
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_glow.png");
    private static final float HINGE_Y = -0.05F;
    private static final float HINGE_Z = 0.03F;
    private static final float REST_OPEN = 0.4F;
    private static final int TEETH = -7566196;
    private final MeshModel.Part chest;
    private final MeshModel.Part abdomen;
    private final MeshModel.Part neck;
    private final MeshModel.Part head;
    private final MeshModel.Part jaw;
    private final MeshModel.Part femur;
    private final MeshModel.Part tibia;
    private final MeshModel.Part tail;
    private final MeshModel.Part tailTip;

    public CrawlerRenderer(Context ctx) {
        super(ctx);
        MeshModel model = MeshModel.load();
        this.chest = model.parts.get("cr_chest");
        this.abdomen = model.parts.get("cr_abdomen");
        this.neck = model.parts.get("cr_neck");
        this.head = model.parts.get("cr_head");
        this.jaw = model.parts.get("cr_jaw");
        this.tailTip = model.parts.get("cr_tail_tip");
        this.femur = model.parts.get("cr_femur");
        this.tibia = model.parts.get("cr_tibia");
        this.tail = model.parts.get("cr_tail");
        this.shadowRadius = 0.5F;
    }

    public void render(CrawlerEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        double dig = e.burrowTime(pt);
        this.shadowRadius = dig < 0.0 ? 0.5F : (float)(0.5 * Math.max(0.0, 1.0 - dig / 40.0));
        if (!VisionClient.alone()) {
            if (e.rig == null) {
                e.rig = new CrawlerRig();
            }

            CrawlerRig r = e.rig;
            r.update(e, pt);
            Vec3 o = e.getPosition(pt);
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            frame(ps, vc, this.chest, o, r.center, r.chestRight.scale(-1.0), r.up, r.chestFwd, light, overlay);
            frame(ps, vc, this.abdomen, o, r.center, r.pelvisRight.scale(-1.0), r.up, r.pelvisFwd, light, overlay);
            segment(ps, vc, this.neck, o, r.neckBase, r.neckMid, r.up, 0.18, 1.0F, light, overlay);
            segment(ps, vc, this.neck, o, r.neckMid, r.head, r.up, 0.18, 1.0F, light, overlay);
            double twitch = twitch(e, pt);
            double time = (e.tickCount + pt) / 20.0;
            Vec3 baseLeft = r.headUp.cross(r.headDir);
            Vec3 hDir = r.headDir
                .add(baseLeft.scale(twitch * 0.5 * Math.sin(time * 37.0)))
                .add(r.headUp.scale(twitch * 0.32 * Math.sin(time * 53.0 + 1.0)))
                .normalize();
            Vec3 side = baseLeft.scale(Math.cos(twitch * 0.6 * Math.sin(time * 29.0))).add(r.headUp.scale(Math.sin(twitch * 0.6 * Math.sin(time * 29.0))));
            Vec3 hUp = hDir.cross(side).normalize();
            Vec3 hLeft = hUp.cross(hDir);
            frame(ps, vc, this.head, o, r.head, hLeft, hUp, hDir, light, overlay);

            for (CrawlerRig.Leg l : r.legs) {
                segment(ps, vc, this.femur, o, l.hip, l.knee, r.fwd, 1.0, 1.0F, light, overlay);
                segment(ps, vc, this.tibia, o, l.knee, l.tip, r.fwd, 1.0, 1.0F, light, overlay);
            }

            for (int i = 0; i < r.tail.length - 1; i++) {
                segment(ps, vc, i == r.tail.length - 2 ? this.tailTip : this.tail, o, r.tail[i], r.tail[i + 1], r.up, 1.0, 1.0F - i * 0.1F, light, overlay);
            }

            float open = 0.4F + (float)r.jawOpen + (float)(twitch * 0.22 * Math.sin(time * 71.0));
            ps.pushPose();
            place(ps, o, r.head, hLeft, hUp, hDir);
            ps.pushPose();
            ps.translate(0.0F, -0.05F, 0.03F);
            ps.mulPose(new Quaternionf().rotationX(open));
            this.jaw.draw(ps.last(), vc, light, overlay);
            VertexConsumer glow = Late.glow(buffers, RenderType.eyes(GLOW));
            this.jaw.draw(ps.last(), glow, 15728880, OverlayTexture.NO_OVERLAY, -7566196);
            ps.popPose();
            this.head.draw(ps.last(), glow, 15728880, OverlayTexture.NO_OVERLAY, -7566196);
            ps.popPose();
            super.render(e, entityYaw, pt, ps, buffers, light);
        }
    }

    private static double twitch(CrawlerEntity e, float pt) {
        double t = (e.tickCount + pt) / 20.0 + e.getId() * 0.37;
        double period = 3.1;
        double phase = t / period;
        long n = (long)Math.floor(phase);
        double start = (n * 2654435761L & 65535L) / 65536.0 * 0.75;
        double in = (phase - n - start) * period;
        double length = 0.22 + (n * 40503L & 255L) / 255.0 * 0.3;
        return !(in < 0.0) && !(in > length) ? Math.sin(Math.PI * in / length) : 0.0;
    }

    static void frame(PoseStack ps, VertexConsumer vc, MeshModel.Part part, Vec3 o, Vec3 at, Vec3 left, Vec3 up, Vec3 fwd, int light, int overlay) {
        ps.pushPose();
        place(ps, o, at, left, up, fwd);
        part.draw(ps.last(), vc, light, overlay);
        ps.popPose();
    }

    static void segment(
        PoseStack ps, VertexConsumer vc, MeshModel.Part part, Vec3 o, Vec3 a, Vec3 b, Vec3 hint, double modelLen, float thickness, int light, int overlay
    ) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (!(len < 1.0E-4)) {
            Vec3 y = d.scale(1.0 / len);
            Vec3 z = perp(hint, y);
            ps.pushPose();
            place(ps, o, a, y.cross(z), y, z);
            ps.scale(thickness, (float)(len / modelLen), thickness);
            part.draw(ps.last(), vc, light, overlay);
            ps.popPose();
        }
    }

    private static Vec3 perp(Vec3 hint, Vec3 y) {
        Vec3 z = hint.subtract(y.scale(hint.dot(y)));
        if (z.lengthSqr() < 1.0E-6) {
            z = Math.abs(y.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0).subtract(y.scale(y.y)) : new Vec3(1.0, 0.0, 0.0);
        }

        return z.normalize();
    }

    static void place(PoseStack ps, Vec3 origin, Vec3 at, Vec3 x, Vec3 y, Vec3 z) {
        ps.translate(at.x - origin.x, at.y - origin.y, at.z - origin.z);
        ps.mulPose(
            new Quaternionf()
                .setFromNormalized(new Matrix3f((float)x.x, (float)x.y, (float)x.z, (float)y.x, (float)y.y, (float)y.z, (float)z.x, (float)z.y, (float)z.z))
        );
    }

    public ResourceLocation getTextureLocation(CrawlerEntity e) {
        return TEXTURE;
    }
}
