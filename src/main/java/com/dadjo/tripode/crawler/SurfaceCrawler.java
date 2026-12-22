package com.dadjo.tripode.crawler;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;

public final class SurfaceCrawler {
    static final double HALF = 0.45;
    private static final int MAX_EXPANSIONS = 3000;
    private static final int MAX_RANGE = 40;
    private final CrawlerEntity mob;
    private List<SurfaceCrawler.Waypoint> path = List.of();
    private int index;
    private Vec3 goal;
    private double speed;
    private double stopDist;
    private int repath;
    private Direction face = Direction.UP;
    private Vec3 progressPos = Vec3.ZERO;
    private SurfaceCrawler.Node anchor;
    private int lastSmoothed = -1;
    private int stuckTicks;
    private int stuckCount;
    private int directTicks;
    private double directBest;
    private int directIdle;
    private int waitTicks;
    private String lastFail = "";
    private static final double LEAP_DROP = 60.0;
    private static final double LEAP_SPEED = 0.9;
    private static final double LEAP_MIN_GAIN = 3.0;
    private Vec3 leapFrom;
    private Vec3 leapTo;
    private Direction leapFace;
    private double leapArc;
    private int leapTick;
    private int leapTicks;
    public static boolean debug;
    public int range = 40;
    public double leapMax = 18.0;
    private boolean detouring;
    private String lastDetour = "";
    private Vec3 stallPos = Vec3.ZERO;
    private int stalled;
    private String lastRoute = "";
    private static final Logger LOG = LogUtils.getLogger();
    private int freeFor;
    private static final double MAX_STEP = 1.2;

    SurfaceCrawler(CrawlerEntity mob) {
        this.mob = mob;
    }

    public void moveTo(Vec3 goal, double pace, double stopDist) {
        if (this.goal == null || this.goal.distanceToSqr(goal) > 2.25) {
            this.repath = 0;
            this.waitTicks = 0;
        }

        if (this.goal == null || this.goal.distanceToSqr(goal) > 64.0) {
            this.detouring = false;
        }

        this.goal = goal;
        this.speed = pace * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
        this.stopDist = stopDist;
    }

    public void stop() {
        this.goal = null;
        this.path = List.of();
        this.index = 0;
    }

    public boolean isIdle() {
        return this.goal == null;
    }

    Vec3 center() {
        return this.mob.position().add(0.0, 0.45, 0.0);
    }

    public int stalledTicks() {
        return this.stalled;
    }

    public void leapFree(Vec3 velocity, int ticks) {
        this.freeFor = ticks;
        this.leapTo = null;
        this.path = List.of();
        this.index = 0;
        this.directTicks = 0;
        this.mob.setNoGravity(false);
        this.mob.setDeltaMovement(velocity);
        this.mob.fallDistance = 0.0F;
    }

    public Vec3 goal() {
        return this.goal;
    }

    void tick() {
        Level level = this.mob.level();
        if (this.freeFor > 0) {
            this.freeFor--;
            this.mob.setNoGravity(false);
            this.mob.fallDistance = 0.0F;
            this.face = Direction.UP;
            this.mob.setSurface(this.face);
        } else {
            if (this.goal != null && !(this.center().distanceTo(this.goal) <= this.stopDist + 0.5) && !(this.mob.position().distanceTo(this.stallPos) > 1.0)) {
                this.stalled++;
            } else {
                this.stallPos = this.mob.position();
                this.stalled = 0;
            }

            if (this.leapTo != null) {
                this.leapTick(level);
            } else {
                Vec3 c = this.center();
                BlockPos cell = supportCell(level, c, this.face);
                Direction holding = holdFace(level, cell, this.face);
                if (holding == null) {
                    if (this.mob.isNoGravity()) {
                        int solids = 0;

                        for (BlockPos p : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
                            if (solid(level, p)) {
                                solids++;
                            }
                        }

                        this.lastFail = String.format(
                            "let go at %.2f %.2f %.2f cell %s solids %d (face %s, path %d/%d) v %s",
                            c.x,
                            c.y,
                            c.z,
                            cell.toShortString(),
                            solids,
                            this.face.getName(),
                            this.index,
                            this.path.size(),
                            this.mob.getDeltaMovement()
                        );
                    }

                    this.mob.setNoGravity(false);
                    this.face = Direction.UP;
                    this.mob.setSurface(this.face);
                } else {
                    this.face = holding;
                    this.mob.setNoGravity(true);
                    boolean anchored = solid(level, cell.relative(this.face.getOpposite()));
                    if (anchored) {
                        this.anchor = new SurfaceCrawler.Node(cell, this.face);
                    }

                    if (this.goal != null) {
                        if (c.distanceTo(this.goal) <= this.stopDist) {
                            this.stop();
                        } else if (this.waitTicks > 0) {
                            this.waitTicks--;
                        } else if (this.directTicks <= 0 && (--this.repath <= 0 && anchored || this.index >= this.path.size())) {
                            this.repath = 12;
                            SurfaceCrawler.Node start = !anchored && this.anchor != null ? this.anchor : new SurfaceCrawler.Node(cell, this.face);
                            this.path = this.find(level, start, this.goal);
                            this.index = 0;
                            boolean complete = !this.path.isEmpty() && this.path.get(this.path.size() - 1).center().distanceTo(this.goal) < 2.0;
                            if (!complete
                                && !this.path.isEmpty()
                                && this.path.get(this.path.size() - 1).center().distanceTo(this.goal) > c.distanceTo(this.goal) - 0.5) {
                                this.path = List.of();
                            }

                            if (complete) {
                                this.detouring = false;
                            } else if (this.detouring) {
                                this.path = List.of();
                            }

                            if (this.path.isEmpty() && c.distanceTo(this.goal) >= 1.2 && (!anchored || !this.tryLeap(level, c))) {
                                List<Vec3> route = this.bigRoute(level, c);
                                Vec3 sub = route == null ? null : this.alongRoute(route);
                                if (route != null && anchored && this.tryRouteLeap(level, c, route)) {
                                    this.detouring = true;
                                    sub = null;
                                }

                                if (sub != null) {
                                    this.path = this.find(level, start, sub);
                                    this.index = 0;
                                    if (!this.path.isEmpty()) {
                                        this.detouring = true;
                                        this.lastFail = "detour";
                                    }
                                }

                                this.lastDetour = this.leapTo != null
                                    ? "detour: leap"
                                    : (
                                        sub == null
                                            ? "detour: none"
                                            : String.format(
                                                "detour to %.1f %.1f %.1f from %s %s -> %d",
                                                sub.x,
                                                sub.y,
                                                sub.z,
                                                start.pos().toShortString(),
                                                start.face().getName(),
                                                this.path.size()
                                            )
                                    );
                            }

                            if (this.leapTo != null) {
                                return;
                            }

                            if (!this.path.isEmpty()) {
                                this.directTicks = 0;
                            } else if (c.distanceTo(this.goal) < 1.2) {
                                this.stop();
                            } else {
                                this.startDirect();
                                this.lastFail = "no path";
                            }
                        }
                    }

                    Vec3 v = Vec3.ZERO;
                    if (this.directTicks > 0 && this.goal != null && this.waitTicks <= 0) {
                        this.directTicks--;
                        double d = c.distanceTo(this.goal);
                        if (d < this.directBest - 0.3) {
                            this.directBest = d;
                            this.directIdle = 0;
                        } else if (++this.directIdle > 20) {
                            this.directTicks = 0;
                            this.waitTicks = 80;
                            this.lastFail = "hors d'atteinte : il attend";
                        }

                        if (this.directTicks > 0) {
                            v = this.direct(level, c, cell);
                        }

                        this.path = List.of();
                        this.index = 0;
                    }

                    if (c.distanceTo(this.progressPos) > 0.3 || this.index >= this.path.size()) {
                        this.progressPos = c;
                        this.stuckTicks = 0;
                    } else if (++this.stuckTicks > 30) {
                        this.repath = 0;
                        this.stuckTicks = 0;
                        if (++this.stuckCount >= 2) {
                            this.stuckCount = 0;
                            this.startDirect();
                            this.lastFail = "stuck on an edge";
                        }

                        this.index = this.path.size();
                    }

                    if (anchored && (this.mob.tickCount % 4 == 0 || this.index != this.lastSmoothed)) {
                        this.smoothAhead(level, c);
                        this.lastSmoothed = this.index;
                    }

                    while (this.index < this.path.size()) {
                        SurfaceCrawler.Waypoint w = this.path.get(this.index);
                        Vec3 dx = w.center().subtract(c);
                        double dist = dx.length();
                        if (!(dist < (w.corner() ? 0.06 : 0.25))) {
                            Vec3 straight = dx.scale(Math.min(this.speed, dist) / dist);
                            v = new Vec3(this.axis(dx.x, straight.x), this.axis(dx.y, straight.y), this.axis(dx.z, straight.z));
                            if (this.face == Direction.UP && dx.horizontalDistanceSqr() > 0.0025 && (dx.y > 0.0 || dx.y < -0.3)) {
                                Vec3 hd = new Vec3(dx.x, 0.0, dx.z);
                                double hl = hd.length();
                                v = hd.scale(Math.min(this.speed, hl) / hl);
                            }
                            break;
                        }

                        if (w.corner()) {
                            this.mob.setPos(w.center().x, w.center().y - 0.45, w.center().z);
                            c = w.center();
                        }

                        this.face = w.face();
                        this.index++;
                        this.stuckCount = 0;
                    }

                    if (solid(level, BlockPos.containing(c).relative(this.face.getOpposite()))) {
                        v = v.subtract(normal(this.face).scale(0.04));
                    }

                    this.mob.setDeltaMovement(v);
                    if (this.face == Direction.UP && v.horizontalDistanceSqr() > 1.0E-4) {
                        float yaw = (float)(Mth.atan2(v.z, v.x) * (180.0F / (float)Math.PI)) - 90.0F;
                        this.mob.setYRot(yaw);
                        this.mob.yBodyRot = yaw;
                    }

                    this.mob.setSurface(this.face);
                    if (debug && this.mob.tickCount % 5 == 0) {
                        this.showDebug(level, c, cell);
                    }
                }
            }
        }
    }

    private Vec3 direct(Level level, Vec3 c, BlockPos cell) {
        Vec3 to = this.goal.subtract(c);
        if (to.lengthSqr() < 1.0E-6) {
            return Vec3.ZERO;
        } else {
            Vec3 dir = to.normalize();

            for (Direction d : Direction.values()) {
                if (d != this.face.getOpposite() && normal(d).dot(dir) > 0.3 && solid(level, cell.relative(d))) {
                    this.face = d.getOpposite();
                    break;
                }
            }

            Vec3 n = normal(this.face);
            Vec3 along = dir.subtract(n.scale(dir.dot(n)));
            if (!solid(level, cell.relative(this.face.getOpposite())) && !this.mob.verticalCollisionBelow) {
                along = along.scale(0.4).subtract(n);
            }

            return along.lengthSqr() < 1.0E-6 ? Vec3.ZERO : along.normalize().scale(this.speed);
        }
    }

    private void startDirect() {
        this.directTicks = 60;
        this.directBest = Double.MAX_VALUE;
        this.directIdle = 0;
    }

    private boolean tryLeap(Level level, Vec3 c) {
        double dist = c.distanceTo(this.goal);
        if (dist < 3.0) {
            return false;
        } else {
            for (double lift : new double[]{0.0, 2.0, 4.0}) {
                SurfaceCrawler.Landing l = this.landing(level, c, this.goal.add(0.0, lift, 0.0));
                if (l != null && !(l.at().distanceTo(this.goal) > dist - 3.0) && this.startLeap(level, c, l)) {
                    return true;
                }
            }

            return false;
        }
    }

    private SurfaceCrawler.Landing landing(Level level, Vec3 c, Vec3 aim) {
        Vec3 dir = aim.subtract(c).normalize();
        Vec3 end = c.add(dir.scale(c.distanceTo(aim) + 2.0));
        BlockHitResult hit = level.clip(new ClipContext(c, end, Block.COLLIDER, Fluid.ANY, this.mob));
        SurfaceCrawler.Landing l;
        if (hit.getType() == Type.BLOCK && hit.getLocation().distanceTo(c) < c.distanceTo(aim) + 1.0) {
            BlockPos cell = hit.getBlockPos().relative(hit.getDirection());
            if (level.getBlockState(hit.getBlockPos()).is(Blocks.BARRIER)) {
                return null;
            }

            if (!solid(level, hit.getBlockPos()) || !passable(level, cell)) {
                return null;
            }

            l = new SurfaceCrawler.Landing(Vec3.atCenterOf(cell), hit.getDirection());
        } else {
            BlockHitResult down = level.clip(new ClipContext(aim, aim.add(0.0, -4.0, 0.0), Block.COLLIDER, Fluid.ANY, this.mob));
            if (down.getType() != Type.BLOCK || down.getDirection() != Direction.UP) {
                return null;
            }

            BlockPos cellx = down.getBlockPos().above();
            if (!solid(level, down.getBlockPos()) || !passable(level, cellx)) {
                return null;
            }

            l = new SurfaceCrawler.Landing(Vec3.atCenterOf(cellx), Direction.UP);
        }

        Vec3 d = l.at().subtract(c);
        return !(d.length() < 1.5) && !(d.horizontalDistance() > this.leapMax) && !(-d.y > 60.0) && !(d.y > 4.0) ? l : null;
    }

    private boolean startLeap(Level level, Vec3 c, SurfaceCrawler.Landing l) {
        double drop = Math.max(0.0, c.y - l.at().y);

        for (double arc : new double[]{Math.min(3.0, l.at().distanceTo(c) * 0.15), 0.0}) {
            if (this.arcClear(level, c, l.at(), arc)) {
                this.leapFrom = c;
                this.leapTo = l.at();
                this.leapFace = l.face();
                this.leapArc = arc;
                this.leapTick = 0;
                double speed = 0.9 * (1.0 + Math.min(1.5, drop / 20.0));
                this.leapTicks = Math.max(6, (int)Math.ceil(c.distanceTo(l.at()) / speed));
                this.path = List.of();
                this.index = 0;
                this.directTicks = 0;
                this.lastFail = "saut";
                return true;
            }
        }

        return false;
    }

    private boolean tryRouteLeap(Level level, Vec3 c, List<Vec3> route) {
        double now = this.routeLeft(c, route);
        SurfaceCrawler.Landing best = null;
        double bestLeft = now - 6.0;

        for (int k = 1; k + 1 < route.size(); k++) {
            Vec3 a = route.get(k);
            Vec3 b = route.get(k + 1);
            int steps = Math.max(1, (int)(a.distanceTo(b) / 3.0));

            for (int s = 0; s <= steps; s++) {
                SurfaceCrawler.Landing l = this.landing(level, c, a.lerp(b, (double)s / steps));
                if (l != null) {
                    double left = this.routeLeft(l.at(), route);
                    if (left < bestLeft) {
                        bestLeft = left;
                        best = l;
                    }
                }
            }
        }

        return best != null && this.startLeap(level, c, best);
    }

    private double routeLeft(Vec3 p, List<Vec3> route) {
        Vec3 foot2 = route.get(3);
        double across = Math.hypot(this.goal.x - p.x, this.goal.z - p.z);
        double footAcross = Math.hypot(this.goal.x - foot2.x, this.goal.z - foot2.z);
        boolean there = across <= footAcross + 1.5;
        return across + (there ? Math.abs(this.goal.y - p.y) : Math.max(0.0, p.y - foot2.y) + Math.max(0.0, this.goal.y - foot2.y));
    }

    private List<Vec3> bigRoute(Level level, Vec3 c) {
        Vec3 flat = new Vec3(this.goal.x - c.x, 0.0, this.goal.z - c.z);
        int n = (int)Math.ceil(flat.length());
        if (n < 1) {
            return null;
        } else {
            int top = Mth.floor(Math.max(c.y, this.goal.y));
            int[] ground = new int[n + 1];

            for (int i = 0; i <= n; i++) {
                Vec3 p = c.add(flat.scale((double)i / n));
                ground[i] = groundAt(level, Mth.floor(p.x), Mth.floor(p.z), top);
            }

            int i1 = 0;

            while (i1 < n && ground[i1] >= c.y - 3.0) {
                i1++;
            }

            int i2 = n;

            while (i2 > i1 && ground[i2] >= this.goal.y - 3.0) {
                i2--;
            }

            if (ground[i1] != Integer.MIN_VALUE && ground[i2] != Integer.MIN_VALUE) {
                Vec3 foot1 = c.add(flat.scale((double)i1 / n));
                Vec3 foot2 = c.add(flat.scale(Math.min((double)n, i2 + 0.6) / n));
                double low1 = ground[i1] + 1.5;
                double low2 = ground[i2] + 1.5;
                if (c.y > low1 + 2.0 && Math.hypot(foot2.x - c.x, foot2.z - c.z) <= 4.0) {
                    foot1 = c;
                    low1 = low2 = c.y;
                }

                List<Vec3> route = List.of(
                    c,
                    new Vec3(foot1.x, c.y, foot1.z),
                    new Vec3(foot1.x, low1, foot1.z),
                    new Vec3(foot2.x, low2, foot2.z),
                    new Vec3(foot2.x, this.goal.y, foot2.z),
                    this.goal
                );
                if (debug) {
                    StringBuilder s = new StringBuilder();

                    for (Vec3 p : route) {
                        s.append(String.format(" (%.1f %.1f %.1f)", p.x, p.y, p.z));
                    }

                    this.lastRoute = "route" + s;
                }

                return route;
            } else {
                return null;
            }
        }
    }

    private Vec3 alongRoute(List<Vec3> route) {
        double left = this.range * 0.6;

        for (int k = 0; k + 1 < route.size(); k++) {
            Vec3 a = route.get(k);
            Vec3 b = route.get(k + 1);
            double len = a.distanceTo(b);
            if (len >= left) {
                return a.lerp(b, left / len);
            }

            left -= len;
        }

        return this.goal;
    }

    private static int groundAt(Level level, int x, int z, int top) {
        MutableBlockPos p = new MutableBlockPos(x, top, z);
        int y = top;
        int min = level.getMinBuildHeight();

        while (y >= min && solid(level, p.setY(y))) {
            y--;
        }

        while (y >= min) {
            if (solid(level, p.setY(y))) {
                return y;
            }

            y--;
        }

        return Integer.MIN_VALUE;
    }

    private Vec3 arcPoint(double t) {
        return this.leapFrom.lerp(this.leapTo, t).add(0.0, this.leapArc * 4.0 * t * (1.0 - t), 0.0);
    }

    private boolean arcClear(Level level, Vec3 from, Vec3 to, double arc) {
        double len = from.distanceTo(to);
        int n = (int)Math.ceil(len / 0.5);

        for (int i = 1; i < n; i++) {
            double t = (double)i / n;
            if ((1.0 - t) * len < 0.8) {
                break;
            }

            Vec3 p = from.lerp(to, t).add(0.0, arc * 4.0 * t * (1.0 - t), 0.0);
            if (!level.noCollision(this.mob, AABB.ofSize(p, 0.8, 0.8, 0.8))) {
                return false;
            }
        }

        return true;
    }

    private void leapTick(Level level) {
        this.mob.setNoGravity(false);
        this.leapTick++;
        double t = Math.min(1.0, (double)this.leapTick / this.leapTicks);
        Vec3 v = this.arcPoint(t).subtract(this.center());
        this.mob.setDeltaMovement(v);
        this.mob.fallDistance = 0.0F;
        if (v.horizontalDistanceSqr() > 1.0E-4) {
            float yaw = (float)(Mth.atan2(v.z, v.x) * (180.0F / (float)Math.PI)) - 90.0F;
            this.mob.setYRot(yaw);
            this.mob.yBodyRot = yaw;
        }

        boolean blocked = this.leapTick > 2 && (this.mob.horizontalCollision || this.mob.verticalCollision);
        if (t >= 1.0 || blocked) {
            this.face = blocked ? this.face : this.leapFace;
            if (!blocked) {
                this.mob.setSurface(this.face);
            }

            this.leapTo = null;
            this.repath = 0;
            this.path = List.of();
            this.index = 0;
            this.lastFail = blocked ? "saut interrompu" : "atterri";
        }

        if (debug && this.mob.tickCount % 5 == 0) {
            this.showDebug(level, this.center(), BlockPos.containing(this.center()));
        }
    }

    private void showDebug(Level level, Vec3 c, BlockPos cell) {
        if (level instanceof ServerLevel sl) {
            for (int player = this.index; player < this.path.size(); player++) {
                Vec3 p = this.path.get(player).center();
                sl.sendParticles(player == this.index ? ParticleTypes.FLAME : ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
            }

            if (this.goal != null) {
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.goal.x, this.goal.y, this.goal.z, 2, 0.1, 0.1, 0.1, 0.0);
            }

            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + 0.8, c.z, 1, 0.0, 0.0, 0.0, 0.0);
            Player player = sl.getNearestPlayer(this.mob, 48.0);
            if (player != null) {
                CrawlerEntity nearest = sl.getEntitiesOfClass(CrawlerEntity.class, player.getBoundingBox().inflate(48.0))
                    .stream()
                    .min(Comparator.comparingDouble(s -> s.distanceToSqr(player)))
                    .orElse(null);
                if (nearest == this.mob) {
                    if (this.mob.tickCount % 20 == 0) {
                        LOG.info("CRAWLER-DEBUG #{} {} | {}", new Object[]{this.mob.getId(), this.state(), this.lastRoute});
                    }

                    Vec3 v = this.mob.getDeltaMovement();
                    player.displayClientMessage(
                        Component.literal(
                            String.format(
                                "#%d %s | face %s | goal %s | path %d/%d | v %.2f | %s",
                                this.mob.getId(),
                                this.lastFail,
                                this.face.getName(),
                                this.goal == null ? "-" : String.format("%.1f", c.distanceTo(this.goal)),
                                this.index,
                                this.path.size(),
                                v.length(),
                                this.lastDetour
                            )
                        ),
                        true
                    );
                }
            }
        }
    }

    public String state() {
        Vec3 c = this.center();
        BlockPos cell = BlockPos.containing(c);
        Vec3 v = this.mob.getDeltaMovement();
        String wp = this.index < this.path.size()
            ? String.format(
                "%.2f %.2f %.2f %s",
                this.path.get(this.index).center().x,
                this.path.get(this.index).center().y,
                this.path.get(this.index).center().z,
                this.path.get(this.index).face().getName()
            )
            : "-";
        boolean anchored = solid(this.mob.level(), cell.relative(this.face.getOpposite()));
        return String.format(
            "face %s | cell %d %d %d | pos %.3f %.3f %.3f | v %.3f %.3f %.3f | wp %s | grav %s | anchored %s | bump %s%s | path %d/%d | goal %s | direct %d | stuck %d | %s | %s",
            this.face.getName(),
            cell.getX(),
            cell.getY(),
            cell.getZ(),
            c.x,
            c.y,
            c.z,
            v.x,
            v.y,
            v.z,
            wp,
            !this.mob.isNoGravity(),
            anchored,
            this.mob.horizontalCollision ? "H" : "",
            this.mob.verticalCollision ? "V" : "",
            this.index,
            this.path.size(),
            this.goal == null ? "-" : String.format("%.1f", c.distanceTo(this.goal)),
            this.directTicks,
            this.stuckTicks,
            this.lastDetour,
            this.lastFail
        );
    }

    private double axis(double gap, double straightShare) {
        return Math.abs(gap) < 0.35 ? Mth.clamp(gap, -this.speed, this.speed) : straightShare;
    }

    private void smoothAhead(Level level, Vec3 c) {
        if (this.index < this.path.size()) {
            Vec3 n = normal(this.face);
            double plane = this.path.get(this.index).center().dot(n);
            if (this.path.get(this.index).face() == this.face && !(Math.abs(c.dot(n) - plane) > 0.15)) {
                int best = this.index;

                for (int k = this.index + 1; k < Math.min(this.path.size(), this.index + 8); k++) {
                    SurfaceCrawler.Waypoint w = this.path.get(k);
                    if (w.corner() || w.face() != this.face || Math.abs(w.center().dot(n) - plane) > 0.01) {
                        break;
                    }

                    if (this.clearLine(level, c, w.center())) {
                        best = k;
                    }
                }

                this.index = best;
            }
        }
    }

    private boolean clearLine(Level level, Vec3 a, Vec3 b) {
        Axis na = this.face.getAxis();
        Vec3 u = na == Axis.X ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
        Vec3 w = na == Axis.Z ? new Vec3(0.0, 1.0, 0.0) : new Vec3(0.0, 0.0, 1.0);
        int steps = Mth.ceil(a.distanceTo(b) / 0.25);

        for (int i = 0; i <= steps; i++) {
            Vec3 p = a.lerp(b, (double)i / steps);

            for (int su = -1; su <= 1; su += 2) {
                for (int sw = -1; sw <= 1; sw += 2) {
                    BlockPos cell = BlockPos.containing(p.add(u.scale(su * 0.44)).add(w.scale(sw * 0.44)));
                    if (!passable(level, cell) || !solid(level, cell.relative(this.face.getOpposite()))) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    public static BlockPos supportCell(Level level, Vec3 c, Direction face) {
        BlockPos base = BlockPos.containing(c);
        if (solid(level, base.relative(face.getOpposite()))) {
            return base;
        } else {
            BlockPos best = base;
            double bestD = Double.MAX_VALUE;

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos p = base.offset(dx, dy, dz);
                        if (dx * face.getStepX() + dy * face.getStepY() + dz * face.getStepZ() == 0) {
                            Vec3 pc = Vec3.atCenterOf(p);
                            if (!(Math.abs(pc.x - c.x) > 0.95)
                                && !(Math.abs(pc.y - c.y) > 0.95)
                                && !(Math.abs(pc.z - c.z) > 0.95)
                                && passable(level, p)
                                && solid(level, p.relative(face.getOpposite()))) {
                                double d = pc.distanceToSqr(c);
                                if (d < bestD) {
                                    bestD = d;
                                    best = p;
                                }
                            }
                        }
                    }
                }
            }

            return best;
        }
    }

    private static Direction holdFace(Level level, BlockPos cell, Direction current) {
        if (solid(level, cell.relative(current.getOpposite()))) {
            return current;
        } else if (solid(level, cell.below())) {
            return Direction.UP;
        } else {
            for (Direction d : Plane.HORIZONTAL) {
                if (solid(level, cell.relative(d))) {
                    return d.getOpposite();
                }
            }

            if (solid(level, cell.above())) {
                return Direction.DOWN;
            } else {
                for (BlockPos p : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
                    if (solid(level, p)) {
                        return current;
                    }
                }

                return null;
            }
        }
    }

    private List<SurfaceCrawler.Waypoint> find(Level level, SurfaceCrawler.Node start, Vec3 goal) {
        PriorityQueue<SurfaceCrawler.Entry> open = new PriorityQueue<>((a, b) -> Double.compare(a.f(), b.f()));
        Map<SurfaceCrawler.Node, Double> g = new HashMap<>();
        Map<SurfaceCrawler.Node, SurfaceCrawler.Step> came = new HashMap<>();
        Set<SurfaceCrawler.Node> closed = new HashSet<>();
        g.put(start, 0.0);
        open.add(new SurfaceCrawler.Entry(start, h(start, goal)));
        SurfaceCrawler.Node best = start;
        double bestH = h(start, goal);
        int expansions = 0;
        List<Object[]> nbs = new ArrayList<>();

        while (!open.isEmpty() && expansions++ < 3000) {
            SurfaceCrawler.Node cur = open.poll().node();
            if (closed.add(cur)) {
                double hc = h(cur, goal);
                if (hc < bestH) {
                    bestH = hc;
                    best = cur;
                }

                if (hc < 0.6) {
                    break;
                }

                double gc = g.get(cur);
                nbs.clear();
                neighbours(level, cur, nbs);

                for (Object[] nb : nbs) {
                    SurfaceCrawler.Node next = (SurfaceCrawler.Node)nb[0];
                    if (!closed.contains(next) && next.pos().distManhattan(start.pos()) <= this.range) {
                        double ng = gc + (Double)nb[1] + penalty(next.face());
                        if (ng < g.getOrDefault(next, Double.MAX_VALUE)) {
                            g.put(next, ng);
                            came.put(next, new SurfaceCrawler.Step(cur, (BlockPos)nb[2]));
                            open.add(new SurfaceCrawler.Entry(next, ng + h(next, goal)));
                        }
                    }
                }
            }
        }

        if (best.equals(start)) {
            return List.of();
        } else {
            LinkedList<SurfaceCrawler.Waypoint> out = new LinkedList<>();
            SurfaceCrawler.Node at = best;

            while (!at.equals(start)) {
                SurfaceCrawler.Step s = came.get(at);
                out.addFirst(new SurfaceCrawler.Waypoint(center(at), at.face(), false));
                if (s.via() != null) {
                    out.addFirst(new SurfaceCrawler.Waypoint(Vec3.atCenterOf(s.via()), at.face(), true));
                }

                at = s.prev();
            }

            return new ArrayList<>(out);
        }
    }

    private static void neighbours(Level level, SurfaceCrawler.Node n, List<Object[]> out) {
        BlockPos p = n.pos();
        Direction f = n.face();
        Direction into = f.getOpposite();

        for (Direction d : Direction.values()) {
            if (d.getAxis() != f.getAxis()) {
                BlockPos q = p.relative(d);
                if (!passable(level, q)) {
                    if (solid(level, q)) {
                        if (passable(level, p)) {
                            out.add(new Object[]{new SurfaceCrawler.Node(p, d.getOpposite()), 1.2, null});
                        }

                        if (f == Direction.UP && passable(level, q.above()) && passable(level, p.above()) && top(level, q) - floorUnder(level, p) <= 1.2) {
                            out.add(new Object[]{new SurfaceCrawler.Node(q.above(), Direction.UP), 1.5, null});
                        }
                    }
                } else if (solid(level, q.relative(into))) {
                    out.add(new Object[]{new SurfaceCrawler.Node(q, f), 1.0, null});
                } else {
                    BlockPos r = q.relative(into);
                    if (passable(level, r)) {
                        out.add(new Object[]{new SurfaceCrawler.Node(r, d), 1.6, q});
                        if (f == Direction.UP && solid(level, r.below())) {
                            out.add(new Object[]{new SurfaceCrawler.Node(r, Direction.UP), 1.5, null});
                        }
                    }
                }
            }
        }
    }

    private static double top(Level level, BlockPos p) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        return p.getY() + (shape.isEmpty() ? 0.0 : shape.max(Axis.Y));
    }

    private static double floorUnder(Level level, BlockPos p) {
        return passable(level, p) ? top(level, p.below()) : top(level, p);
    }

    private static double penalty(Direction face) {
        return face == Direction.UP ? 0.0 : (face == Direction.DOWN ? 0.6 : 0.3);
    }

    private static double h(SurfaceCrawler.Node n, Vec3 goal) {
        return center(n).distanceTo(goal);
    }

    private static Vec3 center(SurfaceCrawler.Node n) {
        return Vec3.atCenterOf(n.pos()).subtract(normal(n.face()).scale(0.05));
    }

    public static Vec3 normal(Direction d) {
        return new Vec3(d.getStepX(), d.getStepY(), d.getStepZ());
    }

    public static boolean solid(Level level, BlockPos p) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        if (shape.isEmpty()) {
            return false;
        } else {
            AABB b = shape.bounds();
            return b.getXsize() >= 0.75 && b.getZsize() >= 0.75;
        }
    }

    public static boolean passable(Level level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && !level.getFluidState(p).is(FluidTags.LAVA);
    }

    private record Entry(SurfaceCrawler.Node node, double f) {
    }

    private record Landing(Vec3 at, Direction face) {
    }

    record Node(BlockPos pos, Direction face) {
    }

    private record Step(SurfaceCrawler.Node prev, BlockPos via) {
    }

    private record Waypoint(Vec3 center, Direction face, boolean corner) {
    }
}
