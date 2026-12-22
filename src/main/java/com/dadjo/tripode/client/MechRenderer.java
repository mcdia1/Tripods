package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.crawler.CrawlerRig;
import com.dadjo.tripode.mech.MechEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public class MechRenderer extends EntityRenderer<MechEntity> {
    private static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/robot.png");
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_glow.png");
    private static final int SOFT_LIGHT = -7559004;
    private static final int GLASS = 1186519248;
    private static final float PILOT_Y = -0.05F;
    private static final float PILOT_FEET_Z = -0.78F;
    private final MeshModel.Part body;
    private final MeshModel.Part glass;
    private final MeshModel.Part femur;
    private final MeshModel.Part tibia;

    public MechRenderer(Context ctx) {
        super(ctx);
        MeshModel model = MeshModel.load();
        this.body = model.parts.get("m_body");
        this.glass = model.parts.get("m_glass");
        this.femur = model.parts.get("m_femur");
        this.tibia = model.parts.get("m_tibia");
        this.shadowRadius = 1.3F;
    }

    public void render(MechEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!VisionClient.alone()) {
            if (e.rig == null) {
                e.rig = new CrawlerRig(CrawlerRig.HEXAPOD);
            }

            CrawlerRig r = e.rig;
            e.shownFrame();
            r.update(e, pt);
            Minecraft mc = Minecraft.getInstance();
            boolean inside = mc.player != null && mc.player.getVehicle() == e && mc.options.getCameraType().isFirstPerson();
            Vec3 o = e.getPosition(pt);
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            if (!inside) {
                for (CrawlerRig.Leg l : r.legs) {
                    CrawlerRenderer.segment(ps, vc, this.femur, o, l.hip, l.knee, r.fwd, 1.0, 1.0F, light, overlay);
                    CrawlerRenderer.segment(ps, vc, this.tibia, o, l.knee, l.tip, r.fwd, 1.0, 1.0F, light, overlay);
                }

                Vec3 left = r.right.scale(-1.0);
                CrawlerRenderer.frame(ps, vc, this.body, o, r.center, left, r.up, r.fwd, light, overlay);
                ps.pushPose();
                CrawlerRenderer.place(ps, o, r.center, left, r.up, r.fwd);
                this.body.draw(ps.last(), Late.glow(buffers, RenderType.eyes(GLOW)), 15728880, OverlayTexture.NO_OVERLAY, -7559004);
                this.pilot(e, pt, ps, buffers, light);
                this.glass.draw(ps.last(), buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)), light, overlay, 1186519248);
                ps.popPose();
            }

            super.render(e, entityYaw, pt, ps, buffers, light);
        }
    }

    private void pilot(MechEntity e, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        Player p = e.pilot();
        if (p != null) {
            ps.pushPose();
            ps.translate(0.0F, -0.05F, -0.78F);
            ps.mulPose(new Quaternionf().rotationX((float) (Math.PI / 2)));
            ps.mulPose(new Quaternionf().rotationY(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot) * (float) (Math.PI / 180.0)));
            MechClient.drawingPilot = true;
            this.entityRenderDispatcher.getRenderer(p).render(p, 0.0F, pt, ps, buffers, light);
            MechClient.drawingPilot = false;
            ps.popPose();
        }
    }

    public ResourceLocation getTextureLocation(MechEntity e) {
        return TEXTURE;
    }
}
