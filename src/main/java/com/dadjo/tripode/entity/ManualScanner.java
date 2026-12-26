package com.dadjo.tripode.entity;

import static com.dadjo.tripode.entity.ScannerState.*;
import static com.dadjo.tripode.net.PilotCommand.*;

import com.dadjo.tripode.entity.ScannerPath.Node;
import com.dadjo.tripode.net.PilotInput;
import com.dadjo.tripode.net.ScannerSync;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Owned by one machine. Only the server runs tick/input. Clients consume immutable path samples. */
public final class ManualScanner {
    static final int EXTENSION = 10;
    private final TripodEntity ship;
    private final ScannerCollision collision;
    private final ScannerPath path = new ScannerPath();
    private ScannerState state = IDLE;
    private int age, session, sequence, blocked, keys, lastInput;
    private long since;
    private double standingY, drop;
    private float crouch, arm, yaw, pitch, startCrouch, startArm;
    private boolean descend;
    private List<Node> samples = List.of(), previous = List.of();
    private int receivedAt;

    ManualScanner(TripodEntity ship) {
        this.ship = ship;
        collision = new ScannerCollision(ship);
    }

    public int session() { return session; }
    public ScannerState state() { return state; }
    public boolean busy() { return state != IDLE; }
    public boolean active() { return state == ACTIVE; }
    public boolean boundary() { return collision.boundary; }
    public float crouch() { return crouch; }
    public float arm() { return arm; }
    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public double length() { return samples.isEmpty() ? 0 : samples.getLast().length(); }
    /** Interpolate on the longer of two consecutive prefixes, so even a fast return follows corners. */
    public List<Node> visiblePath(float pt) {
        if (previous.isEmpty() || samples.isEmpty() || ship.tickCount - receivedAt > 1) return samples;
        double before = previous.getLast().length(), after = length();
        List<Node> longer = before > after ? previous : samples;
        double end = Mth.lerp(pt, before, after);
        int i = longer.size() - 1;
        while (i > 0 && longer.get(i - 1).length() >= end) i--;
        if (i == 0) return longer.subList(0, 1);
        var visible = new ArrayList<>(longer.subList(0, i));
        Node a = longer.get(i - 1), b = longer.get(i);
        visible.add(a.towards(b, (end - a.length()) / (b.length() - a.length())));
        return visible;
    }
    public Vec3 tip() { return point(samples.getLast()); }
    public static Vec3 point(Node n) { return new Vec3(n.x(), n.y(), n.z()); }
    double standingY() { return standingY; }

    // Same model coordinates as Belly.socket(5), also usable on a dedicated server.
    public static double[] mount() {
        return new double[]{ Math.sin(Math.toRadians(100)) * 7.1 * 1.6, -10.25 * 1.6,
            Math.cos(Math.toRadians(100)) * 7.1 * 1.6 };
    }

    Vec3 socket() {
        double[] s = mount();
        Vec3 f = TripodEntity.forward(ship.getYRot());
        return ship.hullCenter().add(0, ship.bodyLift() + s[1], 0)
            .add(f.z * s[0], 0, -f.x * s[0]).add(f.scale(s[2]));
    }

    void message(String key) {
        if (ship.pilot() != null) ship.pilot().displayClientMessage(Component.translatable("tripode.scanner." + key), true);
    }

    void begin(PilotInput input) {
        standingY = ship.getY();
        session = ship.getRandom().nextInt(1, Integer.MAX_VALUE);
        sequence = blocked = keys = 0;
        lastInput = ship.tickCount;
        yaw = Mth.wrapDegrees(input.yaw());
        pitch = Mth.clamp(input.pitch(), -89, 89);
        change(BRAKING);
    }

    void input(PilotInput input) {
        lastInput = ship.tickCount;
        if ((input.flags() & LET_GO) != 0) descend = true;
        if (descend || (input.scannerKeys() & TOGGLE) != 0) {
            cancel();
        } else if (active()) {
            keys = input.scannerKeys();
            yaw = Mth.wrapDegrees(input.yaw());
            pitch = Mth.clamp(input.pitch(), -89, 89);
        }
    }

    void cancel() {
        ScannerState next = state.cancel();
        if (next != state) change(next);
    }

    void destroy() {
        if (!busy()) return;
        dispose();
        sync(true);
    }

    void dispose() {
        state = IDLE;
        session = keys = 0;
        arm = crouch = 0;
        path.clear();
        samples = previous = List.of();
        descend = collision.boundary = false;
    }

    private void change(ScannerState next) {
        state = next;
        since = ship.level().getGameTime();
        age = keys = 0;
        startArm = arm;
        startCrouch = crouch;
        collision.boundary = false;
        if (state == IDLE) {
            boolean leave = descend;
            dispose();
            sync(true);
            ship.scannerFinished(leave);
        } else sync(true);
    }

    void tick() {
        if (!busy()) return;
        if (!ship.validPilot(ship.pilot()) || ship.tickCount - lastInput > 100) cancel();
        age++;
        switch (state) {
            case BRAKING -> {
                if (age < 10) break;
                if (ship.swingingLeg() >= 0 || (drop = collision.drop()) == 0) {
                    message("space");
                    change(IDLE);
                    return;
                }
                change(CROUCHING);
                return;
            }
            case CROUCHING -> {
                double next = ScannerPath.ease(age / 60.0);
                if (!collision.supported() || !collision.canLower((next - crouch) * drop)) {
                    message("space");
                    change(STANDING);
                    return;
                }
                pose(next);
                if (age >= 60) {
                    Vec3 root = socket();
                    if (!collision.socketClear(root)) {
                        message("space");
                        change(STANDING);
                    } else {
                        path.start(root.x, root.y, root.z);
                        change(DEPLOYING);
                    }
                    return;
                }
            }
            case DEPLOYING -> {
                arm = (float)ScannerPath.ease(age / 40.0);
                if (!path.advance(0, -1, 0, EXTENSION / 40.0, collision::clear)) {
                    message("space");
                    change(RETRACTING);
                    return;
                }
                if (age >= 40) {
                    change(ACTIVE);
                    return;
                }
            }
            case ACTIVE -> {
                if (ship.tickCount - lastInput > TIMEOUT) keys = 0;
                if ((keys & REVERSE) != 0) {
                    if (!retreat(speed())) return;
                } else {
                    blocked = 0;
                    Vec3 dir = Vec3.directionFromRotation(pitch, yaw).scale(bit(ADVANCE))
                        .add(Vec3.directionFromRotation(0, yaw - 90).scale(bit(PORT) - bit(STARBOARD)))
                        .add(0, bit(UP) - bit(DOWN), 0);
                    if (dir.lengthSqr() > 1e-8) {
                        collision.boundary = false;
                        path.advance(dir.x, dir.y, dir.z, speed(), collision::clear);
                    }
                }
            }
            case RETRACTING -> {
                if (!retreat(ScannerPath.RETURN)) return;
                if (path.size() <= 1) {
                    change(FOLDING);
                    return;
                }
            }
            case FOLDING -> {
                arm = startArm * (float)(1 - ScannerPath.ease(age / 30.0));
                if (age >= 30) {
                    path.clear();
                    change(STANDING);
                    return;
                }
            }
            case EMERGENCY -> {
                change(STANDING);
                return;
            }
            case STANDING -> {
                pose(startCrouch * (1 - ScannerPath.ease(age / 70.0)));
                if (age >= 70) {
                    change(IDLE);
                    return;
                }
            }
            default -> { return; }
        }
        sync(false);
    }

    private void pose(double progress) {
        crouch = (float)progress;
        ship.setPos(ship.getX(), standingY - progress * drop, ship.getZ());
    }

    private int bit(int flag) { return (keys & flag) != 0 ? 1 : 0; }
    private double speed() { return bit(FINE) == 1 ? ScannerPath.FINE : ScannerPath.STEP; }

    private boolean retreat(double distance) {
        collision.boundary = false;
        if (path.retreat(distance, collision::clear)) {
            blocked = 0;
        } else {
            if (blocked++ % 20 == 0) message("blocked");
            if (blocked >= 100) {
                LogUtils.getLogger().warn("Scanner {} blocked for 100 ticks at {}, resetting", ship.getUUID(), path.tip());
                message("reset");
                arm = 0;
                path.clear();
                change(EMERGENCY);
                return false;
            }
        }
        return true;
    }

    private ScannerSync packet(int keep) {
        return new ScannerSync(ship.getId(), session, sequence, state, since, crouch, arm, yaw, pitch,
            collision.boundary, keep, samples.subList(keep, samples.size()));
    }

    private void sync(boolean transition) {
        List<Node> current = path.snapshot();
        int keep = 0;
        // Full keyframes also repair any lost prefix within two seconds.
        if (!transition && age % 40 != 0) {
            while (keep < current.size() && keep < samples.size() && current.get(keep) == samples.get(keep)) keep++;
        }
        samples = current;
        sequence++;
        PacketDistributor.sendToPlayersTrackingEntity(ship, packet(keep));
    }

    void tracking(ServerPlayer player) {
        if (busy()) PacketDistributor.sendToPlayer(player, packet(0));
    }

    public void receive(ScannerSync data) {
        if (!ship.level().isClientSide || session == data.session() && session != 0 && sequence >= data.sequence()) return;
        if (data.keep() != 0 && (session != data.session() || sequence + 1 != data.sequence()
            || samples.size() < data.keep())) return;
        var next = new ArrayList<>(samples.subList(0, data.keep()));
        next.addAll(data.tail());
        if (data.state() == ACTIVE && next.isEmpty()) return;
        previous = data.session() == session && data.sequence() == sequence + 1 ? samples : List.of();
        receivedAt = ship.tickCount;
        samples = List.copyOf(next);
        session = data.session();
        sequence = data.sequence();
        state = data.state();
        since = data.since();
        crouch = data.crouch();
        arm = data.arm();
        yaw = data.yaw();
        pitch = data.pitch();
        collision.boundary = data.boundary();
    }
}
