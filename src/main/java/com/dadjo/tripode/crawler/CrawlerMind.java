package com.dadjo.tripode.crawler;

import com.dadjo.tripode.entity.TripodSafety;

import com.dadjo.tripode.entity.TripodEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.Tags.Blocks;

final class CrawlerMind {
    private static final double FEEL = 4.0;
    private static final double SENSE = 24.0;
    private static final int FRESH = 30;
    private static final double SNIFF = 10.0;
    private static final double ON_TRAIL = 3.5;
    private static final int TRAIL_AHEAD = 3;
    static final double REACH = 2.8;
    private static final double CLOSE = 7.0;
    private static final double CIRCLE = 3.2;
    private static final int ATTACK_COOLDOWN = 25;
    private static final int FADE_TICKS = 22;
    private static final int MAX_CIRCLING = 50;
    private static final int POUNCE_COOLDOWN = 60;
    private static final int DODGE_COOLDOWN = 45;
    private static final double MAX_LEAD = 40.0;
    private static final double CHARGE = 1.45;
    private static final float PIN_HEALTH = 8.0F;
    private static final int PIN_HITS = 3;
    private static final float RETREAT_BELOW = 0.4F;
    private static final int MAX_RETREATS = 2;
    private static final int RETREAT_TICKS = 160;
    private static final int FLANK_TICKS = 100;
    private static final int STALK_AFTER = 60;
    private static final int LOUD_AFTER = 100;
    private static final int SHRIEK_BEFORE_STRIKE = 9;
    private static final double SEEN_CONE = 0.55;
    private static final double SEEN_FROM = 64.0;
    private static final double CREEP = 0.45;
    private static final double CREEP_MOST = 0.85;
    private static final double TRAIL_QUIET = 0.7;
    private static final double BEHIND = 1.6;
    private static final int CALL_EVERY = 300;
    private static final int GIVE_UP = 3600;
    private static final int STALLED_BEFORE_BREAKING = 30;
    private static final double BREAK_REACH = 3.5;
    private static final double BREAK_FROM = 24.0;
    private final CrawlerEntity mob;
    CrawlerMind.Mode mode = CrawlerMind.Mode.SEARCH;
    Vec3 knownAt;
    Vec3 knownVelocity = Vec3.ZERO;
    long knownTick = -4611686018427387904L;
    String knownBy = "nothing";
    private long trailTick = -4611686018427387904L;
    private int deadBefore = Integer.MIN_VALUE;
    private Trails.Trail lastTrail;
    private Vec3 searchFrom;
    private Vec3 searchSpot;
    private int searchingFor;
    private int spotFor;
    private int modeT;
    private long retreatEnded = -4611686018427387904L;
    private int flank = 1;
    private int retreats;
    private int attackIn;
    private int fadeFor;
    private int circlingFor;
    private int pounceIn;
    private int dodgeIn;
    private int hitsLanded;
    private int stunnedFor;
    private BlockPos breaking;
    private int breakFor;
    private int unseenFor;
    private int loudFor;
    private int ambushIn;
    boolean quiet;
    private int walledFor;
    private static final double WALLED_FROM = 6.0;
    int dodges;
    int pounces;
    int blocksBroken;
    int modesSeen;
    int ambushes;

    CrawlerMind(CrawlerEntity mob) {
        this.mob = mob;
    }

    void guess(Vec3 at) {
        if (at != null) {
            this.searchFrom = at;
        }
    }

    private void know(Vec3 at, Vec3 velocity, String by, long now) {
        this.knownAt = at;
        this.knownVelocity = velocity;
        this.knownTick = now;
        this.knownBy = by;
    }

    boolean fresh(long now) {
        return now - this.knownTick <= 30L;
    }

    private void set(CrawlerMind.Mode next) {
        if (this.mode != next) {
            this.mode = next;
            this.modeT = 0;
            this.modesSeen = this.modesSeen | 1 << next.ordinal();
        }
    }

    boolean hasBeen(CrawlerMind.Mode m) {
        return (this.modesSeen & 1 << m.ordinal()) != 0;
    }

    void tick(ServerPlayer target) {
        if (TripodSafety.protects(mob, target.getUUID())) return;
        long now = this.mob.level().getGameTime();
        this.modeT++;
        if (this.attackIn > 0) {
            this.attackIn--;
        }

        if (this.pounceIn > 0) {
            this.pounceIn--;
        }

        if (this.dodgeIn > 0) {
            this.dodgeIn--;
        }

        Trails.Trail trail = Trails.of(target.getUUID());
        this.lastTrail = trail;
        Vec3 c = this.mob.crawler.center();
        this.sense(target, trail, c, now);
        Vec3 body = target.position().add(0.0, target.getBbHeight() / 2.0F, 0.0);
        double dist = c.distanceTo(body);
        if (dist > 6.0) {
            this.walledFor = Math.max(0, this.walledFor - 1);
        } else {
            this.walledFor = reaches(this.mob, target, c) ? 0 : this.walledFor + 1;
        }

        if (this.seenBy(target, c)) {
            this.unseenFor = 0;
        } else {
            this.unseenFor++;
        }

        if (this.loudFor > 0) {
            this.loudFor--;
        }

        this.quiet = this.unseenFor > 60 && this.loudFor <= 0 && target.getVehicle() == null && !this.mob.capture.active();
        if (this.ambushIn > 0) {
            this.mob.crawler.stop();
            this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (--this.ambushIn == 0) {
                this.mob.swing(InteractionHand.MAIN_HAND);
                if (dist < 3.4 && reaches(this.mob, target, c) && this.mob.doHurtTarget(target)) {
                    this.hitsLanded++;
                }

                this.attackIn = 25;
                this.fadeFor = 22;
            }
        } else if (this.mob.capture.active()) {
            this.set(CrawlerMind.Mode.CARRY);
            if (!this.mob.capture.tick() && this.mode == CrawlerMind.Mode.CARRY) {
                this.set(CrawlerMind.Mode.CHASE);
            }
        } else if (this.stunnedFor > 0) {
            this.stunnedFor--;
            this.mob.crawler.stop();
        } else if (this.mode == CrawlerMind.Mode.RETREAT) {
            this.retreat(target, c, now);
        } else if (this.mob.getHealth() < this.mob.getMaxHealth() * 0.4F && this.retreats < 2 && this.fresh(now) && dist < 12.0) {
            this.retreats++;
            this.flank = -this.flank;
            this.mob.cry();
            this.set(CrawlerMind.Mode.RETREAT);
        } else {
            if (this.fresh(now) && this.quiet) {
                this.set(CrawlerMind.Mode.STALK);
                this.stalk(target, c, dist);
            } else if (this.fresh(now)) {
                this.set(CrawlerMind.Mode.CHASE);
                this.chase(target, trail, c, dist, now);
            } else if (this.followTrail(trail, c, now)) {
                this.set(CrawlerMind.Mode.TRACK);
            } else {
                this.search(c, now);
            }

            this.breakThrough(target, c, dist);
        }
    }

    private void sense(ServerPlayer t, Trails.Trail trail, Vec3 c, long now) {
        Vec3 body = t.position().add(0.0, t.getBbHeight() / 2.0F, 0.0);
        double dist = c.distanceTo(body);
        if (dist < 4.0) {
            this.know(t.position(), trail.velocity, "contact", now);
        } else if (dist < 24.0 && this.mob.level().clip(new ClipContext(c, t.getEyePosition(), Block.COLLIDER, Fluid.NONE, this.mob)).getType() != Type.BLOCK) {
            this.know(t.position(), trail.velocity, "sight", now);
        } else if (trail.noiseTick >= now - 1L && trail.noiseAt != null && c.distanceTo(trail.noiseAt) <= trail.noiseRadius) {
            this.know(trail.noiseAt, trail.velocity, "hearing", now);
        } else if (this.mob.ownerId != null
            && this.mob.level() instanceof ServerLevel sl
            && sl.getEntity(this.mob.ownerId) instanceof TripodEntity tripod
            && !tripod.dying()
            && tripod.brain.watching(t.getUUID())) {
            this.know(t.position(), trail.velocity, "tripod", now);
        }

        if (this.knownTick == now && !trail.points.isEmpty()) {
            this.trailTick = trail.points.get(trail.points.size() - 1).tick();
        }
    }

    private boolean seenBy(ServerPlayer t, Vec3 c) {
        Vec3 eye = t.getEyePosition();
        Vec3 to = c.subtract(eye);
        double d = to.length();
        if (!(d > 64.0) && !(d < 0.001)) {
            return t.getViewVector(1.0F).dot(to.scale(1.0 / d)) < 0.55
                ? false
                : this.mob.level().clip(new ClipContext(eye, c, Block.COLLIDER, Fluid.NONE, t)).getType() != Type.BLOCK;
        } else {
            return d < 0.001;
        }
    }

    private void stalk(ServerPlayer t, Vec3 c, double dist) {
        this.searchingFor = 0;
        this.searchFrom = this.knownAt;
        this.mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
        Vec3 look = t.getViewVector(1.0F);
        Vec3 lookFlat = new Vec3(look.x, 0.0, look.z);
        lookFlat = lookFlat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : lookFlat.normalize();
        Vec3 at = this.knownAt;
        Vec3 toMe = new Vec3(c.x - at.x, 0.0, c.z - at.z);
        double flat = toMe.length();
        double facing = flat < 0.001 ? -1.0 : lookFlat.dot(toMe.scale(1.0 / flat));
        if (this.attackIn <= 0 && dist < 2.8 && facing < 0.3 && reaches(this.mob, t, c)) {
            this.mob.shriek();
            this.ambushIn = 9;
            this.loudFor = 100;
            this.unseenFor = 0;
            this.quiet = false;
            this.ambushes++;
            this.set(CrawlerMind.Mode.CHASE);
        } else {
            double base = this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
            double pace = Mth.clamp((this.knownVelocity.horizontalDistance() * 1.2 + 0.03) / Math.max(0.05, base), 0.45, 0.85);
            double mine = Math.atan2(toMe.z, toMe.x);
            double behind = Math.atan2(-lookFlat.z, -lookFlat.x);
            double turn = Math.atan2(Math.sin(behind - mine), Math.cos(behind - mine));
            Vec3 goal;
            if (Math.abs(turn) < 0.6) {
                goal = at.add(-lookFlat.x * 1.6, 0.5, -lookFlat.z * 1.6);
            } else {
                double r = Mth.clamp(flat, 4.0, 16.0);
                double a = mine + Math.signum(turn) * 0.7;
                goal = at.add(Math.cos(a) * r, 0.5, Math.sin(a) * r);
            }

            this.mob.crawler.moveTo(goal, pace, 0.5);
        }
    }

    private void chase(ServerPlayer t, Trails.Trail trail, Vec3 c, double dist, long now) {
        this.searchingFor = 0;
        this.searchFrom = this.knownAt;
        if (t.getVehicle() instanceof LivingEntity mount && !TripodSafety.protects(mob, mount.getUUID())) {
            Vec3 m = mount.position();
            double flat = Math.hypot(m.x - c.x, m.z - c.z);
            this.mob.crawler.moveTo(m.add(this.knownVelocity.scale(10.0)).add(0.0, 0.5, 0.0), 1.45, 0.5);
            if (!(flat < 3.5999999999999996) || this.attackIn > 0 || !reaches(this.mob, mount, c) && !reaches(this.mob, t, c)) {
                if (this.pounceIn <= 0 && flat > 3.0 && flat < 16.0) {
                    Vec3 to = m.add(this.knownVelocity.scale(flat / 1.6)).add(0.0, 0.6, 0.0).subtract(c);
                    this.leap(to.normalize().scale(Math.min(1.9, 0.5 + to.length() * 0.11)).add(0.0, 0.3, 0.0), 12);
                    this.pounceIn = 30;
                    this.pounces++;
                }
            } else {
                this.mob.swing(InteractionHand.MAIN_HAND);
                mount.hurt(this.mob.damageSources().mobAttack(this.mob), 8.0F);
                t.stopRiding();
                this.attackIn = 25;
                this.mob.cry();
            }
        } else if (!(dist < 7.0) || !this.knownBy.equals("contact") && !this.knownBy.equals("sight")) {
            double lead = Math.min(40.0, dist / this.speed());
            Vec3 aim = this.knownAt.add(this.knownVelocity.x * lead, 0.0, this.knownVelocity.z * lead);
            if (!this.roomAt(aim)) {
                aim = this.knownAt;
            }

            if (now - this.retreatEnded < 100L && dist > 8.0) {
                Vec3 away = new Vec3(c.x - this.knownAt.x, 0.0, c.z - this.knownAt.z);
                if (away.lengthSqr() > 0.001) {
                    Vec3 side = new Vec3(-away.z, 0.0, away.x).normalize().scale(this.flank * Math.min(10.0, dist * 0.6));
                    aim = aim.add(side);
                }
            }

            this.mob.crawler.moveTo(aim.add(0.0, 0.5, 0.0), 1.0, 1.0);
            this.mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
            double theirSpeed = this.knownVelocity.horizontalDistance();
            if (this.pounceIn <= 0 && dist > 4.0 && dist < 13.0 && this.knownBy.equals("sight") && theirSpeed > 0.15) {
                Vec3 to = this.knownAt.add(this.knownVelocity.scale(dist / 1.3)).add(0.0, 0.6, 0.0).subtract(c);
                this.leap(to.normalize().scale(Math.min(1.35, 0.45 + to.length() * 0.09)).add(0.0, 0.32, 0.0), 12);
                this.pounceIn = 60;
                this.pounces++;
            }
        } else {
            this.fight(t, c, dist);
        }
    }

    private double speed() {
        return Math.max(0.1, this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.0);
    }

    private boolean roomAt(Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.5, at.z);
        return this.mob.level().getBlockState(p).getCollisionShape(this.mob.level(), p).isEmpty();
    }

    private void fight(ServerPlayer t, Vec3 c, double dist) {
        this.mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
        Vec3 look = t.getViewVector(1.0F);
        Vec3 toMe = c.subtract(t.position());
        Vec3 lookFlat = new Vec3(look.x, 0.0, look.z);
        Vec3 toMeFlat = new Vec3(toMe.x, 0.0, toMe.z);
        double facing = !(lookFlat.lengthSqr() < 1.0E-4) && !(toMeFlat.lengthSqr() < 1.0E-4) ? lookFlat.normalize().dot(toMeFlat.normalize()) : 0.0;
        if (this.dodgeIn <= 0 && aimedAt(t, c)) {
            Vec3 side = new Vec3(-toMeFlat.z, 0.0, toMeFlat.x);
            side = side.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : side.normalize().scale(this.mob.getRandom().nextBoolean() ? 1.0 : -1.0);
            this.leap(side.scale(0.95).add(0.0, 0.34, 0.0), 10);
            this.dodgeIn = 45;
            this.dodges++;
        } else if (dist < 3.4 && !reaches(this.mob, t, c)) {
            this.mob.crawler.moveTo(t.position().add(0.0, 0.5, 0.0), 1.0, 0.3);
        } else if (!(dist < 2.8) || t.getAbilities().invulnerable || !(t.getHealth() <= 8.0F) && this.hitsLanded < 3) {
            if (this.fadeFor > 0) {
                this.fadeFor--;
                Vec3 away = toMeFlat.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : toMeFlat.normalize();
                this.mob.crawler.moveTo(t.position().add(away.scale(6.0)).add(0.0, 0.5, 0.0), 1.0, 1.0);
            } else if (this.attackIn > 0 || !(dist < 2.8) || !(facing < 0.3) && this.circlingFor <= 50) {
                if (facing > 0.3 && this.circlingFor <= 50) {
                    this.circlingFor++;
                    double mine = Math.atan2(toMeFlat.z, toMeFlat.x);
                    double behind = Math.atan2(-lookFlat.z, -lookFlat.x);
                    double turn = Math.atan2(Math.sin(behind - mine), Math.cos(behind - mine));
                    double a = mine + Math.signum(turn == 0.0 ? 1.0 : turn) * 0.9;
                    this.mob.crawler.moveTo(t.position().add(Math.cos(a) * 3.2, 0.5, Math.sin(a) * 3.2), 1.0, 0.6);
                } else {
                    this.mob.crawler.moveTo(t.position().add(0.0, 0.5, 0.0), 1.0, 1.2);
                }
            } else {
                this.mob.swing(InteractionHand.MAIN_HAND);
                if (this.mob.doHurtTarget(t)) {
                    this.hitsLanded++;
                }

                this.attackIn = 25;
                this.fadeFor = 22;
                this.circlingFor = 0;
                this.mob.voiceOnStrike();
            }
        } else {
            this.hitsLanded = 0;
            this.mob.cry();
            this.mob.capture.start(t);
            this.set(CrawlerMind.Mode.CARRY);
        }
    }

    static boolean reaches(CrawlerEntity mob, LivingEntity t, Vec3 c) {
        double h = t.getBbHeight();

        for (double up : new double[]{h * 0.9, h * 0.5, 0.15}) {
            Vec3 to = t.position().add(0.0, up, 0.0);
            if (mob.level().clip(new ClipContext(c, to, Block.COLLIDER, Fluid.NONE, mob)).getType() != Type.BLOCK) {
                return true;
            }
        }

        return false;
    }

    private static boolean aimedAt(ServerPlayer t, Vec3 c) {
        if (!t.isUsingItem()) {
            return false;
        } else {
            Item item = t.getUseItem().getItem();
            return !(item instanceof ProjectileWeaponItem) && !(item instanceof TridentItem)
                ? false
                : t.getViewVector(1.0F).dot(c.subtract(t.getEyePosition()).normalize()) > 0.95;
        }
    }

    private void leap(Vec3 velocity, int ticks) {
        this.mob.crawler.leapFree(velocity, ticks);
    }

    void stun(int ticks) {
        this.stunnedFor = ticks;
        this.set(CrawlerMind.Mode.CHASE);
    }

    void letGoHurt() {
        this.hitsLanded = 0;
        this.retreats = Math.min(this.retreats, 1);
        this.flank = -this.flank;
        this.set(CrawlerMind.Mode.RETREAT);
    }

    private void retreat(ServerPlayer t, Vec3 c, long now) {
        Vec3 away = new Vec3(c.x - t.getX(), 0.0, c.z - t.getZ());
        if (away.lengthSqr() < 0.001) {
            away = new Vec3(1.0, 0.0, 0.0);
        }

        this.mob.crawler.moveTo(c.add(away.normalize().scale(20.0)), 1.0, 2.0);
        if (this.modeT % 10 == 0) {
            this.mob.heal(1.0F);
        }

        boolean sensed = c.distanceTo(t.position()) < 24.0
            && this.mob.level().clip(new ClipContext(c, t.getEyePosition(), Block.COLLIDER, Fluid.NONE, this.mob)).getType() != Type.BLOCK;
        if (this.modeT > 160 || this.modeT > 60 && !sensed && c.distanceTo(t.position()) > 22.0) {
            this.retreatEnded = now;
            this.hitsLanded = 0;
            this.set(CrawlerMind.Mode.TRACK);
        }
    }

    private boolean followTrail(Trails.Trail trail, Vec3 c, long now) {
        List<Trails.Point> points = trail.points;
        if (points.isEmpty()) {
            return false;
        } else {
            int i = trail.indexOf(this.trailTick);
            if (i >= 0 && points.get(i).segment() < this.deadBefore) {
                i = -1;
            }

            if (i < 0) {
                for (int j = points.size() - 1; j >= 0; j--) {
                    if (points.get(j).segment() >= this.deadBefore && points.get(j).pos().distanceTo(c) < 10.0) {
                        i = j;
                        break;
                    }
                }

                if (i < 0) {
                    return false;
                }
            }

            int segment = points.get(i).segment();

            for (int jx = points.size() - 1; jx > i; jx--) {
                Trails.Point p = points.get(jx);
                if (p.segment() == segment && p.pos().distanceTo(c) < 3.5) {
                    i = jx;
                    break;
                }
            }

            this.trailTick = points.get(i).tick();
            int end = i;

            while (end + 1 < points.size() && points.get(end + 1).segment() == segment) {
                end++;
            }

            if (end == i && segment != trail.segment && points.get(i).pos().distanceTo(c) < 3.5) {
                this.searchFrom = points.get(i).pos();
                this.deadBefore = segment + 1;
                this.trailTick = -4611686018427387904L;
                return false;
            } else {
                Vec3 goal = points.get(Math.min(end, i + 3)).pos();
                this.mob.crawler.moveTo(goal.add(0.0, 0.5, 0.0), this.quiet ? 0.7 : 0.9, 1.2);
                this.searchingFor = 0;
                return true;
            }
        }
    }

    private void search(Vec3 c, long now) {
        this.set(CrawlerMind.Mode.SEARCH);
        this.searchingFor++;
        if (this.searchFrom == null) {
            this.searchFrom = this.knownAt != null ? this.knownAt : c;
        }

        if (this.searchSpot == null || ++this.spotFor > 100 || c.distanceTo(this.searchSpot) < 2.5) {
            double a = this.mob.getRandom().nextDouble() * Math.PI * 2.0;
            double r = 5.0 + this.mob.getRandom().nextDouble() * Math.min(26.0, 8.0 + this.searchingFor / 40.0);
            this.searchSpot = this.searchFrom.add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
            this.spotFor = 0;
        }

        this.mob.crawler.moveTo(this.searchSpot.add(0.0, 0.5, 0.0), 0.75, 2.0);
        if (this.searchingFor % 300 == 150) {
            if (!this.quiet) {
                this.mob.cry();
            }

            if (this.mob.ownerId != null
                && this.mob.level() instanceof ServerLevel sl
                && sl.getEntity(this.mob.ownerId) instanceof TripodEntity tripod
                && !tripod.dying()) {
                tripod.brain.monsterCalls(this.searchFrom);
            }
        }

        if (this.searchingFor > 3600) {
            this.mob.leave();
        }
    }

    private void breakThrough(ServerPlayer t, Vec3 c, double dist) {
        if (this.mob.level() instanceof ServerLevel sl
            && sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
            && (this.mob.crawler.stalledTicks() >= 30 || this.walledFor >= 30)
            && !(dist > 24.0)) {
            if (this.breaking == null || sl.getBlockState(this.breaking).isAir()) {
                BlockPos found = null;

                for (Vec3 to : new Vec3[]{t.getEyePosition(), t.position().add(0.0, 0.3, 0.0)}) {
                    Vec3 dir = to.subtract(c).normalize();
                    BlockHitResult hit = sl.clip(new ClipContext(c, c.add(dir.scale(3.5)), Block.COLLIDER, Fluid.NONE, this.mob));
                    if (hit.getType() == Type.BLOCK && soft(sl, hit.getBlockPos())) {
                        found = hit.getBlockPos();
                        break;
                    }
                }

                if (found == null) {
                    this.stopBreaking();
                    return;
                }

                this.breaking = found;
                this.breakFor = 0;
                this.loudFor = 100;
            }

            BlockState state = sl.getBlockState(this.breaking);
            int need = 8 + (int)(state.getDestroySpeed(sl, this.breaking) * 12.0F);
            this.breakFor++;
            sl.destroyBlockProgress(this.mob.getId(), this.breaking, Math.min(9, this.breakFor * 10 / need));
            if (this.breakFor % 8 == 1) {
                this.mob.swing(InteractionHand.MAIN_HAND);
                sl.playSound(null, this.breaking, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0F, 1.3F);
            }

            if (this.breakFor >= need) {
                sl.destroyBlockProgress(this.mob.getId(), this.breaking, -1);
                if (!TripodSafety.supports(mob, breaking)) sl.destroyBlock(this.breaking, true, this.mob);
                this.blocksBroken++;
                this.breaking = null;
            }
        } else {
            this.stopBreaking();
        }
    }

    private void stopBreaking() {
        if (this.breaking != null && this.mob.level() instanceof ServerLevel sl) {
            sl.destroyBlockProgress(this.mob.getId(), this.breaking, -1);
        }

        this.breaking = null;
    }

    static boolean soft(ServerLevel sl, BlockPos p) {
        BlockState s = sl.getBlockState(p);
        if (!s.isAir() && !s.hasBlockEntity()) {
            float hardness = s.getDestroySpeed(sl, p);
            return !(hardness < 0.0F) && !(hardness > 3.5F)
                ? s.is(BlockTags.MINEABLE_WITH_AXE)
                    || s.is(BlockTags.MINEABLE_WITH_SHOVEL)
                    || s.is(BlockTags.LEAVES)
                    || s.is(BlockTags.WOOL)
                    || s.is(BlockTags.DOORS)
                    || s.is(BlockTags.TRAPDOORS)
                    || s.is(Blocks.GLASS_BLOCKS)
                    || s.is(Blocks.GLASS_PANES)
                : false;
        } else {
            return false;
        }
    }

    String describe(long now) {
        String trail = this.lastTrail == null
            ? "no trail"
            : "trail "
                + this.lastTrail.points.size()
                + " pts seg "
                + this.lastTrail.segment
                + " here "
                + this.lastTrail.indexOf(this.trailTick)
                + " noise "
                + (now - this.lastTrail.noiseTick)
                + " ticks r"
                + Math.round(this.lastTrail.noiseRadius);
        return this.mode
            + " "
            + this.modeT
            + (this.quiet ? " quiet" : "")
            + " unseen "
            + this.unseenFor
            + " ambushes "
            + this.ambushes
            + " | "
            + trail
            + " | knows by "
            + this.knownBy
            + " "
            + (now - this.knownTick)
            + " ago | dodges "
            + this.dodges
            + " pounces "
            + this.pounces
            + " blocks "
            + this.blocksBroken
            + " | hits "
            + this.hitsLanded
            + " retreats "
            + this.retreats
            + " | "
            + this.mob.crawler.state();
    }

    static enum Mode {
        SEARCH,
        TRACK,
        CHASE,
        RETREAT,
        CARRY,
        STALK;
    }
}
