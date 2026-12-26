package com.dadjo.tripode.client;

import com.dadjo.tripode.anim.TripodRig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class ScanGun {
    static final double SIZE = 1.3;
    private static final double HINGE_R = 0.7;
    private static final double HINGE_Z = 1.05;
    private static final double LENS_Z = 2.7;
    private static final double FOCUS_Z = 5.2;
    private static final double TIP_R = -0.2;
    private static final double TIP_Z = 2.95;
    private static final int STILL = 0;
    private static final int PRONG = 1;
    private static final int RING = 2;
    private static final int FIN = 3;
    private static final Nano.Kit KIT = new Nano.Kit();
    static final double SMALL = 0.46;

    private ScanGun() {
    }

    private static double prongAngle(int p) {
        return (Math.PI / 2) + p * Math.PI * 2.0 / 3.0;
    }

    static ScanGun.Aim aim(TripodRig r, double t) {
        if (!(r.scanArm <= 0.001) && r.gunTip != null && r.gunDir != null && r.gunSide != null) {
            double shut = t < 0.0 ? 0.0 : Nano.smooth((t - 104.0) / 16.0);
            return aim(r.tent[5], r.gunJoint, r.gunTip, r.gunDir, r.gunSide, 1.3, r.scanArm, shut, t - 120.0, r.time());
        } else {
            return null;
        }
    }

    static ScanGun.Aim small(TripodRig r, int k) {
        TripodRig.HuntGun g = r.huntGuns[k];
        if (!(g.arm <= 0.001) && g.tip != null && g.dir != null && g.side != null) {
            double lock = !(g.t < 0.0) && !(g.t > 4.25) ? (g.t - 3.5) * 20.0 : -1.0;
            double shut = g.t < 0.0 ? 0.0 : Nano.smooth((g.t - 3.15) / 0.3500000000000001);
            return aim(r.tent[TripodRig.HUNTERS[k]], g.joint, g.tip, g.dir, g.side, 0.46, g.arm, shut, lock, r.time());
        } else {
            return null;
        }
    }

    private static ScanGun.Aim aim(Vec3[] chain, int last, Vec3 tip, Vec3 dir, Vec3 side, double size, double arm, double shut, double lock, double time) {
        ScanGun.Aim a = new ScanGun.Aim();
        Nano.Frame f = a.frame;
        f.size = size;
        f.fwd = dir;
        f.right = a.right = side;
        f.up = f.right.cross(f.fwd);
        f.chain = chain;
        f.last = last;
        double kick = lock >= 0.0 ? Math.exp(-lock / 3.5) * Math.min(1.0, lock + 0.3) : 0.0;
        f.at = tip.subtract(f.fwd.scale(0.7 * kick * size / 1.3));
        double ready = Nano.smooth((arm - 0.9) / 0.1);
        a.open = ready * (Mth.lerp(shut, 0.36 + 0.035 * Math.sin(time * 2.3), -0.05) + 0.3 * kick);
        a.lens = f.on(2.7);
        a.focus = f.on(5.2);
        double c = Math.cos(a.open);
        double s = Math.sin(a.open);

        for (int p = 0; p < 3; p++) {
            a.prongs[p] = f.on(prongAngle(p), 0.7 + -0.2 * c + 2.95 * s, 1.05 + 2.95 * c - -0.2 * s);
        }

        return a;
    }

    static void drawManual(PoseStack ps, MultiBufferSource buffers, Vec3 origin, TripodRig rig, Vec3[] chain,
                           com.dadjo.tripode.entity.ManualScanner scanner, int light) {
        if (scanner.arm() <= .001) return;
        Vec3 dir = Vec3.directionFromRotation(scanner.pitch(), scanner.yaw());
        Vec3 side = dir.cross(new Vec3(0, 1, 0)).normalize();
        double size = .115;
        int last = chain.length - 1;
        // Frame.on(2.7) is the optical centre. Keep it exactly on the authoritative tip.
        Vec3 housing = chain[last].subtract(dir.scale(LENS_Z * size));
        Aim a = aim(chain, last, housing, dir, side, size, scanner.arm(), 0, -1, rig.time());
        draw(ps, buffers, origin, a, scanner.arm(), 0, 0, 0, rig.time(), light);
    }

    static void drawSmall(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, int light) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();

        for (int k = 0; k < r.huntGuns.length; k++) {
            TripodRig.HuntGun g = r.huntGuns[k];
            heardSmall(g);
            ScanGun.Aim a = small(r, k);
            if (a != null && !(cam.distanceTo(a.frame.at) > 90.0) && ViewCone.sees(a.frame.at, a.frame.at, 6.0)) {
                boolean at = g.t >= 0.0 && g.t < 4.25;
                double lock = (g.t - 3.5) * 20.0;
                draw(
                    ps,
                    buffers,
                    o,
                    a,
                    g.arm,
                    at && lock >= 0.0 ? Math.exp(-lock / 6.0) : 0.0,
                    at ? Nano.smooth((g.t - 3.15) / 0.3500000000000001) : 0.0,
                    g.spin,
                    r.time(),
                    light
                );
            }
        }
    }

    private static void heardSmall(TripodRig.HuntGun g) {
        ClientLevel level = Minecraft.getInstance().level;
        double t = g.t;
        double then = g.heard;
        double was = g.armHeard;
        g.heard = t;
        g.armHeard = g.arm;
        if (level != null && g.tip != null) {
            Vec3 p = g.tip;
            if (t > then && then >= 0.0 && t < 4.25) {
                for (int k = 0; k < 3; k++) {
                    if (passed(then, t, 1.85 + 0.25 * k)) {
                        level.playLocalSound(p.x, p.y, p.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.9F, 1.75F + 0.12F * k, false);
                    }
                }

                if (passed(then, t, 3.15)) {
                    level.playLocalSound(p.x, p.y, p.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 1.0F, 1.9F, false);
                }

                if (passed(then, t, 3.5)) {
                    level.playLocalSound(p.x, p.y, p.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.2F, 2.0F, false);
                }
            }

            Nano.sounds(p, was, g.arm, 24.0, 1.4);
        }
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, double t, int light) {
        sounds(r, t);
        ScanGun.Aim a = aim(r, t);
        if (a != null) {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (!(cam.distanceTo(a.frame.at) > 260.0) && ViewCone.sees(a.frame.at, a.frame.at, 14.0)) {
                double lock = t - 120.0;
                draw(
                    ps,
                    buffers,
                    o,
                    a,
                    r.scanArm,
                    t >= 0.0 && lock >= 0.0 ? Math.exp(-lock / 6.0) : 0.0,
                    t < 0.0 ? 0.0 : Nano.smooth((t - 104.0) / 16.0),
                    r.gunSpin,
                    r.time(),
                    light
                );
            }
        }
    }

    private static void draw(
        PoseStack ps, MultiBufferSource buffers, Vec3 o, ScanGun.Aim a, double arm, double flash, double charge, double spin, double time, int light
    ) {
        Nano.State s = new Nano.State();
        s.arm = arm;
        s.time = time;
        s.flash = flash;
        s.charge = charge;
        s.light = light;
        s.far = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(a.frame.at) > (a.frame.size < 1.0 ? 1225 : 12100);
        double c = Math.cos(a.open);
        double sn = Math.sin(a.open);
        double ready = Nano.smooth((s.arm - 0.9) / 0.1);
        double up = Nano.smooth((s.arm - 0.92) / 0.08);
        Nano.draw(ps, buffers, o, a.frame, KIT, (p, m) -> {
            if (p.kind() == 1) {
                m[2] = 0.7 + p.r() * c + p.z() * sn;
                m[1] = 1.05 + p.z() * c - p.r() * sn;
                m[3] += a.open;
            } else if (p.kind() == 2) {
                m[0] += (p.which() % 2 == 0 ? 1.0 : -1.3) * (s.time * 1.4 + spin);
                m[1] += 0.16 * (p.which() + 1) * ready - 0.3 * s.flash;
            } else if (p.kind() == 3) {
                m[2] += 0.1 * up;
                m[3] += 0.2 * up + 0.2 * s.flash;
            }
        }, s);
    }

    private static void sounds(TripodRig r, double t) {
        ClientLevel level = Minecraft.getInstance().level;
        double arm = r.scanArm;
        double was = r.scanArmHeard;
        double then = r.scanHeard;
        r.scanArmHeard = arm;
        r.scanHeard = t;
        if (level != null && r.gunTip != null) {
            Vec3 p = r.gunTip;
            if (t > then && then >= 0.0) {
                for (int k = 0; k < 3; k++) {
                    if (passed(then, t, 46 + new int[]{0, 12, 22}[k])) {
                        level.playLocalSound(p.x, p.y, p.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 5.0F, 1.5F + 0.22F * k, false);
                    }
                }

                if (passed(then, t, 104.0)) {
                    level.playLocalSound(p.x, p.y, p.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 5.0F, 1.4F, false);
                }

                if (passed(then, t, 120.0)) {
                    level.playLocalSound(p.x, p.y, p.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 2.5F, 1.9F, false);
                }
            }

            Nano.sounds(p, was, arm, 64.0, 1.0);
        }
    }

    static boolean passed(double then, double now, double at) {
        return then < at && now >= at;
    }

    static {
        double full = Math.PI * 2;

        for (int j = 0; j < 10; j++) {
            double r = 0.3 + 0.042 * j;

            for (int k = 0; k < 6; k++) {
                KIT.add((k + j % 2 * 0.5) * full / 6.0, -5.0 + 0.5 * j, r, r * 1.13, 0.1, 0.64, 0.13, 0.02 + 0.042 * j, 0, j);
            }
        }

        for (int k = 0; k < 10; k++) {
            KIT.add(k * full / 10.0, -0.05, 0.8, 0.44, 0.24, 0.36, 0.0, 0.46 + 0.01 * k, 0, 0);
        }

        for (int k = 0; k < 10; k++) {
            KIT.add((k + 0.5) * full / 10.0, 0.28, 0.69, 0.36, 0.16, 0.2, 0.0, 0.5 + 0.01 * k, 0, 0);
        }

        for (int k = 0; k < 6; k++) {
            KIT.add((k + 0.5) * full / 6.0, 0.85, 0.6, 0.34, 0.2, 1.1, -0.06, 0.56 + 0.015 * k, 0, 0);
        }

        for (int k = 0; k < 9; k++) {
            KIT.add(k * full / 9.0, 1.42, 0.58, 0.42, 0.2, 0.2, 0.0, 0.62 + 0.01 * k, 0, 0);
        }

        for (int b = 0; b < 3; b++) {
            for (int k = 0; k < 8; k++) {
                double r = 0.44 - 0.055 * b;
                KIT.add(k * full / 8.0, 1.72 + 0.36 * b, r, r * 0.68, 0.11, 0.26, 0.0, 0.68 + 0.05 * b + 0.004 * k, 2, b);
            }
        }

        double[][] bow = new double[][]{{0.0, 0.2, 0.2}, {0.13, 0.72, 0.26}, {0.22, 1.24, 0.08}, {0.2, 1.74, -0.14}, {0.08, 2.2, -0.32}, {-0.1, 2.62, -0.42}};

        for (int p = 0; p < 3; p++) {
            for (int j = 0; j < bow.length; j++) {
                double w = 0.4 - 0.045 * j;
                KIT.add(prongAngle(p), bow[j][1], bow[j][0], w, 0.26 - 0.026 * j, 0.6, bow[j][2], 0.7 + 0.045 * j, 1, p);
                if (j < 4) {
                    KIT.add(prongAngle(p), bow[j][1], bow[j][0] + 0.19, 0.09, 0.2, 0.46, bow[j][2], 0.78 + 0.04 * j, 1, p);
                }
            }
        }

        for (int p = 0; p < 3; p++) {
            for (int jx = 0; jx < 2; jx++) {
                KIT.add(prongAngle(p) + (Math.PI / 3), -0.95 - 0.72 * jx, 0.86 - 0.1 * jx, 0.09, 0.62 - 0.14 * jx, 0.9, 0.2, 0.82 + 0.05 * jx, 3, jx);
            }
        }

        KIT.core = new double[][]{{0.2, 0.34}, {1.5, 0.34}, {1.7, 0.24}, {2.62, 0.2}};
        KIT.lens = 0.27;
    }

    static final class Aim {
        final Nano.Frame frame = new Nano.Frame();
        Vec3 right;
        Vec3 lens;
        Vec3 focus;
        final Vec3[] prongs = new Vec3[3];
        double open;
    }
}
