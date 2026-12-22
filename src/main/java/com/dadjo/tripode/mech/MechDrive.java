package com.dadjo.tripode.mech;

import com.dadjo.tripode.crawler.SurfaceCrawler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class MechDrive {
    static final double HALF = 0.45;
    static final double SPEED = 0.33;
    private static final double LEAP_FORWARD = 0.85;
    private static final double LEAP_OFF = 0.4;
    private static final int LET_GO_TICKS = 8;
    private static final int ROUND_EDGE_TIMEOUT = 20;
    private static final double TOUCHING = 0.14;
    private final MechEntity mob;
    Direction face = Direction.UP;
    final Quaternionf frame = new Quaternionf();
    private int letGoFor;
    private int roundingFor;
    private boolean jumpHeld;
    private Vec3 roundTo;
    private Vec3 thenTo;
    private Direction thenFace;

    MechDrive(MechEntity mob) {
        this.mob = mob;
    }

    private static Vec3 normal(Direction d) {
        return SurfaceCrawler.normal(d);
    }

    void turnTo(Direction next) {
        if (next != this.face) {
            Vector3f from = normal(this.face).toVector3f();
            Vector3f to = normal(next).toVector3f();
            this.frame.premul(new Quaternionf().rotationTo(from, to)).normalize();
            this.face = next;
            this.mob.surfaceChanged();
        }
    }

    void tick(Vec3 wish, boolean jump, Vec3 leapDir) {
        Level level = this.mob.level();
        boolean jumpNow = jump && !this.jumpHeld;
        this.jumpHeld = jump;
        this.mob.setBlockedByNarrow(false);
        if (this.letGoFor > 0) {
            this.letGoFor--;
            this.keepOutOfNarrowInAir(level);
        } else if (this.roundTo != null) {
            this.roundEdge();
        } else {
            Vec3 c = this.mob.position().add(0.0, 0.45, 0.0);
            BlockPos cell = SurfaceCrawler.supportCell(level, c, this.face);
            if (!this.hold(level, c, cell, wish)) {
                this.mob.setNoGravity(false);
                this.keepOutOfNarrowInAir(level);
            } else if (this.roundTo == null) {
                this.mob.setNoGravity(true);
                if (jumpNow) {
                    this.leap(leapDir);
                } else {
                    cell = SurfaceCrawler.supportCell(level, c, this.face);
                    Vec3 n = normal(this.face);
                    Vec3 along = wish.subtract(n.scale(wish.dot(n)));
                    if (along.lengthSqr() > 0.01) {
                        Vec3 dir = along.normalize();

                        for (Direction d : Direction.values()) {
                            if (d.getAxis() != this.face.getAxis() && !(normal(d).dot(dir) < 0.35)) {
                                BlockPos ahead = cell.relative(d);
                                if (SurfaceCrawler.solid(level, ahead)
                                    && (
                                        this.face != Direction.UP
                                            || !SurfaceCrawler.passable(level, ahead.above())
                                            || !SurfaceCrawler.passable(level, cell.above())
                                    )) {
                                    double offset = c.subtract(Vec3.atCenterOf(cell)).dot(normal(d));
                                    if (!(0.05 - offset > 0.14)) {
                                        this.turnTo(d.getOpposite());
                                        n = normal(this.face);
                                        along = wish.subtract(n.scale(wish.dot(n)));
                                        break;
                                    }
                                }
                            }
                        }
                    }

                    Vec3 v = along.lengthSqr() < 1.0E-4 ? Vec3.ZERO : along.scale(0.33 * Math.min(1.0, wish.length()) / along.length());
                    v = this.keepOutOfNarrow(level, c, cell, v);
                    if (SurfaceCrawler.solid(level, cell.relative(this.face.getOpposite()))) {
                        double gap = c.subtract(Vec3.atCenterOf(cell)).dot(n) + 0.05;
                        v = v.subtract(n.scale(Math.min(0.3, Math.max(0.04, gap))));
                    } else if (this.face == Direction.UP) {
                        v = new Vec3(v.x, -0.4, v.z);
                    }

                    this.mob.setDeltaMovement(v);
                }
            }
        }
    }

    private boolean hold(Level level, Vec3 c, BlockPos cell, Vec3 wish) {
        Direction into = this.face.getOpposite();
        if (SurfaceCrawler.solid(level, cell.relative(into))) {
            return true;
        } else if (this.face == Direction.UP && SurfaceCrawler.solid(level, cell.below(2))) {
            return true;
        } else {
            BlockPos beyond = cell.relative(into);
            if (!this.mob.isFalling() && SurfaceCrawler.passable(level, beyond) && SurfaceCrawler.passable(level, cell)) {
                Direction best = null;
                double bestScore = -9.0;

                for (Direction d : Direction.values()) {
                    if (d.getAxis() != this.face.getAxis() && SurfaceCrawler.solid(level, beyond.relative(d.getOpposite())) && !tooNarrow(level, beyond, d, d)) {
                        double score = normal(d).dot(wish);
                        if (score > bestScore) {
                            bestScore = score;
                            best = d;
                        }
                    }
                }

                if (best != null) {
                    this.roundTo = Vec3.atCenterOf(cell);
                    this.thenFace = best;
                    this.thenTo = Vec3.atCenterOf(beyond).subtract(normal(best).scale(0.05));
                    this.roundingFor = 0;
                    return true;
                }
            }

            if (SurfaceCrawler.solid(level, cell.below())) {
                this.turnTo(Direction.UP);
                return true;
            } else {
                Vec3 going = this.mob.getDeltaMovement();
                Direction grab = null;
                double bestDot = -9.0;

                for (Direction dx : Direction.values()) {
                    if (SurfaceCrawler.solid(level, cell.relative(dx))) {
                        double dot = normal(dx).dot(going);
                        if (dot > bestDot) {
                            bestDot = dot;
                            grab = dx;
                        }
                    }
                }

                if (grab == null) {
                    return false;
                } else {
                    this.turnTo(grab.getOpposite());
                    return true;
                }
            }
        }
    }

    private static boolean tooNarrow(Level level, BlockPos cell, Direction going, Direction off) {
        if (!SurfaceCrawler.passable(level, cell.relative(off))) {
            return true;
        } else {
            for (Direction side : Direction.values()) {
                if (side.getAxis() != going.getAxis() && side.getAxis() != off.getAxis()) {
                    return !SurfaceCrawler.passable(level, cell.relative(side)) && !SurfaceCrawler.passable(level, cell.relative(side.getOpposite()));
                }
            }

            return false;
        }
    }

    private Vec3 keepOutOfNarrow(Level level, Vec3 c, BlockPos cell, Vec3 v) {
        Vec3 offset = c.subtract(Vec3.atCenterOf(cell));

        for (Direction d : Direction.values()) {
            if (d.getAxis() != this.face.getAxis()) {
                Vec3 axis = normal(d);
                double along = v.dot(axis);
                if (!(along <= 0.001) && !(offset.dot(axis) + 0.45 + along <= 0.5)) {
                    BlockPos ahead = cell.relative(d);
                    if (this.face == Direction.UP && SurfaceCrawler.solid(level, ahead)) {
                        ahead = ahead.above();
                    }

                    if (SurfaceCrawler.passable(level, ahead) && !tooNarrow(level, cell, d, this.face)) {
                        BlockPos next = ahead.relative(d);
                        if (tooNarrow(level, ahead, d, this.face) || SurfaceCrawler.passable(level, next) && tooNarrow(level, next, d, this.face)) {
                            v = v.subtract(axis.scale(along));
                            this.mob.setBlockedByNarrow(true);
                        }
                    }
                }
            }
        }

        return v;
    }

    private void keepOutOfNarrowInAir(Level level) {
        Vec3 c = this.mob.position().add(0.0, 0.45, 0.0);
        Vec3 v = this.mob.getDeltaMovement();
        BlockPos cell = BlockPos.containing(c);
        Vec3 offset = c.subtract(Vec3.atCenterOf(cell));

        for (Direction d : Direction.values()) {
            Vec3 axis = normal(d);
            double along = v.dot(axis);
            if (!(along <= 0.001) && !(offset.dot(axis) + 0.45 + along <= 0.5)) {
                BlockPos ahead = cell.relative(d);
                if (SurfaceCrawler.passable(level, ahead)) {
                    boolean narrow = false;
                    boolean narrowHere = false;

                    for (Direction side : Direction.values()) {
                        if (side.getAxis() != d.getAxis()
                            && side.getAxis().ordinal() <= side.getOpposite().getAxis().ordinal()
                            && side.getAxisDirection() == AxisDirection.POSITIVE) {
                            narrow |= !SurfaceCrawler.passable(level, ahead.relative(side))
                                && !SurfaceCrawler.passable(level, ahead.relative(side.getOpposite()));
                            narrowHere |= !SurfaceCrawler.passable(level, cell.relative(side))
                                && !SurfaceCrawler.passable(level, cell.relative(side.getOpposite()));
                        }
                    }

                    if (narrow && !narrowHere) {
                        v = v.subtract(axis.scale(along));
                        this.mob.setBlockedByNarrow(true);
                    }
                }
            }
        }

        this.mob.setDeltaMovement(v);
    }

    private void roundEdge() {
        this.mob.setNoGravity(true);
        Vec3 c = this.mob.position().add(0.0, 0.45, 0.0);
        Vec3 d = this.roundTo.subtract(c);
        double dist = d.length();
        if (!(dist < 0.06) && ++this.roundingFor <= 20) {
            this.mob.setDeltaMovement(d.scale(Math.min(0.33, dist) / dist));
        } else {
            this.mob.setPos(this.roundTo.x, this.roundTo.y - 0.45, this.roundTo.z);
            this.mob.setDeltaMovement(Vec3.ZERO);
            if (this.thenFace != null) {
                this.turnTo(this.thenFace);
                this.thenFace = null;
                this.roundTo = this.thenTo;
                this.thenTo = null;
                this.roundingFor = 0;
            } else {
                this.roundTo = null;
            }
        }
    }

    private void leap(Vec3 dir) {
        Vec3 off = normal(this.face);
        this.mob.setNoGravity(false);
        this.mob.setDeltaMovement(dir.scale(0.85).add(off.scale(0.4)));
        this.letGoFor = 8;
        this.mob.leapt();
    }

    boolean roundingEdge() {
        return this.roundTo != null;
    }
}
