package com.dadjo.tripode.net;

/** Wire values and controls shared by the client and the authoritative server. */
public final class PilotCommand {
    public static final byte STOP = 0, FORWARD = 1, BACK = 2, LEFT = 3, RIGHT = 4;
    public static final byte FIRE = 1, HORN = 2, LET_GO = 4, CAPSULE = 8, RIGHT_FIRE = 16;
    public static final int LEFT_ARM = 1, RIGHT_ARM = 0; // Positive model X points to the pilot's left.
    public static final int TIMEOUT = 6;

    private PilotCommand() {}

    public static byte direction(float forward, float left) {
        if (forward > 0) return FORWARD;
        if (forward < 0) return BACK;
        if (left > 0) return LEFT;
        if (left < 0) return RIGHT;
        return STOP;
    }

    public static int offset(byte direction) {
        return switch (direction) {
            case BACK -> 180;
            case LEFT -> -90;
            case RIGHT -> 90;
            default -> 0;
        };
    }

    public static boolean legal(byte direction, byte turn, float yaw, float pitch, byte flags) {
        return direction >= STOP && direction <= RIGHT && turn >= -1 && turn <= 1
            && Float.isFinite(yaw) && Float.isFinite(pitch) && Math.abs(pitch) <= 90
            && (flags & ~(FIRE | RIGHT_FIRE | HORN | LET_GO | CAPSULE)) == 0
            && ((flags & RIGHT_FIRE) == 0 || (flags & (FIRE | CAPSULE)) == 0);
    }

    public static double smooth(double progress) {
        double u = Math.max(0, Math.min(1, progress));
        return u * u * (3 - 2 * u);
    }
}
