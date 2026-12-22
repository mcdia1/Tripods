package com.dadjo.tripode.entity;

import com.dadjo.tripode.turret.ShellEntity;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent.Detonate;

@EventBusSubscriber(
    modid = "tripode"
)
public final class Shield {
    public static final Shield.Shape FIRST = new Shield.Shape(10.0, -13.3, 39.0, 49.0, 75.0);
    private static final RandomSource DICE = RandomSource.create();
    static final float BROKEN = 2.0F;
    static final float BACK = 3.0F;
    public static final int DOWN_MIN = 500;
    public static final int DOWN_MAX = 600;
    private static final Set<TripodEntity> WERE_DOWN = Collections.newSetFromMap(new WeakHashMap<>());
    static final double BOX = 29.0;
    static final double GRID = 20.0;
    private static final Map<Shield.Shape, List<Vec3>> BOXES = new ConcurrentHashMap<>();
    private static final Map<Entity, Vec3> FIRED_FROM = Collections.synchronizedMap(new WeakHashMap<>());
    static final float MOD_BOUNCE = 0.25F;
    private static final Method ON_HIT = onHitMethod();
    private static final Constructor<?> SBW_HIT = sbwHit();
    static final int STREAM_TICKS = 3;
    private static final Map<TripodEntity, long[]> LAST = new WeakHashMap<>();
    public static int blasts;

    private Shield() {
    }

    public static Shield.Shape shape(TripodEntity t) {
        return FIRST;
    }

    public static boolean has(TripodEntity t) {
        return owns(t) && !t.shieldDown() && !t.dying();
    }

    public static boolean owns(TripodEntity t) {
        return t.shieldEnabled();
    }

    public static void bringDown(ServerLevel sl, TripodEntity t, Vec3 at, Entity by) {
        if (has(t)) {
            Shield.Frame f = frame(t);
            Vec3 l = f.local(at);
            Vec3 on = l.lengthSqr() < 1.0E-6 ? new Vec3(0.0, -1.0, 0.0) : l.normalize();
            LAST.remove(t);
            strike(sl, t, f.world(on), on, 2.0F);
            t.setShieldDownUntil(sl.getGameTime() + 500L + DICE.nextInt(101));
            sl.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 2, 0.0, 0.0, 0.0, 0.0);
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);

            for (int k = 0; k < 90; k++) {
                Vec3 d = new Vec3(DICE.nextGaussian(), DICE.nextGaussian(), DICE.nextGaussian());
                if (!(d.lengthSqr() < 1.0E-6)) {
                    Vec3 p = f.world(d.normalize());
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 4, 0.8, 0.8, 0.8, 0.3);
                }
            }

            Vec3 c = f.c();
            sl.playSound(null, at.x, at.y, at.z, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 8.0F, 0.6F);
            sl.playSound(null, c.x, c.y, c.z, (SoundEvent)SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 6.0F, 1.4F);
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 12.0F, 0.5F);
            if (by instanceof Player p) {
                p.displayClientMessage(Component.translatable("tripode.bouclier.coupe"), true);
            }
        }
    }

    public static Vec3[] onBubbleForScenes(TripodEntity t, Vec3 local) {
        Shield.Frame f = frame(t);
        Vec3 l = local.normalize();
        return new Vec3[]{f.world(l), f.normal(l)};
    }

    public static void strikeForScenes(ServerLevel sl, TripodEntity t, Vec3 local, float strength) {
        LAST.remove(t);
        Vec3 l = local.normalize();
        strike(sl, t, frame(t).world(l), l, strength);
    }

    public static void backIn(TripodEntity t, int ticks) {
        if (t.shieldDown()) {
            t.setShieldDownUntil(t.level().getGameTime() + ticks);
        }
    }

    private static void comesBack(ServerLevel sl, TripodEntity t) {
        Shield.Frame f = frame(t);
        Vec3 c = f.c();
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 12.0F, 0.5F);
        LAST.remove(t);
        strike(sl, t, f.world(new Vec3(0.0, -1.0, 0.0)), new Vec3(0.0, -1.0, 0.0), 3.0F);
    }

    public static Shield.Frame frame(Vec3 hull, Vec3 fwd, Shield.Shape s) {
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        Vec3 f = new Vec3(fwd.x, 0.0, fwd.z).normalize();
        Vec3 left = up.cross(f);
        return new Shield.Frame(hull.add(0.0, s.cy, 0.0).add(f.scale(s.cz)), left, up, f, s);
    }

    static Shield.Frame frame(TripodEntity t) {
        return frame(t.hullCenter().add(0.0, t.bodyLift(), 0.0), TripodEntity.forward(t.getYRot()), shape(t));
    }

    static List<Vec3> boxes(Shield.Shape s) {
        return BOXES.computeIfAbsent(s, k -> {
            List<Vec3> out = new ArrayList<>();

            for (int x = -6; x <= 6; x++) {
                for (int y = -6; y <= 6; y++) {
                    for (int z = -8; z <= 8; z++) {
                        double r = Math.sqrt(Math.pow(x * 20.0 / k.ax, 2.0) + Math.pow(y * 20.0 / k.ay, 2.0) + Math.pow(z * 20.0 / k.az, 2.0));
                        if (r >= 0.55 && r <= 0.97) {
                            out.add(new Vec3(x * 20.0, y * 20.0, z * 20.0));
                        }
                    }
                }
            }

            return out;
        });
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Projectile p) {
            if (p.getOwner() instanceof Player pl) {
                FIRED_FROM.put(p, pl.getEyePosition());
            }
        }
    }

    static void shotBy(TripodEntity t, Entity direct, Entity by) {
        if (by == null && direct instanceof Projectile p) {
            by = p.getOwner();
        }

        if (t.autonomous() && by instanceof Player pl && !t.friendly(pl) && !pl.isSpectator()) {
            Vec3 from = direct == null ? null : FIRED_FROM.get(direct);
            t.brain.shotAt(from != null ? from : pl.getEyePosition());
        }
    }

    static void struckShield(TripodEntity t, TripodPart box, DamageSource source) {
        if (t.level() instanceof ServerLevel sl && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            Entity direct = source.getDirectEntity();
            Entity by = source.getEntity();
            if (direct != t && by != t) {
                shotBy(t, direct, by);
                Vec3 p = direct != null ? direct.position() : (by != null ? by.getEyePosition() : box.position());
                Shield.Frame f = frame(t);
                Vec3 on = struckWhere(t, f, direct, by, p);
                strike(sl, t, f.world(on), on, direct instanceof Projectile ? 0.75F : 0.5F);
            }
        }
    }

    static void tick(ServerLevel sl, TripodEntity t) {
        if (t.isAlive() && owns(t) && !t.dying()) {
            if (t.shieldDown()) {
                WERE_DOWN.add(t);
            } else {
                if (WERE_DOWN.remove(t)) {
                    comesBack(sl, t);
                }

                Shield.Frame f = frame(t);
                double reach = f.size() + 6.0;
                AABB box = new AABB(f.c.x - reach, f.c.y - reach, f.c.z - reach, f.c.x + reach, f.c.y + reach, f.c.z + reach);

                for (Projectile p : sl.getEntitiesOfClass(Projectile.class, box, x -> x.isAlive() && x.getOwner() != t && !t.friendly(x.getOwner()))) {
                    Vec3 v = p.getDeltaMovement();
                    if (!(v.lengthSqr() < 0.0025)) {
                        Vec3 prev = new Vec3(p.xo, p.yo, p.zo);
                        Vec3 now = p.position();
                        Vec3 next = now.add(v);
                        Vec3 hit = entry(f, prev, now);
                        if (hit == null) {
                            hit = entry(f, now, next);
                        }

                        if (hit != null) {
                            Vec3 l = f.local(hit).normalize();
                            Vec3 n = f.normal(l);
                            double speed = v.length();
                            shotBy(t, p, p.getOwner());
                            // Reflected shots can reach ground long after this shield unloads.
                            TripodSafety.inherit(t, p);
                            if (p instanceof ShellEntity shell) {
                                shell.burstOn(sl, t, hit);
                            } else if (t.standby()) {
                                // Standby shields absorb the shot without returning fire.
                                p.discard();
                                strike(sl, t, hit, l, 1.0F);
                            } else if (!vanilla(p) && DICE.nextFloat() >= 0.25F) {
                                impact(sl, t, p, hit.subtract(v.normalize().scale(0.3)), l);
                            } else if (!vanilla(p)
                                || !(p instanceof AbstractHurtingProjectile) && !(p instanceof FireworkRocketEntity) && !(p instanceof ShulkerBullet)) {
                                Vec3 out = v.subtract(n.scale(2.0 * v.dot(n))).scale(0.35);
                                p.setPos(hit.x + n.x * 0.6, hit.y + n.y * 0.6, hit.z + n.z * 0.6);
                                p.setDeltaMovement(out);
                                p.hurtMarked = true;
                                strike(sl, t, hit, l, (float)Mth.clamp(0.35 + speed / 3.5, 0.35, 1.0));
                            } else {
                                sl.sendParticles(ParticleTypes.FLASH, hit.x, hit.y, hit.z, 1, 0.0, 0.0, 0.0, 0.0);
                                sl.sendParticles(ParticleTypes.LARGE_SMOKE, hit.x, hit.y, hit.z, 8, 0.6, 0.6, 0.6, 0.02);
                                p.discard();
                                strike(sl, t, hit, l, 1.0F);
                            }
                        }
                    }
                }
            }
        }
    }

    static Vec3 struckWhere(TripodEntity t, Shield.Frame f, Entity direct, Entity by, Vec3 p) {
        Vec3 at = null;
        if (direct instanceof Projectile pr && pr.getDeltaMovement().lengthSqr() > 1.0E-4) {
            Vec3 v = pr.getDeltaMovement().normalize();
            at = crossing(f, pr.position(), v);
            if (at == null) {
                at = crossing(f, new Vec3(pr.xo, pr.yo, pr.zo), v);
            }
        } else if (by instanceof LivingEntity le && (direct == null || direct == le)) {
            at = aimedAt(t, f, le.getEyePosition(), le.getLookAngle());
        }

        Vec3 l = f.local(at != null ? at : p);
        return l.lengthSqr() < 1.0E-6 ? new Vec3(0.0, -1.0, 0.0) : l.normalize();
    }

    static Vec3 crossing(Shield.Frame f, Vec3 p, Vec3 dir) {
        Vec3 o = f.local(p);
        Vec3 d = f.local(p.add(dir)).subtract(o);
        double A = d.lengthSqr();
        double B = 2.0 * o.dot(d);
        double C = o.lengthSqr() - 1.0;
        double disc = B * B - 4.0 * A * C;
        return !(A < 1.0E-12) && !(disc < 0.0) ? p.add(dir.scale((-B - Math.sqrt(disc)) / (2.0 * A))) : null;
    }

    public static Vec3 entry(Shield.Frame f, Vec3 a, Vec3 b) {
        Vec3 la = f.local(a);
        Vec3 lb = f.local(b);
        Vec3 d = lb.subtract(la);
        double qa = d.dot(d);
        double qb = 2.0 * la.dot(d);
        double qc = la.dot(la) - 1.0;
        if (!(qc <= 0.0) && !(qa < 1.0E-12)) {
            double disc = qb * qb - 4.0 * qa * qc;
            if (disc < 0.0) {
                return null;
            } else {
                double s = (-qb - Math.sqrt(disc)) / (2.0 * qa);
                return s >= 0.0 && s <= 1.0 ? a.lerp(b, s) : null;
            }
        } else {
            return null;
        }
    }

    static boolean vanilla(Projectile p) {
        return "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(p.getType()).getNamespace());
    }

    private static Method onHitMethod() {
        for (String name : new String[]{"onHit", "m_6532_"}) {
            try {
                Method m = Projectile.class.getDeclaredMethod(name, HitResult.class);
                m.setAccessible(true);
                return m;
            } catch (RuntimeException | ReflectiveOperationException var5) {
            }
        }

        LogUtils.getLogger().warn("Tripode: can't reach Projectile.onHit; other mods' projectiles will only vanish on the shield");
        return null;
    }

    static void impact(ServerLevel sl, TripodEntity t, Projectile p, Vec3 at, Vec3 local) {
        int before = t.shieldHits();
        p.setPos(at.x, at.y, at.z);
        Entity target = t;
        double best = Double.MAX_VALUE;
        if (t.getParts() != null) {
            for (PartEntity<?> part : t.getParts()) {
                if (part instanceof TripodPart tp && tp.shield && tp.position().distanceToSqr(at) < best) {
                    best = tp.position().distanceToSqr(at);
                    target = tp;
                }
            }
        }

        Vec3 n = frame(t).normal(local);
        Direction side = Direction.getNearest((float)n.x, (float)n.y, (float)n.z);
        hit(p, new BlockHitResult(at, side, BlockPos.containing(at), false));
        if (p.isAlive()) {
            hit(p, entityHit(new EntityHitResult(target, at)));
        }

        if (p.isAlive()) {
            p.discard();
        }

        if (t.shieldHits() == before) {
            strike(sl, t, at, local, 1.0F);
        }
    }

    private static void hit(Projectile p, HitResult h) {
        if (ON_HIT != null) {
            try {
                ON_HIT.invoke(p, h);
            } catch (RuntimeException | ReflectiveOperationException var3) {
                LogUtils.getLogger().debug("Tripode: {} on the shield: {}", p.getType(), var3.toString());
            }
        }
    }

    private static Constructor<?> sbwHit() {
        try {
            return Class.forName("com.atsuishio.superbwarfare.world.phys.ExtendedEntityRayTraceResult").getConstructor(EntityHitResult.class);
        } catch (RuntimeException | LinkageError | ReflectiveOperationException var1) {
            return null;
        }
    }

    private static EntityHitResult entityHit(EntityHitResult plain) {
        if (SBW_HIT != null) {
            try {
                return (EntityHitResult)SBW_HIT.newInstance(plain);
            } catch (RuntimeException | ReflectiveOperationException var2) {
            }
        }

        return plain;
    }

    static void strike(ServerLevel sl, TripodEntity t, Vec3 at, Vec3 local, float strength) {
        long now = sl.getGameTime();
        long[] last = LAST.computeIfAbsent(t, k -> new long[]{-4611686018427387904L, 0L});
        if (now - last[0] >= 3L || !(strength < Float.intBitsToFloat((int)last[1]) + 0.3F)) {
            last[0] = now;
            last[1] = Float.floatToIntBits(strength);
            t.shieldHit(local, strength);
            strength = Math.min(1.0F, strength);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6 + (int)(strength * 10.0F), 0.5, 0.5, 0.5, 0.25);
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 4.0F + 4.0F * strength, 0.45F + 0.15F * DICE.nextFloat());
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 3.0F * strength, 0.5F + 0.1F * DICE.nextFloat());
        }
    }

    static void struck(TripodEntity t, DamageSource source) {
        if (t.level() instanceof ServerLevel sl && !source.is(DamageTypeTags.IS_EXPLOSION) && owns(t)) {
            Entity direct = source.getDirectEntity();
            Entity by = source.getEntity();
            if ((direct != null || by != null) && direct != t && by != t) {
                shotBy(t, direct, by);
                Shield.Frame f = frame(t);
                Vec3 p;
                if (direct instanceof Projectile) {
                    p = direct.position();
                } else if (!(by instanceof LivingEntity le && (direct == null || direct == le))) {
                    if (direct == null) {
                        return;
                    }

                    p = direct.position();
                } else {
                    p = aimedAt(t, f, le.getEyePosition(), le.getLookAngle());
                    if (p == null) {
                        return;
                    }
                }

                Vec3 l = f.local(p);
                if (l.length() <= 1.15 && !t.shieldDown()) {
                    Vec3 on = struckWhere(t, f, direct, by, p);
                    strike(sl, t, f.world(on), on, direct instanceof Projectile ? 0.6F : 0.5F);
                } else {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 8, 0.2, 0.2, 0.2, 0.15);
                    sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 5, 0.2, 0.2, 0.2, 0.2);
                    sl.playSound(null, p.x, p.y, p.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.35F, 1.6F + 0.2F * DICE.nextFloat());
                }
            }
        }
    }

    static Vec3 aimedAt(TripodEntity t, Shield.Frame f, Vec3 eye, Vec3 look) {
        double reach = 256.0;
        if (has(t)) {
            Vec3 o = f.local(eye);
            Vec3 dl = f.local(eye.add(look)).subtract(o);
            double A = dl.lengthSqr();
            double B = 2.0 * o.dot(dl);
            double C = o.lengthSqr() - 1.0;
            double disc = B * B - 4.0 * A * C;
            if (A > 1.0E-9 && disc >= 0.0) {
                double sq = Math.sqrt(disc);
                double d0 = (-B - sq) / (2.0 * A);
                double d1 = (-B + sq) / (2.0 * A);
                double d = C > 0.0 ? d0 : d1;
                if (d >= 0.0 && d <= reach) {
                    return eye.add(look.scale(d));
                }
            }
        }

        Vec3 end = eye.add(look.scale(reach));
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        List<AABB> boxes = new ArrayList<>();
        boxes.add(t.getBoundingBox());

        for (PartEntity<?> part : t.getParts()) {
            boxes.add(part.getBoundingBox());
        }

        for (AABB box : boxes) {
            Optional<Vec3> hit = box.clip(eye, end);
            if (hit.isPresent() && hit.get().distanceToSqr(eye) < bestD) {
                best = hit.get();
                bestD = best.distanceToSqr(eye);
            }
        }

        return best;
    }

    @SubscribeEvent
    public static void onDetonate(Detonate event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            blasts++;
            Vec3 var11 = event.getExplosion().center();

            for (TripodEntity t : sl.getEntitiesOfClass(TripodEntity.class, new AABB(var11, var11).inflate(90.0), Shield::has)) {
                Shield.Frame f = frame(t);
                Vec3 l = f.local(var11);
                Vec3 on = l.lengthSqr() < 1.0E-6 ? new Vec3(0.0, -1.0, 0.0) : l.normalize();
                Vec3 surface = f.world(on);
                double away = l.length() <= 1.0 ? 0.0 : surface.distanceTo(var11);
                if (!(away > 10.0)) {
                    strike(sl, t, surface, on, (float)Mth.clamp(1.0 - away / 10.0, 0.3, 1.0));
                    shotBy(t, event.getExplosion().getDirectSourceEntity(), event.getExplosion().getIndirectSourceEntity());
                }
            }
        }
    }

    public record Frame(Vec3 c, Vec3 left, Vec3 up, Vec3 fwd, Shield.Shape s) {
        public Vec3 local(Vec3 p) {
            Vec3 d = p.subtract(this.c);
            return new Vec3(d.dot(this.left) / this.s.ax, d.dot(this.up) / this.s.ay, d.dot(this.fwd) / this.s.az);
        }

        public Vec3 world(Vec3 l) {
            return this.c.add(this.left.scale(l.x * this.s.ax)).add(this.up.scale(l.y * this.s.ay)).add(this.fwd.scale(l.z * this.s.az));
        }

        public Vec3 normal(Vec3 l) {
            return this.left.scale(l.x / this.s.ax).add(this.up.scale(l.y / this.s.ay)).add(this.fwd.scale(l.z / this.s.az)).normalize();
        }

        public double size() {
            return Math.max(this.s.ax, Math.max(this.s.ay, this.s.az));
        }
    }

    public record Shape(double cy, double cz, double ax, double ay, double az) {
    }
}
