package com.dadjo.tripode.crawler;

import net.minecraft.util.Mth;

public final class Strike {
    public static final double COCKED = 0.12;
    public static final double IMPACT = 0.2;
    public static final double HIT_STOP = 0.08;
    public static final double LOOK_DOWN = 0.45;
    public static final double AT_SPIKE = 0.95;
    public static final double LOOK_ALONG = 1.15;
    public static final double AT_KNEE = 1.45;
    public static final double AT_HIP = 1.7;
    public static final double AT_HEAD = 2.0;
    public static final double LIFT_START = 1.6;
    public static final double LIFT_END = 2.3;
    public static final double SCREAM_END = 3.5;
    public static final double HAUL_END = 3.85;
    public static final double RELEASE = 4.05;
    public static final double LIE = 3.0;
    public static final double RISE = 1.4;
    public static final double CLEAR_HEAD = 1.0;
    static final int IMPACT_TICK = 4;
    static final int SCREAM_TICK = 46;
    static final int HAUL_TICK = 77;
    static final int RELEASE_TICK = 81;
    static final int END_TICK = 82;
    static final int LANDING_TIMEOUT = 200;
    static final double REACH = 3.5;
    static final float DAMAGE = 12.0F;
    static final int COOLDOWN = 600;
    static final int RETREAT_TICKS = 160;
    static final double RETREAT_DISTANCE = 28.0;
    static final int HUNT_TICKS = 600;

    private Strike() {
    }

    public static double key(double t, double... tv) {
        if (t <= tv[0]) {
            return tv[1];
        } else {
            for (int i = 0; i + 3 < tv.length; i += 2) {
                if (t < tv[i + 2]) {
                    double u = (t - tv[i]) / (tv[i + 2] - tv[i]);
                    return Mth.lerp(u * u * (3.0 - 2.0 * u), tv[i + 1], tv[i + 3]);
                }
            }

            return tv[tv.length - 1];
        }
    }

    public static enum Then {
        CHASE,
        RETREAT,
        VANISH;
    }
}
