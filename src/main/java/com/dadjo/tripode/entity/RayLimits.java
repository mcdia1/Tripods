package com.dadjo.tripode.entity;

/** Angles relative to a shoulder in the hull's horizontal reference frame. */
public final class RayLimits {
    static final double SIDE = Math.toRadians(60);
    static final double DOWN = Math.toRadians(55);
    public static final int SHARED = 130;
    public static final int RELOAD = 179;

    private RayLimits() {}

    static boolean accepts(double ahead, double lateral, double vertical, double down) {
        double flat = Math.hypot(ahead, lateral);
        return flat >= 0.001 && ahead >= flat * Math.cos(SIDE) - 1e-9 && -vertical <= flat * Math.tan(down) + 1e-9;
    }

    static double bearing(double ahead, double lateral) {
        return Math.clamp(Math.atan2(lateral, ahead), -SIDE, SIDE);
    }

    static double elevation(double vertical, double flat) {
        return Math.max(-DOWN, Math.atan2(vertical, flat));
    }

    static boolean ready(long now, long ownStart, long otherStart, long readyAt) {
        return now >= readyAt && now - ownStart >= 170 && now - otherStart >= SHARED;
    }
}
