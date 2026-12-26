package com.dadjo.tripode.entity;

import com.dadjo.tripode.net.PilotCommand;
import static com.dadjo.tripode.net.PilotCommand.*;

/** Pure control and geometry checks, independent of game classes or a running level. */
public final class PilotCheck {
    private static int checks;

    private static void check(boolean pass) {
        if (!pass) throw new AssertionError("Pilot check failed at " + (checks + 1));
        checks++;
    }

    public static void main(String[] args) {
        for (int keys = 0; keys < 16; keys++) {
            boolean w = (keys & 1) != 0, s = (keys & 2) != 0;
            boolean a = (keys & 4) != 0, d = (keys & 8) != 0;
            byte chosen = direction((w ? 1 : 0) - (s ? 1 : 0), (a ? 1 : 0) - (d ? 1 : 0));
            byte turning = turn((w ? 1 : 0) - (s ? 1 : 0), (a ? 1 : 0) - (d ? 1 : 0));
            check(turning == (w && !s && a != d ? (a ? -1 : 1) : 0));
            check(legal(chosen, turning, 0, 0, (byte)0));
            check(chosen == (w != s ? (w ? FORWARD : BACK) : a != d ? (a ? LEFT : RIGHT) : STOP));
        }
        check(direction(1, 1) == FORWARD && direction(0, 1) == LEFT && direction(0, 0) == STOP);
        check(offset(FORWARD) == 0 && offset(BACK) == 180 && offset(LEFT) == -90 && offset(RIGHT) == 90);
        check(LEFT_ARM == 1 && RIGHT_ARM == 0);
        for (int i = -128; i <= 127; i++) {
            check(legal((byte)i, (byte)0, 0, 0, FIRE) == (i >= STOP && i <= RIGHT));
            check(legal(FORWARD, (byte)i, 90, 90, RIGHT_FIRE) == (Math.abs(i) <= 1));
            check(legal(LEFT, (byte)i, 90, 90, RIGHT_FIRE) == (i == 0));
            check(validAction((byte)i, 0) == (i >= NONE && i <= RECALL));
            check(validAction((byte)i, 123) == (i >= FOLLOW && i <= RECALL));
            check(!validAction((byte)i, -1));
        }
        check(!legal(STOP, (byte)0, Float.NaN, 0, FIRE));
        check(!legal(STOP, (byte)0, 0, Float.POSITIVE_INFINITY, FIRE));
        check(!legal(STOP, (byte)0, 0, -91, FIRE));
        check(!legal(STOP, (byte)0, 0, 0, (byte)(RIGHT_FIRE | FIRE)));
        check(!legal(STOP, (byte)0, 0, 0, (byte)(RIGHT_FIRE | CAPSULE)));
        check(!legal(STOP, (byte)0, 0, 0, (byte)32));
        check(legal(STOP, (byte)0, 0, 0, (byte)(FIRE | CAPSULE)));
        check(!legal(RIGHT, (byte)1, 360, 12, (byte)(HORN | LET_GO)));

        for (int yaw = -180; yaw <= 180; yaw++) {
            double x = Math.cos(Math.toRadians(yaw)), z = Math.sin(Math.toRadians(yaw));
            check(RayLimits.accepts(x, z, 0, RayLimits.DOWN) == (Math.abs(yaw) <= 60));
            // Manual aiming preserves the direction even directly behind the hull.
            double scale = RayLimits.pilotScale(Math.hypot(x, z));
            check(Math.abs(Math.atan2(z * scale, x * scale) - Math.toRadians(yaw)) < 1e-9);
        }
        for (int pitch = -89; pitch <= 89; pitch++) {
            double y = Math.tan(Math.toRadians(pitch));
            check(RayLimits.accepts(1, 0, y, RayLimits.DOWN) == (pitch >= -55));
            double scale = RayLimits.pilotScale(Math.hypot(y, 1));
            check(Math.abs(Math.atan2(y * scale, scale) - Math.toRadians(pitch)) < 1e-8);
        }
        check(RayLimits.pilotScale(0) == 0 && RayLimits.pilotScale(1e-7) == 0);
        for (double distance : new double[]{0.0001, 0.5, 1, 34.56, 35, 36, 37, 260}) {
            check(Math.abs(distance * RayLimits.pilotScale(distance) - Math.max(36, distance)) < 1e-8);
        }
        // At 130 ticks the second arm becomes available, while the first is still cooling.
        for (int tick = 0; tick <= 180; tick++) {
            check(RayLimits.ready(tick, 0, -100000, RayLimits.RELOAD) == (tick >= 179));
            check(RayLimits.ready(tick, -100000, 0, RayLimits.SHARED) == (tick >= 130));
        }
        check(!RayLimits.ready(129, -10000, 0, 0));
        check(RayLimits.ready(130, -10000, 0, 0));
        check(!RayLimits.ready(178, 0, -10000, RayLimits.RELOAD));
        check(RayLimits.ready(179, 0, -10000, RayLimits.RELOAD));
        check(!RayLimits.ready(179, 0, 130, RayLimits.RELOAD));
        check(!RayLimits.ready(100, -10000, -10000, RayLimits.SHARED));
        check(PilotCommand.smooth(-1) == 0 && PilotCommand.smooth(1.1) == 1);
        double last = 0;
        for (int i = 1; i <= 84; i++) {
            double u = PilotCommand.smooth(i / 84.0);
            check(u > last && u - last < 0.018);
            check(Math.abs(u + PilotCommand.smooth(1 - i / 84.0) - 1) < 1e-9);
            double outward = lateral(u, true), inward = lateral(1 - u, false);
            check(outward >= 0 && outward <= 1 && Math.abs(outward + inward - 1) < 1e-9);
            if (u <= 0.25) check(outward == 0 && inward == 1);
            last = u;
        }
        check(last == 1);
        System.out.println("Pilot checks passed: " + checks);
    }
}
