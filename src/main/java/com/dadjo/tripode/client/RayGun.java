package com.dadjo.tripode.client;

import com.dadjo.tripode.anim.TripodRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class RayGun {
    private static final double SIZE = 1.6F;
    private static final int STILL = 0;
    private static final int CLAW = 1;
    private static final int RING = 2;
    private static final int HALO = 3;
    private static final int FIN = 4;
    private static final int SHIELD = 5;
    static final int CLAWS = 4;
    private static final double HINGE_R = 0.82;
    private static final double HINGE_Z = 0.75;
    private static final double LENS_Z = 2.6;
    private static final double TIP_R = -0.42;
    private static final double TIP_Z = 4.1;
    private static final Nano.Kit KIT = new Nano.Kit();
    private static final MeshModel.Part UPPER;
    private static final MeshModel.Part FOREARM;
    private static final MeshModel.Part ELBOW;
    private static final MeshModel.Part UPPER_LIGHT;
    private static final MeshModel.Part FOREARM_LIGHT;

    private RayGun() {
    }

    private static double angle(int p) {
        return (p + 0.5) * Math.PI * 2.0 / 4.0;
    }

    static double built(double t) {
        int c = 40;
        int f = 90;
        int k = 40;
        if (t < 0.0 || t >= c + f + k) {
            return 0.0;
        } else {
            return t < c + f + 8 ? Mth.clamp(t / 26.0, 0.0, 1.0) : Mth.clamp(1.0 - (t - c - f - 8.0) / (k - 9), 0.0, 1.0);
        }
    }

    static RayGun.Aim aim(TripodRig r, int i, double[] phase) {
        Vec3[] p = r.armChain[i];
        Vec3 dir = r.armHeadDir[i];
        if (p != null && p.length == 3 && dir != null) {
            RayGun.Aim a = new RayGun.Aim();
            Nano.Frame f = a.frame;
            f.size = 1.6F;
            f.fwd = dir;
            f.up = TripodRenderer.perp(r.up, dir);
            f.right = f.fwd.cross(f.up);
            f.chain = p;
            f.last = 2;
            a.t = phase[3];
            a.arm = built(a.t);
            int c = 40;
            int fi = 90;
            boolean charging = a.t >= 0.0 && a.t < c;
            a.fire = phase[2];
            a.charge = charging ? Nano.smooth((a.t - 12.0) / (c - 12)) : (a.fire > 0.5 ? 1.0 : a.arm * 0.4);
            double on = a.t - c;
            a.flash = on >= 0.0 && a.fire > 0.5 ? Math.exp(-on / 5.0) : 0.0;
            double push = a.fire > 0.5 ? 0.35 + 0.9 * a.flash + 0.06 * Math.sin(a.t * 5.3) : 0.0;
            f.at = p[2].subtract(dir.scale(push));
            double ready = Nano.smooth((a.arm - 0.55) / 0.45);
            a.open = -0.05
                + ready * (a.fire > 0.5 ? 0.52 + 0.03 * Math.sin(a.t * 3.7) + 0.16 * a.flash : 0.5 - 0.2 * a.charge + 0.02 * Math.sin(a.t * 2.9) * a.charge);
            a.lens = f.on(2.4);
            a.focus = f.on(5.6);
            double co = Math.cos(a.open);
            double s = Math.sin(a.open);

            for (int k = 0; k < 4; k++) {
                a.tips[k] = f.on(angle(k), 0.82 + -0.42 * co + 4.1 * s, 0.75 + 4.1 * co - -0.42 * s);
            }

            return a;
        } else {
            return null;
        }
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, int i, double[] phase, int light, int lod, double dim) {
        RayGun.Aim a = aim(r, i, phase);
        if (a != null) {
            double was = r.armHeard[i];
            r.armHeard[i] = a.arm;
            Nano.sounds(a.frame.at, was, a.arm, 110.0, 0.7);
            if (ViewCone.sees(a.frame.at, r.armChain[i][0], 14.0)) {
                arm(ps, buffers, o, r, i, a, light, lod, dim);
                Nano.State s = new Nano.State();
                s.arm = a.arm;
                s.time = r.time() + i * 1.7;
                s.charge = a.charge;
                s.flash = Math.max(a.flash, a.fire * (0.4 + 0.08 * Math.sin(a.t * 4.1)));
                s.light = light;
                s.dim = dim;
                s.coreOn = Math.max(0.3 + 0.05 * Math.sin(s.time * 1.3), Nano.smooth(a.arm));
                double co = Math.cos(a.open);
                double sn = Math.sin(a.open);
                double ready = Nano.smooth((a.arm - 0.85) / 0.15);
                double run = Math.max(0.0, Math.min(a.t, 130.0));
                double u = Math.min(1.0, run / 40.0);
                double spin = run <= 0.0 ? 0.0 : 5.0 * u * u * u + Math.max(0.0, run - 40.0) * 0.4;
                Nano.draw(ps, buffers, o, a.frame, KIT, (p, m) -> {
                    switch (p.kind()) {
                        case 1:
                            m[2] = 0.82 + p.r() * co + p.z() * sn;
                            m[1] = 0.75 + p.z() * co - p.r() * sn;
                            m[3] += a.open;
                            break;
                        case 2:
                            m[0] += (p.which() % 2 == 0 ? 1.0 : -1.3) * (spin + s.time * 0.8);
                            m[1] += 0.14 * p.which() * ready - 0.2 * a.flash;
                            break;
                        case 3:
                            m[0] -= spin * 0.8 + s.time * 0.5;
                            m[1] += 0.5 * a.charge + 0.08 * Math.sin(s.time * 3.0) + 0.9 * a.flash;
                            m[2] += 0.35 * a.fire - 0.35 * a.charge * (1.0 - a.fire);
                            break;
                        case 4:
                            m[3] += 0.25 * ready + 0.15 * a.fire;
                            break;
                        case 5:
                            m[2] += 0.14 * ready + 0.2 * a.fire;
                            m[3] += 0.12 * ready + 0.18 * a.fire;
                    }
                }, s);
            }
        }
    }

    private static void arm(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, int i, RayGun.Aim a, int light, int lod, double dim) {
        Vec3[] p = r.armChain[i];
        float s = 1.6F;
        double g = dim
            * Math.min(1.0, 0.16 + 0.04 * Math.sin(r.time() * 1.3 + i) + 0.5 * a.charge * (0.75 + 0.25 * Math.sin(a.t * (1.2 + 0.1 * a.t))) + 0.3 * a.fire);

        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = pass == 0
                ? buffers.getBuffer(RenderType.entityCutoutNoCull(TripodRenderer.ALIEN ? TripodRenderer.TEXTURE : Nano.TEXTURE))
                : Late.glow(buffers, RenderType.eyes(Nano.GLOW));

            for (int j = 0; j < 2; j++) {
                Vec3 d = p[j + 1].subtract(p[j]);
                double len = d.length();
                if (!(len < 1.0E-4)) {
                    Vec3 y = d.scale(1.0 / len);
                    Vec3 z = TripodRenderer.perp(r.fwd, y);
                    ps.pushPose();
                    TripodRenderer.place(ps, o, p[j], y.cross(z), y, z);
                    if (pass == 0 && j == 1) {
                        ps.pushPose();
                        ps.scale(s, s, s);
                        ELBOW.at(lod).drawShaded(ps.last(), vc, light, OverlayTexture.NO_OVERLAY);
                        ps.popPose();
                    }

                    ps.scale(s, (float)(len / 9.5), s);
                    if (pass == 0) {
                        (j == 0 ? UPPER : FOREARM).at(lod).drawShaded(ps.last(), vc, light, OverlayTexture.NO_OVERLAY);
                    } else {
                        (j == 0 ? UPPER_LIGHT : FOREARM_LIGHT).draw(ps.last(), vc, 15728880, OverlayTexture.NO_OVERLAY, Nano.heat(g, 1.0));
                    }

                    ps.popPose();
                }
            }
        }
    }

    static {
        KIT.swept = 9.0;
        KIT.crawl = 0.62;
        KIT.grain = 1.2;
        KIT.from = -13.0;
        KIT.to = 4.0;
        KIT.ring(8, 0.0, -0.15, 0.72, 0.6, 0.34, 0.6, 0.0, -1.0, 0.0, 0, 0);
        KIT.ring(10, 0.5, 0.38, 0.8, 0.54, 0.4, 0.5, 0.0, -1.0, 0.0, 0, 0);
        double[][] bow = new double[][]{
            {0.02, 0.2, 0.12}, {0.14, 0.85, 0.18}, {0.2, 1.5, 0.02}, {0.12, 2.15, -0.16}, {-0.04, 2.78, -0.28}, {-0.24, 3.35, -0.36}
        };

        for (int p = 0; p < 4; p++) {
            for (int j = 0; j < bow.length; j++) {
                KIT.add(angle(p), bow[j][1], bow[j][0], 0.62 - 0.075 * j, 0.36 - 0.04 * j, 0.74, bow[j][2], -1.0, 1, p);
            }
        }

        for (int j = 0; j < 8; j++) {
            double r = 0.78 + 0.03 * j;
            KIT.ring(8, j % 2 * 0.5, -5.4 + 0.66 * j, r, r * 0.84, 0.13, 0.84, 0.12, 0.02 + 0.045 * j, 0.0, 0, j);
        }

        KIT.ring(12, 0.0, -0.1, 1.16, 0.56, 0.34, 0.5, 0.0, 0.42, 0.008, 0, 0);

        for (int p = 0; p < 4; p++) {
            double a = angle(p) + (Math.PI / 4);
            KIT.add(a, 0.8, 1.06, 0.86, 0.2, 1.1, 0.2, 0.5 + 0.02 * p, 5, p);
            KIT.add(a, 1.5, 1.2, 0.7, 0.16, 0.8, 0.3, 0.56 + 0.02 * p, 5, p);
            KIT.add(a, 2.05, 1.36, 0.46, 0.14, 0.7, 0.4, 0.62 + 0.02 * p, 5, p);
        }

        for (int b = 0; b < 3; b++) {
            KIT.ring(9, 0.0, 1.1 + 0.5 * b, 0.56 - 0.05 * b, 0.4 - 0.03 * b, 0.13, 0.3, 0.0, 0.6 + 0.05 * b, 0.004, 2, b);
        }

        for (int p = 0; p < 4; p++) {
            for (int j = 0; j < 5; j++) {
                KIT.add(angle(p), bow[j][1] + 0.1, bow[j][0] + 0.27 - 0.02 * j, 0.36 - 0.04 * j, 0.22, 0.6, bow[j][2], 0.7 + 0.035 * j, 1, p);
            }

            KIT.add(angle(p), 3.9, -0.44, 0.17, 0.14, 0.7, -0.36, 0.88, 1, p);
        }

        KIT.ring(18, 0.0, 2.5, 2.25, 0.62, 0.24, 0.3, 0.0, 0.8, 0.003, 3, 0);
        KIT.ring(6, 0.0, 2.5, 2.5, 0.3, 0.42, 0.5, 0.0, 0.88, 0.006, 3, 0);

        for (int p = 0; p < 4; p++) {
            for (int j = 0; j < 2; j++) {
                KIT.add(angle(p) + (Math.PI / 4), -0.85 - 0.8 * j, 1.22 - 0.12 * j, 0.12, 0.72 - 0.16 * j, 0.95, 0.2, 0.84 + 0.04 * j, 4, j);
            }
        }

        KIT.core = new double[][]{{0.3, 0.42}, {1.3, 0.42}, {1.6, 0.34}, {2.3000000000000003, 0.28}};
        KIT.lens = 0.36;
        Nano.Piece up = new Nano.Piece();
        up.wheel(10, 0.0, 0.0, 0.0, 0.0, 0.98, 1.5, 0.42, 0.66).wheel(8, 0.5, 0.0, 0.0, 0.0, 0.5, 1.9, 0.5, 0.5);
        up.block(0.5, 4.9, 0.0, 0.3, 8.6, 0.62).block(-0.5, 4.9, 0.0, 0.3, 8.6, 0.62);

        for (int j = 0; j < 6; j++) {
            up.plate(Math.PI / 2, 1.9 + 1.22 * j, 0.5, 1.42 - 0.06 * j, 0.2, 1.5, 0.12);
        }

        for (double x : new double[]{-0.3, 0.3}) {
            up.block(x, 2.6, -0.56, 0.4, 3.2, 0.4).block(x, 5.6, -0.56, 0.2, 3.6, 0.2).block(x, 7.5, -0.5, 0.44, 0.6, 0.5);
        }

        for (double y : new double[]{2.2, 4.8, 7.6}) {
            up.ring(8, 0.5, y, 0.74, 0.62, 0.16, 0.34, 0.0);
        }

        UPPER = TripodRenderer.ALIEN ? up.steel() : up.part();
        Nano.Piece fore = new Nano.Piece();

        for (int k = 0; k < 4; k++) {
            double a = (k + 0.5) * Math.PI / 2.0;

            for (int j = 0; j < 3; j++) {
                fore.plate(a, 2.1 + 2.55 * j, 0.74 - 0.05 * j, 0.78 - 0.06 * j, 0.24, 2.4, -0.03);
            }

            fore.plate(a, 4.4, 0.86, 0.16, 0.2, 5.6, -0.02);
        }

        fore.ring(10, 0.0, 0.95, 0.82, 0.56, 0.3, 0.5, 0.0).ring(10, 0.5, 4.6, 0.78, 0.5, 0.2, 0.34, 0.0).ring(10, 0.0, 8.5, 0.68, 0.46, 0.26, 0.6, 0.0);

        for (int j = 0; j < 4; j++) {
            fore.plate(Math.PI / 2, 2.0 + 1.5 * j, 1.0 - 0.04 * j, 0.14, 0.8 - 0.12 * j, 0.7, -0.5);
        }

        FOREARM = TripodRenderer.ALIEN ? fore.steel() : fore.part();
        Nano.Piece elbow = new Nano.Piece();
        elbow.wheel(10, 0.0, 0.0, 0.0, 0.0, 0.82, 1.2, 0.4, 0.56)
            .wheel(8, 0.0, 0.82, 0.0, 0.0, 0.42, 0.34, 0.42, 0.44)
            .wheel(8, 0.0, -0.82, 0.0, 0.0, 0.42, 0.34, 0.42, 0.44);
        elbow.block(0.0, 0.5, -1.1, 0.34, 1.5, 0.9)
            .block(0.0, 1.3, -1.6, 0.26, 1.5, 0.7)
            .block(0.0, 2.1, -1.95, 0.18, 1.4, 0.45)
            .block(0.0, 2.9, -2.15, 0.1, 1.2, 0.24);
        ELBOW = TripodRenderer.ALIEN ? elbow.steel() : elbow.part();
        UPPER_LIGHT = new Nano.Piece().block(0.0, 5.0, 0.0, 0.34, 7.6, 0.3).part();
        FOREARM_LIGHT = new Nano.Piece().block(0.0, 4.8, 0.0, 0.62, 7.2, 0.62).part();
    }

    static final class Aim {
        final Nano.Frame frame = new Nano.Frame();
        Vec3 lens;
        Vec3 focus;
        final Vec3[] tips = new Vec3[4];
        double t;
        double arm;
        double charge;
        double fire;
        double flash;
        double open;
    }
}
