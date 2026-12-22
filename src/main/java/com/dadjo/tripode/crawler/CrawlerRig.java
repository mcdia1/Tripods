package com.dadjo.tripode.crawler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CrawlerRig {
    public static final double SPIDER_SIZE = 2.0;
    public static final double SPIDER_STAND = 1.24;
    public static final double HEX_SIZE = 3.0;
    public static final double HEX_STAND = 1.8599999999999999;
    private final double S;
    private final double SHOULDER_DIST;
    private final double PELVIS_DIST;
    private final double STAND;
    private final double MIN_CLEAR;
    private final double FEMUR;
    private final double TIBIA;
    private final double STEP_DIST;
    private final double LIFT;
    private final double TAIL_SEG;
    private final double NECK_SEG;
    private final double MAX_DROP;
    private final double REACH_UP;
    private final double MAX_STEP_DOWN;
    private final double SEARCH_RADIUS;
    private final double CEILING_MAX;
    static final double LEAD_TIME = 0.35;
    static final double HALF_BOX = 0.45;
    static final double TURN_RATE = 4.5;
    static final double SURFACE_RATE = 5.0;
    static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
    public static final CrawlerRig.Layout SPIDER = new CrawlerRig.Layout(
        2.0,
        new double[]{0.48, 0.18, -0.12, -0.4},
        new double[]{1.8, 0.64, -0.44, -1.5},
        new double[]{0.96, 1.44, 1.44, 1.0},
        0.22,
        new int[][]{{0, -1, 0}, {0, 1, 1}, {1, -1, 1}, {1, 1, 0}, {2, -1, 0}, {2, 1, 1}, {3, -1, 1}, {3, 1, 0}},
        new int[]{0, 2, 4, 6, 7, 5, 3, 1}
    );
    public static final CrawlerRig.Layout HEXAPOD = new CrawlerRig.Layout(
        3.0,
        new double[]{0.8999999999999999, 0.0, -0.8999999999999999},
        new double[]{2.2199999999999998, 0.06, -2.04},
        new double[]{1.8599999999999999, 2.46, 1.8599999999999999},
        0.72,
        new int[][]{{0, -1, 0}, {0, 1, 1}, {1, -1, 1}, {1, 1, 0}, {2, -1, 0}, {2, 1, 1}},
        new int[]{0, 2, 4, 5, 3, 1}
    );
    public final CrawlerRig.Leg[] legs;
    private final double[] hipFwd;
    private final double[] homeFwd;
    private final double[] homeSide;
    private final double hipWidth;
    private final double frontHome;
    private final double rearHome;
    private final double footHalfWidth;
    private final int[] ring;
    private long lastNanos;
    private boolean ready;
    private boolean wasAirborne;
    private boolean clambering;
    private Vec3 lastHc = Vec3.ZERO;
    private Vec3 vel = Vec3.ZERO;
    private Vec3 track = Vec3.ZERO;
    private Vec3 surfUp = UP;
    private Vec3 heading = new Vec3(0.0, 0.0, 1.0);
    private double turnRate;
    private double time;
    private double airTime;
    private double bodyH;
    private double pitch;
    private double roll;
    private double shift;
    private double bob;
    private double bend;
    private double stand;
    public Vec3 center;
    public Vec3 shoulders;
    public Vec3 pelvis;
    public Vec3 neckBase;
    public Vec3 neckMid;
    public Vec3 head;
    public Vec3 fwd;
    public Vec3 up;
    public Vec3 right;
    public Vec3 chestFwd;
    public Vec3 chestRight;
    public Vec3 pelvisFwd;
    public Vec3 pelvisRight;
    public Vec3 headDir = new Vec3(0.0, 0.0, 1.0);
    public Vec3 headUp = UP;
    public double jawOpen;
    public double headRoll;
    public final Vec3[] tail = new Vec3[7];
    public int strikeLeg = -1;
    private Vec3 strikeFrom;
    private Vec3 strikeHold;
    private Vec3 burrowFrom;
    private Vec3 burrowFlat;
    private static final Vec3[] PROBES;

    public CrawlerRig() {
        this(SPIDER);
    }

    public CrawlerRig(CrawlerRig.Layout layout) {
        this.S = layout.size();
        this.SHOULDER_DIST = 0.3 * this.S;
        this.PELVIS_DIST = 0.26 * this.S;
        this.STAND = 0.62 * this.S;
        this.MIN_CLEAR = 0.4 * this.S;
        this.FEMUR = 0.72 * this.S;
        this.TIBIA = 0.88 * this.S;
        this.STEP_DIST = 0.3 * this.S;
        this.LIFT = 0.26 * this.S;
        this.TAIL_SEG = 0.14 * this.S;
        this.NECK_SEG = 0.09 * this.S;
        this.MAX_DROP = 1.0 * this.S;
        this.REACH_UP = 0.95 * this.S;
        this.MAX_STEP_DOWN = 0.85 * this.S;
        this.SEARCH_RADIUS = 0.45 * this.S;
        this.CEILING_MAX = this.STAND + 0.4 * this.S;
        this.stand = this.STAND;
        this.hipFwd = layout.hipFwd();
        this.homeFwd = layout.homeFwd();
        this.homeSide = layout.homeSide();
        this.hipWidth = layout.hipWidth();
        this.ring = layout.ring();
        this.frontHome = this.homeFwd[0];
        this.rearHome = this.homeFwd[this.homeFwd.length - 1];
        this.footHalfWidth = this.homeSide[this.homeSide.length / 2];
        this.legs = new CrawlerRig.Leg[layout.legs().length];

        for (int i = 0; i < this.legs.length; i++) {
            int[] spec = layout.legs()[i];
            this.legs[i] = new CrawlerRig.Leg(spec[0], spec[1], spec[2]);
        }
    }

    public <E extends LivingEntity & CrawlerRig.Host> void update(E e, float pt) {
        long now = System.nanoTime();
        double dt = (now - this.lastNanos) / 1.0E9;
        if (!this.ready || !(dt < 0.001)) {
            this.lastNanos = now;
            Level level = e.level();
            Vec3 hc = e.getPosition(pt).add(0.0, 0.45, 0.0);
            double climbing = e.deathTime > 0 ? -1.0 : e.clamberTime(pt);
            if (climbing >= 0.0) {
                this.clamber((CrawlerEntity)e, climbing, hc, Mth.clamp(dt, 0.0, 0.05));
            } else {
                double digging = e.deathTime > 0 ? -1.0 : e.burrowTime(pt);
                if (digging >= 0.0) {
                    this.burrow(e, Math.min(digging, 80.0), hc, Mth.clamp(dt, 0.0, 0.05));
                } else {
                    if (this.clambering) {
                        this.letGo(hc);
                    }

                    if (!this.ready || dt > 0.25 || hc.distanceToSqr(this.lastHc) > 16.0) {
                        this.reset(e, hc, normal(e.getSurface()));
                        dt = 0.016666666666666666;
                    }

                    double st = e.deathTime > 0 ? -1.0 : e.strikeTime(pt);
                    Entity victim = st >= 0.0 ? level.getEntity(e.strikeVictimId()) : null;
                    if (victim == null) {
                        st = -1.0;
                    }

                    boolean striking = st >= 0.0;
                    Vec3 torso = striking ? victim.getPosition(pt).add(0.0, victim.getBbHeight() * 0.58, 0.0) : null;
                    if (striking && st >= 0.2 && st < 0.28 && this.center != null) {
                        this.lastHc = hc;
                    } else {
                        if (striking && this.strikeLeg < 0 && this.center != null) {
                            this.strikeLeg = torso.subtract(this.center).dot(this.right) >= 0.0 ? 1 : 0;
                            CrawlerRig.Leg l = this.legs[this.strikeLeg];
                            l.swinging = false;
                            l.onGround = l.aimOnGround = false;
                            this.strikeFrom = l.foot;
                            this.strikeHold = l.foot;
                        } else if (!striking && this.strikeLeg >= 0) {
                            CrawlerRig.Leg l = this.legs[this.strikeLeg];
                            l.planted = this.strikeHold;
                            startStep(l, 0.32);
                            this.strikeLeg = -1;
                        }

                        boolean falling = !e.isNoGravity() && !e.onGround() && !e.isInWater();
                        this.airTime = falling ? this.airTime + Math.min(dt, 0.05) : 0.0;
                        boolean airborne = this.airTime > 0.35;
                        Vec3 surfT = airborne ? UP : this.terrainNormal(level, e);
                        double guide = e.surfaceGuide();
                        if (!airborne && guide > 0.0) {
                            Vec3 mixed = surfT.scale(1.0 - guide).add(normal(e.getSurface()).scale(guide));
                            if (mixed.lengthSqr() > 1.0E-4) {
                                surfT = mixed.normalize();
                            }
                        }

                        dt = Math.min(dt, 0.05);
                        this.time += dt;
                        this.vel = this.vel.lerp(hc.subtract(this.lastHc).scale(1.0 / dt), k(dt, 10.0));
                        this.lastHc = hc;
                        this.track = this.track.add(this.vel.scale(dt));
                        this.track = this.track.add(hc.subtract(this.track).scale(k(dt, 5.0)));
                        if (this.track.distanceTo(hc) > 0.6 * this.S) {
                            this.track = hc;
                        }

                        double ang = Math.acos(Mth.clamp(this.surfUp.dot(surfT), -1.0, 1.0));
                        if (ang > 1.0E-4) {
                            Vec3 axis = this.surfUp.cross(surfT);
                            axis = axis.lengthSqr() < 1.0E-8 ? perpendicular(this.surfUp, this.heading) : axis.normalize();
                            double step = ang * k(dt, 5.0);
                            this.surfUp = rotate(this.surfUp, axis, step).normalize();
                            this.heading = rotate(this.heading, axis, step);
                        }

                        Vec3 n = this.surfUp;
                        Vec3 vPlane = project(this.vel, n);
                        Vec3 hPrev = project(this.heading, n);
                        hPrev = hPrev.lengthSqr() < 1.0E-6 ? perpendicular(n, UP) : hPrev.normalize();
                        Vec3 headingT = vPlane.length() > 0.35 ? vPlane.normalize() : hPrev;
                        Vec3 ownHeading = e.rigHeading(pt);
                        if (ownHeading != null) {
                            Vec3 flat = project(ownHeading, n);
                            if (flat.lengthSqr() > 1.0E-4) {
                                headingT = flat.normalize();
                            }
                        }

                        boolean carrying = striking && e instanceof CrawlerEntity c && c.captureTime(pt) >= 3.5;
                        if (striking && !carrying) {
                            Vec3 toVictim = project(torso.subtract(this.track), n);
                            if (toVictim.lengthSqr() > 1.0E-4) {
                                headingT = toVictim.normalize();
                            }
                        }

                        double turn = Math.atan2(hPrev.cross(headingT).dot(n), hPrev.dot(headingT));
                        double turnStep = Mth.clamp(turn * k(dt, 4.0), -4.5 * dt, 4.5 * dt);
                        this.heading = rotate(hPrev, n, turnStep).normalize();
                        this.turnRate = Mth.lerp(k(dt, 8.0), this.turnRate, turnStep / dt);
                        Vec3 fwd0 = this.heading;
                        Vec3 right0 = fwd0.cross(n).normalize();
                        boolean floor = n.y > 0.9;
                        Vec3 sp = this.track.subtract(n.scale(0.45));
                        boolean dying = e.deathTime > 0;
                        double deathF = Math.min(1.0, (e.deathTime + pt) / 20.0);
                        double clearance = Math.min(
                            this.free(level, e, sp, n),
                            Math.min(this.free(level, e, sp.add(fwd0.scale(0.5)), n), this.free(level, e, sp.add(fwd0.scale(-0.4)), n))
                        );
                        this.stand = this.stand + (Mth.clamp(clearance - 0.3 * this.S, 0.28 * this.S, this.STAND) - this.stand) * k(dt, 6.0);
                        double rayTop = Math.min(this.REACH_UP, clearance - 0.05);
                        boolean landed = this.wasAirborne && !airborne;
                        this.wasAirborne = airborne;
                        double speed = vPlane.length();
                        boolean moving = (speed > 0.2 || Math.abs(this.turnRate) > 0.4) && !airborne && !dying;
                        Vec3 lead = vPlane.scale(0.35);
                        double run = Mth.clamp(speed / 7.0, 0.0, 1.5);
                        double maxLead = (0.6 + 0.3 * run) * this.S;
                        if (lead.length() > maxLead) {
                            lead = lead.normalize().scale(maxLead);
                        }

                        double stepDur = Math.max(0.08, Mth.lerp(run, Mth.clamp(0.32 - speed * 0.025, 0.15, 0.32), 0.11));
                        double threshold = moving ? this.STEP_DIST * (1.0 + 0.6 * run) : this.STEP_DIST * 0.4;
                        if (striking && st > 0.3) {
                            threshold = this.STEP_DIST * 2.0;
                        }

                        double farBehind = (0.9 + 0.5 * run) * this.S;
                        boolean[] groupSwinging = new boolean[2];

                        for (CrawlerRig.Leg l : this.legs) {
                            if (l.swinging) {
                                groupSwinging[l.group] = true;
                            }
                        }

                        int count = this.legs.length;
                        Vec3[] wants = new Vec3[count];
                        double[] need = new double[count];

                        for (int i = 0; i < count; i++) {
                            CrawlerRig.Leg lx = this.legs[i];
                            Vec3 home = this.home(sp, fwd0, right0, lx);
                            wants[i] = home.add(lead);
                            if (i != this.strikeLeg) {
                                if (dying) {
                                    lx.swinging = false;
                                    lx.foot = lx.planted;
                                } else if (airborne) {
                                    lx.swinging = false;
                                    double twitch = Math.sin(this.time * 9.0 + i * 1.7) * 0.08 * this.S;
                                    Vec3 hang = sp.add(right0.scale(lx.side * this.homeSide[lx.row] * 0.85))
                                        .add(fwd0.scale(this.homeFwd[lx.row] * 0.85))
                                        .add(UP.scale(-0.3 * this.S + twitch));
                                    lx.planted = lx.planted.lerp(hang, k(dt, 8.0));
                                    lx.onGround = false;
                                    lx.foot = lx.planted;
                                } else if (landed) {
                                    startStep(lx, 0.22 + i * 0.04);
                                } else if (!lx.swinging) {
                                    CrawlerRig.Hold spot = this.hold(level, e, wants[i], sp, n, right0, lx.side, rayTop, floor);
                                    double d = lx.planted.distanceTo(spot.pos());
                                    boolean crossed = lx.planted.subtract(sp).dot(right0) * lx.side < 0.1 * this.S;
                                    if (d > threshold || crossed) {
                                        need[i] = d + (crossed ? 10 : 0);
                                    }

                                    if (d > farBehind) {
                                        need[i] += 100.0;
                                    }
                                }
                            }
                        }

                        for (int pass = 0; pass < count && !dying && !airborne; pass++) {
                            int best = -1;

                            for (int ix = 0; ix < count; ix++) {
                                if (!(need[ix] <= 0.0) && !this.legs[ix].swinging) {
                                    boolean urgent = need[ix] >= 100.0;
                                    if ((urgent || !groupSwinging[1 - this.legs[ix].group]) && (best < 0 || need[ix] > need[best])) {
                                        best = ix;
                                    }
                                }
                            }

                            if (best < 0) {
                                break;
                            }

                            startStep(this.legs[best], need[best] >= 100.0 ? stepDur * 0.8 : stepDur);
                            groupSwinging[this.legs[best].group] = true;
                            need[best] = 0.0;
                        }

                        double shiftTarget = 0.0;

                        for (int ixx = 0; ixx < count; ixx++) {
                            CrawlerRig.Leg lx = this.legs[ixx];
                            if (!dying && !airborne && ixx != this.strikeLeg) {
                                if (!lx.swinging) {
                                    lx.foot = lx.planted;
                                } else {
                                    if (lx.t < 0.7 || lx.aim == null) {
                                        CrawlerRig.Hold want = this.hold(level, e, wants[ixx], sp, n, right0, lx.side, rayTop, floor);
                                        lx.aim = lx.aim == null ? want.pos() : lx.aim.lerp(want.pos(), k(dt, 12.0));
                                        lx.aimOnGround = want.solid();
                                    }

                                    lx.target = lx.aim;
                                    double rise = lx.target.subtract(lx.from).dot(n);
                                    if (rise > 0.3 && lx.dur < 0.36) {
                                        lx.t = lx.t * (lx.dur / 0.36);
                                        lx.dur = 0.36;
                                    }

                                    lx.t = lx.t + dt / lx.dur;
                                    if (lx.t >= 1.0) {
                                        lx.swinging = false;
                                        lx.planted = lx.target;
                                        lx.onGround = lx.aimOnGround;
                                        lx.foot = lx.planted;
                                        this.bob += 0.6;
                                    } else {
                                        double s = Math.sin(Math.PI * lx.t);
                                        Vec3 arc = lx.from.lerp(lx.target, ease(lx.t)).add(n.scale((this.LIFT + Math.max(0.0, rise)) * s));
                                        double upT = ease(Mth.clamp(lx.t / 0.55, 0.0, 1.0));
                                        double over = ease(Mth.clamp((lx.t - 0.25) / 0.75, 0.0, 1.0));
                                        Vec3 h = lx.from.lerp(lx.target, over);
                                        double peak = Math.max(rise, 0.0) + this.LIFT * 0.6;
                                        double hAlong = peak * upT - (peak - rise) * ease(Mth.clamp((lx.t - 0.7) / 0.3, 0.0, 1.0));
                                        Vec3 ledge = h.add(n.scale(hAlong - h.subtract(lx.from).dot(n)));
                                        lx.foot = arc.lerp(ledge, smoothstep(0.2, 0.5, rise));
                                        shiftTarget -= lx.side * 0.02 * this.S * s;
                                    }
                                }
                            }
                        }

                        double[] halfSum = new double[2];
                        double[] halfMax = new double[]{-1.0E9, -1.0E9};
                        int[] halfN = new int[2];
                        double leftSum = 0.0;
                        double rightSum = 0.0;
                        int leftN = 0;
                        int rightN = 0;

                        for (CrawlerRig.Leg lx : this.legs) {
                            boolean stands = lx.swinging ? lx.aimOnGround : lx.onGround;
                            if (stands) {
                                double s = support(lx, n).subtract(sp).dot(n);
                                int half = lx.row < this.homeFwd.length / 2 ? 0 : 1;
                                halfSum[half] += s;
                                halfN[half]++;
                                halfMax[half] = Math.max(halfMax[half], s);
                                if (lx.side < 0) {
                                    leftSum += s;
                                    leftN++;
                                } else {
                                    rightSum += s;
                                    rightN++;
                                }
                            }
                        }

                        double fh = halfN[0] > 0 ? halfSum[0] / halfN[0] : (halfN[1] > 0 ? halfSum[1] / halfN[1] : 0.0);
                        double rh = halfN[1] > 0 ? halfSum[1] / halfN[1] : fh;
                        if (halfN[0] == 0) {
                            halfMax[0] = fh;
                        }

                        if (halfN[1] == 0) {
                            halfMax[1] = rh;
                        }

                        double lh = leftN > 0 ? leftSum / leftN : (fh + rh) / 2.0;
                        double rgh = rightN > 0 ? rightSum / rightN : (fh + rh) / 2.0;
                        double frontH = Math.max(fh + this.stand, halfMax[0] + this.MIN_CLEAR);
                        double rearH = Math.max(rh + this.stand, halfMax[1] + this.MIN_CLEAR);
                        double pitchT = Mth.clamp(Math.atan2(frontH - rearH, (this.frontHome - this.rearHome) * 0.6), -0.8, 0.8) - Math.min(run, 1.0) * 0.12;
                        double rollT = Mth.clamp(Math.atan2(rgh - lh, 2.0 * this.footHalfWidth) * 0.6, -0.25, 0.25);
                        double hT = (frontH + rearH) / 2.0 - Math.min(run, 1.0) * 0.18 * this.S;
                        double hRate = 10.0;
                        if (airborne) {
                            hT = this.stand * 0.6;
                            pitchT = Mth.clamp(this.vel.y * 0.04, -0.4, 0.4);
                            rollT = 0.0;
                            hRate = 30.0;
                        }

                        hT = Mth.clamp(hT, 0.1, this.stand + 1.0);
                        this.bob = this.bob * Math.exp(-8.0 * dt);
                        hT -= this.bob * 0.02 * this.S;
                        if (!moving) {
                            hT += Math.sin(this.time * 2.2) * 0.008 * this.S;
                        }

                        if (dying) {
                            hT = Mth.lerp(deathF, hT, (fh + rh) / 2.0 + 0.17 * this.S);
                            rollT = Mth.lerp(deathF, rollT, 0.6);
                        }

                        if (striking) {
                            hT += this.S
                                * Strike.key(
                                    st, 0.0, 0.0, 0.12, -0.16, 0.2, 0.02, 0.3, -0.1, 1.6, -0.05, 2.3, 0.16, 3.5, 0.16, 3.85, 0.32, 4.05, -0.22, 4.15, -0.1
                                );
                            pitchT += Strike.key(
                                st, 0.0, 0.0, 0.12, -0.25, 0.2, 0.15, 0.3, -0.1, 1.6, -0.05, 2.3, 0.38, 3.5, 0.38, 3.85, 0.62, 4.05, -0.5, 4.15, -0.35
                            );
                            rollT += this.legs[Math.max(this.strikeLeg, 0)].side
                                * Strike.key(st, 0.0, 0.0, 0.12, 0.18, 0.2, 0.1, 0.3, 0.0, 3.5, 0.0, 3.85, 0.2, 4.05, -0.15, 4.15, 0.0);
                            hRate = 22.0;
                        }

                        this.bodyH = this.bodyH + (hT - this.bodyH) * k(dt, hRate);
                        this.pitch = this.pitch + (pitchT - this.pitch) * k(dt, striking ? 20.0 : 6.0);
                        this.roll = this.roll + (rollT - this.roll) * k(dt, striking ? 20.0 : (dying ? 4.0 : 5.0));
                        this.shift = this.shift + (shiftTarget - this.shift) * k(dt, 6.0);
                        this.bend = this.bend + (Mth.clamp(-this.turnRate * 0.06, -0.25, 0.25) - this.bend) * k(dt, 3.0);
                        double sp1 = Math.sin(this.pitch);
                        double cp = Math.cos(this.pitch);
                        Vec3 f1 = fwd0.scale(cp).add(n.scale(sp1));
                        Vec3 u1 = n.scale(cp).subtract(fwd0.scale(sp1));
                        double sr = Math.sin(this.roll);
                        double cr = Math.cos(this.roll);
                        this.fwd = f1;
                        this.right = right0.scale(cr).add(u1.scale(sr));
                        this.up = u1.scale(cr).subtract(right0.scale(sr));
                        this.center = sp.add(n.scale(this.bodyH)).add(right0.scale(this.shift));
                        double sb = Math.sin(this.bend);
                        double cb = Math.cos(this.bend);
                        this.chestFwd = this.fwd.scale(cb).add(this.right.scale(sb));
                        this.chestRight = this.right.scale(cb).subtract(this.fwd.scale(sb));
                        this.pelvisFwd = this.fwd.scale(cb).subtract(this.right.scale(sb));
                        this.pelvisRight = this.right.scale(cb).add(this.fwd.scale(sb));
                        this.shoulders = this.center.add(this.chestFwd.scale(this.SHOULDER_DIST));
                        this.pelvis = this.center.subtract(this.pelvisFwd.scale(this.PELVIS_DIST));

                        for (CrawlerRig.Leg lxx : this.legs) {
                            double along = this.hipFwd[lxx.row];
                            Vec3 lr = along >= 0.0 ? this.chestRight : this.pelvisRight;
                            Vec3 base = this.center.add((along >= 0.0 ? this.chestFwd : this.pelvisFwd).scale(along));
                            lxx.hip = base.add(lr.scale(lxx.side * this.hipWidth)).add(this.up.scale(0.04 * this.S));
                            if (lxx == (this.strikeLeg >= 0 ? this.legs[this.strikeLeg] : null)) {
                                lxx.foot = this.strikeFoot(lxx, st, torso);
                            }

                            this.solve(lxx, lxx.foot, lr.scale(lxx.side), this.up);
                        }

                        double headYaw = Math.toRadians(Mth.rotLerp(pt, e.yHeadRotO, e.yHeadRot));
                        double hp = Math.toRadians(e.getViewXRot(pt)) + 0.15;
                        Vec3 hd = new Vec3(-Math.sin(headYaw) * Math.cos(hp), -Math.sin(hp), Math.cos(headYaw) * Math.cos(hp));
                        double offFloor = 1.0 - Mth.clamp(n.y, 0.0, 1.0);
                        hd = hd.lerp(this.fwd, offFloor * 0.4).normalize();
                        Vec3 ownLook = e.rigLook(pt);
                        if (ownLook != null) {
                            hd = ownLook;
                        }

                        double lunge = 0.0;
                        double shake = 0.0;
                        if (striking) {
                            hd = victim.getEyePosition(pt).subtract(this.shoulders).normalize();
                            lunge = Strike.key(st, 0.0, 0.0, 2.3, 0.1, 2.6, 0.85, 3.5, 0.95, 3.8, 0.1, 4.05, 0.7, 4.15, 0.4);
                            shake = Strike.key(st, 2.3, 0.0, 2.4, 1.0, 3.4, 1.0, 3.55, 0.0);
                        }

                        double yawRel = Mth.clamp(Math.atan2(-hd.dot(this.right), hd.dot(this.fwd)), -1.6, 1.6);
                        double pitchRel = Mth.clamp(Math.asin(Mth.clamp(hd.dot(this.up), -1.0, 1.0)), -1.35, 1.25);
                        hd = this.fwd
                            .scale(Math.cos(pitchRel) * Math.cos(yawRel))
                            .subtract(this.right.scale(Math.cos(pitchRel) * Math.sin(yawRel)))
                            .add(this.up.scale(Math.sin(pitchRel)))
                            .normalize();
                        this.neckBase = this.shoulders.add(this.chestFwd.scale(0.06 * this.S)).add(this.up.scale(0.06 * this.S));
                        Vec3 midDir = this.chestFwd.lerp(hd, 0.55).normalize();
                        Vec3 midT = this.neckBase.add(midDir.scale(this.NECK_SEG + lunge * 0.45));
                        this.neckMid = this.neckMid == null ? midT : this.neckMid.lerp(midT, k(dt, striking ? 30.0 : 18.0));
                        Vec3 headT = this.neckMid.add(hd.scale(this.NECK_SEG + lunge * 0.55));
                        if (shake > 0.0) {
                            headT = headT.add(
                                new Vec3(Math.sin(this.time * 71.0), Math.sin(this.time * 83.0 + 1.0), Math.sin(this.time * 67.0 + 2.0)).scale(0.03 * shake)
                            );
                            hd = hd.add(
                                    new Vec3(Math.sin(this.time * 59.0), Math.sin(this.time * 47.0 + 1.0), Math.sin(this.time * 53.0 + 2.0))
                                        .scale(0.05 * shake)
                                )
                                .normalize();
                        }

                        this.head = this.head == null ? headT : this.head.lerp(headT, k(dt, striking ? 30.0 : 18.0));
                        this.headDir = this.headDir.lerp(hd, k(dt, striking ? 25.0 : 12.0)).normalize();
                        Vec3 hu = this.up.subtract(this.headDir.scale(this.up.dot(this.headDir)));
                        this.headUp = hu.lengthSqr() < 1.0E-6 ? this.fwd : hu.normalize();
                        double headRollT = striking
                            ? Strike.key(st, 2.3, 0.0, 2.45, -0.35, 3.5, -0.5, 3.8, 0.0) + 0.04 * shake * Math.sin(this.time * 43.0)
                            : 0.0;
                        this.headRoll = this.headRoll + (headRollT - this.headRoll) * k(dt, 18.0);
                        double strike = Math.sin(Math.min(1.0, e.getAttackAnim(pt) * 1.4) * Math.PI);
                        double jawT = 0.14 + 0.05 * Math.max(0.0, Math.sin(this.time * 0.9)) + strike * 0.85 + e.cryJaw(pt);
                        if (striking) {
                            jawT = Strike.key(st, 0.0, 0.14, 0.12, 0.5, 0.2, 0.25, 0.3, 0.2, 2.3, 0.25, 2.5, 1.3, 3.5, 1.35, 3.7, 0.4, 4.05, 0.7, 4.15, 0.2)
                                + 0.06 * shake * Math.sin(this.time * 61.0);
                        }

                        this.jawOpen = this.jawOpen + (jawT - this.jawOpen) * k(dt, striking ? 30.0 : 14.0);
                        this.updateTail(dt);
                    }
                }
            }
        }
    }

    private void clamber(CrawlerEntity e, double t, Vec3 hc, double dt) {
        this.clambering = true;
        this.ready = true;
        this.time += dt;
        Vec3 rim = e.clamberRim();
        Vec3 axis = e.clamberAxis();
        Vec3 out = e.clamberHeading();
        double lean = Clamber.lean(t);
        this.fwd = axis.scale(Math.cos(lean)).add(out.scale(Math.sin(lean)));
        this.up = axis.scale(Math.sin(lean)).subtract(out.scale(Math.cos(lean)));
        this.right = this.fwd.cross(this.up).normalize();
        this.center = Clamber.center(rim, axis, out, t);
        this.chestFwd = this.pelvisFwd = this.fwd;
        this.chestRight = this.pelvisRight = this.right;
        this.shoulders = this.center.add(this.fwd.scale(this.SHOULDER_DIST));
        this.pelvis = this.center.subtract(this.fwd.scale(this.PELVIS_DIST));
        Vec3 sideways = out.cross(axis);

        for (int i = 0; i < this.legs.length; i++) {
            CrawlerRig.Leg l = this.legs[i];
            l.hip = this.center.add(this.fwd.scale(this.hipFwd[l.row])).add(this.right.scale(l.side * this.hipWidth)).add(this.up.scale(0.04 * this.S));
            double angle = Math.toRadians(Clamber.ROW_ANGLE[l.row]);
            Vec3 hold = rim.add(out.scale(Math.cos(angle) * 1.55)).add(sideways.scale(l.side * Math.sin(angle) * 1.55));
            Vec3 tucked = l.hip.subtract(this.fwd.scale(0.25 * this.S)).add(this.right.scale(l.side * 0.1 * this.S));
            double u = Mth.clamp((t - Clamber.CLAMPS_AT[i]) / 6.0, 0.0, 1.0);
            l.foot = tucked.lerp(hold, ease(u)).add(axis.scale(0.3 * this.S * Math.sin(Math.PI * u)));
            this.solve(l, l.foot, this.right.scale(l.side), this.up);
        }

        Vec3 hd = t < 44.0
            ? this.fwd.scale(0.8).add(out.scale(0.35)).add(sideways.scale(0.5 * Math.sin(t * 0.22)))
            : out.add(axis.scale(0.1)).add(sideways.scale(0.45 * Math.signum(Math.sin(t * 0.35))));
        hd = hd.normalize();
        this.neckBase = this.shoulders.add(this.fwd.scale(0.06 * this.S)).add(this.up.scale(0.06 * this.S));
        Vec3 midT = this.neckBase.add(this.fwd.lerp(hd, 0.55).normalize().scale(this.NECK_SEG));
        this.neckMid = this.neckMid == null ? midT : this.neckMid.lerp(midT, k(dt, 18.0));
        Vec3 headT = this.neckMid.add(hd.scale(this.NECK_SEG));
        this.head = this.head == null ? headT : this.head.lerp(headT, k(dt, 18.0));
        this.headDir = this.headDir.lerp(hd, k(dt, 12.0)).normalize();
        Vec3 hu = this.up.subtract(this.headDir.scale(this.up.dot(this.headDir)));
        this.headUp = hu.lengthSqr() < 1.0E-6 ? this.fwd : hu.normalize();
        this.headRoll = 0.0;
        this.jawOpen = this.jawOpen + (Clamber.jaw(t) - this.jawOpen) * k(dt, 14.0);
        this.updateTail(dt);
        this.lastHc = hc;
        this.track = hc;
    }

    private <E extends LivingEntity & CrawlerRig.Host> void burrow(E e, double t, Vec3 hc, double dt) {
        if (this.burrowFrom == null) {
            this.burrowFrom = this.center != null ? this.center : hc.add(0.0, this.STAND - 0.45, 0.0);
            Vec3 flat = this.fwd == null ? Vec3.ZERO : new Vec3(this.fwd.x, 0.0, this.fwd.z);
            this.burrowFlat = flat.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
        }

        this.clambering = true;
        this.ready = true;
        this.time += dt;
        double tip = Burrow.tip(t);
        this.fwd = this.burrowFlat.scale(Math.cos(tip)).add(0.0, -Math.sin(tip), 0.0).normalize();
        this.up = UP.scale(Math.cos(tip)).add(this.burrowFlat.scale(Math.sin(tip))).normalize();
        this.right = this.fwd.cross(this.up).normalize();
        this.center = this.burrowFrom.add(0.0, Burrow.sink(t) * this.S, 0.0).add(this.burrowFlat.scale(Burrow.creep(t) * this.S));
        this.chestFwd = this.pelvisFwd = this.fwd;
        this.chestRight = this.pelvisRight = this.right;
        this.shoulders = this.center.add(this.fwd.scale(this.SHOULDER_DIST));
        this.pelvis = this.center.subtract(this.fwd.scale(this.PELVIS_DIST));
        double groundY = this.burrowFrom.y - this.STAND;
        Vec3 flatRight = this.burrowFlat.cross(UP).normalize();
        Vec3 hole = new Vec3(this.burrowFrom.x, groundY, this.burrowFrom.z).add(this.burrowFlat.scale(0.35 * this.S));

        for (int i = 0; i < this.legs.length; i++) {
            CrawlerRig.Leg l = this.legs[i];
            l.hip = this.center.add(this.fwd.scale(this.hipFwd[l.row])).add(this.right.scale(l.side * this.hipWidth)).add(this.up.scale(0.04 * this.S));
            Vec3 home = new Vec3(this.burrowFrom.x, groundY, this.burrowFrom.z)
                .add(this.burrowFlat.scale(this.homeFwd[l.row]))
                .add(flatRight.scale(l.side * this.homeSide[l.row]));
            Vec3 foot = home;
            if (l.row < 2) {
                double phase = t * 0.85 + i * 1.3;
                double scrape = 0.5 + 0.5 * Math.sin(phase);
                foot = home.lerp(hole, 0.2 + 0.55 * scrape).add(0.0, 0.18 * this.S * Math.max(0.0, Math.cos(phase)), 0.0);
            }

            Vec3 under = l.hip.add(this.fwd.scale(0.2 * this.S)).add(0.0, -0.35 * this.S, 0.0);
            foot = foot.lerp(under, Burrow.tuck(l.row, t));
            l.foot = foot;
            this.solve(l, l.foot, this.right.scale(l.side), this.up);
        }

        Vec3 hd = this.fwd.add(0.0, -0.3, 0.0).add(flatRight.scale(0.25 * Math.sin(t * 0.6))).normalize();
        this.neckBase = this.shoulders.add(this.fwd.scale(0.06 * this.S)).add(this.up.scale(0.06 * this.S));
        Vec3 midT = this.neckBase.add(this.fwd.lerp(hd, 0.55).normalize().scale(this.NECK_SEG));
        this.neckMid = this.neckMid == null ? midT : this.neckMid.lerp(midT, k(dt, 18.0));
        Vec3 headT = this.neckMid.add(hd.scale(this.NECK_SEG));
        this.head = this.head == null ? headT : this.head.lerp(headT, k(dt, 18.0));
        this.headDir = this.headDir.lerp(hd, k(dt, 12.0)).normalize();
        Vec3 hu = this.up.subtract(this.headDir.scale(this.up.dot(this.headDir)));
        this.headUp = hu.lengthSqr() < 1.0E-6 ? this.fwd : hu.normalize();
        this.headRoll = 0.0;
        this.jawOpen = this.jawOpen + (Burrow.jaw(t) - this.jawOpen) * k(dt, 14.0);
        this.updateTail(dt);
        this.lastHc = hc;
        this.track = hc;
    }

    private void letGo(Vec3 hc) {
        this.clambering = false;
        this.lastHc = this.track = hc;
        this.vel = Vec3.ZERO;
        this.surfUp = UP;
        Vec3 flat = project(this.fwd, UP);
        this.heading = flat.lengthSqr() < 1.0E-6 ? perpendicular(UP, this.right) : flat.normalize();
        this.pitch = Math.asin(Mth.clamp(this.fwd.y, -1.0, 1.0));
        this.roll = this.shift = this.bend = this.turnRate = 0.0;
        this.bodyH = this.stand = this.STAND;
        this.airTime = 0.4;
        this.wasAirborne = true;

        for (CrawlerRig.Leg l : this.legs) {
            l.planted = l.foot;
            l.swinging = false;
            l.onGround = l.aimOnGround = false;
        }
    }

    private void updateTail(double dt) {
        this.tail[0] = this.pelvis.subtract(this.pelvisFwd.scale(0.04 * this.S)).add(this.up.scale(0.05 * this.S));

        for (int i = 1; i < this.tail.length; i++) {
            Vec3 rest = this.pelvisFwd
                .scale(-0.8)
                .add(UP.scale(-0.35 - i * 0.07))
                .add(this.pelvisRight.scale(Math.sin(this.time * 1.4 - i * 0.6) * 0.18))
                .normalize();
            Vec3 cur = this.tail[i] == null ? rest : this.tail[i].subtract(this.tail[i - 1]);
            cur = cur.lengthSqr() < 1.0E-8 ? rest : cur.normalize();
            Vec3 dir = cur.lerp(rest, k(dt, Math.max(2, 8 - i))).normalize();
            this.tail[i] = this.tail[i - 1].add(dir.scale(this.TAIL_SEG));
        }
    }

    private Vec3 strikeFoot(CrawlerRig.Leg l, double st, Vec3 torso) {
        if (st >= 4.05) {
            return this.strikeHold;
        } else {
            Vec3 dir = torso.subtract(l.hip).normalize();
            Vec3 through = torso.add(dir.scale(Strike.key(st, 0.2, 0.55, 1.4, 0.85)));
            Vec3 foot;
            if (st < 0.12) {
                double u = st / 0.12;
                Vec3 cocked = l.hip.add(this.up.scale(1.7)).subtract(dir.scale(0.6)).add(this.right.scale(l.side * 0.5));
                foot = this.strikeFrom.lerp(cocked, 1.0 - (1.0 - u) * (1.0 - u));
            } else if (st < 0.2) {
                double u = (st - 0.12) / 0.08000000000000002;
                foot = this.strikeHold.lerp(through, u * u);
            } else {
                foot = through;
            }

            if (st < 0.12) {
                this.strikeHold = foot;
            }

            if (st >= 0.2) {
                this.strikeHold = foot;
            }

            return foot;
        }
    }

    private Vec3 terrainNormal(Level level, Entity e) {
        Vec3 feet = Vec3.ZERO;
        int standing = 0;
        Vec3 c = Vec3.ZERO;

        for (CrawlerRig.Leg l : this.legs) {
            if (l.onGround && !l.swinging) {
                c = c.add(l.planted);
                standing++;
            }
        }

        if (standing >= Math.min(4, this.legs.length - 1)) {
            c = c.scale(1.0 / standing);
            Vec3 prev = null;
            Vec3 first = null;

            for (int i : this.ring) {
                CrawlerRig.Leg lx = this.legs[i];
                if (lx.onGround && !lx.swinging) {
                    Vec3 p = lx.planted.subtract(c);
                    if (prev != null) {
                        feet = feet.add(prev.cross(p));
                    } else {
                        first = p;
                    }

                    prev = p;
                }
            }

            feet = feet.add(prev.cross(first));
            if (feet.dot(this.surfUp) < 0.0) {
                feet = feet.scale(-1.0);
            }

            feet = feet.lengthSqr() > 1.0E-6 ? feet.normalize() : Vec3.ZERO;
        }

        Vec3 from = this.track;
        double reach = 0.9 * this.S;
        Vec3 relief = Vec3.ZERO;

        for (Vec3 d : PROBES) {
            BlockHitResult hit = clip(level, e, from, from.add(d.scale(reach)));
            if (hit != null) {
                double w = 1.0 - hit.getLocation().distanceTo(from) / reach;
                relief = relief.subtract(d.scale(w));
            }
        }

        relief = relief.length() > 0.25 ? relief.normalize() : Vec3.ZERO;
        Vec3 n = feet.scale(0.6).add(relief.scale(0.4));
        if (n.lengthSqr() < 1.0E-4) {
            n = this.surfUp;
        }

        return n.normalize();
    }

    private Vec3 home(Vec3 sp, Vec3 fwd0, Vec3 right0, CrawlerRig.Leg l) {
        return sp.add(right0.scale(l.side * this.homeSide[l.row])).add(fwd0.scale(this.homeFwd[l.row]));
    }

    private static void startStep(CrawlerRig.Leg l, double dur) {
        l.swinging = true;
        l.t = 0.0;
        l.dur = dur;
        l.from = l.planted;
        l.target = l.planted;
        l.aim = null;
    }

    private void reset(LivingEntity e, Vec3 hc, Vec3 n) {
        this.ready = true;
        this.lastHc = hc;
        this.track = hc;
        this.vel = Vec3.ZERO;
        this.surfUp = n;
        double yaw = Math.toRadians(e.getViewYRot(1.0F));
        Vec3 h = project(new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw)), n);
        this.heading = h.lengthSqr() < 1.0E-6 ? perpendicular(n, UP) : h.normalize();
        this.turnRate = 0.0;
        this.bodyH = this.STAND;
        this.pitch = this.roll = this.shift = this.bob = this.bend = 0.0;
        Vec3 right0 = this.heading.cross(n).normalize();
        Vec3 sp = hc.subtract(n.scale(0.45));

        for (CrawlerRig.Leg l : this.legs) {
            CrawlerRig.Hold h0 = this.hold(e.level(), e, this.home(sp, this.heading, right0, l), sp, n, right0, l.side, this.REACH_UP, n.y > 0.9);
            l.planted = h0.pos();
            l.onGround = l.aimOnGround = h0.solid();
            l.foot = l.planted;
            l.swinging = false;
        }

        this.head = null;
        this.neckMid = null;
        this.strikeLeg = -1;
        Arrays.fill(this.tail, null);
    }

    private void solve(CrawlerRig.Leg l, Vec3 target, Vec3 outward, Vec3 bodyUp) {
        Vec3 d = target.subtract(l.hip);
        double len = d.length();
        Vec3 dir = len < 1.0E-6 ? bodyUp.scale(-1.0) : d.scale(1.0 / len);
        len = Mth.clamp(len, (this.FEMUR + this.TIBIA) * 0.3, this.FEMUR + this.TIBIA - 0.001);
        double cosA = (this.FEMUR * this.FEMUR + len * len - this.TIBIA * this.TIBIA) / (2.0 * this.FEMUR * len);
        double sinA = Math.sqrt(Math.max(0.0, 1.0 - cosA * cosA));
        Vec3 pole = bodyUp.add(outward.scale(0.35));
        Vec3 perp = pole.subtract(dir.scale(pole.dot(dir)));
        perp = perp.lengthSqr() < 1.0E-8 ? outward : perp.normalize();
        l.knee = l.hip.add(dir.scale(this.FEMUR * cosA)).add(perp.scale(this.FEMUR * sinA));
        l.tip = l.hip.add(dir.scale(len));
    }

    private CrawlerRig.Hold hold(Level level, Entity e, Vec3 home, Vec3 sp, Vec3 n, Vec3 right0, int side, double top, boolean floor) {
        Vec3 down = this.castAlong(level, e, home, n, top, this.MAX_DROP);
        if (down != null) {
            double depth = sp.subtract(down).dot(n);
            if (floor && !(depth <= this.MAX_STEP_DOWN)) {
                Vec3 alt = this.floorSearch(level, e, home, sp, right0, side, top);
                return new CrawlerRig.Hold(alt != null ? alt : down, true);
            } else {
                return new CrawlerRig.Hold(down, true);
            }
        } else {
            Vec3 out = project(home.subtract(sp), n);
            if (out.lengthSqr() > 1.0E-6) {
                Vec3 outN = out.normalize();

                for (double hh : new double[]{0.25 * this.S, 0.6 * this.S}) {
                    Vec3 a = sp.add(n.scale(hh));
                    Vec3 b = home.add(n.scale(hh)).add(outN.scale(0.5));
                    BlockHitResult hit = clip(level, e, a, b);
                    if (hit != null) {
                        return new CrawlerRig.Hold(hit.getLocation(), true);
                    }
                }

                for (double hhx : new double[]{0.4, 1.1}) {
                    Vec3 a = home.subtract(n.scale(hhx));
                    Vec3 b = sp.subtract(n.scale(hhx));
                    BlockHitResult hit = clip(level, e, a, b);
                    if (hit != null) {
                        return new CrawlerRig.Hold(hit.getLocation(), true);
                    }
                }
            }

            if (floor) {
                Vec3 alt = this.floorSearch(level, e, home, sp, right0, side, top);
                if (alt != null) {
                    return new CrawlerRig.Hold(alt, true);
                }
            }

            return new CrawlerRig.Hold(home.subtract(n.scale(0.35 * this.S)), false);
        }
    }

    private Vec3 castAlong(Level level, Entity e, Vec3 p, Vec3 n, double top, double drop) {
        Vec3 b = p.subtract(n.scale(drop));

        for (double s = top; s > -0.6; s--) {
            Vec3 a = p.add(n.scale(s));
            BlockHitResult hit = level.clip(new ClipContext(a, b, Block.COLLIDER, Fluid.NONE, e));
            if (!hit.isInside()) {
                return hit.getType() == Type.MISS ? null : hit.getLocation();
            }
        }

        return null;
    }

    private static BlockHitResult clip(Level level, Entity e, Vec3 a, Vec3 b) {
        BlockHitResult hit = level.clip(new ClipContext(a, b, Block.COLLIDER, Fluid.NONE, e));
        return hit.getType() != Type.MISS && !hit.isInside() ? (hit.getLocation() == null ? null : hit) : null;
    }

    private Vec3 floorSearch(Level level, Entity e, Vec3 want, Vec3 sp, Vec3 right0, int side, double top) {
        double baseY = sp.y;
        Vec3 best = null;
        double bestScore = this.SEARCH_RADIUS;
        int bx = Mth.floor(want.x);
        int bz = Mth.floor(want.z);
        int by = Mth.floor(baseY - 0.5);
        MutableBlockPos pos = new MutableBlockPos();
        MutableBlockPos above = new MutableBlockPos();

        for (int dy = Mth.ceil(top); dy >= -1; dy--) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    pos.set(bx + dx, by + dy, bz + dz);
                    VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                    if (!shape.isEmpty()) {
                        double topY = pos.getY() + shape.max(Axis.Y);
                        if (!(topY > baseY + top) && !(topY < baseY - this.MAX_STEP_DOWN)) {
                            above.set(pos.getX(), pos.getY() + 1, pos.getZ());
                            if (level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                                double m = 0.15;
                                double x = Mth.clamp(want.x, pos.getX() + shape.min(Axis.X) + m, pos.getX() + shape.max(Axis.X) - m);
                                double z = Mth.clamp(want.z, pos.getZ() + shape.min(Axis.Z) + m, pos.getZ() + shape.max(Axis.Z) - m);
                                if (!(((x - sp.x) * right0.x + (z - sp.z) * right0.z) * side < 0.1 * this.S)) {
                                    double dxw = x - want.x;
                                    double dzw = z - want.z;
                                    double score = Math.sqrt(dxw * dxw + dzw * dzw) + Math.abs(topY - baseY) * 0.25;
                                    if (score < bestScore) {
                                        bestScore = score;
                                        best = new Vec3(x, topY, z);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return best;
    }

    private double free(Level level, Entity e, Vec3 p, Vec3 n) {
        BlockHitResult hit = clip(level, e, p.add(n.scale(0.05)), p.add(n.scale(this.CEILING_MAX)));
        return hit == null ? this.CEILING_MAX : hit.getLocation().subtract(p).dot(n);
    }

    private static Vec3 support(CrawlerRig.Leg l, Vec3 n) {
        if (!l.swinging) {
            return l.planted;
        } else {
            double t = l.target.subtract(l.from).dot(n) > 0.0 ? smoothstep(0.0, 0.6, l.t) : l.t;
            return l.from.lerp(l.target, t);
        }
    }

    private static Vec3 normal(Direction d) {
        return new Vec3(d.getStepX(), d.getStepY(), d.getStepZ());
    }

    private static Vec3 project(Vec3 v, Vec3 n) {
        return v.subtract(n.scale(v.dot(n)));
    }

    private static Vec3 perpendicular(Vec3 n, Vec3 hint) {
        Vec3 p = project(hint, n);
        if (p.lengthSqr() < 1.0E-6) {
            p = project(Math.abs(n.x) < 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 0.0, 1.0), n);
        }

        return p.normalize();
    }

    private static Vec3 rotate(Vec3 v, Vec3 axis, double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return v.scale(c).add(axis.cross(v).scale(s)).add(axis.scale(axis.dot(v) * (1.0 - c)));
    }

    private static double k(double dt, double rate) {
        return 1.0 - Math.exp(-rate * dt);
    }

    private static double ease(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    private static double smoothstep(double a, double b, double x) {
        return ease(Mth.clamp((x - a) / (b - a), 0.0, 1.0));
    }

    static {
        List<Vec3> dirs = new ArrayList<>();

        for (Direction d : Direction.values()) {
            dirs.add(normal(d));
        }

        for (int x = -1; x <= 1; x += 2) {
            for (int y = -1; y <= 1; y += 2) {
                for (int z = -1; z <= 1; z += 2) {
                    dirs.add(new Vec3(x, y, z).normalize());
                }
            }
        }

        PROBES = dirs.toArray(new Vec3[0]);
    }

    private record Hold(Vec3 pos, boolean solid) {
    }

    public interface Host {
        Direction getSurface();

        default double clamberTime(float partialTick) {
            return -1.0;
        }

        default double burrowTime(float partialTick) {
            return -1.0;
        }

        default double strikeTime(float partialTick) {
            return -1.0;
        }

        default int strikeVictimId() {
            return -1;
        }

        default double cryJaw(float partialTick) {
            return 0.0;
        }

        default double surfaceGuide() {
            return 0.0;
        }

        default Vec3 rigHeading(float partialTick) {
            return null;
        }

        default Vec3 rigLook(float partialTick) {
            return null;
        }
    }

    public record Layout(double size, double[] hipFwd, double[] homeFwd, double[] homeSide, double hipWidth, int[][] legs, int[] ring) {
    }

    public static final class Leg {
        public final int row;
        public final int side;
        public final int group;
        Vec3 planted;
        Vec3 from;
        Vec3 target;
        Vec3 aim;
        boolean swinging;
        boolean aimOnGround;
        boolean onGround;
        double t;
        double dur;
        public Vec3 hip;
        public Vec3 knee;
        public Vec3 foot;
        public Vec3 tip;

        public boolean grounded() {
            return this.onGround && !this.swinging;
        }

        public boolean swinging() {
            return this.swinging;
        }

        Leg(int row, int side, int group) {
            this.row = row;
            this.side = side;
            this.group = group;
        }
    }
}
