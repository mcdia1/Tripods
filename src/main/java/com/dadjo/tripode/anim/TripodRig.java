package com.dadjo.tripode.anim;

import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.client.BeamLight;
import com.dadjo.tripode.client.Belly;
import com.dadjo.tripode.client.Glare;
import com.dadjo.tripode.client.GroundShake;
import com.dadjo.tripode.client.Perf;
import com.dadjo.tripode.client.TripodRenderer;
import com.dadjo.tripode.entity.Harvest;
import com.dadjo.tripode.entity.LegSolver;
import com.dadjo.tripode.entity.TripodDeath;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.entity.TripodLift;
import com.dadjo.tripode.net.PilotCommand;
import java.util.ArrayList;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TripodRig {
    public static final double BEAM_REACH = 240.0;
    public static final double LAMP_SPREAD = 0.115;
    public static final int GRABBERS = 3;
    public static final int TENTACLES = 12;
    public static final int TENT_JOINTS = 18;
    public static final int[] HUNTERS = new int[]{3, 6, 9, 11};
    public static final int FEEDER = 7;
    public static final int SCANNER = 5;
    public Vec3 scanTip;
    public Vec3 scanDir;
    public double scanT = -1.0;
    public double scanArm;
    public double scanArmHeard;
    public double scanHeard = -1.0;
    public double gunSpin;
    public Vec3 gunTip;
    public Vec3 gunDir;
    public Vec3 gunSide;
    public int gunJoint;
    public static final double TENT_SEG = 3.5200000524520876;
    private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
    public final TripodRig.Leg[] legs = new TripodRig.Leg[]{new TripodRig.Leg(), new TripodRig.Leg(), new TripodRig.Leg()};
    private double crouch;
    public final double[] kneeTurn = new double[6];
    public final Vec3[][] armChain = new Vec3[2][];
    public final double[] armHeard = new double[2];
    public final Vec3[] armHeadDir = new Vec3[2];
    public final Vec3[] armAim = new Vec3[2];
    public final Vec3[] armTip = new Vec3[2];
    public final Vec3[] armTipV = new Vec3[2];
    public final Vec3[] armElbow = new Vec3[2];
    public final Vec3[] armElbowV = new Vec3[2];
    public final double[] armRing = new double[2];
    public Vec3 hull = Vec3.ZERO;
    public Vec3 fwd = new Vec3(0.0, 0.0, 1.0);
    public Vec3 up = UP;
    public Vec3 left = new Vec3(1.0, 0.0, 0.0);
    public Vec3 headPos = Vec3.ZERO;
    public Vec3 headDir = new Vec3(0.0, 0.0, 1.0);
    public Vec3 headUp = UP;
    public Vec3 eye = Vec3.ZERO;
    public double beamLength = 240.0;
    public double dazzle;
    private double dazzleWanted;
    public final Vec3[][] tent = new Vec3[12][18];
    public double iris;
    public boolean noBeam;
    public final Vec3[] lampEye = new Vec3[]{Vec3.ZERO, Vec3.ZERO, Vec3.ZERO};
    public double sideLens = 1.0;
    public double heart;
    public double heartRate = 0.28;
    public double heartAt = -1.0;
    public double nerve;
    public double claws;
    public double red;
    public double fair;
    public double dark;
    public boolean hunted;
    public double ribs;
    public Vec3 lampDir = null;
    public double headYaw;
    public double headPitch;
    public Vec3 headOrigin = Vec3.ZERO;
    public Vec3 headL = new Vec3(1.0, 0.0, 0.0);
    public Vec3 headU = UP;
    public Vec3 headF = new Vec3(0.0, 0.0, 1.0);
    private Vec3 headPivot;
    private double headYawMax;
    private double headPitchDown;
    private double headPitchUp;
    public final double[] lampLength = new double[]{240.0, 240.0, 240.0};
    private final double[] lampWanted = new double[]{240.0, 240.0, 240.0};
    private final long[] lampLooked = new long[]{Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};
    private final double[] lampDazzle = new double[3];
    private double lastDt;
    public static double forceIris = -1.0;
    private final Vec3[][] tentPrev = new Vec3[12][18];
    private boolean ready;
    private boolean grabbing;
    private Vec3 lastLift;
    private double returnTime;
    private final boolean[] hunting;
    private long lastNanos;
    private double feetClock;
    private double feetLate;
    private double yaw;
    private double bob;
    private double bobV;
    private double time;
    private Vec3 smoothUp;
    private Vec3 sway;
    private int frame;
    private int lastShots;
    public boolean offscreen;
    public final BeamLight beamLight;
    public final BeamLight[] lampLight;
    public long drawnAt;
    private double deathWas;
    private Vec3 deathSlide;
    private static final double LIMP_G = 18.0;
    private static final MutableBlockPos NEAR = new MutableBlockPos();
    public static final int HUNT_JOINTS = 64;
    private static final double TRAIL_STEP = 0.45;
    public final TripodRig.HuntGun[] huntGuns;
    private final TripodRig.Hunter[] hunters;
    private final TripodRig.Feeder feeder;
    private double[][] tentMood;
    private int moodSeed;
    private double tentExcite;
    private static final int MOOD_A = 0;
    private static final int MOOD_B = 1;
    private static final int MOOD_DRIFT = 2;
    private static final int MOOD_P1 = 3;
    private static final int MOOD_P2 = 4;
    private static final int MOOD_P3 = 5;
    private static final int MOOD_AMP = 6;
    private static final int MOOD_TWITCH = 7;
    private static final int MOOD_TWITCH_P = 8;
    private static final int MOOD_LAG = 9;
    private static final int MOOD_SQUASH = 10;
    private static final int MOOD_SIZE = 11;
    private static final double STIR = 4.6;
    private static final double STIR_EXCITED = 0.6;
    private static final double TWITCH_KICK = 16.0;
    private boolean dead;
    private Level deadLevel;

    public TripodRig() {
        for (int c : HUNTERS) {
            this.tent[c] = new Vec3[64];
            this.tentPrev[c] = new Vec3[64];
        }

        this.tent[7] = new Vec3[64];
        this.tentPrev[7] = new Vec3[64];
        this.hunting = new boolean[12];
        this.smoothUp = UP;
        this.sway = Vec3.ZERO;
        this.beamLight = new BeamLight();
        this.lampLight = new BeamLight[]{new BeamLight(), new BeamLight(), new BeamLight()};
        this.drawnAt = -1L;
        this.deathWas = -1.0;
        this.deathSlide = Vec3.ZERO;
        this.huntGuns = new TripodRig.HuntGun[]{new TripodRig.HuntGun(), new TripodRig.HuntGun(), new TripodRig.HuntGun(), new TripodRig.HuntGun()};
        this.hunters = new TripodRig.Hunter[HUNTERS.length];
        this.feeder = new TripodRig.Feeder();
    }

    public static Vec3[] spring(Vec3 at, Vec3 vel, Vec3 want, double k, double ratio, double dt) {
        if (at != null && vel != null) {
            double c = 2.0 * Math.sqrt(k) * ratio;
            int n = (int)Math.ceil(dt / 0.01);
            double h = dt / Math.max(1, n);

            for (int s = 0; s < n; s++) {
                Vec3 acc = want.subtract(at).scale(k).subtract(vel.scale(c)).add(0.0, -2.5, 0.0);
                vel = vel.add(acc.scale(h));
                at = at.add(vel.scale(h));
            }

            return new Vec3[]{at, vel};
        } else {
            return new Vec3[]{want, Vec3.ZERO};
        }
    }

    public void headTurns(Vec3 pivot, double yawMax, double pitchDown, double pitchUp) {
        this.headPivot = pivot;
        this.headYawMax = Math.toRadians(yawMax);
        this.headPitchDown = Math.toRadians(pitchDown);
        this.headPitchUp = Math.toRadians(pitchUp);
    }

    public Vec3 onHead(Vec3 m) {
        double s = 1.6F;
        return this.headOrigin.add(this.headL.scale(m.x * s)).add(this.headU.scale(m.y * s)).add(this.headF.scale(m.z * s));
    }

    private void poseHead() {
        if (this.headPivot == null) {
            this.headOrigin = this.hull;
            this.headL = this.left;
            this.headU = this.up;
            this.headF = this.fwd;
        } else {
            double cy = Math.cos(this.headYaw);
            double sy = Math.sin(this.headYaw);
            double cp = Math.cos(this.headPitch);
            double sp = Math.sin(this.headPitch);
            Vec3 f1 = this.fwd.scale(cy).add(this.left.scale(sy));
            this.headL = this.left.scale(cy).subtract(this.fwd.scale(sy));
            this.headF = f1.scale(cp).add(this.up.scale(sp));
            this.headU = this.up.scale(cp).subtract(f1.scale(sp));
            double s = 1.6F;
            Vec3 P = this.headPivot;
            Vec3 onHull = this.left.scale(P.x).add(this.up.scale(P.y)).add(this.fwd.scale(P.z));
            Vec3 onTurned = this.headL.scale(P.x).add(this.headU.scale(P.y)).add(this.headF.scale(P.z));
            this.headOrigin = this.hull.add(onHull.subtract(onTurned).scale(s));
        }
    }

    public boolean huntingNow(int c) {
        return this.hunting[c];
    }

    public boolean ready() {
        return this.ready;
    }

    public double dt() {
        return this.lastDt;
    }

    public double time() {
        return this.time;
    }

    private static double k(double dt, double rate) {
        return 1.0 - Math.exp(-rate * dt);
    }

    private static double ease(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    public void update(TripodEntity e, float pt) {
        long now = System.nanoTime();
        double dt = Mth.clamp((now - this.lastNanos) / 1.0E9, 0.0, 0.05);
        this.lastNanos = now;
        double clock = e.tickCount + pt;
        double feet = dt;
        if (this.ready) {
            this.feetLate = Mth.clamp(this.feetLate + (clock - this.feetClock) / 20.0 - dt, -0.1, 5.0);
            double more = this.feetLate > 1.0 ? this.feetLate : Mth.clamp(this.feetLate, 0.0, dt);
            this.feetLate -= more;
            feet = dt + more;
        }

        this.feetClock = clock;
        this.lastDt = dt;
        this.time += dt;
        this.frame++;
        if (this.tentMood == null) {
            this.moodSeed = e.getUUID().hashCode();
        }

        this.tentExcite = this.tentExcite + ((e.alarmed() ? 1 : 0) - this.tentExcite) * k(dt, 0.6);
        Level level = e.level();
        Vec3 base = e.getPosition(pt).add(0.0, 6.4 + e.bodyLift(), 0.0);
        double wantYaw = e.getViewYRot(pt);
        if (!this.ready) {
            this.yaw = wantYaw;

            for (int i = 0; i < 3; i++) {
                TripodRig.Leg l = this.legs[i];
                l.foot = l.from = l.to = l.seen = e.syncedFoot(i);
            }
        }

        this.yaw = this.yaw + Mth.wrapDegrees(wantYaw - this.yaw) * k(dt, 1.4);
        int raisedLeg = e.syncedRaised();
        if (e.syncedShots() != this.lastShots) {
            if (this.ready && raisedLeg >= 0 && this.legs[raisedLeg].aimAt != null) {
                TripodRig.Leg gun = this.legs[raisedLeg];
                gun.recoil = 1.0;
                gun.gunShotAge = 0.0;
                Vec3 away = base.subtract(gun.aimAt);
                away = new Vec3(away.x, 0.0, away.z);
                if (away.lengthSqr() > 0.001) {
                    this.sway = this.sway.add(away.normalize().scale(4.5));
                }

                this.bobV -= 6.0;
                GroundShake.impact(gun.foot, 6.5);
            }

            this.lastShots = e.syncedShots();
        }

        for (TripodRig.Leg l : this.legs) {
            l.recoil = l.recoil * Math.exp(-5.0 * dt);
            l.gunShotAge += dt;
        }

        Vec3 swayT = Vec3.ZERO;

        for (int i = 0; i < 3; i++) {
            TripodRig.Leg l = this.legs[i];
            Vec3 aim = e.syncedFoot(i);
            if (e.dying()) {
                l.swinging = false;
            } else {
                if (!l.swinging && aim.distanceToSqr(l.seen) > 0.01) {
                    l.swinging = true;
                    l.t = 0.0;
                    l.span = Math.max(1, e.syncedStepTicks()) / 20.0;
                    l.from = l.foot;
                    l.to = aim;
                    l.lift = e.deploying() ? 34.0 : LegSolver.stepLift(level, l.from, aim, l.hip.y);
                }

                if (l.swinging) {
                    boolean next = aim.distanceToSqr(l.to) > 0.01;
                    l.t = l.t + feet / l.span * (next ? 1.5 : 1.0);
                    if (l.t >= 1.0) {
                        l.swinging = false;
                        l.foot = l.seen = l.to;
                        this.bobV -= 3.5;
                        GroundShake.stomp(l.to);
                    } else {
                        double s = Math.sin(Math.PI * l.t);
                        double h = l.lift * Math.pow(s, 0.8) * (l.t < 0.5 ? 1.0 : 1.0 - 0.15 * (l.t - 0.5));
                        l.foot = l.from.lerp(l.to, ease(l.t)).add(0.0, h, 0.0);
                        Vec3 dir = new Vec3(l.foot.x - base.x, 0.0, l.foot.z - base.z);
                        if (dir.lengthSqr() > 0.001) {
                            swayT = swayT.add(dir.normalize().scale(-2.5 * s));
                        }
                    }
                } else {
                    l.foot = l.seen = aim;
                }
            }
        }

        double brace = 0.0;

        for (TripodRig.Leg l : this.legs) {
            if (!(l.aimBlend <= 0.0)) {
                double w = ease(Math.min(1.0, l.aimBlend * 1.6));
                Vec3 dir = new Vec3(l.foot.x - base.x, 0.0, l.foot.z - base.z);
                if (dir.lengthSqr() > 0.001) {
                    swayT = swayT.add(dir.normalize().scale(-3.2 * w));
                }

                brace = Math.max(brace, w);
            }
        }

        this.crouch = this.crouch + (brace * 2.4 - this.crouch) * k(dt, 1.8);
        this.sway = this.sway.lerp(swayT, k(dt, 1.5));
        this.bobV = this.bobV + (-this.bob * 6.0 - this.bobV * 3.0) * dt;
        this.bob = this.bob + this.bobV * dt;
        double breathe = e.dying() ? 0.0 : Math.sin(this.time * 0.9) * 0.25;
        Vec3 a = this.legs[0].foot;
        Vec3 b = this.legs[1].foot;
        Vec3 c = this.legs[2].foot;
        Vec3 n = b.subtract(a).cross(c.subtract(a));
        if (n.y < 0.0) {
            n = n.scale(-1.0);
        }

        n = n.lengthSqr() < 0.001 ? UP : n.normalize();
        Vec3 upT = UP.lerp(n, 0.45).add(this.sway.scale(-0.008)).normalize();
        if (e.dying()) {
            double dt0 = e.dyingTime(pt);
            TripodRig.Leg g = this.legs[TripodDeath.fallingLeg(e)];
            Vec3 toward = new Vec3(g.foot.x - base.x, 0.0, g.foot.z - base.z);
            if (toward.lengthSqr() > 0.001) {
                Vec3 tw = toward.normalize();
                Vec3 across = new Vec3(-tw.z, 0.0, tw.x);
                double tip = 0.13 * smoothstep(2.4, 2.8, dt0)
                    + 0.05 * smoothstep(3.6, 3.9, dt0)
                    + 0.05 * smoothstep(4.8, 5.1, dt0)
                    + 0.95 * Math.pow(Mth.clamp((dt0 - 6.4) / 2.5999999999999996, 0.0, 1.0), 1.6)
                    + (dt0 > 9.0 ? 0.06 * Math.exp(-(dt0 - 9.0) * 3.0) * Math.sin((dt0 - 9.0) * 10.0) : 0.0);
                double roll = 0.14 * smoothstep(6.4, 9.0, dt0);
                upT = upT.add(tw.scale(tip)).add(across.scale(roll)).normalize();
                this.deathSlide = tw.scale(TripodDeath.slide(dt0));
            }

            this.deathShakes(e, dt0);
        }

        this.smoothUp = this.smoothUp.lerp(upT, k(dt, 2.5)).normalize();
        double lock = e.scanner.crouch();
        this.up = this.smoothUp.lerp(new Vec3(0, 1, 0), lock).normalize();
        double r = Math.toRadians(this.yaw + Mth.wrapDegrees(e.getYRot() - this.yaw) * lock);
        Vec3 f = new Vec3(-Math.sin(r), 0.0, Math.cos(r));
        this.fwd = f.subtract(this.up.scale(f.dot(this.up))).normalize();
        this.left = this.up.cross(this.fwd);
        this.hull = base.add(this.sway).add(0.0, this.bob + breathe - this.crouch, 0.0).lerp(base, lock);
        if (e.dying()) {
            this.hull = this.hull.add(this.deathShudder(e.dyingTime(pt))).add(this.deathSlide);
        }

        for (int ix = 0; ix < 3; ix++) {
            TripodRig.Leg lx = this.legs[ix];
            double la = Math.toRadians(TripodEntity.LEG_ANGLES[ix]);
            lx.hip = this.hull.add(this.fwd.scale(Math.cos(la) * 8.0)).add(this.left.scale(Math.sin(la) * 8.0)).add(this.up.scale(-9.6));
            Vec3 out = LegSolver.outward(this.hull, lx.foot);
            lx.angle = lx.angle + (e.syncedBend(ix) - lx.angle) * k(dt, 4.0);
            lx.normal = LegSolver.solve(lx.hip, lx.foot, out, lx.angle, lx.joints);
            if (e.dying()) {
                this.limp(e, lx, ix, dt, e.dyingTime(pt));
            } else {
                lx.limpP = null;
            }

            this.aimLeg(e, lx, ix, dt);
            aimFoot(lx, out, dt);
        }

        Vec3 pivot = this.hull.add(this.up.scale(-0.8)).add(this.fwd.scale(13.1));
        this.headPos = pivot;
        Vec3 look = e.syncedLook();
        Vec3 want = look.lengthSqr() < 1.0 ? this.fwd.add(0.0, -0.5, 0.0).normalize() : look.subtract(pivot).normalize();
        double st = this.time + e.getId() * 7.3;
        want = want.add(
                new Vec3(
                        Math.sin(st * 0.53) + 0.5 * Math.sin(st * 1.31 + 1.0),
                        0.5 * Math.sin(st * 0.71 + 2.0),
                        Math.sin(st * 0.41 + 4.0) + 0.5 * Math.cos(st * 1.13)
                    )
                    .scale(0.05)
            )
            .normalize();
        double along = want.dot(this.fwd);
        if (along < 0.2) {
            want = want.add(this.fwd.scale(0.2 - along)).normalize();
        }

        this.headDir = this.headDir.lerp(want, k(dt, 1.0)).normalize();
        Vec3 hu = this.up.subtract(this.headDir.scale(this.up.dot(this.headDir)));
        this.headUp = hu.lengthSqr() < 1.0E-6 ? this.fwd : hu.normalize();
        this.eye = this.headPos.add(this.headDir.scale(6.880000102519989));
        Vec3 end = this.eye.add(this.headDir.scale(240.0));
        BlockHitResult hit = level.clip(new ClipContext(this.eye, end, Block.COLLIDER, Fluid.ANY, e));
        double lengthWanted = hit.getType() == Type.BLOCK ? this.eye.distanceTo(hit.getLocation()) : 240.0;
        this.beamLength = this.beamLength + (lengthWanted - this.beamLength) * k(dt, 7.0);
        Vec3 bu = this.up.subtract(this.headDir.scale(this.up.dot(this.headDir)));
        bu = bu.lengthSqr() < 1.0E-6 ? this.fwd : bu.normalize();
        if (!this.noBeam && e.lampsOn()) {
            if (TripodeConfig.classicLight()) {
                this.beamLight.update(level, this.eye, this.headDir, bu, this.headDir.cross(bu), 240.0, e);
            }

            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            Vec3 viewDir = new Vec3(camera.getLookVector());
            if (this.frame % 4 == 0) {
                this.dazzleWanted = Glare.measure(level, this.eye, this.headDir, camera.getPosition(), viewDir, e);
            }

            this.dazzle = this.dazzle + (this.dazzleWanted - this.dazzle) * k(dt, 10.0);
            Glare.report(this.dazzle);
        }

        Entity[] prey = new Entity[HUNTERS.length];
        double[] huntT = new double[HUNTERS.length];

        for (int k = 0; k < HUNTERS.length; k++) {
            int id = e.huntId(k);
            huntT[k] = e.huntTime(k, pt);
            prey[k] = id >= 0 ? level.getEntity(id) : null;
            this.hunting[HUNTERS[k]] = prey[k] != null && huntT[k] >= 0.0 && huntT[k] < 8.4;
        }

        int fid = e.feedId();
        double feedT = e.feedTime(pt);
        Entity fed = fid >= 0 ? level.getEntity(fid) : null;
        this.hunting[7] = fid >= 0 && feedT >= 0.0 && feedT < 6.5 && (fed != null || this.feeder.feet != null);
        if (!this.hunting[7]) {
            this.feeder.feet = null;
        }

        this.dead = e.dying();
        this.deadLevel = level;
        double scanAt = e.scanTime(pt);
        Entity scanned = scanAt >= 0.0 ? level.getEntity(e.scanId()) : null;
        this.hunting[5] = scanned != null && !this.dead;
        this.tentacles(dt);
        if (this.hunting[5]) {
            this.scan(scanned, scanAt, pt, dt);
        } else {
            this.scanTip = null;
        }

        this.scanGun(this.hunting[5] ? scanned : null, scanAt, pt, dt);

        for (int k = 0; k < HUNTERS.length; k++) {
            boolean on = this.hunting[HUNTERS[k]];
            if (on) {
                this.hunt(k, HUNTERS[k], prey[k], huntT[k], pt);
            }

            this.huntGun(k, on && !this.dead ? prey[k] : null, huntT[k], pt, dt);
        }

        if (this.hunting[7]) {
            this.feed(fed, fid, feedT, pt);
        }

        int grabbed = e.grabVictimId();
        double grabT = e.grabTime(pt);
        Entity victim = grabbed >= 0 ? level.getEntity(grabbed) : null;
        if (e.liftPhase() != 0 && !this.dead) {
            Entity rider = level.getEntity(e.liftRider());
            Vec3 riderFeet = rider != null ? rider.getPosition(pt) : e.liftPad();
            float age = e.liftAge(pt);
            double reach = switch (e.liftPhase()) {
                case TripodLift.REACH -> PilotCommand.smooth(age / TripodLift.REACH_TICKS);
                case TripodLift.DOWN -> PilotCommand.smooth(age / TripodLift.PICKUP_TICKS);
                case TripodLift.RETRACT -> 1 - PilotCommand.smooth(age / TripodLift.RETRACT_TICKS);
                default -> 1;
            };
            this.cradle(riderFeet, reach);
            this.lastLift = e.liftPhase() == TripodLift.UP ? riderFeet : null;
            this.returnTime = 0;
        } else if (!this.dead && e.heldId() >= 0 && level.getEntity(e.heldId()) != null) {
            this.cradle(level.getEntity(e.heldId()).getPosition(pt), 1);
            this.lastLift = null;
        } else if (this.lastLift != null && !this.dead && victim == null) {
            this.returnTime += dt;
            this.cradle(this.lastLift, 1 - PilotCommand.smooth(this.returnTime / 0.9));
            if (this.returnTime >= 0.9) this.lastLift = null;
        } else if (victim != null && grabT >= 0.0) {
            this.grab(e, victim, grabT, pt);
        } else {
            this.grabbing = false;
        }

        boolean wantOpen = victim != null && grabT >= 3.4 && grabT < 10.85 || this.hunting[7] && feedT >= 3.4 && feedT < 5.5;
        double was = this.iris;
        this.iris = Mth.clamp(this.iris + (wantOpen ? dt / 1.4 : -dt / 0.9), 0.0, 1.0);
        if (forceIris >= 0.0) {
            this.iris = forceIris;
        }

        if (this.iris > 0.02 && this.iris < 0.98 && this.iris != was && this.frame % 2 == 0) {
            Vec3 mouth = this.hull.add(this.up.scale(-17.22F));
            double sa = level.random.nextDouble() * Math.PI * 2.0;
            double rr = 5.7599998F * (0.7 + 0.4 * level.random.nextDouble());
            level.addAlwaysVisibleParticle(
                ParticleTypes.CAMPFIRE_COSY_SMOKE,
                true,
                mouth.x + Math.cos(sa) * rr,
                mouth.y,
                mouth.z + Math.sin(sa) * rr,
                Math.cos(sa) * 0.05,
                -0.08,
                Math.sin(sa) * 0.05
            );
        }

        this.ready = true;
    }

    public void lamps(TripodEntity e, Vec3[] mounts, Vec3 rest, double maxDeg, double lensOut, boolean lit) {
        double dt = this.lastDt;
        double s = 1.6F;
        long tp = Perf.start();
        this.poseHead();
        Vec3 r0 = this.left.scale(rest.x).add(this.up.scale(rest.y)).add(this.fwd.scale(rest.z)).normalize();
        Vec3 want = this.headDir;
        Vec3 spot = e.syncedSpot();
        boolean served = spot.lengthSqr() > 1.0;
        if (served) {
            Vec3 m0 = mounts[0];
            Vec3 glass0 = this.onHead(m0).add((this.lampDir == null ? r0 : this.lampDir).scale(lensOut * s));
            Vec3 d = spot.subtract(glass0);
            if (d.lengthSqr() > 1.0) {
                want = d.normalize();
            }
        }

        if (this.headPivot != null) {
            double wx = want.dot(this.left);
            double wy = want.dot(this.up);
            double wz = want.dot(this.fwd);
            double yawWant = Mth.clamp(Math.atan2(wx, Math.max(wz, 0.05)), -this.headYawMax, this.headYawMax);
            double pitchWant = Mth.clamp(
                Math.asin(Mth.clamp(wy, -1.0, 1.0)) - Math.atan2(rest.y, Math.hypot(rest.x, rest.z)), -this.headPitchDown, this.headPitchUp
            );
            yawWant *= 1 - e.scanner.crouch();
            pitchWant = Mth.lerp(e.scanner.crouch(), pitchWant, Math.toRadians(-7));
            boolean fresh = this.lampDir == null;
            double kk = fresh ? 1.0 : k(dt, served ? 4.5 : 1.6);
            this.headYaw = this.headYaw + (yawWant - this.headYaw) * kk;
            this.headPitch = this.headPitch + (pitchWant - this.headPitch) * kk;
            this.poseHead();
            this.lampDir = this.headL.scale(rest.x).add(this.headU.scale(rest.y)).add(this.headF.scale(rest.z)).normalize();
        } else {
            double max = Math.toRadians(maxDeg);
            double cos = Mth.clamp(want.dot(r0), -1.0, 1.0);
            double angle = Math.acos(cos);
            if (angle > max) {
                Vec3 side = want.subtract(r0.scale(cos));
                side = side.lengthSqr() < 1.0E-8 ? this.up : side.normalize();
                want = r0.scale(Math.cos(max)).add(side.scale(Math.sin(max)));
            }

            this.lampDir = this.lampDir == null ? want : this.lampDir.lerp(want, k(dt, served ? 8.0 : 2.2)).normalize();
        }

        Perf.add("lamps.aim", tp);
        Vec3 bu = this.up.subtract(this.lampDir.scale(this.up.dot(this.lampDir)));
        bu = bu.lengthSqr() < 1.0E-6 ? this.fwd : bu.normalize();

        Level level = e.level();
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 viewDir = new Vec3(camera.getLookVector());

        for (int i = 0; i < mounts.length; i++) {
            Vec3 m = mounts[i];
            Vec3 pivot = this.onHead(m);
            Vec3 eyeAt = pivot.add(this.lampDir.scale(lensOut * s * (i == 0 ? 1.0 : this.sideLens)));
            this.lampEye[i] = eyeAt;
            if (lit && level.getGameTime() != this.lampLooked[i]) {
                long tq = Perf.start();
                this.lampLooked[i] = level.getGameTime();
                BlockHitResult hit = level.clip(new ClipContext(eyeAt, eyeAt.add(this.lampDir.scale(240.0)), Block.COLLIDER, Fluid.ANY, e));
                this.lampWanted[i] = hit.getType() == Type.BLOCK ? eyeAt.distanceTo(hit.getLocation()) : 240.0;
                Perf.add("lamps.reach", tq);
            }

            this.lampLength[i] += (this.lampWanted[i] - this.lampLength[i]) * k(dt, 7.0);
            if (lit && !this.offscreen) {
                long tq = Perf.start();
                if (this.frame % (mounts.length * 2) == i * 2) {
                    this.lampDazzle[i] = Glare.measure(level, eyeAt, this.lampDir, camera.getPosition(), viewDir, e);
                }

                Perf.add("lamps.glare", tq);
            }
        }

        if (lit && !this.offscreen) {
            this.dazzleWanted = 0.0;

            for (double d : this.lampDazzle) {
                this.dazzleWanted = Math.max(this.dazzleWanted, d);
            }

            this.dazzle = this.dazzle + (this.dazzleWanted - this.dazzle) * k(dt, 10.0);
            if (!TripodeConfig.classicLight()) {
                TripodRenderer.dazzle(e, this, this.dazzle);
            }
        } else {
            this.dazzle = this.dazzleWanted = 0.0;
        }
    }

    private void aimLeg(TripodEntity e, TripodRig.Leg l, int i, double dt) {
        boolean aiming = e.syncedRaised() == i;
        double quick = aiming && e.pilotId() >= 0 ? 2.0 : 1.0;
        if (aiming) {
            Vec3 look = e.syncedLook();
            if (look.lengthSqr() > 1.0) {
                l.aimAt = l.aimAt == null ? look : l.aimAt.lerp(look, k(dt, 3.0));
            }

            l.aimTime += dt * quick;
        } else {
            l.aimTime = 0.0;
        }

        boolean armedAway = l.gunArmed < 0.05;
        l.aimBlend = Mth.clamp(l.aimBlend + (aiming ? dt * quick / 1.8 : (armedAway ? -dt / 1.2 : 0.0)), 0.0, 1.0);
        l.raised = l.aimBlend > 0.0;
        l.gunArmedWas = l.gunArmed;
        l.gunChargeWas = l.gunCharge;
        l.gunArmed = Mth.clamp(l.gunArmed + (aiming && l.aimTime > 1.2 ? dt * quick / 1.7 : (aiming ? 0.0 : -dt / 0.9)), 0.0, 1.0);
        l.gunSpin = l.gunArmed <= 0.0 ? 0.0 : l.gunSpin + dt * 22.0 * l.gunCharge * l.gunCharge;
        l.gunCharge = aiming ? Mth.clamp((l.aimTime - 2.7) / 1.3, 0.0, 1.0) : Math.max(0.0, l.gunCharge - dt * 3.0);
        if (l.raised && l.aimAt != null) {
            Vec3[] aimed = new Vec3[11];
            Vec3 aimedNormal = LegSolver.aim(l.hip, l.aimAt, aimed);
            int elbow = 4;
            Vec3 barrel = aimed[10].subtract(aimed[elbow]).normalize();
            double charge = Mth.clamp(l.aimTime / 4.0, 0.0, 1.0);
            double back = 5.0 * charge * charge * charge * (aiming ? 1 : 0) + l.recoil * 11.0;
            double shake = l.gunCharge * l.gunCharge * 0.35;
            Vec3 tremble = new Vec3(Math.sin(this.time * 37.1 + i), Math.sin(this.time * 41.3 + i * 2), Math.sin(this.time * 33.7 + i * 3)).scale(shake);

            for (int j = 0; j <= 10; j++) {
                Vec3 pull = barrel.scale(j >= elbow ? back : back * j / elbow);
                aimed[j] = aimed[j].subtract(pull).add(tremble.scale(j / 10.0));
            }

            double u = l.aimBlend;
            double lift = smoothstep(0.0, 0.35, u);
            double swing = ease(Mth.clamp((u - 0.2) / 0.8, 0.0, 1.0));
            Vec3 up = UP.scale(9.0 * lift);

            for (int j = 0; j <= 10; j++) {
                double along = j / 10.0;
                Vec3 stance = l.joints[j].add(up.scale(along * along));
                Vec3 v0 = stance.subtract(l.hip);
                Vec3 v1 = aimed[j].subtract(l.hip);
                l.joints[j] = l.hip.add(turn(v0, v1, swing));
            }

            l.foot = l.joints[10];
            if (swing > 0.5) {
                l.normal = aimedNormal;
            }
        }
    }

    private void deathShakes(TripodEntity e, double t) {
        if (this.deathWas >= 0.0 && t > this.deathWas) {
            for (int k = 0; k < TripodDeath.TIMES.length; k++) {
                double b = TripodDeath.TIMES[k];
                double p = TripodDeath.POWER[k];
                if (!(this.deathWas >= b) && !(t < b)) {
                    boolean landing = TripodDeath.WHERE[k] == 8;
                    GroundShake.impact(this.hull, landing ? 13.0 : 1.5 + 2.2 * p, landing ? 300.0 : 160.0, landing ? 1.2 : 3.5);
                    this.bobV -= landing ? 0.0 : 3.0 * p;
                    this.sway = this.sway.add(new Vec3(Math.sin(b * 37.0), 0.0, Math.cos(b * 23.0)).scale(1.4 * p));
                }
            }
        }

        this.deathWas = t;
    }

    private Vec3 deathShudder(double t) {
        double amp = t < 2.4 ? 0.55 * (0.4 + 0.6 * t / 2.4) : (t < 9.0 ? 0.25 : 0.35 * Math.exp(-(t - 9.0) * 1.5));
        return new Vec3(
                Math.sin(this.time * 47.0) + 0.5 * Math.sin(this.time * 91.0),
                0.6 * Math.sin(this.time * 53.0),
                Math.sin(this.time * 43.0 + 1.0) + 0.5 * Math.sin(this.time * 77.0)
            )
            .scale(amp);
    }

    private void limp(TripodEntity e, TripodRig.Leg l, int i, double dt, double t) {
        int f = TripodDeath.fallingLeg(e);
        int n = 11;
        double give = i == f ? 2.4 : (i == (f + 1) % 3 ? 6.4 : 8.0);
        if (!(t < give) && l.joints[0] != null) {
            if (l.limpP == null) {
                l.limpP = new double[3 * n];
                l.limpQ = new double[3 * n];
                l.limpRest = new double[n];
                l.limpBend = new double[n];
                int knee = i == f ? 4 : (i == (f + 1) % 3 ? 1 : 5);

                for (int j = 0; j < n; j++) {
                    Vec3 q = l.joints[j];
                    l.limpP[3 * j] = l.limpQ[3 * j] = q.x;
                    l.limpP[3 * j + 1] = l.limpQ[3 * j + 1] = q.y;
                    l.limpP[3 * j + 2] = l.limpQ[3 * j + 2] = q.z;
                    l.limpRest[j] = j == 0 ? 0.0 : q.distanceTo(l.joints[j - 1]);
                    if (j >= 2) {
                        l.limpBend[j] = j - 1 == knee ? 5.28 : Math.min(0.995 * q.distanceTo(l.joints[j - 2]), 20.6976);
                    }
                }

                Vec3 side = l.normal.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : l.normal.normalize().scale(i % 2 == 0 ? 1.0 : -1.0);

                for (int jx = 1; jx < n; jx++) {
                    double w = 0.07 * Math.sin(Math.PI * jx / (n - 1) * 0.8);
                    l.limpQ[3 * jx] -= side.x * w;
                    l.limpQ[3 * jx + 1] -= side.y * w;
                    l.limpQ[3 * jx + 2] -= side.z * w;
                }

                l.limpHip = l.hip;
                l.limpFresh = true;
                l.limpAge = 0.0;
                l.limpStill = false;
            }

            double[] p = l.limpP;
            double[] q = l.limpQ;
            double[] rest = l.limpRest;
            double[] bend = l.limpBend;
            boolean late = l.limpFresh && t > give + 3.0 || l.limpHip.distanceTo(l.hip) > 6.0;
            l.limpFresh = false;
            if (late) {
                dt = 4.0;
            } else if (l.limpStill) {
                dt = 0.0;
            }

            l.limpAge += dt;
            double slack = late ? 1.0 : smoothstep(give + 1.5, give + 4.5, t);
            double hold = 1.0 - smoothstep(give, give + (i == f ? 1.2 : 0.6), t);
            Level level = e.level();
            if (dt > 0.0) {
                int steps = (int)Math.ceil(dt / 0.01);
                double damp = l.limpAge > 6.0 ? 0.96 : 0.985;
                double h = dt / steps;
                double[] ground = new double[n];

                for (int s = 0; s < steps; s++) {
                    Vec3 hip = l.limpHip.lerp(l.hip, (s + 1.0) / steps);

                    for (int jx = 1; jx < n; jx++) {
                        int a = 3 * jx;

                        for (int k = 0; k < 3; k++) {
                            double v = (p[a + k] - q[a + k]) * damp;
                            q[a + k] = p[a + k];
                            p[a + k] += (v + (k == 1 ? -18.0 * h * h : 0.0));
                        }

                        ground[jx] = surfaceNear(level, p[a], p[a + 1], p[a + 2]) + 0.9;
                    }

                    for (int it = 0; it < 10; it++) {
                        p[0] = hip.x;
                        p[1] = hip.y;
                        p[2] = hip.z;

                        for (int jx = 1; jx < n; jx++) {
                            link(p, jx - 1, jx, rest[jx], jx - 1 == 0, false);
                        }

                        for (int jx = 2; jx < n; jx++) {
                            link(p, jx - 2, jx, bend[jx] + (Math.min(bend[jx], 3.6959999999999997) - bend[jx]) * slack, jx - 2 == 0, true);
                        }

                        for (int jx = 1; jx < n; jx++) {
                            if (p[3 * jx + 1] < ground[jx] && p[3 * jx + 1] > ground[jx] - 1.0) {
                                p[3 * jx + 1] = ground[jx];
                            }
                        }
                    }

                    for (int jxx = 1; jxx < n; jxx++) {
                        int a = 3 * jxx;
                        if (!(p[a + 1] > ground[jxx] + 0.05) && !(p[a + 1] < ground[jxx] - 1.0)) {
                            q[a] = p[a] - (p[a] - q[a]) * 0.25;
                            q[a + 2] = p[a + 2] - (p[a + 2] - q[a + 2]) * 0.25;
                            if (q[a + 1] < p[a + 1]) {
                                q[a + 1] = p[a + 1];
                            }
                        }
                    }

                    if (hold > 0.0) {
                        double w = hold * (1.0 - Math.exp(-h * 12.0));

                        for (int jxxx = 1; jxxx < n; jxxx++) {
                            int a = 3 * jxxx;
                            Vec3 want = l.joints[jxxx];
                            p[a] += (want.x - p[a]) * w;
                            p[a + 1] += (want.y - p[a + 1]) * w;
                            p[a + 2] += (want.z - p[a + 2]) * w;
                        }
                    }
                }

                l.limpHip = l.hip;
            }

            if (dt > 0.0 && !l.limpStill) {
                double most = 0.0;

                for (int jxxx = 1; jxxx < n; jxxx++) {
                    int a = 3 * jxxx;
                    most = Math.max(most, Math.abs(p[a] - q[a]) + Math.abs(p[a + 1] - q[a + 1]) + Math.abs(p[a + 2] - q[a + 2]));
                }

                if (l.limpAge > 18.0 || l.limpAge > 6.0 && most < 0.002) {
                    l.limpStill = true;
                }
            }

            for (int jxxx = 0; jxxx < n; jxxx++) {
                l.joints[jxxx] = new Vec3(p[3 * jxxx], p[3 * jxxx + 1], p[3 * jxxx + 2]);
            }

            l.foot = l.joints[10];
        } else {
            l.limpP = null;
        }
    }

    public static double surfaceNear(Level level, double x, double y, double z) {
        int top = Mth.floor(y + 1.5);

        for (int yy = top; yy >= top - 3; yy--) {
            NEAR.set(Mth.floor(x), yy, Mth.floor(z));
            if (LegSolver.hard(level, NEAR)) {
                VoxelShape shape = level.getBlockState(NEAR).getCollisionShape(level, NEAR);
                return yy + (shape.isEmpty() ? 1.0 : shape.max(Axis.Y));
            }
        }

        return -1.0E9;
    }

    private static void link(double[] p, int a, int b, double len, boolean aFixed, boolean atLeast) {
        int i = 3 * a;
        int j = 3 * b;
        double dx = p[j] - p[i];
        double dy = p[j + 1] - p[i + 1];
        double dz = p[j + 2] - p[i + 2];
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(d < 1.0E-6) && (!atLeast || !(d >= len))) {
            double k = (d - len) / d;
            if (aFixed) {
                p[j] -= dx * k;
                p[j + 1] -= dy * k;
                p[j + 2] -= dz * k;
            } else {
                p[i] += dx * k * 0.5;
                p[i + 1] += dy * k * 0.5;
                p[i + 2] += dz * k * 0.5;
                p[j] -= dx * k * 0.5;
                p[j + 1] -= dy * k * 0.5;
                p[j + 2] -= dz * k * 0.5;
            }
        }
    }

    private static Vec3 turn(Vec3 a, Vec3 b, double t) {
        double la = a.length();
        double lb = b.length();
        if (!(la < 1.0E-6) && !(lb < 1.0E-6)) {
            Vec3 na = a.scale(1.0 / la);
            Vec3 nb = b.scale(1.0 / lb);
            double cos = Mth.clamp(na.dot(nb), -1.0, 1.0);
            double ang = Math.acos(cos);
            Vec3 dir;
            if (ang < 1.0E-4) {
                dir = na;
            } else {
                double sa = Math.sin(ang);
                dir = na.scale(Math.sin((1.0 - t) * ang) / sa).add(nb.scale(Math.sin(t * ang) / sa));
            }

            return dir.scale(la + (lb - la) * t);
        } else {
            return a.lerp(b, t);
        }
    }

    private static void aimFoot(TripodRig.Leg l, Vec3 out, double dt) {
        if (!l.footAimed) {
            l.footAimed = true;
            l.footFwd = out;
        }

        if (l.limpP != null) {
            Vec3 along = l.joints[9].subtract(l.foot);
            along = along.lengthSqr() < 1.0E-4 ? UP : along.normalize();
            Vec3 want = along.add(UP.scale(0.25)).normalize();
            double k = l.limpStill ? 1.0 : 1.0 - Math.exp(-4.0 * dt);
            l.footUp = l.footUp.lerp(want, k).normalize();
            l.footOpen = l.footOpen + (0.45 - l.footOpen) * k;
            Vec3 f = l.footFwd.subtract(l.footUp.scale(l.footFwd.dot(l.footUp)));
            if (f.lengthSqr() > 1.0E-5) {
                l.footFwd = f.normalize();
            }
        } else if (l.raised) {
            Vec3 back = l.joints[9].subtract(l.foot);
            if (back.lengthSqr() > 1.0E-4) {
                l.footUp = l.footUp.lerp(back.normalize(), 1.0 - Math.exp(-3.0 * dt)).normalize();
            }

            l.footOpen = l.footOpen + (0.4 + 1.0 * l.gunArmed - l.footOpen) * (1.0 - Math.exp(-4.0 * dt));
        } else if (!l.swinging) {
            l.footUp = UP;
            l.footOpen = 1.0;
            l.footFwd = l.footFwd.subtract(UP.scale(l.footFwd.dot(UP))).normalize();
        } else {
            double raised = smoothstep(0.0, 0.2, l.t) * (1.0 - smoothstep(0.74, 0.96, l.t));
            Vec3 alongLeg = l.joints[9].subtract(l.foot);
            alongLeg = alongLeg.lengthSqr() < 1.0E-4 ? UP : alongLeg.normalize();
            Vec3 flat = new Vec3(l.to.x - l.from.x, 0.0, l.to.z - l.from.z);
            flat = flat.lengthSqr() < 1.0E-4 ? out : flat.normalize();
            Vec3 swingTilt = flat.scale(0.55 * Math.sin((Math.PI * 2) * l.t) * raised);
            l.footUp = UP.lerp(alongLeg, raised * 0.85).add(swingTilt).normalize();
            l.footOpen = 1.0 - 0.55 * raised;
            Vec3 f = l.footFwd.lerp(out, 1.0 - Math.exp(-1.6 * dt));
            f = f.subtract(l.footUp.scale(f.dot(l.footUp)));
            l.footFwd = f.lengthSqr() < 1.0E-5 ? l.footFwd : f.normalize();
        }
    }

    private static double smoothstep(double a, double b, double x) {
        return ease(Mth.clamp((x - a) / (b - a), 0.0, 1.0));
    }

    // Three belly sockets form a cradle below the feet. Never use the hostile grab or open the mouth.
    private void cradle(Vec3 feet, double reach) {
        this.grabbing = true;
        for (int c = 0; c < 3; c++) {
            double[] socket = Belly.socket(c);
            Vec3 root = hull.add(left.scale(socket[0])).add(up.scale(socket[1])).add(fwd.scale(socket[2]));
            double angle = c * Math.PI * 2 / 3;
            Vec3 side = left.scale(Math.cos(angle)).add(fwd.scale(Math.sin(angle)));
            Vec3 rim = feet.add(side.scale(0.62)).add(0, 0.12, 0);
            Vec3 control = root.lerp(rim, 0.54).add(side.scale(8)).add(0, -5, 0);
            for (int j = 0; j < 18; j++) {
                double u = j / 17.0;
                Vec3 rest = root.add(side.scale(2.5 * Math.sin(u * Math.PI))).add(0, -3.52 * j, 0);
                Vec3 carried = j < 16 ? bezier(root, control, rim, j / 15.0)
                    : rim.lerp(feet.add(0, 0.03, 0), (j - 15) * 0.5);
                Vec3 at = rest.lerp(carried, reach);
                tent[c][j] = tentPrev[c][j] = at;
            }
        }
    }

    private void grab(TripodEntity e, Entity victim, double t, float pt) {
        this.grabbing = true;
        Vec3 body = victim.getPosition(pt).add(0.0, victim.getBbHeight() * 0.5, 0.0);
        Vec3 feet = victim.getPosition(pt);

        for (int c = 0; c < 3; c++) {
            double[] s = Belly.socket(c);
            Vec3 root = this.hull.add(this.left.scale(s[0])).add(this.up.scale(s[1])).add(this.fwd.scale(s[2]));
            double around = c * Math.PI * 2.0 / 3.0;
            Vec3 side = new Vec3(Math.cos(around), 0.0, Math.sin(around));
            Vec3 end = feet.add(side.scale(0.5)).add(0.0, -0.9, 0.0);
            Vec3 bulge = root.lerp(end, 0.62).add(side.scale(11.0 + 2.0 * Math.sin(this.time * 0.8 + c))).add(0.0, -9.0, 0.0);
            double reach = ease(Mth.clamp((t - c * 0.3) / 2.4, 0.0, 1.0));
            double coil = ease(Mth.clamp((t - 3.0) / 1.0, 0.0, 1.0));

            for (int j = 0; j < 18; j++) {
                double f = j / 17.0;
                Vec3 along = bezier(root, bulge, end, Math.min(1.0, f / 0.7) * reach);
                if (f > 0.7 && coil > 0.0) {
                    double w = (f - 0.7) / 0.3;
                    double a = around + w * Math.PI * 2.2 + this.time * 0.4;
                    Vec3 wound = feet.add(Math.cos(a) * 0.5, -0.5 + w * 1.45, Math.sin(a) * 0.5);
                    along = along.lerp(wound, coil);
                }

                this.tent[c][j] = along;
                this.tentPrev[c][j] = along;
            }
        }
    }

    private void huntGun(int k, Entity who, double t, float pt, double dt) {
        TripodRig.HuntGun g = this.huntGuns[k];
        boolean on = who != null && t >= 0.8500000000000001 && t < 3.8;
        double was = g.arm;
        g.arm = Mth.clamp(g.arm + (on ? dt / 0.8 : -dt / 0.35), 0.0, 1.0);
        g.t = who == null ? -1.0 : t;
        Vec3[] chain = this.tent[HUNTERS[k]];
        int j = chain.length - 1;

        while (j > 0 && chain[j] == null) {
            j--;
        }

        if ((!(g.arm <= 0.0) || !(was <= 0.0)) && j >= 1 && chain[j - 1] != null) {
            g.joint = j;
            g.tip = chain[j];
            Vec3 along = chain[j].subtract(chain[j - 1]);
            along = along.lengthSqr() < 1.0E-8 ? new Vec3(0.0, -1.0, 0.0) : along.normalize();
            Vec3 want = who != null && t < 4.25 ? who.getPosition(pt).add(0.0, who.getBbHeight() * 0.55, 0.0).subtract(g.tip).normalize() : along;
            g.dir = g.dir == null ? along : g.dir.lerp(want, k(dt, 12.0)).normalize();
            Vec3 level = g.dir.cross(UP);
            Vec3 side = level.lengthSqr() < 0.0025 ? (g.side == null ? this.left : g.side) : level.normalize();
            side = side.subtract(g.dir.scale(side.dot(g.dir)));
            g.side = side.lengthSqr() < 1.0E-5 ? this.left : side.normalize();
            double charge = who == null ? 0.0 : Mth.clamp((t - 3.15) / 0.3500000000000001, 0.0, 1.0);
            g.spin += dt * 26.0 * charge * charge;
        } else {
            g.tip = g.dir = g.side = null;
            g.spin = 0.0;
        }
    }

    private void feed(Entity victim, int id, double t, float pt) {
        TripodRig.Hunter hn = this.feeder.hn;
        int c = 7;
        double[] s = Belly.socket(c);
        Vec3 root = this.hull.add(this.left.scale(s[0])).add(this.up.scale(s[1])).add(this.fwd.scale(s[2]));
        if (victim != null) {
            this.feeder.feet = victim.getPosition(pt);
            this.feeder.h = victim.getBbHeight();
            this.feeder.w = Math.max(0.35, (double)victim.getBbWidth());
        }

        Vec3 feet = this.feeder.feet;
        double h = this.feeder.h;
        double w = this.feeder.w;
        double dt = Math.min(this.lastDt, 0.05);
        Vec3 body = feet.add(0.0, h * 0.55, 0.0);
        if (hn.prey != id || t < hn.lastT - 0.5) {
            hn.prey = id;
            hn.trail.clear();

            for (int j = this.tent[c].length - 1; j >= 0; j--) {
                if (this.tent[c][j] != null) {
                    hn.trail.add(this.tent[c][j]);
                }
            }

            if (hn.trail.isEmpty()) {
                hn.trail.add(root.add(0.0, -2.0, 0.0));
            }

            hn.head = hn.trail.get(0);
            hn.vel = Vec3.ZERO;
            hn.held = 0;
            hn.heldAt.clear();
        }

        hn.lastT = t;
        boolean steered = true;
        Vec3 want;
        double stiff;
        double weave;
        double keep;
        double pull;
        double ramp;
        if (t < 1.4) {
            want = t < 0.84 ? body.add(0.0, -4.5, 0.0) : body;
            stiff = 4.0 + 4.0 * t;
            weave = 1.4;
            keep = 5.0;
            pull = 5.0;
            ramp = 10.0;
        } else if (t < 1.9) {
            double u = (t - 1.4) / 0.5;
            if (hn.held == 0) {
                hn.wrap0 = Math.atan2(hn.head.z - feet.z, hn.head.x - feet.x);
            }

            double a = hn.wrap0 + u * Math.PI * 2.0 * 2.1;
            double rr = w * 0.62 + 0.18;
            Vec3 off = new Vec3(Math.cos(a) * rr, h * (0.25 + 0.6 * u), Math.sin(a) * rr);
            hn.head = feet.add(off);
            hn.vel = Vec3.ZERO;
            steered = false;
            want = hn.head;
            stiff = 0.0;
            weave = 0.0;
            if (hn.trail.isEmpty() || hn.trail.get(0).distanceTo(hn.head) >= 0.45) {
                hn.trail.add(0, hn.head);
                hn.heldAt.add(0, off);
                hn.held++;
            }

            keep = 3.0;
            pull = 7.0;
            ramp = 5.0;
        } else if (t < 5.0) {
            steered = false;
            want = hn.head;
            stiff = 0.0;
            weave = 0.0;
            keep = 0.5;
            pull = 20.0;
            ramp = 4.0;
        } else {
            hn.held = 0;
            hn.heldAt.clear();
            double ux = Mth.clamp((t - 5.0) / 1.5, 0.0, 1.0);
            want = root.add(0.0, -10.0 - 6.0 * (1.0 - ux), 0.0);
            stiff = 5.0;
            weave = 0.5 * (1.0 - ux);
            keep = 0.0;
            pull = 5.0;
            ramp = 14.0;
        }

        this.snake(hn, c, 5, root, feet, dt, steered, want, stiff, weave, keep, pull, ramp);
    }

    private void hunt(int k, int c, Entity victim, double t, float pt) {
        TripodRig.Hunter hn = this.hunters[k] == null ? (this.hunters[k] = new TripodRig.Hunter()) : this.hunters[k];
        double[] s = Belly.socket(c);
        Vec3 root = this.hull.add(this.left.scale(s[0])).add(this.up.scale(s[1])).add(this.fwd.scale(s[2]));
        Vec3 feet = victim.getPosition(pt);
        double h = victim.getBbHeight();
        double w = Math.max(0.35, (double)victim.getBbWidth());
        Vec3 body = feet.add(0.0, h * 0.55, 0.0);
        double dt = Math.min(this.lastDt, 0.05);
        if (hn.prey != victim.getId() || t < hn.lastT - 0.5) {
            hn.prey = victim.getId();
            hn.trail.clear();

            for (int j = this.tent[c].length - 1; j >= 0; j--) {
                if (this.tent[c][j] != null) {
                    hn.trail.add(this.tent[c][j]);
                }
            }

            if (hn.trail.isEmpty()) {
                hn.trail.add(root.add(0.0, -2.0, 0.0));
            }

            hn.head = hn.trail.get(0);
            hn.vel = Vec3.ZERO;
            hn.held = 0;
            hn.heldAt.clear();
            hn.reared = hn.struck = null;
            hn.around = Harvest.startAngle(k);
            hn.beaten = false;
        }

        if (t >= 7.3 && hn.lastT >= 0.0 && hn.lastT < 4.35 && !hn.beaten) {
            hn.beaten = true;
            hn.held = 0;
            hn.heldAt.clear();
            Vec3 off = hn.head.subtract(body).multiply(1.0, 0.0, 1.0);
            off = off.lengthSqr() < 1.0E-4 ? this.left : off.normalize();
            hn.vel = off.scale(26.0).add(0.0, 12.0, 0.0);
        }

        hn.lastT = t;
        if (t > 0.6 && t < 4.25) {
            hn.around = Harvest.turn(hn.around, Harvest.facing(victim.getYRot()), dt);
        }

        boolean steered = true;
        Vec3 want;
        double stiff;
        double weave;
        if (t < 1.6) {
            want = Harvest.watch(victim, feet, hn.around, t).add(0.0, 5.0 * Mth.clamp(1.0 - t / 1.3, 0.0, 1.0), 0.0);
            stiff = 3.2 + 3.6 * t;
            weave = 2.4 * Mth.clamp((1.6 - t) / 0.6, 0.1, 1.0);
        } else if (t < 3.8) {
            want = Harvest.watch(victim, feet, hn.around, t);
            stiff = 10.0;
            weave = 0.1;
        } else if (t < 4.05) {
            Vec3 at = Harvest.watch(victim, feet, hn.around, t);
            Vec3 away = at.subtract(body).multiply(1.0, 0.0, 1.0);
            away = away.lengthSqr() < 1.0E-4 ? this.left : away.normalize();
            want = at.add(away.scale(2.6)).add(0.0, 3.4, 0.0);
            stiff = 16.0;
            weave = 0.2;
            hn.reared = hn.head;
        } else if (t < 4.25) {
            if (hn.reared == null) {
                hn.reared = hn.head;
            }

            double u = (t - 4.05) / 0.20000000000000018;
            hn.head = hn.reared.lerp(body, u * u);
            hn.vel = Vec3.ZERO;
            steered = false;
            want = body;
            stiff = 0.0;
            weave = 0.0;
        } else if (t < 4.7) {
            double u = (t - 4.25) / 0.45;
            if (hn.held == 0) {
                hn.wrap0 = Math.atan2(hn.head.z - feet.z, hn.head.x - feet.x);
            }

            double a = hn.wrap0 + u * Math.PI * 2.0 * 2.1;
            double rr = w * 0.62 + 0.18;
            Vec3 off = new Vec3(Math.cos(a) * rr, h * (0.25 + 0.6 * u), Math.sin(a) * rr);
            hn.head = feet.add(off);
            hn.vel = Vec3.ZERO;
            steered = false;
            want = hn.head;
            stiff = 0.0;
            weave = 0.0;
            if (hn.trail.isEmpty() || hn.trail.get(0).distanceTo(hn.head) >= 0.45) {
                hn.trail.add(0, hn.head);
                hn.heldAt.add(0, off);
                hn.held++;
            }
        } else if (t < 7.3) {
            steered = false;
            want = hn.head;
            stiff = 0.0;
            weave = 0.0;
        } else {
            hn.held = 0;
            hn.heldAt.clear();
            double ux = Mth.clamp((t - 7.3) / 1.1000000000000005, 0.0, 1.0);
            want = root.add(0.0, -10.0 - 8.0 * (1.0 - ux), 0.0);
            stiff = 5.0;
            weave = (hn.beaten ? 3.5 : 0.6) * (1.0 - ux);
        }

        boolean letGo = t >= 7.3;
        boolean hauling = !letGo && t >= 4.7;
        double haul = hauling ? Mth.clamp((t - 4.25 - 0.45) / 0.3, 0.0, 1.0) : 0.0;
        boolean atPrey = t >= 1.1199999999999999;
        double keep = letGo ? 0.0 : (hauling ? Mth.lerp(haul, 3.5, 0.5) : (atPrey ? 3.5 : 8.0));
        double pull = letGo ? 5.0 : (hauling ? Mth.lerp(haul, 7.0, 22.0) : (atPrey ? 7.0 : 4.0));
        double ramp = !atPrey && !hauling ? 14.0 : 5.0;
        this.snake(hn, c, k, root, feet, dt, steered, want, stiff, weave, keep, pull, ramp);
        double bent = ease(this.huntGuns[k].arm);
        if (bent > 0.001 && this.huntGuns[k].dir != null) {
            Vec3[] out = this.tent[c];
            int n = out.length;
            int from = n - 1;
            double len = 0.0;

            while (from > 1 && len < 4.5) {
                len += out[from].distanceTo(out[--from]);
            }

            Vec3 tip = out[n - 1];
            Vec3 behind = tip.subtract(this.huntGuns[k].dir.scale(2.4));
            Vec3 start = out[from];

            for (int jx = from + 1; jx < n - 1; jx++) {
                out[jx] = out[jx].lerp(bezier(start, behind, tip, (double)(jx - from) / (n - 1 - from)), bent);
                this.tentPrev[c][jx] = out[jx];
            }
        }
    }

    private void snake(
        TripodRig.Hunter hn,
        int c,
        int k,
        Vec3 root,
        Vec3 feet,
        double dt,
        boolean steered,
        Vec3 want,
        double stiff,
        double weave,
        double keep,
        double pull,
        double ramp
    ) {
        for (int i = 0; i < hn.held && i < hn.trail.size(); i++) {
            hn.trail.set(i, feet.add(hn.heldAt.get(i)));
        }

        if (hn.held > 0) {
            hn.head = hn.trail.get(0);
        }

        if (steered) {
            Vec3 acc = want.subtract(hn.head).scale(stiff * stiff).subtract(hn.vel.scale(2.0 * stiff));
            hn.vel = hn.vel.add(acc.scale(dt));
            Vec3 step = hn.vel.scale(dt);
            double sp = hn.vel.length();
            if (sp > 0.5 && weave > 0.0) {
                Vec3 dir = hn.vel.scale(1.0 / sp);
                Vec3 across = dir.cross(UP);
                if (across.lengthSqr() < 1.0E-4) {
                    across = this.left;
                }

                across = across.normalize();
                double phase = this.time * (5.5 + Math.min(6.0, sp * 0.12)) + k * 1.9;
                step = step.add(across.scale(Math.cos(phase) * weave * dt * (2.5 + Math.min(8.0, sp * 0.35))));
            }

            hn.head = hn.head.add(step);
        }

        if (hn.held == 0) {
            if (!hn.trail.isEmpty() && !(hn.trail.get(0).distanceTo(hn.head) >= 0.45)) {
                hn.trail.set(0, hn.head);
            } else {
                hn.trail.add(0, hn.head);
            }
        }

        double total = 0.0;
        double[] from = new double[hn.trail.size()];

        for (int i = 1; i < hn.trail.size(); i++) {
            total += hn.trail.get(i).distanceTo(hn.trail.get(i - 1));
            from[i] = total;
        }

        int base = Math.max(0, Math.min(hn.held - 1, hn.trail.size() - 1));
        Vec3 end = hn.trail.get(base);
        double straight = end.distanceTo(root);

        for (int i = Math.max(1, base + 1); i < hn.trail.size(); i++) {
            double d = from[i] - from[base];
            double f = Mth.clamp((d - keep) / ramp, 0.0, 1.0);
            if (!(f <= 0.0)) {
                double along = Mth.clamp(d / Math.max(1.0, total - from[base]), 0.0, 1.0);
                Vec3 rest = end.lerp(root, along).add(0.0, -0.06 * straight * Math.sin(Math.PI * along), 0.0);
                hn.trail.set(i, hn.trail.get(i).lerp(rest, k(dt, pull * f)));
            }
        }

        hn.trail.set(hn.trail.size() - 1, root);
        resample(hn.trail, Math.max(0.45, 0.0), hn.held);
        double len = 0.0;

        for (int ix = 1; ix < hn.trail.size(); ix++) {
            len += hn.trail.get(ix).distanceTo(hn.trail.get(ix - 1));
        }

        Vec3[] out = this.tent[c];
        int n = out.length;
        double seg = len / (n - 1);
        double acc = 0.0;
        int ix = hn.trail.size() - 1;
        out[0] = root;

        for (int j = 1; j < n; j++) {
            double target;
            for (target = j * seg; ix > 0 && acc + hn.trail.get(ix - 1).distanceTo(hn.trail.get(ix)) < target; ix--) {
                acc += hn.trail.get(ix - 1).distanceTo(hn.trail.get(ix));
            }

            if (ix == 0) {
                out[j] = hn.trail.get(0);
            } else {
                Vec3 a = hn.trail.get(ix);
                Vec3 b = hn.trail.get(ix - 1);
                double l = a.distanceTo(b);
                out[j] = l < 1.0E-6 ? a : a.lerp(b, (target - acc) / l);
            }
        }

        for (int j = 0; j < n; j++) {
            this.tentPrev[c][j] = out[j];
        }
    }

    private static void resample(ArrayList<Vec3> trail, double step, int held) {
        if (trail.size() > 420) {
            ArrayList<Vec3> fewer = new ArrayList<>();

            for (int i = 0; i < trail.size(); i++) {
                if (i < held || i % 2 == 0 || i == trail.size() - 1) {
                    fewer.add(trail.get(i));
                }
            }

            trail.clear();
            trail.addAll(fewer);
        }

        for (int ix = trail.size() - 2; ix > Math.max(0, held); ix--) {
            if (trail.get(ix).distanceTo(trail.get(ix + 1)) < step * 0.5) {
                trail.remove(ix);
            }
        }
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, double u) {
        return a.scale((1.0 - u) * (1.0 - u)).add(b.scale(2.0 * u * (1.0 - u))).add(c.scale(u * u));
    }

    private double[] mood(int c) {
        if (this.tentMood == null) {
            this.tentMood = new double[12][];
            Random r = new Random(this.moodSeed);

            for (int i = 0; i < 12; i++) {
                double[] m = new double[]{
                    0.45 + 0.4 * r.nextDouble(),
                    1.2 + 0.9 * r.nextDouble(),
                    0.12 + 0.16 * r.nextDouble(),
                    r.nextDouble() * Math.PI * 2.0,
                    r.nextDouble() * Math.PI * 2.0,
                    r.nextDouble() * Math.PI * 2.0,
                    0.75 + 0.5 * r.nextDouble(),
                    0.28 + 0.3 * r.nextDouble(),
                    r.nextDouble() * Math.PI * 2.0,
                    0.3 + 0.35 * r.nextDouble(),
                    0.75 + 0.5 * r.nextDouble()
                };
                this.tentMood[i] = m;
            }
        }

        return this.tentMood[c];
    }

    private void scan(Entity who, double t, float pt, double dt) {
        int c = 5;
        int n = 12 + c * 7 % 6;
        double[] s = Belly.socket(c);
        Vec3 root = this.hull.add(this.left.scale(s[0])).add(this.up.scale(s[1])).add(this.fwd.scale(s[2]));
        if (this.tent[c][0] == null || this.tent[c][1] == null) {
            for (int j = 0; j < n; j++) {
                this.tent[c][j] = this.tentPrev[c][j] = root.add(0.0, -j * 3.5200000524520876, 0.0);
            }
        }

        Vec3 aim = who.getPosition(pt).add(0.0, who.getBbHeight() * 0.6, 0.0);
        Vec3 point = aim.subtract(root).normalize();
        Vec3 down = new Vec3(0.0, -1.0, 0.0);
        double over = 168.0 - t;
        double raise = ease(Mth.clamp(t / 24.0, 0.0, 1.0)) * ease(Mth.clamp(over / 15.0, 0.0, 1.0));
        Vec3 side = point.cross(down).lengthSqr() < 1.0E-4 ? this.left : point.cross(down).normalize();
        Vec3 p = root;
        double a = 1.0 - Math.exp(-dt * 9.0);
        this.tent[c][0] = root;

        for (int j = 1; j < n; j++) {
            double f = (double)j / (n - 1);
            double w = raise * Math.min(1.0, f * 2.2);
            Vec3 dir = down.scale(1.0 - w).add(point.scale(w));
            if (dir.lengthSqr() < 1.0E-4) {
                dir = point;
            }

            dir = dir.normalize().add(side.scale(0.025 * f * Math.sin(this.time * 17.0 + j * 0.9)));
            p = p.add(dir.normalize().scale(3.5200000524520876));
            this.tent[c][j] = this.tent[c][j].lerp(p, a);
            this.tentPrev[c][j] = this.tent[c][j];
        }

        for (int j = n; j < this.tent[c].length; j++) {
            this.tent[c][j] = null;
        }

        this.scanTip = this.tent[c][n - 1];
        this.scanDir = this.tent[c][n - 1].subtract(this.tent[c][n - 2]).normalize();
        this.scanT = t;
    }

    private void scanGun(Entity who, double t, float pt, double dt) {
        double was = this.scanArm;
        if (who != null && t >= 8.0 && t < 144.0) {
            this.scanArm = Math.max(this.scanArm, Mth.clamp((t - 8.0) / 34.0, 0.0, 1.0));
        } else {
            this.scanArm = Math.max(0.0, this.scanArm - dt / 1.05);
        }

        Vec3[] chain = this.tent[5];
        int j = chain.length - 1;

        while (j > 0 && chain[j] == null) {
            j--;
        }

        if ((!(this.scanArm <= 0.0) || !(was <= 0.0)) && j >= 1 && chain[j - 1] != null) {
            this.gunJoint = j;
            this.gunTip = chain[j];
            Vec3 along = chain[j].subtract(chain[j - 1]).normalize();
            Vec3 want = along;
            if (who != null && t < 144.0) {
                want = who.getPosition(pt).add(0.0, who.getBbHeight() * 0.55, 0.0).subtract(this.gunTip).normalize();
            }

            this.gunDir = this.gunDir == null ? along : this.gunDir.lerp(want, k(dt, 9.0)).normalize();
            Vec3 level = this.gunDir.cross(UP);
            double flat = level.length();
            Vec3 side = this.gunSide == null ? (flat < 0.05 ? this.left : level.scale(1.0 / flat)) : this.gunSide;
            if (flat > 0.05) {
                side = side.lerp(level.scale(1.0 / flat), k(dt, 6.0) * Math.min(1.0, flat));
            }

            side = side.subtract(this.gunDir.scale(side.dot(this.gunDir)));
            this.gunSide = side.lengthSqr() < 1.0E-5 ? this.left : side.normalize();
            double charge = who == null ? 0.0 : Mth.clamp((t - 104.0) / 16.0, 0.0, 1.0);
            this.gunSpin += dt * 26.0 * charge * charge;
        } else {
            this.gunDir = this.gunTip = this.gunSide = null;
            this.gunSpin = 0.0;
        }
    }

    private void tentacles(double dt) {
        for (int c = 0; c < 12; c++) {
            double[] s = Belly.socket(c);
            Vec3 root = this.hull.add(this.left.scale(s[0])).add(this.up.scale(s[1])).add(this.fwd.scale(s[2]));
            if ((!this.grabbing || c >= 3) && !this.hunting[c]) {
                if (this.tent[c][0] == null || this.tent[c][0].distanceTo(root) > 12.0) {
                    for (int j = 0; j < 18; j++) {
                        this.tent[c][j] = this.tentPrev[c][j] = root.add(0.0, -j * 3.5200000524520876, 0.0);
                    }
                }

                this.tent[c][0] = root;
                int joints = c < 3 ? 18 : 12 + c * 7 % 6;

                for (int j = joints; j < this.tent[c].length; j++) {
                    this.tent[c][j] = null;
                }

                double[] m = this.mood(c);
                double amp = this.dead ? 0.0 : 4.6 * m[6] * (1.0 + 0.6 * this.tentExcite);
                double tw = this.time * m[7] * (1.0 + 0.5 * this.tentExcite) + m[8];
                double pulse = Math.pow(Math.max(0.0, Math.sin(tw)), 14.0);
                double twWay = m[8] + Math.floor(tw / (Math.PI * 2)) * 2.39996;

                for (int j = 1; j < joints; j++) {
                    Vec3 p = this.tent[c][j];
                    Vec3 v = p.subtract(this.tentPrev[c][j]).scale(0.93);
                    this.tentPrev[c][j] = p;
                    double lag = j * m[9];
                    double sx = Math.sin(this.time * m[0] + m[3] - lag)
                        + 0.45 * Math.sin(this.time * m[1] + m[4] - lag * 1.7)
                        + 0.7 * Math.sin(this.time * m[2] + m[5]);
                    double sz = Math.sin(this.time * m[0] * m[10] + m[4] - lag)
                        + 0.45 * Math.sin(this.time * m[1] * 1.13 + m[5] - lag * 1.7)
                        + 0.7 * Math.sin(this.time * m[2] * 1.37 + m[3]);
                    double kick = this.dead ? 0.0 : 16.0 * pulse * j / joints;
                    Vec3 acc = new Vec3(amp * sx + kick * Math.cos(twWay), -24.0, amp * sz + kick * Math.sin(twWay));
                    Vec3 sideways = this.left.scale(acc.x).add(this.fwd.scale(acc.z));
                    this.tent[c][j] = p.add(v).add(new Vec3(sideways.x, acc.y, sideways.z).scale(dt * dt));
                }

                for (int it = 0; it < 3; it++) {
                    for (int j = 1; j < joints; j++) {
                        Vec3 d = this.tent[c][j].subtract(this.tent[c][j - 1]);
                        double len = d.length();
                        if (len > 1.0E-4) {
                            this.tent[c][j] = this.tent[c][j - 1].add(d.scale(3.5200000524520876 / len));
                        }
                    }
                }

                if (this.dead) {
                    for (int jx = 1; jx < joints; jx++) {
                        Vec3 q = this.tent[c][jx];
                        double g = surfaceNear(this.deadLevel, q.x, q.y, q.z) + 0.3;
                        if (q.y < g && q.y > g - 1.0) {
                            this.tent[c][jx] = new Vec3(q.x, g, q.z);
                        }
                    }
                }
            }
        }
    }

    private static final class Feeder {
        final TripodRig.Hunter hn = new TripodRig.Hunter();
        Vec3 feet;
        double h = 1.0;
        double w = 0.6;
    }

    public static final class HuntGun {
        public double arm;
        public double armHeard;
        public double spin;
        public double heard = -1.0;
        public double t = -1.0;
        public Vec3 tip;
        public Vec3 dir;
        public Vec3 side;
        public int joint;
    }

    private static final class Hunter {
        int prey = -1;
        double lastT = -1.0;
        final ArrayList<Vec3> trail = new ArrayList<>();
        Vec3 head;
        Vec3 vel = Vec3.ZERO;
        Vec3 reared;
        Vec3 struck;
        int held;
        final ArrayList<Vec3> heldAt = new ArrayList<>();
        double wrap0;
        double around;
        boolean beaten;
    }

    public static final class Leg {
        public final Vec3[] joints = new Vec3[11];
        public Vec3 hip = Vec3.ZERO;
        public Vec3 foot = Vec3.ZERO;
        public Vec3 normal = new Vec3(0.0, 0.0, 1.0);
        public Vec3 footUp = TripodRig.UP;
        public Vec3 footFwd = new Vec3(0.0, 0.0, 1.0);
        public double footOpen = 1.0;
        boolean footAimed;
        boolean raised;
        Vec3 aimAt;
        double aimBlend;
        double aimTime;
        double recoil;
        public double gunArmed;
        public double gunCharge;
        public double gunShotAge = 99.0;
        public double gunArmedWas;
        public double gunChargeWas;
        public double gunSpin;
        Vec3 from = Vec3.ZERO;
        Vec3 to = Vec3.ZERO;
        Vec3 seen = Vec3.ZERO;
        double t = 1.0;
        double lift;
        double angle;
        double span = 2.3;
        boolean swinging;
        double[] limpP;
        double[] limpQ;
        double[] limpRest;
        double[] limpBend;
        Vec3 limpHip;
        boolean limpFresh;
        double limpAge;
        boolean limpStill;

        public boolean gunRaised() {
            return this.raised;
        }
    }
}
