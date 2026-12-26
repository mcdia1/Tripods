package com.dadjo.tripode.entity;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.mech.MechEntity;
import com.dadjo.tripode.stalker.StalkerEntity;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class HeatRay {
    public static final int CHARGE = 40;
    public static final int FIRE = 90;
    public static final int COOL = 40;
    public static final double RANGE = 110.0;
    public static final double SWEEP = 11.0;
    public static final double PILOT_RANGE = 260.0;
    public static final Vec3[] ARM_AT = new Vec3[]{new Vec3(-4.0, -14.5, 4.25), new Vec3(4.0, -14.5, 4.25)};
    public static final int LINKS = 7;
    public static final double LINK = 3.75;
    public static final Vec3[] FIRST_ARM_AT = new Vec3[]{new Vec3(-10.2, 6.4, 5.0), new Vec3(10.2, 6.4, 5.0)};
    public static final double FIRST_ARM_LEN = 19.0;
    public static final double FIRST_MUZZLE = 2.6;
    public static final double FIRST_ARM_MODEL = 13.0;
    private static final int REST = 160;
    private static final int REST_MORE = 200;
    private static final int FIRST_REST = 300;
    private static final int FIRST_REST_MORE = 300;
    private static final int HUNT_REST = 60;
    private static final int HUNT_REST_MORE = 60;
    public int burnsFired;
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Ids.of("tripode", "heat_ray"));
    public static boolean forced;
    boolean inTests;
    private final boolean[] atMob = new boolean[2];
    private final TripodEntity e;
    private final long[] start = new long[]{-100000L, -100000L};
    private long sharedReady;
    private final long[] next = new long[]{0L, 0L};
    private final int[] target = new int[]{-1, -1};
    private final Vec3[] base = new Vec3[2];
    private final Vec3[] side = new Vec3[2];
    private final Vec3[] aim = new Vec3[2];
    private final boolean[] manual = new boolean[2];
    private static final double PILOT_SWEEP = SWEEP;
    private final Vec3[] miss = new Vec3[]{Vec3.ZERO, Vec3.ZERO};
    private static final double MISS_SIDE = 9.0;
    private static final double MISS_LOW = -0.5;
    private static final double MISS_HIGH = 3.0;
    private static final double FOLLOW_CHARGE = 0.08;
    private static final double FOLLOW_FIRE = 0.015;
    private static final double PICK_RANGE = 146.0;
    private static final double HIT_MARGIN = 0.25;
    private static final double FRONT_DOWN = RayLimits.DOWN;
    private static final double MOB_DOWN = Math.toRadians(68.0);
    private static final int LOOKS = 12;
    private static final ExplosionDamageCalculator SPARE_TRIPOD = new ExplosionDamageCalculator() {
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return !(entity instanceof TripodEntity)
                && !(entity instanceof TripodPart)
                && !(entity instanceof CrawlerEntity)
                && !(entity instanceof ProbeEntity);
        }
    };

    HeatRay(TripodEntity e) {
        this.e = e;
    }

    public static double reach() {
        return 42.00000062584877;
    }

    public static Vec3 shoulder(Vec3 hull, Vec3 fwd, Vec3 left, Vec3 up, int arm) {
        Vec3 m = FIRST_ARM_AT[arm];
        double s = 1.6F;
        return hull.add(left.scale(m.x * s)).add(up.scale(m.y * s)).add(fwd.scale(m.z * s));
    }

    public static Vec3 emitter(Vec3 shoulder, Vec3 at) {
        Vec3 d = at.subtract(shoulder);
        double out = 34.56000051498413;
        return d.lengthSqr() < 1.0E-4 ? shoulder : shoulder.add(d.normalize().scale(out));
    }

    private boolean hostile() {
        if (forced) {
            return true;
        } else {
            TripodBrain.State s = this.e.brain.state();
            return this.e.brain.inSight();
        }
    }

    void cancel() {
        for (int arm = 0; arm < 2; arm++) {
            start[arm] = -100000L;
            target[arm] = -1;
            atMob[arm] = manual[arm] = false;
            base[arm] = side[arm] = aim[arm] = null;
            miss[arm] = Vec3.ZERO;
            e.setRay(arm, -100000, Vec3.ZERO);
        }
    }

    void stopManual() {
        if (manual[0] || manual[1]) cancel();
    }

    void syncCooldowns() {
        e.syncShared(sharedReady);
        for (int i = 0; i < 2; i++) e.syncReady(i, next[i]);
    }

    void tick(ServerLevel sl) {
        if (e.standby()) return;
        if (this.e.awake() && !this.e.deploying()) {
            if (forced || this.inTests || !(sl.getServer() instanceof GameTestServer)) {
                long now = sl.getGameTime();
                Vec3 hull = this.e.hullCenter().add(0.0, this.e.bodyLift(), 0.0);
                Vec3 fwd = TripodEntity.forward(this.e.getYRot());
                Vec3 left = new Vec3(fwd.z, 0.0, -fwd.x);
                Vec3 up = new Vec3(0.0, 1.0, 0.0);

                LivingEntity priority = e.priority();
                if (priority != null && (TripodControl.close(e.linkDistance(priority)) || !TripodSafety.legal(e, priority))) {
                    if (target[0] >= 0 || target[1] >= 0) cancel();
                    return;
                }
                for (int arm = 0; arm < 2; arm++) {
                    long t = now - this.start[arm];
                    Vec3 sh = shoulder(hull, fwd, left, up, arm);
                    if (t >= 170L) {
                        if (priority != null) {
                            Vec3 center = middle(priority);
                            if (now >= next[arm] && now - start[1 - arm] >= RayLimits.SHARED
                                && sh.distanceToSqr(center) <= 290 * 290 && inFront(sh, fwd, center)
                                && sl.clip(new ClipContext(sh, center, Block.COLLIDER, Fluid.NONE, e)).getType() == Type.MISS) {
                                start[arm] = now;
                                manual[arm] = false;
                                atMob[arm] = true;
                                target[arm] = priority.getId();
                                miss[arm] = Vec3.ZERO;
                                aim[arm] = center;
                                side[arm] = null;
                                e.setRay(arm, (int)now, center);
                                chargeSound(sl, sh);
                            }
                            continue;
                        }
                        Vec3 burn = forced ? null : this.e.brain.burnAt();
                        boolean mobs = !this.hostile() && burn == null && this.e.brain.mayBurnMobs();
                        if (this.e.autonomous() && this.e.pilot() == null
                            && now >= this.next[arm]
                            && (this.hostile() || burn != null || mobs)
                            && now - this.start[1 - arm] >= (this.hostile() ? 40 : 170)) {
                            LivingEntity prey = this.hostile() ? this.pick(sl, sh, fwd, arm) : null;
                            this.atMob[arm] = false;
                            if (prey == null && burn == null) {
                                prey = this.pickMob(sl, sh, fwd);
                                this.atMob[arm] = prey != null;
                            }

                            if (prey == null) {
                                if (burn != null && inFront(sh, fwd, burn) && now - this.start[1 - arm] >= 170L) {
                                    this.start[arm] = now;
                                    this.manual[arm] = false;
                                    this.target[arm] = -1;
                                    this.miss[arm] = Vec3.ZERO;
                                    this.aim[arm] = burn;
                                    this.side[arm] = null;
                                    this.e.setRay(arm, (int)now, this.aim[arm]);
                                    this.e.brain.burned();
                                    this.burnsFired++;
                                    chargeSound(sl, sh);
                                } else {
                                    this.next[arm] = now + 20L;
                                }
                            } else {
                                this.start[arm] = now;
                                this.manual[arm] = false;
                                this.target[arm] = prey.getId();
                                Vec3 line = middle(prey).subtract(sh);
                                Vec3 across = new Vec3(-line.z, 0.0, line.x);
                                across = across.lengthSqr() < 1.0E-4 ? left : across.normalize();
                                RandomSource rnd = this.e.getRandom();
                                this.miss[arm] = across.scale((rnd.nextDouble() * 2.0 - 1.0) * 9.0).add(0.0, -0.5 + rnd.nextDouble() * 3.5, 0.0);
                                this.aim[arm] = middle(prey).add(this.miss[arm]);
                                this.side[arm] = null;
                                this.e.setRay(arm, (int)now, this.aim[arm]);
                                chargeSound(sl, sh);
                            }
                        }
                    } else {
                        Entity preyx = sl.getEntity(this.target[arm]);
                        if (preyx != null && e.friendly(preyx) || priority != null && preyx != priority) {
                            cancel();
                            return;
                        }
                        boolean there = preyx instanceof LivingEntity l && !e.friendly(l) && l.isAlive();
                        if (t < 40L) {
                            if (beatsAt(t)) {
                                sl.playSound(
                                    null,
                                    this.aim[arm].x,
                                    this.aim[arm].y,
                                    this.aim[arm].z,
                                    SoundEvents.WARDEN_HEARTBEAT,
                                    SoundSource.HOSTILE,
                                    3.5F,
                                    0.6F + 0.5F * (float)t / 40.0F
                                );
                            }

                            if (this.manual[arm]) {
                                Vec3 pt = this.e.pilotTarget();
                                if (pt != null) {
                                    this.aim[arm] = this.aim[arm].lerp(pilotAim(sh, fwd, pt), 0.3);
                                }
                                this.aim[arm] = pilotAim(sh, fwd, this.aim[arm]);
                                this.e.setRay(arm, (int)this.start[arm], this.aim[arm]);
                            } else {
                                if (there && inFront(sh, fwd, middle((LivingEntity)preyx), this.atMob[arm] ? MOB_DOWN : FRONT_DOWN)) {
                                    this.aim[arm] = this.aim[arm].lerp(middle((LivingEntity)preyx).add(this.miss[arm]), 0.08);
                                }

                                this.e.setRay(arm, (int)this.start[arm], this.aim[arm]);
                            }
                        } else if (t < 130L) {
                            if (this.side[arm] == null) {
                                this.base[arm] = this.aim[arm];
                                Vec3 to = this.base[arm].subtract(sh);
                                Vec3 across = new Vec3(-to.z, 0.0, to.x);
                                this.side[arm] = across.lengthSqr() < 1.0E-4 ? left : across.normalize().scale(this.e.getRandom().nextBoolean() ? 1.0 : -1.0);
                                sl.playSound(null, sh.x, sh.y, sh.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 7.0F, 1.4F);
                                sl.playSound(null, sh.x, sh.y, sh.z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 8.0F, 0.5F);
                            }

                            double u = (t - 40L) / 90.0;
                            if (this.manual[arm]) {
                                Vec3 pt = this.e.pilotTarget();
                                if (pt != null) {
                                    this.base[arm] = this.base[arm].lerp(pilotAim(sh, fwd, pt), 0.25);
                                }

                                this.base[arm] = pilotAim(sh, fwd, this.base[arm]);
                                // Keep the sweep lateral when the pilot turns during a shot.
                                Vec3 line = this.base[arm].subtract(sh);
                                Vec3 across = new Vec3(-line.z, 0, line.x);
                                if (across.lengthSqr() >= 1.0E-4) {
                                    this.side[arm] = across.normalize().scale(across.dot(this.side[arm]) < 0 ? -1 : 1);
                                }
                                this.aim[arm] = pilotAim(sh, fwd, this.base[arm].add(this.side[arm].scale(PILOT_SWEEP * Math.sin(u * Math.PI * 4.0))));
                                this.e.setRay(arm, (int)this.start[arm], this.aim[arm]);
                                this.fire(sl, sh, this.aim[arm], (int)t, PILOT_RANGE);
                            } else {
                                if (there && inFront(sh, fwd, middle((LivingEntity)preyx), this.atMob[arm] ? MOB_DOWN : FRONT_DOWN)) {
                                    this.base[arm] = this.base[arm].lerp(middle((LivingEntity)preyx).add(this.miss[arm]), priority == null ? 0.015 : 0.35);
                                }

                                this.aim[arm] = this.base[arm].add(this.side[arm].scale(11.0 * (2.0 * u - 1.0))).add(0.0, Math.sin(u * 9.0) * 1.2, 0.0);
                                this.e.setRay(arm, (int)this.start[arm], this.aim[arm]);
                                this.fire(sl, sh, this.aim[arm], (int)t, priority == null ? 154.0 : 300.0);
                            }
                        } else if (t == 169L) {
                            if (this.manual[arm]) {
                                this.manual[arm] = false;
                            } else if (!this.e.brain.after() && !this.atMob[arm]) {
                                this.next[arm] = now + (long)(300 + this.e.getRandom().nextInt(300)) * this.e.brain.dayFactor();
                            } else {
                                this.next[arm] = now + 60L + this.e.getRandom().nextInt(60);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void chargeSound(ServerLevel sl, Vec3 sh) {
        sl.playSound(null, sh.x, sh.y, sh.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 6.0F, 0.5F);
        sl.playSound(null, sh.x, sh.y, sh.z, SoundEvents.GUARDIAN_ATTACK, SoundSource.HOSTILE, 7.0F, 0.55F);
    }

    private static boolean beatsAt(long t) {
        long at = 4L;

        for (int k = 0; k < 12 && at <= t; k++) {
            if (at == t) {
                return true;
            }

            at += Math.max(3, 12 - k * 2);
        }

        return false;
    }

    public static boolean inFront(Vec3 sh, Vec3 fwd, Vec3 at) {
        return inFront(sh, fwd, at, FRONT_DOWN);
    }

    private static boolean inFront(Vec3 sh, Vec3 fwd, Vec3 at, double down) {
        Vec3 to = at.subtract(sh);
        return RayLimits.accepts(to.dot(fwd), to.x * fwd.z - to.z * fwd.x, to.y, down);
    }

    private static Vec3 pilotAim(Vec3 sh, Vec3 fwd, Vec3 target) {
        Vec3 to = target.subtract(sh);
        double scale = RayLimits.pilotScale(to.length());
        if (scale == 0) return sh.add(fwd.scale(RayLimits.MIN_AIM));
        return scale == 1 ? target : sh.add(to.scale(scale));
    }

    void pilotFire(ServerPlayer player, int arm) {
        if (arm < 0 || arm > 1 || !e.validPilot(player)) return;
        ServerLevel sl = player.serverLevel();
        long now = sl.getGameTime();
        if (!RayLimits.ready(now, start[arm], start[1 - arm], Math.max(next[arm], sharedReady))) {
            player.displayClientMessage(Component.translatable("tripode.pilot.cooling"), true);
            return;
        }
        Vec3 at = e.pilotTarget();
        Vec3 hull = e.hullCenter().add(0, e.bodyLift(), 0);
        Vec3 fwd = TripodEntity.forward(e.getYRot());
        Vec3 sh = shoulder(hull, fwd, new Vec3(fwd.z, 0, -fwd.x), new Vec3(0, 1, 0), arm);
        if (at == null) return;
        start[arm] = now;
        next[arm] = now + RayLimits.RELOAD;
        sharedReady = now + RayLimits.SHARED;
        e.syncShared(sharedReady);
        manual[arm] = true;
        atMob[arm] = false;
        target[arm] = -1;
        miss[arm] = Vec3.ZERO;
        aim[arm] = pilotAim(sh, fwd, at);
        side[arm] = null;
        e.setRay(arm, (int)now, aim[arm]);
        e.syncReady(arm, next[arm]);
        chargeSound(sl, sh);
    }

    public static double armPhase(long now, int rayStart) {
        long t = now - rayStart;
        if (t >= 170L || t < 0L) {
            return 0.0;
        } else if (t < 40L) {
            return Math.max(0.001, t / 40.0);
        } else {
            return t < 130L ? 1.0 + (t - 40L) / 90.0 : 2.0 + (t - 40L - 90L) / 40.0;
        }
    }

    private static Vec3 middle(LivingEntity l) {
        return l.position().add(0.0, l.getBbHeight() * 0.5, 0.0);
    }

    private LivingEntity pick(ServerLevel sl, Vec3 sh, Vec3 fwd, int arm) {
        int other = this.target[1 - arm];
        boolean otherBusy = sl.getGameTime() - this.start[1 - arm] < 130L;
        LivingEntity best = null;
        LivingEntity second = null;
        double bestScore = Double.MAX_VALUE;
        double secondScore = Double.MAX_VALUE;

        for (LivingEntity l : sl.getEntitiesOfClass(LivingEntity.class, new AABB(sh, sh).inflate(146.0), x -> this.fair(x) && this.wants(x))) {
            Vec3 at = middle(l);
            Vec3 to = at.subtract(sh);
            double d = to.length();
            if (!(d > 146.0) && !(d < 6.0) && inFront(sh, fwd, at)) {
                Vec3 em = emitter(sh, at);
                if (sl.clip(new ClipContext(em, l.getEyePosition(), Block.COLLIDER, Fluid.NONE, this.e)).getType() != Type.BLOCK) {
                    double score = d - (l instanceof Player ? 60 : 0);
                    if (otherBusy && l.getId() == other) {
                        if (score < secondScore) {
                            secondScore = score;
                            second = l;
                        }
                    } else if (score < bestScore) {
                        bestScore = score;
                        best = l;
                    }
                }
            }
        }

        return best != null ? best : second;
    }

    private boolean wants(LivingEntity l) {
        return !forced && !(l instanceof Player) && !(l instanceof AbstractVillager) ? l instanceof Mob && chosen(this.e.getUUID(), l.getUUID()) : true;
    }

    public static boolean chosen(UUID tripod, UUID mob) {
        long h = tripod.getMostSignificantBits() ^ Long.rotateLeft(mob.getMostSignificantBits(), 17) ^ mob.getLeastSignificantBits();
        h = (h ^ h >>> 33) * -49064778989728563L;
        h = (h ^ h >>> 33) * -4265267296055464877L;
        return (h ^ h >>> 33) >>> 62 == 0L;
    }

    private LivingEntity pickMob(ServerLevel sl, Vec3 sh, Vec3 fwd) {
        List<Mob> near = sl.getEntitiesOfClass(
            Mob.class,
            new AABB(sh, sh).inflate(154.0),
            mx -> {
                if (this.fair(mx) && this.wants(mx) && !mx.isInvisible() && !mx.isInvulnerable() && !mx.isUnderWater() && !this.e.harvest.holds(mx)) {
                    for (int k = 0; k < 4; k++) {
                        if (this.e.huntId(k) == mx.getId()) {
                            return false;
                        }
                    }

                    double d = middle(mx).distanceTo(sh);
                    return d <= 153.0
                        && Math.hypot(mx.getX() - sh.x, mx.getZ() - sh.z) <= 110.0
                        && d >= 6.0
                        && inFront(sh, fwd, middle(mx), MOB_DOWN)
                        && !this.e.brain.nearItsPrey(mx);
                } else {
                    return false;
                }
            }
        );
        near.sort(Comparator.<Mob, Boolean>comparing(mx -> !(mx instanceof AbstractVillager)).thenComparingDouble(mx -> mx.distanceToSqr(sh)));

        for (int i = 0; i < Math.min(12, near.size()); i++) {
            Mob m = near.get(i);
            if (sl.clip(new ClipContext(emitter(sh, middle(m)), m.getEyePosition(), Block.COLLIDER, Fluid.NONE, this.e)).getType() != Type.BLOCK) {
                return m;
            }
        }

        return null;
    }

    public Vec3 mobAt() {
        long now = this.e.level().getGameTime();

        for (int i = 0; i < 2; i++) {
            if (this.atMob[i] && now - this.start[i] < 130L) {
                return this.aim[i];
            }
        }

        return null;
    }

    private boolean fair(LivingEntity l) {
        if (e.friendly(l) || e.personal() && !TripodSafety.legal(e, l)) return false;
        if (l == e.priority()) return true;
        return l.isAlive()
                && !(l instanceof TripodEntity)
                && !(l instanceof CrawlerEntity)
                && !(l instanceof MechEntity)
                && !(l instanceof ProbeEntity)
                && !(l instanceof StalkerEntity)
            ? !(l instanceof Player p && (p.isCreative() || p.isSpectator()))
            : false;
    }

    private void fire(ServerLevel sl, Vec3 sh, Vec3 at, int t, double reach) {
        Vec3 em = emitter(sh, at);
        Vec3 dir = at.subtract(e.pilot() == null ? em : sh).normalize();
        if ((e.pilot() != null || e.priority() != null) && sl.clip(new ClipContext(sh, em, Block.COLLIDER, Fluid.NONE, e)).getType() == Type.BLOCK) {
            em = sh;
        }
        Vec3 far = em.add(dir.scale(reach));
        BlockHitResult hit = sl.clip(new ClipContext(em, far, Block.COLLIDER, Fluid.NONE, this.e));
        Vec3 end = hit.getType() == Type.BLOCK ? hit.getLocation() : far;

        for (LivingEntity l : sl.getEntitiesOfClass(LivingEntity.class, new AABB(em, end).inflate(1.5), this::fair)) {
            if (l.getBoundingBox().inflate(0.25).clip(em, end).isPresent()) {
                this.disintegrate(sl, l);
            }
        }

        if (t % 6 == 0) {
            sl.playSound(null, em.x, em.y, em.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 5.0F, 0.5F);
        }

        if (t % 12 == 0) {
            sl.playSound(null, em.x, em.y, em.z, SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 8.0F, 0.5F);
        }

        if (t % 10 == 5) {
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 4.0F, 0.5F);
        }

        if (hit.getType() == Type.BLOCK) {
            sl.sendParticles(ParticleTypes.FLAME, end.x, end.y, end.z, 6, 0.6, 0.6, 0.6, 0.05);
            if (t % 8 == 0 && Traces.on(sl)) {
                Traces.scorch(sl, end, this.e.getRandom(), e);
            }

            sl.sendParticles(ParticleTypes.LARGE_SMOKE, end.x, end.y, end.z, 3, 0.8, 0.8, 0.8, 0.03);
            if (t % 4 == 0) {
                sl.explode(this.e, null, SPARE_TRIPOD, end.x, end.y, end.z, 2.4F, !e.personal(), ExplosionInteraction.MOB);
                if (e.personal()) RayFire.ignite(sl, end, e);
            }
        }
    }

    private void disintegrate(ServerLevel sl, LivingEntity l) {
        Vec3 c = middle(l);
        double w = l.getBbWidth() * 0.5;
        double h = l.getBbHeight() * 0.5;
        sl.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.GRAY_CONCRETE_POWDER.defaultBlockState()), c.x, c.y, c.z, 90, w, h, w, 0.02);
        sl.sendParticles(ParticleTypes.ASH, c.x, c.y, c.z, 160, w + 0.4, h + 0.3, w + 0.4, 0.05);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 14, w, h, w, 0.04);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 2.0F, 0.6F);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.SAND_BREAK, SoundSource.HOSTILE, 2.0F, 0.5F);
        l.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false));
        l.hurt(new DamageSource(sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), this.e, this.e), Float.MAX_VALUE);
        if (!(l instanceof Player) && !l.isAlive()) {
            l.discard();
        }
    }
}
