package com.dadjo.tripode.client;

import com.dadjo.tripode.anim.TripodRig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

final class LegGun {
    static final double SIZE = 2.6;
    private static final double RAIL_Z = 1.9;
    private static final double RAIL_R = 1.02;
    private static final double RAIL_LEN = 4.3;
    private static final double FOCUS_Z = 7.6;
    private static final double LOADED = 4.35;
    static final int RAILS = 4;
    private static final int METAL = -2565924;
    private static final int STILL = 0;
    private static final int RAIL = 1;
    private static final int RING = 2;
    private static final int FIN = 3;
    private static final Nano.Kit KIT = new Nano.Kit();

    private LegGun() {
    }

    private static double angle(int p) {
        return (p + 0.5) * Math.PI * 2.0 / 4.0;
    }

    static LegGun.Aim aim(TripodRig.Leg l) {
        if (l.gunRaised() && !(l.gunArmed < 0.003)) {
            Vec3 tip = l.joints[10];
            Vec3 back = l.joints[9];
            if (tip != null && back != null && !(tip.distanceToSqr(back) < 1.0E-6)) {
                LegGun.Aim a = new LegGun.Aim();
                Nano.Frame f = a.frame;
                f.size = 2.6;
                f.fwd = tip.subtract(back).normalize();
                f.up = TripodRenderer.perp(l.normal, f.fwd);
                f.right = f.fwd.cross(f.up);
                f.chain = l.joints;
                f.last = 10;
                double age = l.gunShotAge;
                a.flash = Math.exp(-age * 5.0);
                a.kick = age < 3.0 ? Math.exp(-age * 3.0) * Math.min(1.0, age * 12.0) : 0.0;
                f.at = tip.subtract(f.fwd.scale(2.2 * a.kick));
                a.open = 0.05 * Nano.smooth((l.gunArmed - 0.9) / 0.1) - 0.07 * l.gunCharge + 0.3 * a.kick;
                a.lens = f.on(1.8);
                a.focus = f.on(7.6);
                double c = Math.cos(a.open);
                double s = Math.sin(a.open);

                for (int p = 0; p < 4; p++) {
                    a.tips[p] = f.on(angle(p), 1.02 + 4.3 * s, 1.9 + 4.3 * c);
                }

                return a;
            } else {
                return null;
            }
        } else {
            return null;
        }
    }

    static Vec3 nose(TripodRig.Leg l) {
        LegGun.Aim a = l.gunArmed < 0.9 ? null : aim(l);
        return a == null ? null : a.frame.on(4.05).add(a.frame.fwd.scale(5.002499896287918));
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, TripodRig.Leg l, int light, double dim) {
        LegGun.Aim a = aim(l);
        if (a != null) {
            sounds(l, a);
            if (ViewCone.sees(a.frame.at, a.frame.at, 40.0)) {
                double time = r.time();
                double charge = l.gunCharge;
                double ready = Nano.smooth((l.gunArmed - 0.9) / 0.1);
                double age = l.gunShotAge;
                Nano.State s = new Nano.State();
                s.arm = l.gunArmed;
                s.time = time;
                s.flash = a.flash;
                s.charge = charge;
                s.light = light;
                s.dim = dim;
                s.metal = -2565924;
                double c = Math.cos(a.open);
                double sn = Math.sin(a.open);
                double spin = time * 0.9 + l.gunSpin + (age < 4.0 ? 9.0 * (1.0 - Math.exp(-age * 2.0)) : 0.0);
                Nano.draw(ps, buffers, o, a.frame, KIT, (p, m) -> {
                    if (p.kind() == 1) {
                        m[2] = 1.02 + p.r() * c + p.z() * sn;
                        m[1] = 1.9 + p.z() * c - p.r() * sn;
                        m[3] += a.open;
                    } else if (p.kind() == 2) {
                        m[0] += (p.which() % 2 == 0 ? 1.0 : -1.25) * spin;
                        m[1] += -charge * (0.35 + 0.62 * p.which()) + (2.4 + 0.9 * p.which()) * a.kick + 0.06 * Math.sin(time * 3.0 + p.which() * 2);
                        m[2] += 0.12 * Math.sin(time * 40.0 + p.which()) * charge * charge * 0.3 + 0.5 * a.kick;
                    } else if (p.kind() == 3) {
                        m[2] += 0.12 * ready;
                        m[3] += 0.22 * ready + 0.3 * a.kick;
                    }
                }, s);
                double slid = Nano.smooth((l.gunArmed - 0.82) / 0.18);
                if (slid > 0.01 && age > 4.0) {
                    ps.pushPose();
                    Nano.Frame f = a.frame;
                    TripodRenderer.place(ps, o, f.on(Mth.lerp(slid, 0.2, 4.35) - 0.3 * charge), f.right, f.fwd.scale(-1.0), f.right.cross(f.fwd.scale(-1.0)));
                    TripodPodRenderer.closed(ps, buffers, light, -2565924);
                    ps.popPose();
                }

                effects(l, a, charge, age);
            }
        }
    }

    private static void sounds(TripodRig.Leg l, LegGun.Aim a) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            Vec3 p = a.frame.at;
            if (l.gunArmedWas < 0.02 && l.gunArmed >= 0.02) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.IRON_DOOR_OPEN, SoundSource.HOSTILE, 8.0F, 0.5F, false);
            }

            if (ScanGun.passed(l.gunArmedWas, l.gunArmed, 0.9)) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.PISTON_CONTRACT, SoundSource.HOSTILE, 8.0F, 0.45F, false);
            }

            if (l.gunChargeWas <= 0.0 && l.gunCharge > 0.0) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 10.0F, 0.5F, false);
            }

            Nano.sounds(p, l.gunArmedWas, l.gunArmed, 130.0, 0.55);
        }
    }

    private static void effects(TripodRig.Leg l, LegGun.Aim a, double charge, double age) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            RandomSource rnd = level.random;
            if (charge > 0.0 && age > 4.0 && rnd.nextFloat() < 0.3 + 0.5 * charge) {
                Vec3 d = new Vec3(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).normalize().scale(2.0 + rnd.nextDouble() * 4.0);
                Vec3 m = a.focus;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, m.x + d.x, m.y + d.y, m.z + d.z, -d.x * 0.15, -d.y * 0.15, -d.z * 0.15);
            }

            if (age < 2.5 && rnd.nextFloat() < 0.7 * (1.0 - age / 2.5)) {
                Vec3 m = a.frame.on(rnd.nextDouble() * Math.PI * 2.0, 1.1, rnd.nextDouble() * 6.0);
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, m.x, m.y, m.z, rnd.nextGaussian() * 0.02, 0.06, rnd.nextGaussian() * 0.02);
            }
        }
    }

    static {
        KIT.swept = 13.0;
        KIT.crawl = 0.8;
        KIT.grain = 1.7;
        KIT.grains = 130;
        KIT.from = -20.0;
        KIT.to = 5.0;

        for (int j = 0; j < 10; j++) {
            double r = 0.92 + 0.022 * j;
            KIT.ring(9, j % 2 * 0.5, -6.9 + 0.68 * j, r, 0.68, 0.15, 0.86, 0.11, 0.02 + 0.036 * j, 0.0, 0, j);
        }

        KIT.ring(12, 0.0, -0.1, 1.38, 0.66, 0.42, 0.6, 0.0, 0.4, 0.008, 0, 0);
        KIT.ring(12, 0.5, 0.42, 1.2, 0.54, 0.3, 0.42, 0.0, 0.45, 0.008, 0, 0);
        KIT.ring(8, 0.5, 1.12, 1.04, 0.42, 0.28, 1.3, -0.05, 0.5, 0.01, 0, 0);
        KIT.ring(12, 0.0, 1.82, 1.04, 0.5, 0.32, 0.3, 0.0, 0.56, 0.008, 0, 0);

        for (int p = 0; p < 4; p++) {
            for (int j = 0; j < 6; j++) {
                double z = 0.35 + 0.74 * j;
                KIT.add(angle(p), z, j == 5 ? 0.06 : 0.0, 0.56 - 0.03 * j, 0.36 - 0.025 * j, 0.8, j == 5 ? 0.16 : 0.0, 0.6 + 0.045 * j, 1, p);
                if (j < 5) {
                    KIT.add(angle(p), z + 0.1, 0.26, 0.13, 0.26, 0.56, 0.06, 0.66 + 0.04 * j, 1, p);
                }
            }
        }

        for (int b = 0; b < 3; b++) {
            KIT.ring(14, 0.0, 2.75 + 1.15 * b, 1.78 - 0.12 * b, 0.62 - 0.04 * b, 0.2, 0.34, 0.0, 0.76 + 0.05 * b, 0.003, 2, b);
        }

        for (int p = 0; p < 4; p++) {
            for (int jx = 0; jx < 2; jx++) {
                KIT.add(angle(p) + (Math.PI / 4), -0.95 - 0.95 * jx, 1.5 - 0.14 * jx, 0.16, 0.95 - 0.22 * jx, 1.2, 0.22, 0.84 + 0.05 * jx, 3, jx);
            }
        }

        KIT.core = new double[][]{{0.1, 0.7}, {1.5, 0.7}, {1.75, 0.55}};
        KIT.lens = 0.55;
    }

    static final class Aim {
        final Nano.Frame frame = new Nano.Frame();
        Vec3 lens;
        Vec3 focus;
        final Vec3[] tips = new Vec3[4];
        double open;
        double flash;
        double kick;
    }
}
