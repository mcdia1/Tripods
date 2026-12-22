package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.TripodeConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class OwnBeams {
    static final ResourceLocation BEAM = Ids.of("tripode", "textures/entity/stalker_beam.png");
    private static final int STEPS = 28;
    private static final double[][] HAZE_CORE = new double[][]{{1.1, 1.0}, {0.4, 1.1}};
    private static boolean forced;
    private static boolean hazeBefore;

    private OwnBeams() {
    }

    public static boolean on() {
        return TripodeConfig.ownBeams() || "own".equals(System.getProperty("tripode.lights")) && !TripodeConfig.classicLight();
    }

    static void applyHaze() {
        if (on()) {
            if (!forced) {
                hazeBefore = LambentLink.haze();
                forced = true;
            }

            if (LambentLink.haze()) {
                LambentLink.setHaze(false);
            }
        } else if (forced) {
            forced = false;
            LambentLink.setHaze(hazeBefore);
        }
    }

    static double[] reach(Entity e, Vec3 eye, Vec3 aim, double reach) {
        BlockHitResult hit = e.level().clip(new ClipContext(eye, eye.add(aim.scale(reach)), Block.VISUAL, Fluid.NONE, e));
        boolean lands = hit.getType() == Type.BLOCK;
        return new double[]{lands ? eye.distanceTo(hit.getLocation()) : reach, lands ? 1.0 : 0.0};
    }

    static void draw(
        PoseStack ps,
        MultiBufferSource buffers,
        Vec3 o,
        Entity e,
        float pt,
        Vec3 eye,
        Vec3 aim,
        double len,
        boolean lands,
        double cone,
        double mouth,
        double bright,
        double scale,
        boolean big,
        double power,
        float r,
        float g,
        float b
    ) {
        if (!(power <= 0.01)) {
            double sun = e.level() instanceof ClientLevel cl ? cl.getSkyDarken(pt) : 1.0;
            double amb = Mth.clamp((sun - 0.2) / 0.8, 0.0, 1.0) * e.level().getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15.0;
            double rain = e.level().getRainLevel(pt) * (e.level().canSeeSky(BlockPos.containing(eye)) ? 1 : 0);
            double strength = power * (1.0 - 0.94 * amb) * (1.0 + 0.6 * rain);
            if (!(strength < 0.01)) {
                Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                double time = e.tickCount + pt;
                VertexConsumer vc = Late.glow(buffers, RenderType.eyes(BEAM));
                ps.pushPose();
                ps.translate(-o.x, -o.y, -o.z);
                Pose pose = ps.last();
                Vec3 fallbackSide = TripodRenderer.perp(new Vec3(0.0, 1.0, 0.0), aim);
                double ax = aim.x;
                double ay = aim.y;
                double az = aim.z;
                double ex = eye.x;
                double ey = eye.y;
                double ez = eye.z;
                double cx = cam.x;
                double cy = cam.y;
                double cz = cam.z;
                double tcx = cx - ex;
                double tcy = cy - ey;
                double tcz = cz - ez;
                double alongC = tcx * ax + tcy * ay + tcz * az;
                double ox = tcx - ax * alongC;
                double oy = tcy - ay * alongC;
                double oz = tcz - az * alongC;
                boolean inside = alongC > 0.0 && Math.sqrt(ox * ox + oy * oy + oz * oz) < (mouth + alongC * cone) * 1.3;
                double camFar = Math.sqrt(tcx * tcx + tcy * tcy + tcz * tcz) / scale;
                int steps = camFar < 8.0 ? 28 : (camFar < 18.0 ? 18 : 14);

                for (double[] layer : HAZE_CORE) {
                    boolean first = true;
                    double pax = 0.0;
                    double pay = 0.0;
                    double paz = 0.0;
                    double pbx = 0.0;
                    double pby = 0.0;
                    double pbz = 0.0;
                    double ca = 0.0;
                    double va = 0.0;

                    for (int i = 0; i <= steps; i++) {
                        double d = Math.pow((double)i / steps, 1.35) * len;
                        double px = ex + ax * d;
                        double py = ey + ay * d;
                        double pz = ez + az * d;
                        double rad = (mouth + d * cone) * layer[0];
                        double tx = cx - px;
                        double ty = cy - py;
                        double tz = cz - pz;
                        double t2 = tx * tx + ty * ty + tz * tz;
                        double sx = ay * tz - az * ty;
                        double sy = az * tx - ax * tz;
                        double sz = ax * ty - ay * tx;
                        double s2 = sx * sx + sy * sy + sz * sz;
                        if (s2 < 1.0E-8) {
                            sx = fallbackSide.x;
                            sy = fallbackSide.y;
                            sz = fallbackSide.z;
                        } else {
                            double k = 1.0 / Math.sqrt(s2);
                            sx *= k;
                            sy *= k;
                            sz *= k;
                        }

                        double sin = t2 < 1.0E-6 ? 1.0 : Math.sqrt(s2 / t2);
                        double thick = Math.min(2.6, 0.55 + 0.45 / Math.max(0.17, sin));
                        double near = inside ? smooth(0.6 * Math.sqrt(scale), 2.8 * Math.sqrt(scale), Math.sqrt(t2)) : 1.0;
                        double raw = 255.0 * strength * bright * layer[1] * along(len, lands, scale, d) * thick * near;
                        double c = big ? 255.0 * (1.0 - Math.exp(-raw / (1.0 + 0.13 * scale) / 210.0)) : raw;
                        double v = d / (3.0 * scale) + time * 0.012;
                        double qax = px - sx * rad;
                        double qay = py - sy * rad;
                        double qaz = pz - sz * rad;
                        double qbx = px + sx * rad;
                        double qby = py + sy * rad;
                        double qbz = pz + sz * rad;
                        if (!first) {
                            quad(vc, pose, pax, pay, paz, pbx, pby, pbz, qbx, qby, qbz, qax, qay, qaz, va, v, ca, c, r, g, b);
                        }

                        first = false;
                        pax = qax;
                        pay = qay;
                        paz = qaz;
                        pbx = qbx;
                        pby = qby;
                        pbz = qbz;
                        ca = c;
                        va = v;
                    }
                }

                ps.popPose();
            }
        }
    }

    private static double along(double len, boolean lands, double scale, double d) {
        double fall = 1.0 / (1.0 + d / (9.0 * scale));
        double end = lands ? 1.0 - smooth(len - 1.6 * scale, len, d) : 1.0 - smooth(len * 0.45, len, d);
        double start = 0.55 + 0.45 * smooth(0.0, 0.4 * scale, d);
        return fall * end * start;
    }

    private static void quad(
        VertexConsumer vc,
        Pose pose,
        double ax,
        double ay,
        double az,
        double bx,
        double by,
        double bz,
        double cx,
        double cy,
        double cz,
        double dx,
        double dy,
        double dz,
        double v0,
        double v1,
        double c0,
        double c1,
        float r,
        float g,
        float b
    ) {
        if (!(c0 < 0.5) || !(c1 < 0.5)) {
            vertex(vc, pose, dx, dy, dz, 0.0F, (float)v1, c1, r, g, b);
            vertex(vc, pose, cx, cy, cz, 1.0F, (float)v1, c1, r, g, b);
            vertex(vc, pose, bx, by, bz, 1.0F, (float)v0, c0, r, g, b);
            vertex(vc, pose, ax, ay, az, 0.0F, (float)v0, c0, r, g, b);
            vertex(vc, pose, ax, ay, az, 0.0F, (float)v0, c0, r, g, b);
            vertex(vc, pose, bx, by, bz, 1.0F, (float)v0, c0, r, g, b);
            vertex(vc, pose, cx, cy, cz, 1.0F, (float)v1, c1, r, g, b);
            vertex(vc, pose, dx, dy, dz, 0.0F, (float)v1, c1, r, g, b);
        }
    }

    private static void vertex(VertexConsumer vc, Pose pose, double x, double y, double z, float u, float v, double c, float r, float g, float b) {
        int k = (int)Mth.clamp(c, 0.0, 255.0);
        Vtx.put(
            vc,
            pose,
            (float)x,
            (float)y,
            (float)z,
            0xFF000000 | (int)(k * r) << 16 | (int)(k * g) << 8 | (int)(k * b),
            u,
            v,
            OverlayTexture.NO_OVERLAY,
            15728880,
            0.0F,
            1.0F,
            0.0F
        );
    }

    private static double smooth(double a, double b, double x) {
        double t = Mth.clamp((x - a) / (b - a), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
