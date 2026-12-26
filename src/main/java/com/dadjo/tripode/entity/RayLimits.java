package com.dadjo.tripode.entity;

/** AI firing arc, pilot muzzle clearance, and shared server/HUD cooldown rules. */
public final class RayLimits {
    static final double MIN_AIM = 36; // Beyond the muzzle, 34.56 blocks from the shoulder.
    static final double SIDE = Math.toRadians(60);
    static final double DOWN = Math.toRadians(55);
    public static final int SHARED = 130;
    public static final int RELOAD = 179;

    private RayLimits() {}

    static boolean accepts(double ahead, double lateral, double vertical, double down) {
        double flat = Math.hypot(ahead, lateral);
        return flat >= 0.001 && ahead >= flat * Math.cos(SIDE) - 1e-9 && -vertical <= flat * Math.tan(down) + 1e-9;
    }

    // A pilot may aim in any direction. A degenerate vector needs a fallback direction.
    static double pilotScale(double distance) {
        return distance < 1.0e-4 ? 0 : Math.max(1, MIN_AIM / distance);
    }

    public static boolean ready(long now, long ownStart, long otherStart, long readyAt) {
        return now >= readyAt && now - ownStart >= 170 && now - otherStart >= SHARED;
    }
}
