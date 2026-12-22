package com.dadjo.tripode.crawler;

import net.minecraft.world.phys.Vec3;

public final class Clamber {
    public static final int TICKS = 66;
    static final int SCREAMS_AT = 44;
    static final double RIM = 1.55;
    static final int[] CLAMPS_AT = new int[]{6, 12, 22, 26, 34, 38, 44, 48};
    static final int CLAMP_TICKS = 6;
    static final double[] ROW_ANGLE = new double[]{35.0, 75.0, 115.0, 155.0};

    private Clamber() {
    }

    private static double rise(double t) {
        return Strike.key(t, 0.0, -2.0, 10.0, -1.9, 14.0, -1.2, 18.0, -1.25, 24.0, -0.6, 28.0, -0.62, 36.0, 0.25, 40.0, 0.2, 46.0, 1.05, 58.0, 1.05, 66.0, 1.25);
    }

    private static double reach(double t) {
        return Strike.key(t, 30.0, 0.0, 46.0, 0.35, 66.0, 0.9);
    }

    static double lean(double t) {
        return Strike.key(t, 0.0, 0.05, 30.0, 0.25, 44.0, 1.1, 66.0, 1.3);
    }

    static double jaw(double t) {
        return Strike.key(t, 0.0, 0.1, 20.0, 0.6, 30.0, 0.3, 42.0, 0.4, 46.0, 1.15, 60.0, 1.05, 66.0, 0.7) + 0.06 * Math.sin(t * 3.0);
    }

    public static Vec3 center(Vec3 rim, Vec3 axis, Vec3 out, double t) {
        return rim.add(axis.scale(rise(t))).add(out.scale(reach(t)));
    }
}
