package com.dadjo.tripode.client;

import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.HeatRay;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class GunLight {
    private static final int HOT = 16729620;
    private static final int RAY = 16734746;

    private GunLight() {
    }

    static double smooth(double u) {
        return Nano.smooth(u);
    }

    private static void drawnIn(VertexConsumer vc, Pose pose, Vec3 to, Vec3 fwd, double far, double wide, double power, double clock) {
        for (int k = 0; k < 3; k++) {
            double u = (clock * 1.5 + k / 3.0) % 1.0;
            ScanLight.ring(vc, pose, to.add(fwd.scale(far * (1.0 - u) * (1.0 - u))), fwd, wide * (0.2 + 0.8 * (1.0 - u)), power * Math.sin(Math.PI * u) * 0.8);
        }
    }

    static void leg(ScanLight.Frame w, VertexConsumer vc, Pose pose, TripodEntity e, TripodRig.Leg l) {
        LegGun.Aim a = LegGun.aim(l);
        if (a != null) {
            ScanLight.tint = 16729620;
            Camera camera = w.camera;
            double charge = l.gunCharge;
            double age = l.gunShotAge;
            double far = 1.0 + w.cam.distanceTo(a.focus) / 80.0;
            double clock = w.clock;
            Vec3 fwd = a.frame.fwd;
            double ready = smooth((l.gunArmed - 0.85) / 0.15);
            double c = age > 4.0 ? smooth(charge) : 0.0;
            ScanLight.glow(vc, pose, camera, a.lens, (2.2 + 2.0 * c) * far, ready * (0.35 + 0.4 * c), false);

            for (Vec3 p : a.tips) {
                ScanLight.glow(vc, pose, camera, p, (0.7 + 1.1 * c) * far, ready * (0.3 + 0.7 * c), false);
                if (c > 0.2) {
                    ScanLight.beam(vc, pose, p, a.focus, 0.5, smooth((c - 0.2) / 0.5) * (0.7 + 0.3 * Math.sin(clock * 61.0 + p.x)), false);
                }
            }

            if (c > 0.02) {
                drawnIn(vc, pose, a.focus, fwd, 15.0, 6.5, c, clock);
                ScanLight.glow(vc, pose, camera, a.focus, (1.0 + 4.2 * c + 0.4 * c * Math.sin(clock * 47.0)) * far, Math.min(1.0, 1.3 * c), c > 0.5);
            }

            Vec3 at = e.syncedLook();
            if (at.lengthSqr() > 1.0 && age > 4.0 && charge > 0.0) {
                ScanLight.beam(vc, pose, a.focus, at, 0.22, 0.6 * c, false);
                ScanLight.mark(w, at, Mth.lerp(smooth(charge), 9.5, 2.4), -2.2 * (1.0 - charge) * (1.0 - charge), smooth(charge / 0.3), 0.0, 0.12 * c);
            }

            if (!(age > 2.2)) {
                double flash = Math.exp(-age * 6.0);
                double gone = Math.exp(-age * 2.6);
                Vec3 m = a.focus;
                ScanLight.glow(vc, pose, camera, m, (4.0 + 17.0 * flash) * far, Math.min(1.0, 1.6 * flash), true);

                for (int k = 0; k < 4; k++) {
                    double t = age - 0.05 * k;
                    if (!(t < 0.0)) {
                        ScanLight.ring(
                            vc,
                            pose,
                            m.add(fwd.scale(2 + 7 * k + 14.0 * (1.0 - Math.exp(-t * 3.0)))),
                            fwd,
                            2.5 + (9 - k) * (1.0 - Math.exp(-t * 4.5)),
                            1.2 * Math.exp(-t * 4.2)
                        );
                    }
                }

                if (at.lengthSqr() > 1.0) {
                    double len = m.distanceTo(at);
                    double reach = Math.min(1.0, age * 120.0 / Math.max(1.0, len));
                    ScanLight.beam(vc, pose, m, m.lerp(at, reach), 1.5 * gone + 0.2, gone, false);
                    double hit = age - len / 120.0;
                    if (hit >= 0.0) {
                        ScanLight.mark(w, at, 2.4 + 6.0 * hit, 0.4 * hit, Math.exp(-hit * 4.0), 0.9 * Math.exp(-hit * 5.0), 0.7 * Math.exp(-hit * 3.0));
                    } else {
                        ScanLight.mark(w, at, 2.4, 0.0, 1.4, 0.0, 0.2);
                    }
                }
            }
        }
    }

    static void ray(ScanLight.Frame w, VertexConsumer vc, Pose pose, TripodEntity e, TripodRig r, int i, double[] phase) {
        RayGun.Aim a = RayGun.aim(r, i, phase);
        if (a != null && !(a.arm <= 0.01)) {
            ScanLight.tint = 16734746;
            Camera camera = w.camera;
            double clock = w.clock + i * 3.1;
            double far = 1.0 + w.cam.distanceTo(a.lens) / 80.0;
            double ready = smooth((a.arm - 0.6) / 0.4);
            double c = a.charge;
            Vec3 fwd = a.frame.fwd;
            boolean firing = a.fire > 0.5;
            boolean charging = a.t >= 0.0 && a.t < 40.0;
            ScanLight.glow(vc, pose, camera, a.lens, (1.2 + 1.4 * c) * far, ready * (0.3 + 0.6 * c), false);

            for (Vec3 p : a.tips) {
                ScanLight.glow(vc, pose, camera, p, (0.45 + 0.6 * c) * far, ready * (0.3 + 0.6 * c), false);
            }

            if (charging) {
                double g = smooth((a.t - 14.0) / 26.0);
                if (g > 0.01) {
                    for (Vec3 p : a.tips) {
                        ScanLight.beam(vc, pose, p, a.focus, 0.32, g * (0.7 + 0.3 * Math.sin(clock * 67.0 + p.y)), false);
                    }

                    ScanLight.beam(vc, pose, a.lens, a.focus, 0.3, g * 0.6, false);
                    drawnIn(vc, pose, a.focus, fwd, 8.0, 3.6, g, clock * 1.2);
                    ScanLight.glow(vc, pose, camera, a.focus, (0.8 + 2.4 * g + 0.25 * g * Math.sin(clock * 53.0)) * far, Math.min(1.0, 1.3 * g), g > 0.5);
                }

                Vec3 aim = e.rayAim(i);
                BlockHitResult hit = aim != null && !(aim.lengthSqr() < 1.0) ? strike(e, a.lens, aim.subtract(a.lens).normalize()) : null;
                if (hit != null) {
                    double u = a.t / 40.0;
                    ScanLight.beam(vc, pose, a.focus, hit.getLocation(), 0.16, 0.55 * smooth(u * 2.0), false);
                    if (hit.getType() == Type.BLOCK) {
                        ScanLight.mark(w, hit.getLocation(), Mth.lerp(smooth(u), 6.5, 1.7), 2.4 * (1.0 - u) * (1.0 - u), smooth(u * 3.0), 0.0, 0.15 * u);
                    }
                }
            } else if (firing) {
                BlockHitResult hit = strike(e, a.lens, fwd);
                Vec3 to = hit.getLocation();
                double on = a.t - 40.0;
                double left = 130.0 - a.t;
                double reach = Math.min(1.0, (on + 0.5) / 2.0);
                double k = smooth(left / 6.0) * (1.0 + 1.1 * a.flash);
                Vec3 end = a.lens.lerp(to, reach);
                ScanLight.ray(vc, pose, a.lens, end, (2.1 + 0.15 * Math.sin(clock * 49.0)) * k, Math.min(1.0, 0.4 + k));
                ScanLight.glow(vc, pose, camera, a.frame.on(3.4), (3.6 + 0.5 * Math.sin(clock * 57.0) + 8.0 * a.flash) * far, Math.min(1.0, k), true);

                for (int n = 0; n < 2; n++) {
                    double u = (clock * 2.6 + n * 0.5) % 1.0;
                    ScanLight.ring(vc, pose, a.frame.on(4.5 + 8.0 * u), fwd, 1.2 + 4.2 * u, 0.7 * k * Math.sin(Math.PI * u));
                }

                if (hit.getType() == Type.BLOCK && !(reach < 1.0)) {
                    double wide = Math.max(1.0, w.cam.distanceTo(to) / 60.0);
                    ScanLight.glow(vc, pose, camera, to, (4.4 + 0.8 * Math.sin(clock * 43.0)) * wide * k, 0.95 * k, true);
                    ScanLight.strike(w, to, clock * 2.4 % 1.0, k);
                }
            }
        }
    }

    static BlockHitResult strike(TripodEntity e, Vec3 from, Vec3 dir) {
        double reach = e.pilotId() >= 0 ? HeatRay.PILOT_RANGE : 154.0;
        return e.level().clip(new ClipContext(from, from.add(dir.scale(reach)), Block.COLLIDER, Fluid.NONE, e));
    }
}
