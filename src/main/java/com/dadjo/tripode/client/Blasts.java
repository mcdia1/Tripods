package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class Blasts {
    private static final ResourceLocation FIRE = tex("tripode_blast_fire");
    private static final ResourceLocation SMOKE = tex("tripode_blast_smoke");
    private static final ResourceLocation RING = tex("tripode_blast_ring");
    private static final ResourceLocation SPARK = tex("tripode_blast_spark");
    private static final ResourceLocation FLASH = tex("tripode_blast_flash");
    private static final ResourceLocation BODY = TripodRenderer.TEXTURE;
    private static final int FLAME = 0;
    private static final int SMOKE_PUFF = 1;
    private static final int EMBER = 2;
    private static final int FLASH_ = 3;
    private static final int SHOCK = 4;
    private static final int PIECE = 5;
    private static final int DUST = 6;
    private static final Map<TripodEntity, Blasts.State> STATES = new WeakHashMap<>();
    private static MeshModel.Part piece;

    private static ResourceLocation tex(String name) {
        return Ids.of("tripode", "textures/entity/" + name + ".png");
    }

    private Blasts() {
    }

    private static double now(TripodEntity e, float pt) {
        return ((float)e.level().getGameTime() + pt) / 20.0;
    }

    public static void blast(TripodEntity e, Vec3 at, double p, boolean ground, boolean pieces) {
        Blasts.State st = STATES.computeIfAbsent(e, kx -> new Blasts.State());
        RandomSource rnd = e.level().random;
        double t = now(e, 0.0F);
        double floor = TripodEntity.groundAt(e.level(), at.x, at.z, at.y + 4.0);
        Blasts.Fx f = fx(st, 3, at, Vec3.ZERO, t, 0.5, 14.0 * p, 44.0 * p);
        int flames = (int)(18.0 + 16.0 * p);

        for (int k = 0; k < flames; k++) {
            Vec3 d = dir(rnd, ground ? 0.9 : 0.35);
            double speed = (3.0 + 9.0 * rnd.nextDouble()) * Math.sqrt(p) * 2.2;
            Blasts.Fx fl = fx(
                st,
                0,
                at.add(d.scale(rnd.nextDouble() * 2.0 * p)),
                d.scale(speed * 1.3),
                t + rnd.nextDouble() * 0.15,
                1.1 + 1.3 * rnd.nextDouble(),
                4.0 * p,
                (9.0 + 8.0 * rnd.nextDouble()) * p
            );
            fl.drag = 3.2;
            fl.rise = 3.0;
        }

        int puffs = (int)(14.0 + 14.0 * p);

        for (int k = 0; k < puffs; k++) {
            Vec3 d = dir(rnd, ground ? 0.6 : 0.2);
            double speed = (1.5 + 5.0 * rnd.nextDouble()) * Math.sqrt(p) * 1.6;
            Blasts.Fx s = fx(
                st,
                1,
                at.add(d.scale(rnd.nextDouble() * 2.0 * p)),
                d.scale(speed).add(0.0, 1.5, 0.0),
                t + 0.08 + rnd.nextDouble() * 0.6,
                6.0 + 7.0 * rnd.nextDouble(),
                5.0 * p,
                (14.0 + 14.0 * rnd.nextDouble()) * p
            );
            s.drag = 1.1;
            s.rise = 2.5 + 2.0 * rnd.nextDouble();
            s.shade = 0.2 + 0.2 * rnd.nextDouble();
        }

        int embers = (int)(30.0 * p);

        for (int k = 0; k < embers; k++) {
            Vec3 d = dir(rnd, 0.5);
            Blasts.Fx s = fx(
                st, 2, at, d.scale((12.0 + 26.0 * rnd.nextDouble()) * Math.sqrt(p)), t, 0.8 + 1.8 * rnd.nextDouble(), 0.35 + 0.4 * rnd.nextDouble(), 0.0
            );
            s.drag = 0.6;
            s.rise = -16.0;
            s.ground = floor;
        }

        if (pieces) {
            int n = (int)(3.0 + 3.0 * p);

            for (int k = 0; k < n; k++) {
                Vec3 d = dir(rnd, 0.7);
                Blasts.Fx pc = fx(
                    st, 5, at, d.scale((8.0 + 14.0 * rnd.nextDouble()) * Math.sqrt(p)), t, 12.0 + 6.0 * rnd.nextDouble(), 0.8 + 0.9 * rnd.nextDouble(), 0.0
                );
                pc.rise = -24.0;
                pc.drag = 0.15;
                pc.axis = dir(rnd, 0.0);
                pc.angle = rnd.nextDouble() * 360.0;
                pc.turnRate = (rnd.nextDouble() - 0.5) * 900.0;
                pc.ground = floor;
            }
        }

        if (ground && !Double.isNaN(floor)) {
            Vec3 g = new Vec3(at.x, floor + 0.4, at.z);
            fx(st, 4, g, Vec3.ZERO, t, 1.8, 2.0, 34.0 * p);
            int wall = (int)(26.0 * p);

            for (int k = 0; k < wall; k++) {
                double a = k * Math.PI * 2.0 / wall + rnd.nextDouble() * 0.2;
                Vec3 d = new Vec3(Math.cos(a), 0.0, Math.sin(a));
                Blasts.Fx w = fx(
                    st,
                    6,
                    g.add(d.scale(3.0 * p)),
                    d.scale((14.0 + 10.0 * rnd.nextDouble()) * p).add(0.0, 1.0 + rnd.nextDouble() * 2.0, 0.0),
                    t + rnd.nextDouble() * 0.15,
                    4.0 + 3.0 * rnd.nextDouble(),
                    4.0 * p,
                    (12.0 + 8.0 * rnd.nextDouble()) * p
                );
                w.drag = 1.6;
                w.rise = 0.8;
                w.shade = 0.35 + 0.15 * rnd.nextDouble();
            }
        }
    }

    public static void burn(TripodEntity e, Vec3 at, double strength, double dt) {
        if (!(strength <= 0.01)) {
            Blasts.State st = STATES.computeIfAbsent(e, k -> new Blasts.State());
            RandomSource rnd = e.level().random;
            double t = now(e, 0.0F);
            if (rnd.nextDouble() < dt * 22.0 * strength) {
                Blasts.Fx fl = fx(
                    st,
                    0,
                    at.add(rnd.nextGaussian() * 2.5, 0.0, rnd.nextGaussian() * 2.5),
                    new Vec3(rnd.nextGaussian() * 0.6, 4.0 + 3.0 * rnd.nextDouble(), rnd.nextGaussian() * 0.6),
                    t,
                    0.9 + 0.6 * rnd.nextDouble(),
                    2.5 + 2.0 * strength,
                    5.0 + 5.0 * strength
                );
                fl.drag = 0.8;
                fl.rise = 2.0;
            }

            if (rnd.nextDouble() < dt * 4.0 * (0.3 + strength)) {
                Blasts.Fx s = fx(
                    st,
                    1,
                    at.add(rnd.nextGaussian(), 1.5, rnd.nextGaussian()),
                    new Vec3(rnd.nextGaussian() * 0.5, 2.5 + 2.0 * rnd.nextDouble(), rnd.nextGaussian() * 0.5),
                    t,
                    10.0 + 6.0 * rnd.nextDouble(),
                    4.0,
                    14.0 + 10.0 * rnd.nextDouble()
                );
                s.drag = 0.4;
                s.rise = 1.2;
                s.shade = 0.16 + 0.14 * rnd.nextDouble();
            }

            if (rnd.nextDouble() < dt * 6.0 * strength) {
                Blasts.Fx s = fx(
                    st, 2, at, new Vec3(rnd.nextGaussian() * 2.0, 4.0 + 5.0 * rnd.nextDouble(), rnd.nextGaussian() * 2.0), t, 1.5 + rnd.nextDouble(), 0.25, 0.0
                );
                s.rise = -6.0;
                s.drag = 0.4;
            }
        }
    }

    private static Blasts.Fx fx(Blasts.State st, int kind, Vec3 at, Vec3 vel, double born, double life, double size0, double size1) {
        return fx(st.fx, kind, at, vel, born, life, size0, size1);
    }

    private static Blasts.Fx fx(List<Blasts.Fx> into, int kind, Vec3 at, Vec3 vel, double born, double life, double size0, double size1) {
        Blasts.Fx f = new Blasts.Fx();
        f.kind = kind;
        f.at = at;
        f.vel = vel;
        f.born = born;
        f.life = life;
        f.size0 = size0;
        f.size1 = size1;
        f.spin = Math.random() * Math.PI * 2.0;
        f.turn = (Math.random() - 0.5) * 1.2;
        into.add(f);
        return f;
    }

    private static Vec3 dir(RandomSource rnd, double up) {
        Vec3 d = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() + up * 2.0, rnd.nextGaussian());
        return d.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 1.0, 0.0) : d.normalize();
    }

    public static void draw(TripodEntity e, PoseStack ps, MultiBufferSource buffers, Vec3 o, float pt, int light) {
        Blasts.State st = STATES.get(e);
        if (st != null && !st.fx.isEmpty()) {
            double t = now(e, pt);
            double dt = st.last < 0.0 ? 0.0 : Mth.clamp(t - st.last, 0.0, 0.1);
            st.last = t;
            if (!Minecraft.getInstance().isPaused()) {
                for (Blasts.Fx f : st.fx) {
                    if (!(t < f.born)) {
                        f.vel = f.vel.scale(Math.exp(-f.drag * dt)).add(0.0, f.rise * dt, 0.0);
                        if (f.kind != 5 || !f.landed) {
                            f.at = f.at.add(f.vel.scale(dt));
                            if (f.kind == 5) {
                                f.angle = f.angle + f.turnRate * dt;
                                if (!Double.isNaN(f.ground) && f.at.y <= f.ground + 0.6) {
                                    if (f.vel.y < -6.0) {
                                        f.vel = new Vec3(f.vel.x * 0.4, -f.vel.y * 0.25, f.vel.z * 0.4);
                                        f.turnRate *= 0.4;
                                        dustAt(e, st, f.at, t);
                                    } else {
                                        f.landed = true;
                                        f.vel = Vec3.ZERO;
                                    }

                                    f.at = new Vec3(f.at.x, f.ground + 0.6, f.at.z);
                                }
                            }

                            if (f.kind == 2 && !Double.isNaN(f.ground) && f.at.y < f.ground) {
                                f.life = Math.min(f.life, t - f.born);
                            }
                        }
                    }
                }

                st.fx.removeIf(fx -> t - fx.born > fx.life);
                st.fx.addAll(st.later);
                st.later.clear();
            }

            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Pose pose = ps.last();
            VertexConsumer body = buffers.getBuffer(RenderType.entityCutoutNoCull(BODY));
            if (piece == null) {
                piece = MeshModel.load("/assets/tripode/mesh/tripode_cannon_mesh.json").parts.get("gun_plate");
            }

            for (Blasts.Fx fx : st.fx) {
                if (fx.kind == 5 && !(t < fx.born)) {
                    double sink = Math.max(0.0, t - fx.born - (fx.life - 2.0)) * 0.8;
                    ps.pushPose();
                    ps.translate(fx.at.x - o.x, fx.at.y - o.y - sink, fx.at.z - o.z);
                    ps.mulPose(Axis.of(new Vector3f((float)fx.axis.x, (float)fx.axis.y, (float)fx.axis.z)).rotationDegrees((float)fx.angle));
                    float s = (float)(1.6F * fx.size0);
                    ps.scale(s, s, s);
                    piece.drawShaded(ps.last(), body, light, OverlayTexture.NO_OVERLAY);
                    ps.popPose();
                }
            }

            List<Blasts.Fx> soft = new ArrayList<>();

            for (Blasts.Fx fxx : st.fx) {
                if ((fxx.kind == 1 || fxx.kind == 6) && t >= fxx.born) {
                    soft.add(fxx);
                }
            }

            soft.sort((ax, b) -> Double.compare(b.at.distanceToSqr(cam), ax.at.distanceToSqr(cam)));
            VertexConsumer smoke = buffers.getBuffer(RenderType.entityTranslucent(SMOKE));

            for (Blasts.Fx fxxx : soft) {
                double u = (t - fxxx.born) / fxxx.life;
                double size = fxxx.size0 + (fxxx.size1 - fxxx.size0) * Math.pow(u, 0.5);
                double alpha = Math.min(1.0, u * 10.0) * Math.pow(1.0 - u, 1.3) * (fxxx.kind == 6 ? 0.75 : 0.9);
                double hot = fxxx.kind == 1 ? Math.max(0.0, 1.0 - (t - fxxx.born) * 1.6) : 0.0;
                int r;
                int g;
                int b;
                if (fxxx.kind == 6) {
                    r = (int)(255.0 * (fxxx.shade + 0.1));
                    g = (int)(255.0 * (fxxx.shade + 0.04));
                    b = (int)(255.0 * fxxx.shade);
                } else {
                    double base = fxxx.shade * 255.0;
                    r = (int)Mth.clamp(base + 190.0 * hot, 0.0, 255.0);
                    g = (int)Mth.clamp(base + 80.0 * hot, 0.0, 255.0);
                    b = (int)Mth.clamp(base + 20.0 * hot, 0.0, 255.0);
                }

                billboard(
                    smoke, pose, fxxx, o, cam, t, size, r, g, b, alpha, LightTexture.pack(Math.max(LightTexture.block(light), 7), LightTexture.sky(light))
                );
            }

            VertexConsumer fire = Late.glow(buffers, RenderType.eyes(FIRE));

            for (Blasts.Fx fxxx : st.fx) {
                if (fxxx.kind == 0 && !(t < fxxx.born)) {
                    double u = (t - fxxx.born) / fxxx.life;
                    double size = fxxx.size0 + (fxxx.size1 - fxxx.size0) * Math.pow(u, 0.4);
                    int c = heat(u);
                    double k = Math.pow(1.0 - u, 0.6);
                    billboard(fire, pose, fxxx, o, cam, t, size, (int)((c >> 16 & 0xFF) * k), (int)((c >> 8 & 0xFF) * k), (int)((c & 0xFF) * k), 1.0, 15728880);
                }
            }

            VertexConsumer sparks = Late.glow(buffers, RenderType.eyes(SPARK));

            for (Blasts.Fx fxxxx : st.fx) {
                if (fxxxx.kind == 2 && !(t < fxxxx.born)) {
                    double u = (t - fxxxx.born) / fxxxx.life;
                    streak(sparks, pose, fxxxx, o, cam, (int)(255.0 * (1.0 - 0.3 * u)), (int)(200.0 * (1.0 - 0.6 * u)), (int)(90.0 * (1.0 - u)), 1.0 - u * u);
                }
            }

            VertexConsumer flash = Late.glow(buffers, RenderType.eyes(FLASH));

            for (Blasts.Fx fxxxxx : st.fx) {
                if (fxxxxx.kind == 3 && !(t < fxxxxx.born)) {
                    double u = (t - fxxxxx.born) / fxxxxx.life;
                    double size = fxxxxx.size0 + (fxxxxx.size1 - fxxxxx.size0) * Math.pow(u, 0.3);
                    double k = Math.pow(1.0 - u, 2.0);
                    billboard(flash, pose, fxxxxx, o, cam, t, size, (int)(255.0 * k), (int)(235.0 * k), (int)(190.0 * k), 1.0, 15728880);
                }
            }

            VertexConsumer ring = buffers.getBuffer(RenderType.entityTranslucent(RING));

            for (Blasts.Fx fxxxxxx : st.fx) {
                if (fxxxxxx.kind == 4 && !(t < fxxxxxx.born)) {
                    double u = (t - fxxxxxx.born) / fxxxxxx.life;
                    double r = fxxxxxx.size0 + (fxxxxxx.size1 - fxxxxxx.size0) * (1.0 - Math.pow(1.0 - u, 2.2));
                    double a = Math.pow(1.0 - u, 1.4) * 0.85;
                    Vec3 c = fxxxxxx.at.subtract(o);
                    int sh = 150;
                    quad(
                        ring,
                        pose,
                        c.add(-r, 0.0, -r),
                        c.add(r, 0.0, -r),
                        c.add(r, 0.0, r),
                        c.add(-r, 0.0, r),
                        sh,
                        (int)(sh * 0.93),
                        (int)(sh * 0.82),
                        a,
                        light,
                        new Vec3(0.0, 1.0, 0.0)
                    );
                }
            }
        }
    }

    private static void dustAt(TripodEntity e, Blasts.State st, Vec3 at, double t) {
        RandomSource rnd = e.level().random;

        for (int k = 0; k < 4; k++) {
            Blasts.Fx w = fx(
                st.later,
                6,
                at,
                new Vec3(rnd.nextGaussian() * 3.0, 1.0 + rnd.nextDouble() * 2.0, rnd.nextGaussian() * 3.0),
                t,
                2.5 + rnd.nextDouble() * 2.0,
                2.0,
                6.0
            );
            w.drag = 1.5;
            w.rise = 0.4;
            w.shade = 0.38;
        }
    }

    private static int heat(double u) {
        double[][] stops = new double[][]{
            {0.0, 255.0, 245.0, 215.0}, {0.15, 255.0, 215.0, 110.0}, {0.38, 255.0, 140.0, 35.0}, {0.65, 200.0, 55.0, 12.0}, {1.0, 50.0, 10.0, 4.0}
        };

        for (int i = 0; i + 1 < stops.length; i++) {
            if (u <= stops[i + 1][0]) {
                double k = (u - stops[i][0]) / (stops[i + 1][0] - stops[i][0]);
                int r = (int)Mth.lerp(k, stops[i][1], stops[i + 1][1]);
                int g = (int)Mth.lerp(k, stops[i][2], stops[i + 1][2]);
                int b = (int)Mth.lerp(k, stops[i][3], stops[i + 1][3]);
                return r << 16 | g << 8 | b;
            }
        }

        return 3279364;
    }

    private static void billboard(
        VertexConsumer vc, Pose pose, Blasts.Fx f, Vec3 o, Vec3 cam, double t, double size, int r, int g, int b, double alpha, int light
    ) {
        Vec3 to = cam.subtract(f.at);
        if (!(to.lengthSqr() < 1.0E-6)) {
            to = to.normalize();
            Vec3 x = to.cross(new Vec3(0.0, 1.0, 0.0));
            if (x.lengthSqr() < 1.0E-4) {
                x = new Vec3(1.0, 0.0, 0.0);
            }

            x = x.normalize();
            Vec3 y = x.cross(to).normalize();
            double a = f.spin + f.turn * (t - f.born);
            Vec3 ax = x.scale(Math.cos(a)).add(y.scale(Math.sin(a))).scale(size / 2.0);
            Vec3 ay = y.scale(Math.cos(a)).subtract(x.scale(Math.sin(a))).scale(size / 2.0);
            Vec3 c = f.at.subtract(o);
            quad(vc, pose, c.subtract(ax).subtract(ay), c.add(ax).subtract(ay), c.add(ax).add(ay), c.subtract(ax).add(ay), r, g, b, alpha, light, to);
        }
    }

    private static void streak(VertexConsumer vc, Pose pose, Blasts.Fx f, Vec3 o, Vec3 cam, int r, int g, int b, double alpha) {
        Vec3 v = f.vel;
        double speed = v.length();
        if (!(speed < 0.001)) {
            Vec3 along = v.scale(1.0 / speed);
            Vec3 to = cam.subtract(f.at).normalize();
            Vec3 side = along.cross(to);
            if (!(side.lengthSqr() < 1.0E-6)) {
                side = side.normalize().scale(f.size0 * 0.5);
                Vec3 c = f.at.subtract(o);
                Vec3 back = along.scale(-Math.min(6.0, speed * 0.07 + 0.4));
                Vec3 p0 = c.add(back).subtract(side);
                Vec3 p1 = c.subtract(side);
                Vec3 p2 = c.add(side);
                Vec3 p3 = c.add(back).add(side);
                quad(vc, pose, p0, p1, p2, p3, r, g, b, alpha, 15728880, to);
            }
        }
    }

    private static void quad(VertexConsumer vc, Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int r, int g, int bl, double alpha, int light, Vec3 n) {
        vtx(vc, pose, a, 0.0F, 1.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, b, 1.0F, 1.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, c, 1.0F, 0.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, d, 0.0F, 0.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, d, 0.0F, 0.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, c, 1.0F, 0.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, b, 1.0F, 1.0F, r, g, bl, alpha, light, n);
        vtx(vc, pose, a, 0.0F, 1.0F, r, g, bl, alpha, light, n);
    }

    private static void vtx(VertexConsumer vc, Pose pose, Vec3 p, float u, float v, int r, int g, int b, double alpha, int light, Vec3 n) {
        int a = (int)(255.0 * Mth.clamp(alpha, 0.0, 1.0));
        Vtx.put(
            vc,
            pose,
            (float)p.x,
            (float)p.y,
            (float)p.z,
            a << 24 | Mth.clamp(r, 0, 255) << 16 | Mth.clamp(g, 0, 255) << 8 | Mth.clamp(b, 0, 255),
            u,
            v,
            OverlayTexture.NO_OVERLAY,
            light,
            (float)n.x,
            (float)n.y,
            (float)n.z
        );
    }

    private static final class Fx {
        int kind;
        Vec3 at;
        Vec3 vel;
        double born;
        double life;
        double size0;
        double size1;
        double spin;
        double turn;
        double drag;
        double rise;
        double shade;
        double ground = Double.NaN;
        Vec3 axis = new Vec3(0.0, 1.0, 0.0);
        double angle;
        double turnRate;
        boolean landed;
    }

    private static final class State {
        final List<Blasts.Fx> fx = new ArrayList<>();
        final List<Blasts.Fx> later = new ArrayList<>();
        double last = -1.0;
    }
}
