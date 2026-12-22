package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.vision.Vision;
import com.dadjo.tripode.world.Invasion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class TripodBrain {
    public UUID prowlFor;
    public boolean leaving;
    private Vec3 leaveSpot;
    private static final double PROWL_ERROR = 70.0;
    private static final double LEAVE_FAR = 420.0;
    private static final double SIGHT_RANGE = 200.0;
    private static final double CLOSE_RANGE = 26.0;
    private static final double SEE_WIDTH = 0.16;
    private static final int ALERT_TICKS = 70;
    private static final int LOST_AFTER = 50;
    private static final int SEARCH_TICKS = 3000;
    private static final int HEARD_KEEPS_ABOVE = 1200;
    private static final int MAX_BLIND_SHOTS = 1;
    private static final double HEAR_WALK = 45.0;
    private static final double HEAR_RUN = 120.0;
    private static final int SENSE_EVERY = 300;
    private static final double SENSE_ERROR = 25.0;
    private static final double SENSE_RANGE = 300.0;
    private static final double PREDICT_TICKS = 70.0;
    private static final double PREDICT_MAX = 45.0;
    private static final double FIRE_RANGE = 110.0;
    private static final int AIM_TICKS = 80;
    public int fireAfter = 3000;
    public int searchFireAfter = 1200;
    public int podCooldown = 24000;
    private int nextPodAt;
    public int searchFor = 3000;
    private int searchedFor;
    private int blindShots;
    private static final int SPOT_STALL = 200;
    private static final double SPOT_PROGRESS = 4.0;
    private Vec3 stallSpot;
    private Vec3 stallFrom;
    private int spotStall;
    private static final double LAND_MIN = 14.0;
    private static final double LAND_MAX = 34.0;
    private UUID firedPod;
    private static final double FOLLOW_PAST = 50.0;
    private static final double ESCORT_DISTANCE = 30.0;
    private static final int RETURN_TICKS = 2400;
    static final TicketType<Integer> AWAKE = TicketType.create("tripode_awake", Integer::compare, 60);
    static final int AWAKE_RADIUS = 6;
    private CrawlerEntity sent;
    private Vec3 sentAt;
    private Vec3 capsuleAt;
    private Vec3 deathSpot;
    private Vec3 callAt;
    private int callTick = -9999;
    private static final int CALL_LASTS = 400;
    private ProbeEntity probe;
    private int probeNext = 400;
    private static final double PROBE_NEAR = 70.0;
    private static final int PROBE_EVERY = 1200;
    private boolean breached;
    private static final int PROBE_CAPSULE_AFTER = 240;
    private Vec3 stompAt;
    private int stompBy;
    private static final int STOMP_WAIT = 600;
    private static final double STOMP_SHORT = 4.0;
    private static final double LEFT_TO_MONSTER = 24.0;
    private CrawlerEntity bringing;
    private int bringTick = -9999;
    private ServerPlayer receiving;
    private static final double MEET_DISTANCE = 8.0;
    private final TripodEntity e;
    private TripodBrain.State state = TripodBrain.State.PATROL;
    private int stateT;
    private int huntT;
    private UUID targetId;
    private Vec3 lastSeen;
    private Vec3 patrolSpot;
    private Vec3 searchSpot;
    private Vec3 lookAt;
    private int lastSeenAgo = 9999;
    private UUID markedId;
    private int markedUntil;
    private Vec3 estimate;
    private Vec3 motion = Vec3.ZERO;
    private Vec3 trackedAt;
    private Vec3 fireSpot;
    private Vec3 headDir = new Vec3(0.0, -0.4, 1.0).normalize();
    final double sweepPhase;
    final double sweepRate;
    private static final double TRIPOD_GAP = 50.0;
    private static final double OTHERS_FROM = 200.0;
    private List<? extends TripodEntity> others = List.of();
    private static final double LINE_GAP = 90.0;
    private static final double LINE_AHEAD = 30.0;
    private static final double LINE_FROM = 500.0;
    private static final double TOO_FAR = 420.0;
    private TripodEntity lineLeader;
    private int lineSlot;
    private boolean leadsLine;
    private double linePace = 1.0;
    static final int TURN_TICKS = 140;
    static final int TURN_AGAIN = 600;
    private Vec3 shotFrom;
    private int turnT;
    private long nextTurnAt = Long.MIN_VALUE;
    public int shotsHeard;
    public int shotsTurnedTo;
    public Vec3 forcedLook;
    private static final double DAY_SIGHT_RANGE = 110.0;
    private static final double DAY_CLOSE_RANGE = 16.0;
    private boolean closing;
    private int paceUntil = -1;
    private static final double KEEP_OFF_MIN = 220.0;
    private static final double KEEP_OFF_MAX = 380.0;
    private static final double KEEP_OFF_PACE = 0.8;
    private boolean comingFirst;
    private static final double CALL_FROM = 400.0;
    public int stomps;
    public int called;
    private static final int MAX_BURNS = 3;
    private int burns;
    private static final int STOMP_EVERY = 400;
    private static final double HUNT_OVER = 3.0;
    private int stompNextAt;
    private static final int LEAVE_GIVE_UP = 12000;
    private int leftAt;

    void cancelProbe() {
        if (probe != null) probe.discard();
        probe = null;
    }

    public boolean probing() {
        return this.probe != null && this.probe.isAlive();
    }

    public boolean probeAt(ServerLevel sl, Vec3 hiding, UUID player) {
        if (!e.autonomous() || e.protects(player)) return false;
        if (this.probing()) {
            return false;
        } else {
            this.breached = false;
            this.probe = ProbeEntity.send(sl, this.e, hiding, player);
            return this.probe != null;
        }
    }

    void probeFound(ServerPlayer p) {
        if (!e.autonomous() || e.friendly(p)) return;
        this.targetId = p.getUUID();
        this.lastSeen = p.position();
        this.estimate = p.position();
        this.searchSpot = this.estimate;
        this.searchedFor = 0;
        this.blindShots = 0;
        this.huntT = Math.max(this.huntT, this.searchFireAfter - 240);
        if (!this.breached || this.stompAt != null && this.probing()) {
            this.breached = true;
            Vec3 c = this.e.hullCenter();
            Vec3 to = new Vec3(c.x - p.getX(), 0.0, c.z - p.getZ());
            this.stompAt = to.lengthSqr() < 1.0 ? p.position() : p.position().add(to.normalize().scale(4.0));
            this.stompBy = this.e.tickCount + 600;
        }

        if (this.state != TripodBrain.State.AIM && this.state != TripodBrain.State.WAIT && this.state != TripodBrain.State.ESCORT) {
            this.set(TripodBrain.State.SEARCH);
        }
    }

    private boolean leftToMonster(ServerPlayer p) {
        return p != null
            && (
                CrawlerEntity.holding(p)
                    || !p.level()
                        .getEntitiesOfClass(CrawlerEntity.class, p.getBoundingBox().inflate(24.0), c -> c.isAlive() && this.e.getUUID().equals(c.ownerId))
                        .isEmpty()
            );
    }

    private boolean probeInTheWay() {
        return this.probing() && this.probe.backFor() < 0;
    }

    void stompTick() {
        if (!e.autonomous()) return;
        if (this.stompAt != null) {
            boolean busy = this.state == TripodBrain.State.AIM
                || this.state == TripodBrain.State.WAIT
                || this.state == TripodBrain.State.ESCORT
                || this.state == TripodBrain.State.RETURN
                || this.state == TripodBrain.State.LEAVE
                || this.e.grabVictimId() >= 0
                || this.leftToMonster(this.target());
            if (!busy && this.probeInTheWay()) {
                this.stompBy = this.e.tickCount + 600;
            } else {
                if (busy || this.e.tickCount > this.stompBy || this.e.stomp(this.stompAt)) {
                    this.stompAt = null;
                }
            }
        }
    }

    void probeDone() {
        this.probe = null;
        this.probeNext = this.e.tickCount + 1200 * this.dayFactor();
    }

    public void monsterBrings(CrawlerEntity monster) {
        if (!e.autonomous()) return;
        this.bringing = monster;
        this.bringTick = this.e.tickCount;
        if (this.state != TripodBrain.State.ESCORT && this.state != TripodBrain.State.AIM) {
            this.set(TripodBrain.State.ESCORT);
        }
    }

    public void receive(ServerPlayer victim) {
        if (!e.autonomous() || e.friendly(victim)) return;
        this.receiving = victim;
    }

    private boolean beingBrought() {
        return this.bringing != null && this.bringing.isAlive() && this.e.tickCount - this.bringTick < 40;
    }

    public boolean inSight() {
        return (this.state == TripodBrain.State.ALERT || this.state == TripodBrain.State.HUNT) && this.lastSeenAgo < 40 && !this.probing();
    }

    public boolean mayBurnMobs() {
        return !this.e.quiet && !this.inSight() && this.state != TripodBrain.State.AIM && !this.probing() && !this.beingBrought() && this.e.grabVictimId() < 0;
    }

    boolean nearItsPrey(Entity m) {
        ServerPlayer p = this.state != TripodBrain.State.WAIT && this.state != TripodBrain.State.ESCORT && this.state != TripodBrain.State.RETURN
            ? null
            : this.target();
        return p != null && p.distanceTo(m) < 24.0F;
    }

    public boolean after() {
        return this.state == TripodBrain.State.ALERT || this.state == TripodBrain.State.HUNT || this.state == TripodBrain.State.SEARCH;
    }

    public boolean watching(UUID player) {
        return this.targetId != null && this.targetId.equals(player) && this.lastSeenAgo <= 3;
    }

    public void monsterCalls(Vec3 where) {
        if (!e.autonomous()) return;
        this.callAt = where;
        this.callTick = this.e.tickCount;
    }

    private Vec3 waitingLook(ServerPlayer target) {
        if (this.receiving == null || !this.receiving.isAlive() || !this.beingBrought() && this.e.grabVictimId() != this.receiving.getId()) {
            if (target != null && this.lastSeenAgo < 40) {
                return target.getEyePosition();
            } else if (this.callAt != null && this.e.tickCount - this.callTick < 400) {
                return this.callAt.add(Math.sin(this.e.tickCount * 0.05) * 22.0, 1.0, Math.cos(this.e.tickCount * 0.037) * 22.0);
            } else {
                return this.lastSeen == null ? null : this.lastSeen.add(0.0, 1.6, 0.0);
            }
        } else {
            return this.receiving.getEyePosition();
        }
    }

    public void waitForSent(Vec3 capsule, UUID player) {
        if (!e.autonomous() || e.protects(player)) return;
        this.capsuleAt = capsule;
        this.lastSeen = capsule;
        this.targetId = player;
        this.set(TripodBrain.State.WAIT);
    }

    public void fireSoon() {
        this.blindShots = 0;
        this.nextPodAt = 0;
        this.huntT = Math.max(this.huntT, this.fireAfter - 100);
    }

    TripodBrain(TripodEntity e) {
        this.e = e;
        Random r = new Random();
        this.sweepPhase = r.nextDouble() * Math.PI * 2.0;
        this.sweepRate = 0.75 + r.nextDouble() * 0.5;
    }

    private double sweep(double perTick) {
        return this.stateT * perTick * this.sweepRate + this.sweepPhase;
    }

    public TripodBrain.State state() {
        return this.state;
    }

    Vec3 goal() {
        Vec3 g = this.goalAlone();
        return g != null || this.state != TripodBrain.State.AIM && !this.probing() && this.e.grabVictimId() < 0
            ? this.spaced(g == null ? this.e.position() : g)
            : null;
    }

    private void findOthers(ServerLevel sl) {
        this.others = sl.getEntities(Tripode.TRIPOD.get(), x -> x != this.e && x.isAlive() && !x.dying() && x.distanceTo(this.e) < 200.0);
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private Vec3 spaced(Vec3 g) {
        if (g != null && !this.others.isEmpty()) {
            Vec3 me = this.e.position();

            for (TripodEntity o : this.others) {
                if (o.isAlive()) {
                    Vec3 it = o.position();
                    Vec3 away = new Vec3(me.x - it.x, 0.0, me.z - it.z);
                    if (away.lengthSqr() < 1.0) {
                        away = new Vec3(Math.cos(this.e.getId()), 0.0, Math.sin(this.e.getId()));
                    }

                    away = away.normalize();
                    if (flat(me, it) < 37.5) {
                        return me.add(away.scale(50.0));
                    }

                    if (flat(g, it) < 50.0 && flat(g, it) <= flat(g, me)) {
                        g = new Vec3(it.x, g.y, it.z).add(away.scale(50.0));
                    }
                }
            }

            return g;
        } else {
            return g;
        }
    }

    private Vec3 goalAlone() {
        if (this.probing()) {
            return null;
        } else if (this.turnT > 0 && this.shotFrom != null) {
            Vec3 flat = new Vec3(this.shotFrom.x - this.e.getX(), 0.0, this.shotFrom.z - this.e.getZ());
            return flat.lengthSqr() < 1.0E-6 ? null : this.e.position().add(flat.normalize().scale(3.0));
        } else {
            return switch (this.state) {
                case PATROL -> this.patrolSpot;
                case ALERT, AIM, WAIT -> null;
                case HUNT -> this.lastSeen;
                case SEARCH -> this.burnGoal() != null ? this.burnGoal() : this.searchSpot;
                case ESCORT -> this.beingBrought() ? this.bringing.position() : (this.escortSeesPlayer() ? this.lastSeen : this.sentAt);
                case RETURN -> this.deathSpot;
                case LEAVE -> this.leaveSpot;
            };
        }
    }

    double stopDistance() {
        if (this.state == TripodBrain.State.ESCORT) {
            return this.beingBrought() ? 8.0 : (this.escortSeesPlayer() ? 24.0 : 30.0);
        } else {
            return this.state == TripodBrain.State.HUNT ? 3.0 : 6.0;
        }
    }

    private boolean escortSeesPlayer() {
        return this.lastSeenAgo < 50 && this.lastSeen != null;
    }

    private void findLine(ServerLevel sl) {
        List<TripodEntity> line = new ArrayList<>(
            sl.getEntities(
                Tripode.TRIPOD.get(),
                t -> t.invader && !t.dying() && t.brain.state == TripodBrain.State.PATROL && t.pilot() == null && t.distanceTo(this.e) < 500.0
            )
        );
        if (!line.contains(this.e)) {
            line.add(this.e);
        }

        line.sort(Comparator.comparingInt(Entity::getId));
        int rank = line.indexOf(this.e);
        this.leadsLine = line.size() >= 2 && rank == 0;
        if (line.size() >= 2 && rank != 0) {
            this.lineLeader = line.get(0);
            this.lineSlot = (rank + 1) / 2 * (rank % 2 == 1 ? 1 : -1);
        } else {
            this.lineLeader = null;
        }
    }

    private boolean inLine() {
        return this.lineLeader != null && this.lineLeader.isAlive() && !this.lineLeader.dying() && this.lineLeader.brain.state == TripodBrain.State.PATROL;
    }

    private void keepInLine() {
        TripodEntity lead = this.lineLeader;
        this.closing = lead.brain.closing;
        Vec3 going = lead.brain.patrolSpot == null ? Vec3.ZERO : new Vec3(lead.brain.patrolSpot.x - lead.getX(), 0.0, lead.brain.patrolSpot.z - lead.getZ());
        Vec3 dir = going.lengthSqr() > 4.0 ? going.normalize() : TripodEntity.forward(lead.getYRot());
        Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
        Vec3 place = lead.position().add(side.scale(this.lineSlot * 90.0));
        this.patrolSpot = place.add(dir.scale(30.0));
        Vec3 off = new Vec3(this.e.getX() - place.x, 0.0, this.e.getZ() - place.z);
        double ahead = off.dot(dir);
        double theirs = lead.brain.pace();
        double run = 2.06625;
        if (ahead > 12.0 && Math.abs(off.dot(side)) < 15.0) {
            this.linePace = theirs * 0.6;
        } else if (off.length() > 40.0) {
            this.linePace = run;
        } else if (off.length() > 12.0) {
            this.linePace = Math.min(run, theirs * 1.6);
        } else {
            this.linePace = theirs;
        }

        if (off.length() > 40.0) {
            this.patrolSpot = place;
        }
    }

    double pace() {
        if (this.state == TripodBrain.State.PATROL && this.inLine()) {
            return this.linePace;
        } else if (this.state != TripodBrain.State.SEARCH
            || (this.estimate == null || !(flat(this.estimate, this.e.position()) > 80.0)) && this.burnAt() == null) {
            if (this.state != TripodBrain.State.HUNT && (this.state != TripodBrain.State.ESCORT || !this.escortSeesPlayer())) {
                return this.state == TripodBrain.State.PATROL ? (this.e.invader && !this.closing ? 0.8 : 0.55) : 1.0;
            } else {
                return 2.06625;
            }
        } else {
            return 2.06625;
        }
    }

    public void shotAt(Vec3 from) {
        if (!e.autonomous()) return;
        this.shotsHeard++;
        if (!this.e.dying() && (this.state == TripodBrain.State.PATROL || this.state == TripodBrain.State.LEAVE) && !this.probing()) {
            long now = this.e.level().getGameTime();
            if (now >= this.nextTurnAt) {
                this.nextTurnAt = now + 600L;
                this.shotsTurnedTo++;
                this.shotFrom = from;
                double want = Math.toDegrees(Math.atan2(-(from.x - this.e.getX()), from.z - this.e.getZ()));
                double round = Math.abs(Mth.wrapDegrees(want - this.e.getYRot()));
                this.turnT = (int)(round / Math.toDegrees(TripodEntity.TURN_RATE)) + 140;
            }
        }
    }

    public Vec3 lookAtForTests() {
        return this.lookAt;
    }

    public boolean turningToShot() {
        return this.turnT > 0;
    }

    Vec3 lookAt() {
        return this.forcedLook != null ? this.forcedLook : this.lookAt;
    }

    private void set(TripodBrain.State next) {
        if (next == TripodBrain.State.PATROL && this.state != TripodBrain.State.PATROL && this.state != TripodBrain.State.LEAVE && this.e.invader) {
            if (this.comingFirst) {
                this.comingFirst = false;
            } else {
                this.keepOff(this.awayTicks() * 3 / 2);
            }
        }

        this.state = next;
        this.stateT = 0;
    }

    public boolean daylight() {
        if (this.e.level() instanceof ServerLevel sl) {
            return sl.getServer() instanceof GameTestServer && Invasion.forceDay == null ? false : Invasion.isDay(sl);
        } else {
            return false;
        }
    }

    int dayFactor() {
        return this.daylight() ? 2 : 1;
    }

    private int closingTicks() {
        RandomSource r = this.e.getRandom();
        return this.daylight() ? 1200 + r.nextInt(1200) : 3000 + r.nextInt(1800);
    }

    private int awayTicks() {
        RandomSource r = this.e.getRandom();
        return this.daylight() ? 6000 + r.nextInt(3600) : 2400 + r.nextInt(1800);
    }

    public void closeInFirst(ServerPlayer p) {
        if (!e.autonomous() || e.friendly(p)) return;
        this.prowlFor = p.getUUID();
        this.closing = true;
        this.paceUntil = this.e.tickCount + this.closingTicks();
        this.patrolSpot = null;
        this.comingFirst = true;
    }

    public void keepOff(int ticks) {
        this.closing = false;
        this.paceUntil = this.e.tickCount + ticks;
        this.patrolSpot = null;
    }

    public Vec3 goalForTests() {
        return this.goal();
    }

    public boolean closing() {
        return this.closing;
    }

    private void pace(ServerLevel sl) {
        if (this.e.tickCount >= this.paceUntil) {
            this.comingFirst = false;
            this.closing = !this.closing;
            this.paceUntil = this.e.tickCount + (this.closing ? this.closingTicks() : this.awayTicks());
            this.patrolSpot = null;
            if (this.closing) {
                List<ServerPlayer> about = new ArrayList<>();

                for (ServerPlayer p : sl.players()) {
                    if (!e.friendly(p) && !p.isSpectator() && p.isAlive() && !Vision.seeing(p) && p.distanceTo(this.e) < 600.0F) {
                        about.add(p);
                    }
                }

                if (!about.isEmpty()) {
                    this.prowlFor = about.get(this.e.getRandom().nextInt(about.size())).getUUID();
                }
            }
        }
    }

    private Vec3 keepOffSpot(ServerPlayer prey) {
        RandomSource r = this.e.getRandom();
        Vec3 side = new Vec3(this.e.getX() - prey.getX(), 0.0, this.e.getZ() - prey.getZ());
        double base = side.lengthSqr() < 1.0 ? r.nextDouble() * Math.PI * 2.0 : Math.atan2(side.z, side.x);
        double a = base + (r.nextDouble() - 0.5) * Math.toRadians(120.0);
        double d = 220.0 + r.nextDouble() * 160.0;
        return prey.position().add(Math.cos(a) * d, 0.0, Math.sin(a) * d);
    }

    private ServerPlayer target() {
        if (!e.autonomous() || e.protects(targetId)) return null;
        if (this.targetId != null && this.e.level() instanceof ServerLevel sl) {
            ServerPlayer p = (ServerPlayer)sl.getPlayerByUUID(this.targetId);
            return p != null && !p.isSpectator() && p.isAlive() && !Vision.seeing(p) ? p : null;
        } else {
            return null;
        }
    }

    public void notice(ServerPlayer p) {
        if (!e.autonomous() || e.friendly(p)) return;
        if (!this.e.harvest.holds(p)) {
            this.targetId = p.getUUID();
            this.lastSeen = p.position();
            this.lastSeenAgo = 0;
            this.huntT = 0;
            this.searchedFor = 0;
            this.blindShots = 0;
            this.burns = 0;
            this.e.startle();
            this.set(TripodBrain.State.ALERT);
            this.callOthers(p);
        }
    }

    private void callOthers(ServerPlayer p) {
        if (this.e.level() instanceof ServerLevel sl) {
            for (TripodEntity o : sl.getEntities(
                Tripode.TRIPOD.get(), x -> x != this.e && x.isAlive() && !x.dying() && x.pilot() == null && x.distanceTo(this.e) < 400.0
            )) {
                o.brain.called(p, p.position());
            }
        }
    }

    void called(ServerPlayer p, Vec3 at) {
        if (!e.autonomous() || e.friendly(p)) return;
        if (this.state == TripodBrain.State.PATROL || this.state == TripodBrain.State.SEARCH) {
            this.called++;
            this.targetId = p.getUUID();
            this.lastSeen = at;
            this.estimate = at;
            this.searchSpot = at;
            this.lastSeenAgo = 51;
            this.huntT = 0;
            this.blindShots = 0;
            this.burns = 3;
            this.searchedFor = -((int)(flat(at, this.e.position()) / 0.3306));
            this.set(TripodBrain.State.SEARCH);
        }
    }

    public Vec3 burnAt() {
        if (this.state == TripodBrain.State.SEARCH && !this.probing() && this.burns < 3 && this.lastSeen != null && this.lastSeenAgo <= 1200) {
            Vec3 at = this.lastSeen.add(0.0, 1.0, 0.0);
            Vec3 eye = this.eye();
            double h = eye.y - at.y;
            double need = burnFrom(h);
            if (!(Math.sqrt(need * need + h * h) > 146.0) && !(at.distanceTo(eye) > 300.0)) {
                boolean hidden = this.e.level().clip(new ClipContext(eye, at, Block.COLLIDER, Fluid.NONE, this.e)).getType() == Type.BLOCK;
                return hidden ? at : null;
            } else {
                return null;
            }
        } else {
            return null;
        }
    }

    private Vec3 burnGoal() {
        Vec3 b = this.burnAt();
        if (b == null) {
            return null;
        } else {
            Vec3 to = new Vec3(b.x - this.e.getX(), 0.0, b.z - this.e.getZ());
            if (to.lengthSqr() < 1.0) {
                to = TripodEntity.forward(this.e.getYRot());
            }

            to = to.normalize();
            double need = burnFrom(this.e.hullCenter().y - b.y);
            double d = flat(b, this.e.position());
            if (!(d < need - 4.0) && !(d > need + 14.0)) {
                double off = Math.acos(Math.max(-1.0, Math.min(1.0, to.dot(TripodEntity.forward(this.e.getYRot())))));
                return off < Math.toRadians(35.0) ? this.e.position() : this.e.position().add(to.scale(3.0));
            } else {
                return b.subtract(to.scale(need + 5.0));
            }
        }
    }

    private static double burnFrom(double below) {
        return Math.max(20.0, below / Math.tan(Math.toRadians(50.0)));
    }

    void burned() {
        this.burns++;
    }

    public void marked(ServerPlayer p, int ticks) {
        if (!e.autonomous() || e.friendly(p)) return;
        this.notice(p);
        this.markedId = p.getUUID();
        this.markedUntil = this.e.tickCount + ticks;
    }

    public void forgetForTests() {
        this.targetId = null;
        this.markedId = null;
        this.set(TripodBrain.State.PATROL);
    }

    boolean mayScan() {
        return this.state == TripodBrain.State.PATROL || this.state == TripodBrain.State.SEARCH || this.state == TripodBrain.State.RETURN;
    }

    void scanned(ServerPlayer p, int ticks) {
        this.marked(p, ticks);
    }

    public int podIn() {
        return Math.max(0, this.nextPodAt - this.e.tickCount);
    }

    public void podIn(int ticks) {
        this.nextPodAt = this.e.tickCount + ticks;
    }

    public Vec3 lastSeenForTests() {
        return this.lastSeen;
    }

    public boolean tracksMarked(UUID player) {
        return this.markedId != null && this.markedId.equals(player) && this.e.tickCount < this.markedUntil;
    }

    private Vec3 eye() {
        return this.e.hullCenter().add(TripodEntity.forward(this.e.getYRot()).scale(21.0)).add(0.0, -0.8, 0.0);
    }

    private boolean sees(ServerPlayer p) {
        if (!e.autonomous() || e.friendly(p)) return false;
        if (!p.isSpectator() && p.isAlive() && !p.isInvisible() && !Vision.seeing(p)) {
            Vec3 eye = this.eye();
            Vec3 at = p.getEyePosition();
            Vec3 to = at.subtract(eye);
            double dist = to.length();
            boolean day = this.daylight();
            if (dist > (day ? 110.0 : 200.0)) {
                return false;
            } else {
                double along = to.dot(this.headDir);
                double off = along <= 0.0 ? 99.0 : to.subtract(this.headDir.scale(along)).length() / along;
                boolean inView = off <= 0.16 || dist <= (day ? 16.0 : 26.0) || this.state != TripodBrain.State.PATROL && dist < 110.0 && along > 0.0;
                return !inView ? false : this.e.level().clip(new ClipContext(eye, at, Block.COLLIDER, Fluid.NONE, this.e)).getType() != Type.BLOCK;
            }
        } else {
            return false;
        }
    }

    private void startLeaving(ServerLevel sl) {
        Player near = sl.getNearestPlayer(this.e, 1000.0);
        Vec3 away = near == null ? TripodEntity.forward(this.e.getYRot()) : new Vec3(this.e.getX() - near.getX(), 0.0, this.e.getZ() - near.getZ());
        if (away.lengthSqr() < 1.0E-4) {
            away = TripodEntity.forward(this.e.getYRot());
        }

        this.leaveSpot = this.e.position().add(away.normalize().scale(420.0));
        if (this.state != TripodBrain.State.LEAVE) {
            this.leftAt = this.e.tickCount;
            this.set(TripodBrain.State.LEAVE);
        }
    }

    private boolean goneFromSight(ServerLevel sl) {
        boolean anyone = false;

        for (ServerPlayer p : sl.players()) {
            if (!p.isSpectator() && Math.hypot(p.getX() - this.e.getX(), p.getZ() - this.e.getZ()) <= 640.0) {
                anyone = true;
            }
        }

        return !anyone || this.e.tickCount - this.leftAt > 12000 && this.unseen(sl);
    }

    private boolean unseen(ServerLevel sl) {
        Vec3 hull = this.e.hullCenter();

        for (ServerPlayer p : sl.players()) {
            if (!p.isSpectator()) {
                Vec3 to = hull.subtract(p.getEyePosition());
                double d = to.length();
                if (d < 150.0) {
                    return false;
                }

                if (d < 340.0 && to.normalize().dot(p.getViewVector(1.0F)) > 0.3) {
                    return false;
                }
            }
        }

        return true;
    }

    void tick() {
        if (!e.autonomous()) return;
        if (this.e.level() instanceof ServerLevel sl) {
            this.stateT++;
            this.lastSeenAgo++;
            if (this.turnT <= 0 || (this.state == TripodBrain.State.PATROL || this.state == TripodBrain.State.LEAVE) && !this.probing()) {
                if (this.turnT > 0) {
                    this.turnT--;
                }
            } else {
                this.turnT = 0;
            }

            if (this.lookAt != null) {
                Vec3 want = this.lookAt.subtract(this.eye());
                if (want.lengthSqr() > 1.0) {
                    this.headDir = this.headDir.lerp(want.normalize(), 0.05).normalize();
                }
            }

            if (this.e.tickCount % 20 == 0
                && (
                    this.state == TripodBrain.State.WAIT
                        || this.state == TripodBrain.State.ESCORT
                        || this.state == TripodBrain.State.RETURN
                        || this.state == TripodBrain.State.LEAVE
                )) {
                sl.getChunkSource().addRegionTicket(AWAKE, this.e.chunkPosition(), 6, this.e.getId());
            }

            ServerPlayer target = this.target();
            if (target != null && this.e.harvest.holds(target)) {
                if (this.state == TripodBrain.State.AIM) {
                    this.e.lowerLeg();
                }

                this.targetId = null;
                target = null;
                if (this.state != TripodBrain.State.PATROL && this.state != TripodBrain.State.LEAVE) {
                    this.set(TripodBrain.State.PATROL);
                }
            }

            if (target != null && this.e.tickCount % 10 == 0) {
                if (this.trackedAt != null) {
                    this.motion = target.position().subtract(this.trackedAt).scale(0.1);
                }

                this.trackedAt = target.position();
            }

            if (target != null && (this.sees(target) || this.tracksMarked(target.getUUID()))) {
                this.lastSeen = target.position();
                this.lastSeenAgo = 0;
                this.searchedFor = 0;
                this.blindShots = 0;
                this.burns = 0;
            }

            if (this.e.tickCount % 20 == 0) {
                this.findOthers(sl);
            }

            if (this.state == TripodBrain.State.SEARCH || this.state == TripodBrain.State.RETURN) {
                this.searchedFor++;
            }

            if (this.leaving
                && this.state != TripodBrain.State.LEAVE
                && this.state != TripodBrain.State.AIM
                && this.state != TripodBrain.State.WAIT
                && this.state != TripodBrain.State.ESCORT
                && this.e.grabVictimId() < 0) {
                this.startLeaving(sl);
            }

            switch (this.state) {
                case PATROL:
                    if (this.e.invader && this.e.tickCount % 20 == 0) {
                        this.findLine(sl);
                    }

                    if (this.inLine()) {
                        this.keepInLine();
                    } else if (this.e.invader) {
                        this.pace(sl);
                    }

                    boolean rethink = this.stateT % 1600 == 0 && (!this.e.invader || this.closing);
                    if (!this.inLine()
                        && (this.patrolSpot == null || Math.hypot(this.patrolSpot.x - this.e.getX(), this.patrolSpot.z - this.e.getZ()) < 10.0 || rethink)) {
                        ServerPlayer prey = this.prowlFor == null || e.protects(prowlFor) ? null : (ServerPlayer)sl.getPlayerByUUID(this.prowlFor);
                        if (prey == null || prey.isSpectator() || Vision.seeing(prey) || !(prey.distanceTo(this.e) < 600.0F)) {
                            double a = this.e.getRandom().nextDouble() * Math.PI * 2.0;
                            double r = 60.0 + this.e.getRandom().nextDouble() * 100.0;
                            this.patrolSpot = this.e.position().add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
                        } else if (this.e.invader && !this.closing) {
                            this.patrolSpot = this.keepOffSpot(prey);
                        } else {
                            double a = this.e.getRandom().nextDouble() * Math.PI * 2.0;
                            double r = this.e.getRandom().nextDouble() * 70.0;
                            this.patrolSpot = prey.position().add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
                        }

                        if (this.leadsLine && this.e.invader) {
                            Vec3 to = new Vec3(this.patrolSpot.x - this.e.getX(), 0.0, this.patrolSpot.z - this.e.getZ());
                            double was = Math.toRadians(this.e.getYRot());
                            double want = Math.atan2(-to.x, to.z);
                            double turn = Math.atan2(Math.sin(want - was), Math.cos(want - was));
                            double h = was + Math.max(-Math.toRadians(40.0), Math.min(Math.toRadians(40.0), turn));
                            double r = Math.max(120.0, to.length());
                            this.patrolSpot = this.e.position().add(-Math.sin(h) * r, 0.0, Math.cos(h) * r);
                        }
                    }

                    if (this.e.invader && !this.inLine() && this.e.tickCount % 20 == 0) {
                        ServerPlayer near = null;

                        for (ServerPlayer p : sl.players()) {
                            if (!p.isSpectator() && p.isAlive() && (near == null || p.distanceToSqr(this.e) < near.distanceToSqr(this.e))) {
                                near = p;
                            }
                        }

                        if (near != null && Math.hypot(near.getX() - this.e.getX(), near.getZ() - this.e.getZ()) > 420.0) {
                            double a = this.e.getRandom().nextDouble() * Math.PI * 2.0;
                            double r = this.e.getRandom().nextDouble() * 70.0;
                            Vec3 back = near.position().add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
                            if (this.patrolSpot == null || Math.hypot(this.patrolSpot.x - near.getX(), this.patrolSpot.z - near.getZ()) > 360.0) {
                                this.patrolSpot = back;
                            }
                        }
                    }

                    double swing = Math.sin(this.sweep(0.018)) * 1.2 + Math.toRadians(this.e.getYRot());
                    this.lookAt = this.e.hullCenter().add(-Math.sin(swing) * 70.0, -70.0, Math.cos(swing) * 70.0);
                    Vec3 burning = this.e.heatRay.mobAt();
                    if (burning != null) {
                        this.lookAt = burning;
                    }

                    if (this.turnT > 0) {
                        this.lookAt = this.shotFrom;
                    }

                    for (ServerPlayer px : sl.players()) {
                        if (this.sees(px) && !this.e.harvest.holds(px)) {
                            this.notice(px);
                            return;
                        }
                    }
                    break;
                case ALERT:
                    if (target == null) {
                        this.set(TripodBrain.State.PATROL);
                    } else {
                        this.lookAt = target.getEyePosition();
                        if (this.stateT > 70) {
                            this.set(TripodBrain.State.HUNT);
                        }
                    }
                    break;
                case HUNT:
                    this.huntT++;
                    if (target == null) {
                        this.set(TripodBrain.State.PATROL);
                    } else {
                        this.lookAt = this.lastSeenAgo < 40 ? target.getEyePosition() : this.lastSeen.add(0.0, 1.6, 0.0);
                        if (this.lastSeenAgo < 5
                            && this.stompAt == null
                            && !this.probeInTheWay()
                            && this.e.tickCount >= this.stompNextAt
                            && this.e.tickCount % 5 == 0
                            && this.e.grabVictimId() < 0
                            && !this.leftToMonster(target)
                            && this.e.stomp(target.position())) {
                            this.stompNextAt = this.e.tickCount + 400;
                            this.stomps++;
                        }

                        boolean inRange = this.lastSeenAgo < 60 && target.distanceTo(this.e) < 110.0;
                        if ((this.huntT < this.fireAfter * this.dayFactor() || !inRange || !this.startAim(target, target.position())) && this.lastSeenAgo > 50) {
                            Vec3 ahead = this.motion.scale(70.0);
                            if (ahead.length() > 45.0) {
                                ahead = ahead.normalize().scale(45.0);
                            }

                            this.estimate = this.lastSeen.add(ahead.x, 0.0, ahead.z);
                            this.searchSpot = this.estimate;
                            this.set(TripodBrain.State.SEARCH);
                        }
                    }
                    break;
                case SEARCH:
                    this.huntT++;
                    if (this.lastSeenAgo < 10) {
                        this.set(TripodBrain.State.HUNT);
                    } else if (this.searchedFor <= this.searchFor && target != null) {
                        this.follow(target);
                        if (!this.probing()
                            && this.e.tickCount >= this.probeNext
                            && this.estimate != null
                            && this.stateT > 60
                            && (this.burns >= 3 || this.stateT > 400)
                            && Math.hypot(this.estimate.x - this.e.getX(), this.estimate.z - this.e.getZ()) < 70.0
                            && ProbeEntity.covered(sl, this.estimate)
                            && !this.probeAt(sl, this.estimate, target.getUUID())) {
                            this.probeNext = this.e.tickCount + 200;
                        }

                        if (this.probing()) {
                            this.lookAt = this.probe.position();
                        } else if (this.blindShots < 1
                            && this.huntT >= this.searchFireAfter * this.dayFactor()
                            && this.burnAt() == null
                            && this.startAim(target, this.estimate)) {
                            this.blindShots++;
                        } else {
                            if (this.searchSpot == null
                                || Math.hypot(this.searchSpot.x - this.e.getX(), this.searchSpot.z - this.e.getZ()) < 12.0
                                || this.spotStuck()) {
                                double a = this.e.getRandom().nextDouble() * Math.PI * 2.0;
                                double r = 8.0 + this.e.getRandom().nextDouble() * 22.0;
                                this.searchSpot = this.estimate.add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
                            }

                            this.lookAt = this.estimate.add(Math.sin(this.sweep(0.05)) * 20.0, 1.0, Math.cos(this.sweep(0.037)) * 20.0);
                        }
                    } else {
                        this.targetId = null;
                        this.set(TripodBrain.State.PATROL);
                    }
                    break;
                case AIM:
                    if (target == null) {
                        this.e.lowerLeg();
                        this.set(TripodBrain.State.PATROL);
                    } else {
                        this.lookAt = this.fireSpot;
                        if (!this.e.legRaised() && !this.e.raiseLegToward(this.fireSpot)) {
                            this.stateT = 0;
                        } else {
                            if (this.stateT == 1) {
                                this.e.chargeSound();
                            }

                            if (this.stateT == 80) {
                                this.firedPod = this.e.firePod(this.fireSpot, target.getUUID());
                                this.nextPodAt = this.e.tickCount + this.podCooldown;
                                this.capsuleAt = this.fireSpot;
                                this.sent = null;
                                this.sentAt = null;
                            }

                            if (this.stateT > 115) {
                                this.e.lowerLeg();
                                this.huntT = 0;
                                this.set(TripodBrain.State.WAIT);
                            }
                        }
                    }
                    break;
                case WAIT:
                    if (target != null) {
                        this.lookAt = this.waitingLook(target);
                    }

                    if (this.stateT % 20 == 0) {
                        if (this.sentIsDone(sl)) {
                            this.sentGone(target);
                        } else if (target != null && this.huntLeftCapsule(sl, target)) {
                            this.set(TripodBrain.State.ESCORT);
                        }
                    }
                    break;
                case ESCORT:
                    if (target != null) {
                        this.lookAt = this.waitingLook(target);
                    }

                    if (this.stateT % 20 == 0 && this.sentIsDone(sl)) {
                        this.sentGone(target);
                    }
                    break;
                case RETURN:
                    if (target == null) {
                        this.targetId = null;
                        this.set(TripodBrain.State.PATROL);
                    } else if (this.lastSeenAgo < 10) {
                        this.set(TripodBrain.State.HUNT);
                    } else if (this.stateT % 20 == 0 && !this.sentIsDone(sl)) {
                        this.set(TripodBrain.State.ESCORT);
                    } else if (this.stateT <= 2400 && !(Math.hypot(this.deathSpot.x - this.e.getX(), this.deathSpot.z - this.e.getZ()) < 12.0)) {
                        this.lookAt = this.deathSpot.add(Math.sin(this.sweep(0.05)) * 12.0, 1.0, Math.cos(this.sweep(0.037)) * 12.0);
                    } else {
                        this.estimate = this.deathSpot;
                        this.searchSpot = null;
                        this.set(TripodBrain.State.SEARCH);
                    }
                    break;
                case LEAVE:
                    this.lookAt = this.turnT > 0
                        ? this.shotFrom
                        : this.e.hullCenter().add(TripodEntity.forward(this.e.getYRot()).scale(80.0)).add(0.0, -40.0, 0.0);
                    if (this.e.tickCount % 20 == 0) {
                        if (this.goneFromSight(sl)) {
                            this.e.discard();
                        } else if (Math.hypot(this.leaveSpot.x - this.e.getX(), this.leaveSpot.z - this.e.getZ()) < 12.0) {
                            this.startLeaving(sl);
                        }
                    }
            }
        }
    }

    private void follow(ServerPlayer target) {
        double dist = target.distanceTo(this.e);
        if (this.stateT % 20 == 0) {
            boolean moving = this.motion.horizontalDistance() > 0.04;
            boolean loud = moving && !target.isCrouching() && (dist < 45.0 || dist < 120.0 && target.isSprinting());
            if (loud) {
                this.clue(target, 7.0);
                this.searchedFor = Math.min(this.searchedFor, this.searchFor - 1200);
            }
        }

        if (this.stateT % 300 == 0 && dist < 300.0) {
            this.clue(target, 25.0);
        }
    }

    private boolean spotStuck() {
        if (this.searchSpot == this.stallSpot && !(Math.hypot(this.stallFrom.x - this.e.getX(), this.stallFrom.z - this.e.getZ()) > 4.0)) {
            return ++this.spotStall > 200;
        } else {
            this.stallSpot = this.searchSpot;
            this.stallFrom = this.e.position();
            this.spotStall = 0;
            return false;
        }
    }

    private void clue(ServerPlayer target, double error) {
        double a = this.e.getRandom().nextDouble() * Math.PI * 2.0;
        double r = this.e.getRandom().nextDouble() * error;
        this.estimate = target.position().add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
        if (this.searchSpot == null || this.searchSpot.distanceTo(this.estimate) > 12.0) {
            this.searchSpot = this.estimate;
        }
    }

    private boolean startAim(ServerPlayer target, Vec3 around) {
        if (this.e.tickCount < this.nextPodAt) {
            return false;
        } else {
            Vec3 eye = this.eye();

            for (int i = 0; i < 24; i++) {
                double a = this.e.getRandom().nextDouble() * Math.PI * 2.0;
                double r = 14.0 + this.e.getRandom().nextDouble() * 20.0;
                double x = around.x + Math.cos(a) * r;
                double z = around.z + Math.sin(a) * r;
                if (!(Math.hypot(x - target.getX(), z - target.getZ()) < 14.0)) {
                    double y = TripodEntity.groundAt(this.e.level(), x, z, eye.y - 4.0);
                    if (!Double.isNaN(y)) {
                        Vec3 spot = new Vec3(x, y, z);
                        if (!(eye.distanceTo(spot) > 200.0)
                            && this.e.level().clip(new ClipContext(eye, spot.add(0.0, 0.5, 0.0), Block.COLLIDER, Fluid.NONE, this.e)).getType() != Type.BLOCK) {
                            this.fireSpot = spot;
                            this.set(TripodBrain.State.AIM);
                            return true;
                        }
                    }
                }
            }

            return false;
        }
    }

    private boolean sentIsDone(ServerLevel sl) {
        if (this.firedPod != null && sl.getEntity(this.firedPod) instanceof TripodPod pod) {
            if (!pod.hatched()) {
                return false;
            }

            this.capsuleAt = pod.position();
        }

        if (this.sent != null && (this.sent.isRemoved() || !this.sent.isAlive())) {
            this.sentAt = this.sent.position();
            this.sent = null;
        }

        if (this.sent == null) {
            List<CrawlerEntity> found = sl.getEntitiesOfClass(
                CrawlerEntity.class, this.e.getBoundingBox().inflate(600.0), c -> c.isAlive() && this.e.getUUID().equals(c.ownerId)
            );
            if (!found.isEmpty()) {
                this.sent = found.get(0);
            }
        }

        if (this.sent == null) {
            return true;
        } else {
            this.sentAt = this.sent.position();
            return false;
        }
    }

    private boolean huntLeftCapsule(ServerLevel sl, ServerPlayer target) {
        return this.sent != null
            && this.capsuleAt != null
            && Math.hypot(this.sent.getX() - this.capsuleAt.x, this.sent.getZ() - this.capsuleAt.z) > 50.0
            && Math.hypot(target.getX() - this.capsuleAt.x, target.getZ() - this.capsuleAt.z) > 50.0;
    }

    private void sentGone(ServerPlayer target) {
        this.huntT = 0;
        if (target == null) {
            this.set(TripodBrain.State.PATROL);
        } else if (this.lastSeenAgo < 50) {
            this.set(TripodBrain.State.HUNT);
        } else if (this.sentAt != null) {
            this.deathSpot = this.sentAt;
            this.set(TripodBrain.State.RETURN);
        } else {
            this.estimate = target.position();
            this.searchSpot = this.estimate;
            this.set(TripodBrain.State.SEARCH);
        }
    }

    public String describe() {
        ServerPlayer t = this.target();
        return this.state
            + (this.probing() ? " [" + this.probe.describe() + "]" : "")
            + " t="
            + this.stateT
            + " hunt="
            + this.huntT
            + "/"
            + this.fireAfter
            + " seen "
            + this.lastSeenAgo
            + " ticks ago search="
            + this.searchedFor
            + "/"
            + this.searchFor
            + " blind shots="
            + this.blindShots
            + (t == null ? "" : " target " + t.getGameProfile().getName() + " at " + (int)t.distanceTo(this.e));
    }

    public static enum State {
        PATROL,
        ALERT,
        HUNT,
        SEARCH,
        AIM,
        WAIT,
        ESCORT,
        RETURN,
        LEAVE;
    }
}
