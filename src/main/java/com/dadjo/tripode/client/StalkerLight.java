package com.dadjo.tripode.client;

import com.dadjo.tripode.stalker.StalkerEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class StalkerLight {
    private static final LampBeam BEAM = new LampBeam(30.0F, (float)Math.atan(0.2), 0.0F, 7.0F);
    private static final float R = 2.0240002F;
    private static final float G = 2.112F;
    private static final float B = 2.2F;

    private StalkerLight() {
    }

    static double power(StalkerEntity e, float pt) {
        if (!e.isAlive()) {
            return 0.0;
        } else {
            double on = e.tickCount + pt;
            double st = e.stateTime(pt);
            switch (e.state()) {
                case WRECK:
                    return 0.0;
                case KO:
                    if (st > 16.0) {
                        return 0.0;
                    }

                    double s = Math.sin(st * 3.1) * Math.sin(st * 1.3 + 0.5);
                    return s > st / 16.0 - 0.4 ? 0.9 * (1.0 - st / 16.0) : 0.02;
                case REBOOT:
                    return stutter(st, 24.0);
                default:
                    if (on < 45.0) {
                        return stutter(on, 45.0);
                    } else {
                        double p = 1.0 - 0.035 * Math.max(0.0, Math.sin(on * 1.7) * Math.sin(on * 0.37 + 2.0) * Math.sin(on * 5.3));
                        switch (e.state()) {
                            case PATROL:
                                if (Math.sin(on * 0.53 + e.getId()) * Math.sin(on * 0.071) > 0.93) {
                                    p *= 0.3;
                                }
                                break;
                            case SPOT:
                                p *= 1.15;
                                break;
                            case FLASH:
                                p *= 1.0 + 3.5 * Math.sin(Math.PI * Mth.clamp(st / 10.0, 0.0, 1.0));
                        }

                        return p;
                    }
            }
        }
    }

    private static double stutter(double t, double over) {
        if (t >= over) {
            return 1.0;
        } else {
            double s = Math.sin(t * 2.3) * Math.sin(t * 0.9 + 1.0);
            return s > (over - t) / (over * 1.33) ? 0.6 + 0.4 * t / over : 0.04;
        }
    }

    static void offer(StalkerEntity e, Vec3[] glass, Vec3[] aim, Vec3 up, double power) {
        if (!(power <= 0.01)) {
            int key = e.getId() * 8;
            Vec3 mid = aim[0].add(aim[1]).normalize();
            double apart = Math.acos(Mth.clamp(aim[0].dot(aim[1]), -1.0, 1.0));
            if (apart < Math.toRadians(6.0)) {
                LambentLamps.pair(e, key, BEAM, glass[0], glass[1], mid, up, power, 2.0240002F, 2.112F, 2.2F);
            } else {
                for (int k = 0; k < 2; k++) {
                    LambentLamps.spot(e, key + 1 + k, BEAM, glass[k], aim[k], power, 2.0240002F, 2.112F, 2.2F, false);
                }
            }
        }
    }
}
