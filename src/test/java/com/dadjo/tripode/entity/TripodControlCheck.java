package com.dadjo.tripode.entity;

import java.util.UUID;
import static com.dadjo.tripode.entity.TripodControl.Mode.*;
import static com.dadjo.tripode.entity.TripodControl.Result.*;

/** Plain Java 21. No game bootstrap, test server, registries or Minecraft classes. */
public final class TripodControlCheck {
    private static int checks;

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Failed check " + (checks + 1));
        checks++;
    }

    private static TripodControl reload(TripodControl t) {
        return new TripodControl(t.personal(), t.owner(), t.mode().name());
    }

    public static void main(String[] args) {
        UUID a = new UUID(1, 7);
        UUID b = new UUID(2, 7);
        var wild = new TripodControl(false, null, "");
        check(wild.mode() == AUTONOMOUS && !wild.personal());
        check(wild.select(a, 1, false) == DENIED && wild.select(a, 2, true) == DENIED);
        check(!wild.toggle(a) && !wild.board(a));
        check(!new TripodControl(false, a, "STANDBY").owns(a));

        var first = new TripodControl(true, null, "AUTONOMOUS");
        check(first.mode() == STANDBY && first.owner() == null);
        check(!first.board(a) && !first.toggle(a));
        check(first.select(a, 0, true) == DENIED);
        check(first.select(a, 1, false) == CONFIRM);
        check(first.select(b, 1, false) == BUSY && first.select(b, 2, true) == BUSY);
        check(reload(first).select(a, 2, true) == DENIED);
        check(first.select(a, 101, true) == DENIED);
        check(first.select(b, 102, false) == CONFIRM);
        check(first.select(a, 103, true) == BUSY);
        check(first.select(b, 201, true) == BOUND);
        check(first.owns(new UUID(2, 7)) && !first.owns(a) && !first.owns(null));
        check(first.select(a, 204, true) == DENIED && first.select(a, 205, false) == DENIED);
        check(first.select(b, 206, false) == SELECTED);
        check(!first.toggle(a) && !first.board(a) && first.owns(b));
        check(first.toggle(b) && first.mode() == AUTONOMOUS);
        check(!first.board(b) && first.owns(b));
        var loaded = reload(first);
        check(loaded.mode() == AUTONOMOUS && loaded.owns(b));
        check(loaded.toggle(b) && loaded.mode() == STANDBY);
        check(loaded.board(b) && loaded.mode() == PILOTED);
        check(!loaded.toggle(b) && !loaded.board(b) && !loaded.board(a));
        check(loaded.select(b, 220, false) == DENIED && loaded.owns(b));
        var interrupted = reload(loaded);
        check(interrupted.mode() == STANDBY && interrupted.owns(b) && interrupted.board(b));
        interrupted.leave();
        check(interrupted.mode() == STANDBY && interrupted.owns(b));
        check(new TripodControl(true, a, "UNKNOWN").mode() == STANDBY);

        var second = new TripodControl(true, a, "STANDBY");
        check(!second.owns(b) && !first.owns(a) && second.owns(a) && first.owns(b));
        check(TripodControl.inRange(64, 70, 64, 160));
        check(!TripodControl.inRange(64.001, 70, 64, 160));
        check(TripodControl.inRange(0, 64, 64, 160));
        check(!TripodControl.inRange(0, 225, 64, 160));
        check(!TripodControl.inRange(50, 20, 64, 160));
        UUID tripod = new UUID(3, 7), other = new UUID(4, 7);
        check(TripodControl.below(0, 96) && TripodControl.below(16, 160));
        check(!TripodControl.below(16.01, 90) && !TripodControl.below(0, 161));
        check(!TripodControl.below(0, 4) && !TripodControl.below(0, -80));
        check(TripodControl.close(0) && TripodControl.close(119.99) && TripodControl.close(120));
        check(!TripodControl.close(Math.nextUp(120.0)) && !TripodControl.close(250));
        check(TripodControl.sameSide(a, a, false, true));
        check(!TripodControl.sameSide(a, b, false, true));
        check(TripodControl.sameSide(a, b, true, true));
        check(TripodControl.sameSide(a, b, false, false));
        check(!TripodControl.sameSide(a, null, false, false));
        check(!TripodControl.sameSide(null, null, true, false));
        check(TripodControl.commands(tripod, a, tripod, a));
        check(!TripodControl.commands(tripod, a, other, a));
        check(!TripodControl.commands(tripod, a, tripod, b));
        check(!TripodControl.commands(tripod, null, tripod, null));
        System.out.println("TripodControl checks passed: " + checks);
    }
}
