package com.dadjo.tripode.crawler;

import com.dadjo.tripode.entity.TripodSafety;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.entity.TripodEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

final class Capture {
    static final int IMPACT_TICK = 4;
    static final int SCREAM_TICK = 46;
    static final int CARRY_FROM = 70;
    static final double CARRY_SECONDS = 3.5;
    private static final double CARRY_PACE = 0.55;
    private static final double ARRIVED = 16.0;
    private static final int HELD_UP_TICKS = 80;
    private static final int ALONE_TICKS = 300;
    private static final float IMPACT_DAMAGE = 4.0F;
    private static final float BLEED = 1.0F;
    private static final float KEEP_ALIVE = 2.0F;
    private static final int BLEED_EVERY = 60;
    private static final float STRUGGLE_STEP = 0.06F;
    private static final float DRAIN = 0.012F;
    private static final float RESCUE_DAMAGE = 8.0F;
    static final int STUNNED_TICKS = 50;
    private final CrawlerEntity mob;
    ServerPlayer victim;
    int age;
    int arrivedFor;
    int escapes;
    float gauge;
    float damageTaken;
    int heaves;
    private long lastHeave = -4611686018427387904L;

    Capture(CrawlerEntity mob) {
        this.mob = mob;
    }

    boolean active() {
        return this.victim != null;
    }

    void start(ServerPlayer v) {
        if (TripodSafety.protects(mob, v.getUUID())) return;
        this.victim = v;
        this.age = 0;
        this.arrivedFor = 0;
        this.gauge = 0.0F;
        this.damageTaken = 0.0F;
        v.stopRiding();
        this.mob.crawler.stop();
        this.mob.setCaptive(v.getId());
        this.mob.setStruggle(0.0F);
    }

    private TripodEntity tripod() {
        return this.mob.ownerId != null
                && this.mob.level() instanceof ServerLevel sl
                && sl.getEntity(this.mob.ownerId) instanceof TripodEntity t
                && t.isAlive()
                && !t.dying() && t.autonomous() && !t.friendly(victim)
            ? t
            : null;
    }

    boolean tick() {
        ServerPlayer v = this.victim;
        if (v != null && !TripodSafety.protects(mob, v.getUUID()) && v.isAlive() && !v.isRemoved() && !v.hasDisconnected()) {
            this.age++;
            if (this.age <= 4 && !CrawlerMind.reaches(this.mob, v, this.mob.crawler.center())) {
                this.end();
                return false;
            } else {
                v.resetFallDistance();
                this.mob.getLookControl().setLookAt(v, 60.0F, 60.0F);
                ServerLevel sl = (ServerLevel)this.mob.level();
                if (this.age == 4) {
                    sl.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.HOSTILE, 1.6F, 0.55F);
                    sl.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.2F, 0.75F);
                    this.hurt(v, 4.0F);
                }

                if (this.age >= 4) {
                    Aloft.hold(v);
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 8, false, false));
                    v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 3, false, false));
                }

                if (this.age == 46) {
                    sl.playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(), (SoundEvent)Tripode.SCREAM.get(), SoundSource.HOSTILE, 8.0F, 1.0F);
                }

                if (this.age > 4) {
                    this.gauge = Math.max(0.0F, this.gauge - 0.012F);
                    this.mob.setStruggle(this.gauge);
                }

                if (this.age < 70) {
                    this.mob.crawler.stop();
                    return true;
                } else {
                    if (this.age % 60 == 0) {
                        this.hurt(v, 1.0F);
                    }

                    TripodEntity tripod = this.tripod();
                    if (tripod != null) {
                        tripod.brain.monsterBrings(this.mob);
                        Vec3 under = tripod.position();
                        double across = Math.hypot(under.x - this.mob.getX(), under.z - this.mob.getZ());
                        if (across > 16.0 && this.arrivedFor == 0) {
                            this.mob.crawler.moveTo(new Vec3(under.x, this.mob.getY() + 0.5, under.z), 0.55, 14.0);
                            return true;
                        } else {
                            this.mob.crawler.stop();
                            if (this.arrivedFor++ == 0) {
                                tripod.brain.receive(v);
                                tripod.startGrab(v);
                            }

                            if (tripod.grabVictimId() == v.getId() && tripod.grabTime(0.0F) >= 4.0) {
                                this.victim = null;
                                this.mob.setCaptive(-1);
                                this.mob.setStruggle(0.0F);
                                this.mob.delivered();
                                return false;
                            } else if (this.arrivedFor > 400) {
                                this.release();
                                return false;
                            } else {
                                return true;
                            }
                        }
                    } else if (this.age > 370) {
                        this.release();
                        return false;
                    } else {
                        this.mob.crawler.stop();
                        return true;
                    }
                }
            }
        } else {
            this.end();
            return false;
        }
    }

    private void hurt(ServerPlayer v, float amount) {
        if (TripodSafety.protects(mob, v.getUUID())) return;
        float a = Math.min(amount, v.getHealth() - 2.0F);
        if (a > 0.0F) {
            v.hurt(this.mob.damageSources().mobAttack(this.mob), a);
        }
    }

    void struggle(ServerPlayer v) {
        if (v == this.victim && this.age > 4 && this.arrivedFor <= 0) {
            long now = this.mob.level().getGameTime();
            if (now != this.lastHeave) {
                this.lastHeave = now;
                this.heaves++;
                this.gauge = this.gauge + 0.06F / (1.0F + 0.5F * this.escapes);
                this.mob.setStruggle(Math.min(1.0F, this.gauge));
                if (this.gauge >= 1.0F) {
                    this.escapes++;
                    this.mob.level().playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.HOSTILE, 1.4F, 0.6F);
                    this.release();
                    this.mob.stunned(50);
                }
            }
        }
    }

    boolean hurtWhileCarrying(float amount) {
        if (this.victim == null) {
            return false;
        } else {
            this.damageTaken += amount;
            if (this.damageTaken < 8.0F) {
                return false;
            } else {
                this.release();
                return true;
            }
        }
    }

    void release() {
        ServerPlayer v = this.victim;
        this.end();
        if (v != null && !TripodSafety.protects(mob, v.getUUID()) && v.isAlive()) {
            v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1, false, true));
            v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 1, false, true));
        }
    }

    void end() {
        if (this.victim != null) {
            Aloft.release(this.victim);
        }

        this.victim = null;
        this.mob.setCaptive(-1);
        this.mob.setStruggle(0.0F);
    }
}
