package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.turret.ShellEntity;
import com.dadjo.tripode.turret.TurretEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

public class TurretRenderer extends EntityRenderer<TurretEntity> {
    static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/tourelle.png");
    private static final float MOUNT_UP = 12.0F;
    private static final float BARREL_UP = 27.0F;
    private static final float CLAW_UP = 25.0F;
    private static final float CLAW_OUT = 8.5F;
    private static final float REST_PITCH = 16.0F;
    private static final float CLAW_OPEN = 24.0F;
    static MeshModel model;
    private final MeshModel.Part base;
    private final MeshModel.Part baseGlow;
    private final MeshModel.Part mount;
    private final MeshModel.Part mountGlow;
    private final MeshModel.Part barrel;
    private final MeshModel.Part barrelGlow;
    private final MeshModel.Part clawL;
    private final MeshModel.Part clawR;
    private final MeshModel.Part[] rings = new MeshModel.Part[3];
    private static final Map<TurretEntity, TurretRenderer.Anim> ANIM = new WeakHashMap<>();

    public TurretRenderer(Context ctx) {
        super(ctx);
        MeshModel m = model();
        this.base = m.parts.get("base");
        this.baseGlow = m.parts.get("base_glow");
        this.mount = m.parts.get("mount");
        this.mountGlow = m.parts.get("mount_glow");
        this.barrel = m.parts.get("barrel");
        this.barrelGlow = m.parts.get("barrel_glow");
        this.clawL = m.parts.get("claw_l");
        this.clawR = m.parts.get("claw_r");

        for (int i = 0; i < 3; i++) {
            this.rings[i] = m.parts.get("ring" + i);
        }

        this.shadowRadius = 1.2F;
        TurretEntity.clientTick = TurretClient::tick;
    }

    static MeshModel model() {
        if (model == null) {
            model = MeshModel.load("/assets/tripode/mesh/tourelle_mesh.json");
        }

        return model;
    }

    private static double kick(double t, double width) {
        if (t <= 0.0) {
            return 0.0;
        } else {
            double x = t / width;
            return x * Math.exp(1.0 - x);
        }
    }

    public void render(TurretEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!VisionClient.alone()) {
            Minecraft mc = Minecraft.getInstance();
            Player g = e.gunner();
            boolean mine = g != null && g == mc.player;
            TurretRenderer.Anim an = ANIM.computeIfAbsent(e, k -> new TurretRenderer.Anim());
            double now = ((float)e.level().getGameTime() + pt) / 20.0;
            double dt = Double.isNaN(an.last) ? 0.0 : Mth.clamp(now - an.last, 0.0, 0.1);
            an.last = now;
            an.wake = g != null ? Math.min(1.0, an.wake + dt / 0.8) : Math.max(0.0, an.wake - dt / 1.6);
            double wake = an.wake * an.wake * (3.0 - 2.0 * an.wake);
            double wantCharge = mine ? TurretClient.charge() : 0.0;
            an.charge = an.charge + (wantCharge - an.charge) * Math.min(1.0, dt * 14.0);
            double charge = an.charge;
            float loaded = e.loaded(pt);
            float since = e.sinceShot(pt);
            double fire = since < 0.0F ? 0.0 : Math.exp(-since / 2.5);
            double time = e.tickCount + pt;
            float aimYaw = mine ? g.getViewYRot(pt) : Mth.rotLerp(pt, e.yRotO, e.getYRot());
            float aimPitch = mine ? Mth.clamp(g.getViewXRot(pt), -55.0F, 12.0F) : Mth.lerp(pt, e.xRotO, e.getXRot());
            float pitch = (float)Mth.lerp(wake, 16.0, aimPitch);
            double level = (0.18 + 0.82 * wake) * (0.25 + 0.75 * loaded * loaded) + 0.6 * charge + 1.2 * fire;
            double pulse = 0.85 + 0.15 * Math.sin(time * (0.25 + 1.6 * charge));
            int glow = (int)Mth.clamp(45.0 + 210.0 * level * pulse, 0.0, 255.0);
            int glowColor = 0xFF000000 | glow << 16 | glow << 8 | glow;
            int overlay = OverlayTexture.NO_OVERLAY;
            float s = 0.0625F;
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            ps.pushPose();
            ps.pushPose();
            ps.scale(s, s, s);
            this.base.draw(ps.last(), vc, light, overlay);
            int vein = (int)Mth.clamp((90.0 + 110.0 * wake) * (0.75 + 0.25 * Math.sin(time * 0.08)) + 80.0 * fire, 0.0, 255.0);
            this.baseGlow.draw(ps.last(), vc, 15728880, overlay, 0xFF000000 | vein << 16 | vein << 8 | vein);
            ps.popPose();
            ps.translate(0.0F, 12.0F * s, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - aimYaw));
            ps.pushPose();
            ps.scale(s, s, s);
            this.mount.draw(ps.last(), vc, light, overlay);
            this.mountGlow.draw(ps.last(), vc, 15728880, overlay, glowColor);
            double claw = 24.0 * (1.0 - wake) - 5.0 * charge + 12.0 * kick(since, 2.0);

            for (int side = -1; side <= 1; side += 2) {
                ps.pushPose();
                ps.translate(side * 8.5F, 13.0F, 0.0F);
                ps.mulPose(Axis.ZP.rotationDegrees((float)(-side * claw)));
                (side < 0 ? this.clawL : this.clawR).draw(ps.last(), vc, light, overlay);
                ps.popPose();
            }

            ps.popPose();
            ps.translate(0.0F, 15.0F * s, 0.0F);
            ps.mulPose(Axis.XP.rotationDegrees(-pitch + (float)(Math.sin(time * 4.1) * 0.5 * charge * charge)));
            ps.mulPose(Axis.YP.rotationDegrees((float)(Math.cos(time * 3.3) * 0.4 * charge * charge)));
            double recoil = 6.0 * kick(since + 1.0F, 1.2) + 1.2 * charge;
            ps.translate(0.0, 0.0, recoil * s);
            ps.scale(s, s, s);
            this.barrel.draw(ps.last(), vc, light, overlay);
            this.barrelGlow.draw(ps.last(), vc, 15728880, overlay, glowColor);
            Pose barrelPose = copy(ps.last());
            Pose[] ringPose = new Pose[3];

            for (int i = 0; i < 3; i++) {
                double speed = (35.0F + 220.0F * loaded * loaded) * (0.15 + 0.85 * wake) + 900.0 * charge + 1400.0 * kick(since - i * 1.3, 2.0);
                an.spin[i] = (an.spin[i] + speed * dt * (i % 2 == 0 ? 1.0 : -1.25)) % 360.0;
                double slide = (3.0 + i * 1.5) * charge - (7 + i * 3) * kick(since - i * 1.3, 2.2);
                double swell = 1.0 + 0.35 * kick(since - i * 1.3, 2.2) - 0.08 * charge;
                ps.pushPose();
                ps.translate(0.0, 0.0, slide);
                ps.mulPose(Axis.ZP.rotationDegrees((float)an.spin[i]));
                ps.scale((float)swell, (float)swell, 1.0F);
                ringPose[i] = copy(ps.last());
                this.rings[i].draw(ringPose[i], vc, 15728880, overlay, glowColor);
                ps.popPose();
            }

            ps.popPose();
            VertexConsumer eyes = Late.glow(buffers, RenderType.eyes(TEXTURE));
            int halo = (int)Mth.clamp(255.0 * (0.1 + 0.5 * level * pulse), 0.0, 255.0);
            int haloColor = 0xFF000000 | halo << 16 | halo << 8 | halo;
            this.barrelGlow.draw(barrelPose, eyes, 15728880, overlay, haloColor);

            for (int i = 0; i < 3; i++) {
                this.rings[i].draw(ringPose[i], eyes, 15728880, overlay, haloColor);
            }

            super.render(e, entityYaw, pt, ps, buffers, light);
        }
    }

    private static Pose copy(Pose p) {
        PoseStack k = new PoseStack();
        k.last().pose().set(p.pose());
        k.last().normal().set(p.normal());
        return k.last();
    }

    public ResourceLocation getTextureLocation(TurretEntity e) {
        return TEXTURE;
    }

    private static final class Anim {
        final double[] spin = new double[3];
        double last = Double.NaN;
        double wake;
        double charge;
    }

    public static class Shell extends EntityRenderer<ShellEntity> {
        private final MeshModel.Part body = TurretRenderer.model().parts.get("shell");
        private final MeshModel.Part glow = TurretRenderer.model().parts.get("shell_glow");

        public Shell(Context ctx) {
            super(ctx);
        }

        public void render(ShellEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
            if (!VisionClient.alone()) {
                float yaw = Mth.lerp(pt, e.yRotO, e.getYRot());
                float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
                ps.pushPose();
                ps.translate(0.0, 0.25, 0.0);
                ps.mulPose(Axis.YP.rotationDegrees(yaw + 180.0F));
                ps.mulPose(Axis.XP.rotationDegrees(pitch));
                ps.mulPose(Axis.ZP.rotationDegrees((e.tickCount + pt) * 40.0F));
                float s = 0.0875F;
                ps.scale(s, s, s);
                this.body.draw(ps.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(TurretRenderer.TEXTURE)), 15728880, OverlayTexture.NO_OVERLAY);
                this.glow.draw(ps.last(), Late.glow(buffers, RenderType.eyes(TurretRenderer.TEXTURE)), 15728880, OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }
        }

        public ResourceLocation getTextureLocation(ShellEntity e) {
            return TurretRenderer.TEXTURE;
        }
    }
}
