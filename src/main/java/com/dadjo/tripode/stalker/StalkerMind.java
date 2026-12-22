package com.dadjo.tripode.stalker;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.vision.Vision;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class StalkerMind {
    public static double wakeChance = 0.2;
    public static double wakeWhenHit = 0.55;
    public static final int MARKED_TICKS = 600;
    static final double WAKE_NEAR = 7.0;
    static final double WAKE_RESET = 20.0;
    private final Set<UUID> tried = new HashSet<>();
    static final double PATROL_SPEED = 0.075;
    static final double CHARGE_SPEED = 0.25;
    static final double SHAKEN_SPEED = 0.15;
    static final double SIGHT = 26.0;
    static final double SIGHT_CROUCHED = 11.0;
    static final double SIGHT_ANGLE = 70.0;
    static final double NEAR = 5.0;
    public static double koChance = 0.15;
    public static boolean testsSeeCreative;
    public int strikes;
    static final int SPOT_T = 12;
    static final int FLASH_T = 10;
    static final int CHARGE_MAX = 140;
    static final int STAGGER_T = 12;
    static final int KO_MIN = 120;
    static final int KO_MORE = 60;
    static final int REBOOT_T = 40;
    static final int RECOIL_T = 20;
    static final int FLASH_AGAIN = 240;
    private final StalkerEntity e;
    StalkerMind.State state = StalkerMind.State.PATROL;
    int stateT;
    int stateFor;
    double heading;
    double turnRate;
    double speed;
    private Vec3 waypoint;
    private Vec3 aim;
    private Vec3 lastSeen;
    private Player target;
    private Vec3 demoAim;
    private int lostFor;
    private int pauseFor;
    private int shakenFor;
    private int lastFlash = -10000;
    private int waypointFor;
    private double prevSpeed;
    private Vec3 prevPos;

    StalkerMind(StalkerEntity e) {
        this.e = e;
        this.heading = e.getYRot();
    }

    public double headingForTests() {
        return this.heading;
    }

    public StalkerMind.State state() {
        return this.state;
    }

    private void set(StalkerMind.State s, int lasts) {
        this.state = s;
        this.stateT = 0;
        this.stateFor = lasts;
        this.e.showState(s);
    }

    private void sound(SoundEvent s, float volume, float pitch) {
        this.e.level().playSound(null, this.e.getX(), this.e.getY() + 2.0, this.e.getZ(), s, SoundSource.HOSTILE, volume, pitch);
    }

    void tick(ServerLevel level) {
        RandomSource r = this.e.getRandom();
        this.stateT++;
        Vec3 pos = this.e.position();
        double moved = this.prevPos == null ? 0.0 : Math.hypot(pos.x - this.prevPos.x, pos.z - this.prevPos.z);
        this.prevPos = pos;
        if (this.target != null
            && (!this.target.isAlive() || this.target.isSpectator() || this.target.isCreative() && !testsSeeCreative || this.target.level() != level)) {
            this.target = null;
        }

        if (this.shakenFor > 0) {
            this.shakenFor--;
        }

        switch (this.state) {
            case PATROL:
                this.patrol(level, r);
                break;
            case SPOT:
                this.speed = 0.0;
                this.face(this.target, 25.0, r);
                if (this.stateT >= this.stateFor) {
                    if (this.target == null && this.demoAim == null) {
                        this.set(StalkerMind.State.PATROL, 0);
                    } else if (this.e.tickCount - this.lastFlash > 240) {
                        this.lastFlash = this.e.tickCount;
                        this.sound(SoundEvents.BEACON_ACTIVATE, 1.2F, 1.9F);
                        this.set(StalkerMind.State.FLASH, 10);
                    } else {
                        this.startCharge();
                    }
                }
                break;
            case FLASH:
                this.speed = 0.0;
                this.face(this.target, 25.0, r);
                if (this.stateT == 3 && this.target != null) {
                    this.blind(this.target);
                }

                if (this.stateT >= this.stateFor) {
                    if (this.target == null && this.demoAim == null) {
                        this.set(StalkerMind.State.PATROL, 0);
                    } else {
                        this.startCharge();
                    }
                }
                break;
            case CHARGE:
                this.charge(level, r, moved);
                break;
            case STAGGER:
                this.speed = Math.max(this.speed * 0.85, this.stateT < 4 ? 0.0 : 0.06);
                this.heading = this.heading + (r.nextDouble() - 0.5) * 7.0;
                if (this.stateT >= this.stateFor) {
                    if (this.target != null) {
                        if (this.sees(level, this.target)) {
                            this.aim = lead(this.target, 4);
                        }

                        this.set(StalkerMind.State.CHARGE, 140);
                    } else if (this.demoAim != null) {
                        this.set(StalkerMind.State.CHARGE, 140);
                    } else {
                        this.set(StalkerMind.State.PATROL, 0);
                    }
                }
                break;
            case KO:
                this.speed = 0.0;
                if (this.stateT >= this.stateFor) {
                    this.sound(SoundEvents.BEACON_ACTIVATE, 1.0F, 1.5F);
                    this.set(StalkerMind.State.REBOOT, 40);
                }
                break;
            case REBOOT:
                this.speed = 0.0;
                if (this.stateT == 20) {
                    this.heading = this.heading + (r.nextBoolean() ? 1 : -1) * (30.0 + r.nextDouble() * 40.0);
                }

                if (this.stateT >= this.stateFor) {
                    this.shakenFor = 100;
                    Player p = this.target != null && this.target.isAlive() ? this.target : this.look(level);
                    if (p != null) {
                        this.spot(p);
                    } else {
                        this.set(StalkerMind.State.PATROL, 0);
                    }
                }
                break;
            case RECOIL:
                this.face(this.target, 10.0, r);
                this.speed = -0.05;
                if (this.stateT >= this.stateFor) {
                    if (this.target != null && this.sees(level, this.target) && this.e.distanceTo(this.target) < 26.0) {
                        this.set(StalkerMind.State.SPOT, 6);
                    } else {
                        this.set(StalkerMind.State.PATROL, 0);
                    }
                }
                break;
            case WRECK:
                this.wreck(level, r);
        }

        this.prevSpeed = moved;
    }

    private void patrol(ServerLevel level, RandomSource r) {
        this.waypointFor--;
        if (this.waypoint == null || this.waypointFor <= 0 || this.horizontalDistance(this.waypoint) < 2.0) {
            double a = r.nextDouble() * Math.PI * 2.0;
            double d = 6.0 + r.nextDouble() * 10.0;
            this.waypoint = this.e.position().add(Math.cos(a) * d, 0.0, Math.sin(a) * d);
            this.waypointFor = 200;
        }

        double t = this.e.tickCount;
        double wobble = 28.0 * Math.sin(t * 0.045 + this.e.getId()) + 12.0 * Math.sin(t * 0.17 + this.e.getId() * 2.3);
        this.steer(this.bearing(this.waypoint) + wobble, 0.06, 0.82, 5.0);
        if (this.pauseFor > 0) {
            this.pauseFor--;
            this.speed = 0.0;
        } else {
            this.speed = 0.075 * (0.8 + 0.25 * Math.sin(t * 0.3));
            if (r.nextInt(90) == 0) {
                this.pauseFor = 8 + r.nextInt(22);
            }
        }

        if (r.nextInt(140) == 0) {
            this.heading = this.heading + (r.nextBoolean() ? 1 : -1) * (40.0 + r.nextDouble() * 50.0);
            this.turnRate = 0.0;
            this.sound((SoundEvent)Tripode.STALKER_TWITCH.get(), 0.9F, 0.9F + r.nextFloat() * 0.2F);
            level.broadcastEntityEvent(this.e, (byte)85);
        }

        if (this.e.horizontalCollision && this.pauseFor == 0) {
            this.heading = this.heading + (110.0 + r.nextDouble() * 140.0);
            this.turnRate = 0.0;
            this.waypoint = null;
        }

        double sweep = Math.toRadians(this.heading + 35.0 * Math.sin(t * 0.04));
        this.e.getLookControl().setLookAt(this.e.getX() - Math.sin(sweep) * 8.0, this.e.getY() + 0.6, this.e.getZ() + Math.cos(sweep) * 8.0, 8.0F, 30.0F);
        if (this.e.tickCount % 5 == 0) {
            Player p = this.look(level);
            if (p != null) {
                this.spot(p);
            }
        }
    }

    public void testWalkTo(Vec3 at) {
        this.waypoint = at;
        this.waypointFor = 100000;
    }

    public void spot(Player p) {
        this.target = p;
        this.lastSeen = p.position();
        this.lostFor = 0;
        this.sound((SoundEvent)Tripode.STALKER_SPOT.get(), 1.4F, 0.95F + this.e.getRandom().nextFloat() * 0.1F);
        this.set(StalkerMind.State.SPOT, 12);
    }

    public void demo(Vec3 at) {
        this.target = null;
        this.demoAim = at;
        this.set(StalkerMind.State.SPOT, 12);
    }

    void hurtBy(Player p) {
        if (this.state == StalkerMind.State.PATROL || this.state == StalkerMind.State.RECOIL) {
            this.spot(p);
        } else if (this.state == StalkerMind.State.WRECK && this.e.getRandom().nextDouble() < wakeWhenHit) {
            this.wake(p);
        }
    }

    public void makeWreck() {
        this.speed = 0.0;
        this.target = null;
        this.set(StalkerMind.State.WRECK, Integer.MAX_VALUE);
    }

    public boolean wrecked() {
        return this.state == StalkerMind.State.WRECK;
    }

    void searchedBy(Player p) {
        if (this.state == StalkerMind.State.WRECK && this.e.getRandom().nextDouble() < wakeChance) {
            this.wake(p);
        }
    }

    private void wreck(ServerLevel level, RandomSource r) {
        this.speed = 0.0;
        if (this.e.tickCount % 10 == 0) {
            this.tried.removeIf(id -> {
                Player px = level.getPlayerByUUID(id);
                return px == null || px.distanceTo(this.e) > 20.0;
            });

            for (Player p : level.players()) {
                if (!p.isSpectator()
                    && (!p.isCreative() || testsSeeCreative)
                    && p.isAlive()
                    && !Vision.seeing(p)
                    && !(p.distanceTo(this.e) > 7.0)
                    && this.tried.add(p.getUUID())
                    && r.nextDouble() < wakeChance) {
                    this.wake(p);
                    return;
                }
            }
        }
    }

    public void wakeForScenes() {
        this.wake(null);
    }

    void wake(Player p) {
        this.target = p;
        this.tried.clear();
        this.heading = this.e.getYRot();
        this.sound(SoundEvents.BEACON_ACTIVATE, 1.4F, 1.2F);
        this.sound(SoundEvents.ROOTED_DIRT_BREAK, 1.5F, 0.6F);
        this.set(StalkerMind.State.REBOOT, 65);
    }

    private void startCharge() {
        this.aim = this.target != null ? lead(this.target, 8) : this.demoAim;
        this.speed = 0.05;
        this.set(StalkerMind.State.CHARGE, 140);
    }

    private void charge(ServerLevel level, RandomSource r, double moved) {
        if (this.target == null && this.demoAim != null) {
            this.demoCharge(level, r);
        } else if (this.target == null) {
            this.set(StalkerMind.State.PATROL, 0);
        } else {
            boolean sees = this.sees(level, this.target);
            if (sees) {
                this.lastSeen = this.target.position();
                this.lostFor = 0;
            } else {
                this.lostFor++;
            }

            if (this.stateT % 12 == 0) {
                this.aim = sees ? lead(this.target, 6) : this.lastSeen;
            }

            if (this.aim != null && this.horizontalDistance(this.aim) < 1.5) {
                this.aim = sees ? this.target.position() : this.lastSeen;
            }

            double top = this.shakenFor > 0 ? 0.15 : 0.25;
            this.speed = Math.min(top, this.speed + 0.035);
            this.steer(this.bearing(this.aim) + (r.nextDouble() - 0.5) * 14.0, 0.11, 0.7, 5.5);
            this.e.getLookControl().setLookAt(this.target, 40.0F, 40.0F);
            if (this.horizontalDistance(this.target.position()) < 2.0 && Math.abs(this.target.getY() - this.e.getY()) < 2.5) {
                this.strike(level, this.target);
            } else if (this.e.horizontalCollision && this.prevSpeed > 0.17) {
                this.bonk(level, r);
            } else {
                if (this.lostFor > 60) {
                    this.waypoint = this.lastSeen;
                    this.waypointFor = 200;
                    this.set(StalkerMind.State.PATROL, 0);
                } else if (this.stateT >= this.stateFor) {
                    this.set(StalkerMind.State.RECOIL, 20);
                }
            }
        }
    }

    private void demoCharge(ServerLevel level, RandomSource r) {
        double top = this.shakenFor > 0 ? 0.15 : 0.25;
        this.speed = Math.min(top, this.speed + 0.035);
        this.steer(this.bearing(this.demoAim) + (r.nextDouble() - 0.5) * 14.0, 0.11, 0.7, 5.5);
        this.e.getLookControl().setLookAt(this.demoAim.x, this.demoAim.y + 1.0, this.demoAim.z, 40.0F, 40.0F);
        if (this.horizontalDistance(this.demoAim) < 2.0) {
            this.strikes++;
            level.broadcastEntityEvent(this.e, (byte)84);
            this.sound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.4F);
            this.demoAim = null;
            this.set(StalkerMind.State.RECOIL, 20);
        } else {
            if (this.e.horizontalCollision && this.prevSpeed > 0.17) {
                this.bonk(level, r);
            } else if (this.stateT >= this.stateFor) {
                this.set(StalkerMind.State.RECOIL, 20);
            }
        }
    }

    private void bonk(ServerLevel level, RandomSource r) {
        double h = Math.toRadians(this.heading);
        Vec3 run = new Vec3(-Math.sin(h), 0.0, Math.cos(h));
        AABB box = this.e.getBoundingBox().move(0.0, 0.1, 0.0);
        boolean bx = Math.abs(run.x) > 0.05 && !level.noCollision(this.e, box.move(Math.signum(run.x) * 0.2, 0.0, 0.0));
        boolean bz = Math.abs(run.z) > 0.05 && !level.noCollision(this.e, box.move(0.0, 0.0, Math.signum(run.z) * 0.2));
        Vec3 n = !bx && !bz ? run.scale(-1.0) : new Vec3(bx ? -Math.signum(run.x) : 0.0, 0.0, bz ? -Math.signum(run.z) : 0.0).normalize();
        double into = -run.dot(n);
        Vec3 along = run.add(n.scale(into));
        double pace = Mth.clamp(this.prevSpeed / 0.5, 0.3, 1.2);
        Vec3 off = n.scale(into * 0.5).add(along.scale(0.75));
        this.e.setDeltaMovement(off.scale(0.55 * pace).add(0.0, 0.1 + 0.14 * into, 0.0));
        this.e.hurtMarked = true;
        BlockPos front = BlockPos.containing(this.e.position().add(run.scale(0.9)).add(0.0, 0.8, 0.0));
        BlockState hitBlock = level.getBlockState(front);
        boolean wood = hitBlock.is(BlockTags.LOGS)
            || hitBlock.is(BlockTags.PLANKS)
            || hitBlock.is(BlockTags.LEAVES)
            || hitBlock.getSoundType() == SoundType.WOOD;
        float loud = (float)Mth.clamp((0.35 + 0.65 * into) * (0.6 + 0.4 * pace), 0.25, 1.3);
        this.sound(wood ? (SoundEvent)Tripode.STALKER_IMPACT_WOOD.get() : (SoundEvent)Tripode.STALKER_IMPACT.get(), loud, 0.92F + r.nextFloat() * 0.16F);
        double ko = koChance >= 1.0 ? 1.0 : koChance * Mth.clamp((into - 0.3) / 0.6, 0.0, 1.2);
        if (r.nextDouble() < ko) {
            this.speed = 0.0;
            this.sound(SoundEvents.BEACON_DEACTIVATE, 1.2F, 1.3F);
            this.set(StalkerMind.State.KO, 120 + r.nextInt(60));
        } else {
            if (along.length() > 0.35) {
                this.heading = Math.toDegrees(Math.atan2(-along.x, along.z));
            } else {
                this.heading = this.heading + (r.nextBoolean() ? 1 : -1) * (25.0 + r.nextDouble() * 25.0);
            }

            this.turnRate = 0.0;
            this.speed = into > 0.7 ? 0.0 : 0.08 * (1.0 - into);
            this.shakenFor = (int)(30.0 + 50.0 * into);
            this.set(StalkerMind.State.STAGGER, (int)Math.round(12.0 * (0.35 + 0.65 * into)));
        }
    }

    private void strike(ServerLevel level, Player p) {
        this.strikes++;
        level.broadcastEntityEvent(this.e, (byte)84);
        this.e.doHurtTarget(p);
        Vec3 push = p.position().subtract(this.e.position()).multiply(1.0, 0.0, 1.0).normalize();
        p.knockback(1.1, -push.x, -push.z);
        p.hurtMarked = true;
        p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160));
        if (p instanceof ServerPlayer sp) {
            for (TripodEntity t : level.getEntitiesOfClass(TripodEntity.class, this.e.getBoundingBox().inflate(250.0))) {
                if (!t.dying()) {
                    t.brain.notice(sp);
                }
            }

            TripodEntity nearest = null;

            for (TripodEntity tx : level.getEntitiesOfClass(TripodEntity.class, this.e.getBoundingBox().inflate(1024.0))) {
                if (!tx.dying() && (nearest == null || tx.distanceToSqr(sp) < nearest.distanceToSqr(sp))) {
                    nearest = tx;
                }
            }

            if (nearest != null) {
                nearest.brain.marked(sp, 600);
            }
        }

        this.sound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.4F);
        this.set(StalkerMind.State.RECOIL, 20);
    }

    private void blind(Player p) {
        Vec3 to = this.e.position().add(0.0, 2.0, 0.0).subtract(p.getEyePosition());
        double dist = to.length();
        double facing = p.getViewVector(1.0F).dot(to.normalize());
        if (dist < 24.0 && facing > Math.cos(Math.toRadians(40.0)) && this.sees((ServerLevel)this.e.level(), p)) {
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
        }
    }

    private Player look(ServerLevel level) {
        Player best = null;
        double bestD = 1.0E9;

        for (Player p : level.players()) {
            if (!p.isSpectator() && (!p.isCreative() || testsSeeCreative) && p.isAlive() && !p.isInvisible() && !Vision.seeing(p)) {
                double d = this.e.distanceTo(p);
                double range = p.isCrouching() ? 11.0 : 26.0;
                if (!(d > range) && !(d > bestD)) {
                    double off = Math.abs(Mth.wrapDegrees(this.bearing(p.position()) - this.e.getYHeadRot()));
                    if ((!(d > 5.0) || !(off > 70.0)) && this.sees(level, p)) {
                        best = p;
                        bestD = d;
                    }
                }
            }
        }

        return best;
    }

    private boolean sees(ServerLevel level, Player p) {
        Vec3 eye = this.e.position().add(0.0, 1.8, 0.0);
        return level.clip(new ClipContext(eye, p.getEyePosition(), Block.VISUAL, Fluid.NONE, this.e)).getType() != Type.BLOCK;
    }

    private static Vec3 lead(Player p, int ticks) {
        Vec3 v = p.getDeltaMovement();
        return p.position().add(v.x * ticks, 0.0, v.z * ticks);
    }

    private double bearing(Vec3 to) {
        return Math.toDegrees(Math.atan2(-(to.x - this.e.getX()), to.z - this.e.getZ()));
    }

    private double horizontalDistance(Vec3 to) {
        return Math.hypot(to.x - this.e.getX(), to.z - this.e.getZ());
    }

    private void steer(double want, double pull, double damp, double most) {
        double err = Mth.wrapDegrees(want - this.heading);
        this.turnRate = (this.turnRate + err * pull) * damp;
        this.heading = this.heading + Mth.clamp(this.turnRate, -most, most);
    }

    private void face(Player p, double most, RandomSource r) {
        if (p == null && this.demoAim != null) {
            this.steer(this.bearing(this.demoAim), 0.3, 0.5, most);
            this.e.getLookControl().setLookAt(this.demoAim.x, this.demoAim.y + 1.0, this.demoAim.z, 60.0F, 60.0F);
        } else if (p != null) {
            this.steer(this.bearing(p.position()), 0.3, 0.5, most);
            this.e.getLookControl().setLookAt(p, 60.0F, 60.0F);
        }
    }

    public static enum State {
        PATROL,
        SPOT,
        FLASH,
        CHARGE,
        STAGGER,
        KO,
        REBOOT,
        RECOIL,
        WRECK;
    }
}
