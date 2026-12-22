package com.dadjo.tripode.entity;

import java.util.UUID;

/** Persistent machine state. The short-lived confirmation and the pilot never survive a reload. */
final class TripodControl {
    enum Mode { AUTONOMOUS, STANDBY, PILOTED }
    enum Result { CONFIRM, BOUND, BUSY, DENIED, SELECTED }

    private final boolean personal;
    private UUID owner;
    private Mode mode;
    private UUID pending;
    private long expires;

    TripodControl(boolean personal, UUID owner, String savedMode) {
        this.personal = personal;
        this.owner = personal ? owner : null;
        mode = !personal || owner != null && Mode.AUTONOMOUS.name().equals(savedMode)
            ? Mode.AUTONOMOUS : Mode.STANDBY;
    }

    boolean personal() { return personal; }
    UUID owner() { return owner; }
    Mode mode() { return mode; }
    boolean owns(UUID id) { return owner != null && owner.equals(id); }

    Result select(UUID player, long now, boolean confirm) {
        if (!personal || mode == Mode.PILOTED) return Result.DENIED;
        if (owner != null) return owns(player) ? Result.SELECTED : Result.DENIED;
        if (mode != Mode.STANDBY) return Result.DENIED;
        if (pending != null && now < expires && !pending.equals(player)) return Result.BUSY;
        if (!confirm) {
            pending = player;
            expires = now + 100;
            return Result.CONFIRM;
        }
        if (!player.equals(pending) || now >= expires) return Result.DENIED;
        owner = player;
        pending = null;
        return Result.BOUND;
    }

    static boolean sameSide(UUID owner, UUID other, boolean sameTeam, boolean pvp) {
        return owner != null && (sameTeam || other != null && (owner.equals(other) || !pvp));
    }

    static boolean commands(UUID machine, UUID owner, UUID parent, UUID unitOwner) {
        return owner != null && owner.equals(unitOwner) && machine.equals(parent);
    }

    static boolean below(double horizontal, double height) {
        return horizontal <= 16 && height >= 5 && height <= 160;
    }

    static boolean close(double horizontal) {
        return horizontal <= 120;
    }

    static boolean inRange(double horizontal, double playerY, double ground, double hull) {
        double vertical = Math.max(0, Math.max(ground - playerY, playerY - hull));
        return horizontal * horizontal + vertical * vertical <= 64 * 64;
    }

    boolean toggle(UUID player) {
        if (!owns(player) || mode == Mode.PILOTED) return false;
        mode = mode == Mode.STANDBY ? Mode.AUTONOMOUS : Mode.STANDBY;
        return true;
    }

    boolean board(UUID player) {
        if (!owns(player) || mode != Mode.STANDBY) return false;
        mode = Mode.PILOTED;
        return true;
    }

    void leave() {
        if (mode == Mode.PILOTED) mode = Mode.STANDBY;
    }
}
