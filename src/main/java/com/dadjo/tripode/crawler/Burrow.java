package com.dadjo.tripode.crawler;

public final class Burrow {
    public static final int TICKS = 80;

    private Burrow() {
    }

    static double tip(double t) {
        return Strike.key(t, 0.0, 0.0, 14.0, 0.7, 40.0, 0.85, 80.0, 1.0);
    }

    static double sink(double t) {
        return Strike.key(t, 0.0, 0.0, 12.0, -0.05, 24.0, -0.4, 40.0, -0.95, 56.0, -1.55, 70.0, -2.1, 80.0, -2.6);
    }

    static double creep(double t) {
        return Strike.key(t, 0.0, 0.0, 80.0, 0.4);
    }

    static double jaw(double t) {
        return Strike.key(t, 0.0, 0.2, 10.0, 0.95, 22.0, 0.5, 80.0, 0.6) + 0.08 * Math.sin(t * 2.3);
    }

    static double tuck(int row, double t) {
        double from = 26 + row * 7;
        double u = Math.max(0.0, Math.min(1.0, (t - from) / 16.0));
        return u * u * (3.0 - 2.0 * u);
    }
}
