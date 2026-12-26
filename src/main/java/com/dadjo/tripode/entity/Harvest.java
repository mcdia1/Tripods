package com.dadjo.tripode.entity;

import com.dadjo.tripode.crawler.Aloft;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.mech.MechEntity;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.slf4j.Logger;

public final class Harvest {
    private static final Logger LOG = LogUtils.getLogger();
    public static final int HUNTERS = 4;
    public static final int CAPACITY = 6;
    static final double REACH = 18.0;
    static final double LOSE = 30.0;
    public static final double DOWN = 1.6;
    public static final double SCANNED = 3.8;
    public static final double REARED = 4.05;
    public static final double CAUGHT = 4.25;
    public static final double CAGED = 7.3;
    public static final double FREE = 8.4;
    public static final double SWEEP = 1.85;
    public static final double SWEPT = 3.15;
    public static final double LOCK = 3.5;
    static final int BEATEN = 200;
    public static final double CAGE_LEFT = 14.0;
    public static final double CAGE_UP = 9.65;
    public static final double CAGE_FWD = -10.0;
    public static final double CAGE_R = 4.2;
    public static final double CAGE_H = 6.5;
    public static final double ANCHOR_UP = 14.9;
    public static final double FEED_REACH = 1.4;
    public static final double FEED_WRAP = 1.9;
    public static final double FEED_OUT = 4.0;
    public static final double FEED_IN = 5.0;
    public static final double FEED_DONE = 6.5;
    public static final double MIST_AT = 6.2;
    public static final double MIST_FOR = 5.5;
    public static int feedEvery = 400;
    public static int feedMore = 400;
    public static final double MOUTH_DOWN = 16.7;
    public static final double VENT_BACK = 38.0;
    public static final double VENT_UP = 23.5;
    public static final double VENT_SIDE = 5.0;
    static final double CUT_PER_DAMAGE = 0.035;
    static final double SHOT_LETS_GO = 0.4;
    static final double PRY = 60.0;
    static final int SPARED = 400;
    static final int MENDED = 1200;
    private final TripodEntity t;
    private final Map<UUID, Long> spared = new HashMap<>();
    private final Map<UUID, Integer> lastSwing = new HashMap<>();
    private final Map<UUID, Long> swingSeen = new HashMap<>();
    private final Map<UUID, Boolean> swingNew = new HashMap<>();
    private final Map<UUID, Double> pried = new HashMap<>();
    private final Set<UUID> repelled = new HashSet<>();
    private long mendAt = -1L;
    private long nextFeed = -1L;
    private long mistUntil = -1L;
    private UUID feeding;
    private Vec3 feedFrom;
    private Vec3 feedTaken;
    private boolean ground;
    private final List<UUID> caged = new ArrayList<>();
    private final Vec3[] caughtAt = new Vec3[4];
    private final int[] spot = new int[4];
    private final double[] around = new double[4];
    private final boolean[] beaten = new boolean[4];

    public static double facing(float yaw) {
        double r = Math.toRadians(yaw);
        return Math.atan2(Math.cos(r), -Math.sin(r));
    }

    public static double turn(double a, double to, double dt) {
        double d = Math.atan2(Math.sin(to - a), Math.cos(to - a));
        return a + Math.max(-2.4, Math.min(2.4, d * 3.5)) * dt;
    }

    public static double startAngle(int k) {
        return k * Math.PI / 2.0 + 0.6;
    }

    public static Vec3 watch(Entity prey, Vec3 feet, double a, double s) {
        double h = prey.getBbHeight();
        double out = Math.max(0.35, (double)prey.getBbWidth()) * 0.6 + 3.2;
        double b = a + 0.35 * Math.sin(s * 1.7);
        Vec3 from = feet.add(0.0, h * 0.7, 0.0);
        Vec3 to = feet.add(Math.cos(b) * out, h * 0.55 + 0.75 + 0.2 * Math.sin(s * 2.6), Math.sin(b) * out);
        BlockHitResult hit = prey.level().clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, prey));
        return hit.getType() == Type.BLOCK ? hit.getLocation().lerp(from, 0.15) : to;
    }

    Harvest(TripodEntity t) {
        this.t = t;
    }

    public boolean holds(Entity e) {
        if (!this.caged.contains(e.getUUID()) && this.t.feedId() != e.getId()) {
            for (int k = 0; k < 4; k++) {
                if (this.caughtAt[k] != null && this.t.huntId(k) == e.getId()) {
                    return true;
                }
            }

            return false;
        } else {
            return true;
        }
    }

    public void cageForTests(Entity e) {
        if (!t.autonomous() || t.friendly(e)) return;
        if (!this.caged.contains(e.getUUID())) {
            this.caged.add(e.getUUID());
        }
    }

    public static Vec3 cage(Vec3 hull, Vec3 fwd) {
        Vec3 f = new Vec3(fwd.x, 0.0, fwd.z).normalize();
        Vec3 left = new Vec3(0.0, 1.0, 0.0).cross(f);
        return hull.add(left.scale(14.0)).add(0.0, 9.65, 0.0).add(f.scale(-10.0));
    }

    Vec3 cage() {
        return cage(this.t.hullCenter().add(0.0, this.t.bodyLift(), 0.0), TripodEntity.forward(this.t.getYRot()));
    }

    Vec3 spotIn(int i) {
        double a = i * 2.39996;
        double r = i == 0 ? 0.0 : 1.7 + 0.5 * (i % 2);
        return this.cage().add(Math.cos(a) * r, -3.1, Math.sin(a) * r);
    }

    private int busy() {
        int n = 0;

        for (int k = 0; k < 4; k++) {
            if (this.t.huntId(k) >= 0) {
                n++;
            }
        }

        return n;
    }

    void tick(ServerLevel sl) {
        if (!t.canHarvest()) return;
        this.caged.removeIf(id -> {
            if (sl.getEntity(id) instanceof LivingEntity l && !allowed(l)) {
                free(l);
                return true;
            }
            return false;
        });
        long now = sl.getGameTime();
        if (now % 200 == 0) spared.values().removeIf(until -> until <= now);
        Vec3 cg = this.cage();

        for (int i = 0; i < this.caged.size(); i++) {
            if (sl.getEntity(this.caged.get(i)) instanceof LivingEntity l && l.isAlive()) {
                if (l instanceof ServerPlayer p) {
                    Aloft.hold(p);
                    boolean out = Math.hypot(p.getX() - cg.x, p.getZ() - cg.z) > 6.7 || p.getY() < cg.y - 3.25 - 3.0 || p.getY() > cg.y + 3.25 + 1.0;
                    if (out) {
                        hold(p, this.spotIn(i));
                    } else if (this.swung(p) && this.t.feedId() < 0) {
                        this.pry(sl, p, cg);
                    }
                } else {
                    hold(l, this.spotIn(i));
                }
            }
        }

        if (this.mendAt > 0L && sl.getGameTime() >= this.mendAt) {
            this.t.setCageBroken(0);
            this.mendAt = -1L;
        }

        this.caged.removeIf(u -> sl.getEntity(u) instanceof LivingEntity lx && !lx.isAlive());

        for (int k = 0; k < 4; k++) {
            int id = this.t.huntId(k);
            if (id >= 0) {
                double s = (now - this.t.huntStart(k)) / 20.0;
                if (this.beaten[k]) {
                    if (s >= 8.4) {
                        this.t.setHunt(k, -1, 0);
                        this.beaten[k] = false;
                    }
                } else if (!(sl.getEntity(id) instanceof LivingEntity prey && allowed(prey))) {
                    this.end(k, sl.getEntity(id) instanceof LivingEntity v ? v : null);
                } else if (this.caughtAt[k] == null) {
                    if (prey == t.priority() ? reachable(prey) : this.across(prey) <= LOSE && open(prey)) {
                        if (s > 0.6) {
                            this.around[k] = turn(this.around[k], facing(prey.getYRot()), 0.05);
                        }

                        if (!(s >= 1.2000000000000002) || !(s < 4.25) || !this.beat(sl, k, prey, s)) {
                            if (s >= 1.6 && prey instanceof Mob m) {
                                m.getNavigation().stop();
                                Vec3 eye = watch(prey, prey.position(), this.around[k], s);
                                m.getLookControl().setLookAt(eye.x, eye.y, eye.z);
                            }

                            if (now - this.t.huntStart(k) == 32L) {
                                sl.playSound(
                                    null, prey.getX(), prey.getY() + 1.5, prey.getZ(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 1.6F, 0.9F
                                );
                            }

                            if (s >= 4.25) {
                                this.caughtAt[k] = prey.position();
                                this.spot[k] = this.caged.size() + this.busyCaught();
                                sl.playSound(null, prey.getX(), prey.getY(), prey.getZ(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 1.6F, 0.6F);
                                sl.playSound(null, prey.getX(), prey.getY(), prey.getZ(), SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 1.4F, 0.5F);
                                LOG.debug("HARVEST caught {} ({})", prey.getType(), k);
                            } else if (s >= 4.0 && s < 4.06) {
                                sl.playSound(null, prey.getX(), prey.getY() + 4.0, prey.getZ(), SoundEvents.PHANTOM_SWOOP, SoundSource.HOSTILE, 1.5F, 0.5F);
                            }
                        }
                    } else {
                        this.end(k, prey);
                    }
                } else if (s < 7.3 && (prey instanceof ServerPlayer hp && this.swung(hp) && this.hack(sl, hp) || this.shot(sl, prey))) {
                    this.end(k, prey);
                    if (prey instanceof ServerPlayer gone) {
                        this.spare(gone);
                    }
                } else {
                    if (s < 7.3) {
                        double u = (s - 4.25) / 3.05;
                        u = u * u * (3.0 - 2.0 * u);
                        Vec3 to = this.spotIn(Math.min(this.spot[k], 5));
                        Vec3 from = this.caughtAt[k];
                        Vec3 h = this.t.hullCenter();
                        Vec3 out = new Vec3(to.x - h.x, 0.0, to.z - h.z).normalize();
                        Vec3 ctrl = to.add(out.scale(14.0)).add(0.0, -2.0, 0.0);
                        Vec3 at = from.scale((1.0 - u) * (1.0 - u)).add(ctrl.scale(2.0 * u * (1.0 - u))).add(to.scale(u * u));
                        hold(prey, at);
                    } else if (!this.caged.contains(prey.getUUID())) {
                        if (prey == t.priority()) {
                            this.caged.addFirst(prey.getUUID());
                            this.nextFeed = now + 40;
                        } else this.caged.add(prey.getUUID());
                        if (this.nextFeed < sl.getGameTime()) {
                            this.nextFeed = sl.getGameTime() + feedEvery / 2 + sl.random.nextInt(feedMore);
                        }

                        Vec3 c = this.cage();
                        sl.playSound(null, c.x, c.y, c.z, SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 3.0F, 0.6F);
                        sl.playSound(null, c.x, c.y, c.z, SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 3.0F, 0.5F);
                        LOG.debug("HARVEST caged {}, {} in the cage", prey.getType(), this.caged.size());
                    }

                    if (s >= 8.4) {
                        this.t.setHunt(k, -1, 0);
                        this.caughtAt[k] = null;
                    }
                }
            }
        }

        if (t.scanner.busy()) {
            if (t.feedId() >= 0) feed(sl, now);
            return;
        }
        this.feed(sl, now);
        if (now % 10L == 0L && this.caged.size() + this.busy() < 6) {
            int free = -1;

            for (int kx = 0; kx < 4 && free < 0; kx++) {
                if (this.t.huntId(kx) < 0) {
                    free = kx;
                }
            }

            if (free >= 0) {
                Vec3 h = this.t.hullCenter();
                AABB under = new AABB(h.x - 18.0, h.y - 160.0, h.z - 18.0, h.x + 18.0, h.y - 12.0, h.z + 18.0);
                LivingEntity best = t.priority();
                if (best != null) {
                    if (!takes(best) || !reachable(best)) return;
                } else {
                    double bestD = Double.MAX_VALUE;
                    for (LivingEntity lx : sl.getEntitiesOfClass(LivingEntity.class, under, this::takes)) {
                        double d = this.across(lx);
                        if (d <= REACH && d < bestD) {
                            best = lx;
                            bestD = d;
                        }
                    }
                }

                if (best != null) {
                    this.t.setHunt(free, best.getId(), (int)now);
                    this.caughtAt[free] = null;
                    this.around[free] = startAngle(free);
                    this.beaten[free] = false;
                    sl.playSound(null, h.x, h.y - 12.0, h.z, SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 4.0F, 0.5F);
                    LOG.debug("HARVEST after {} ({})", best.getType(), free);
                }
            }
        }
    }

    Vec3 mouth() {
        return this.t.hullCenter().add(0.0, this.t.bodyLift() - 16.7, 0.0);
    }

    private void feed(ServerLevel sl, long now) {
        if (now < this.mistUntil) {
            this.mist(sl, now);
        }

        int id = this.t.feedId();
        if (id < 0) {
            if (!this.caged.isEmpty() && now >= this.nextFeed && this.t.grabVictimId() < 0) {
                UUID u = this.caged.get(0);
                this.caged.remove(0);
                if (sl.getEntity(u) instanceof LivingEntity l && l.isAlive()) {
                    this.feeding = u;
                    this.feedFrom = l.position();
                    this.feedTaken = null;
                    this.ground = false;
                    this.t.setFeed(l.getId(), (int)now);
                    this.nextFeed = now + feedEvery + sl.random.nextInt(feedMore);
                    sl.playSound(null, this.feedFrom.x, this.feedFrom.y, this.feedFrom.z, SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 3.0F, 0.6F);
                    LOG.debug("HARVEST feeding on {}", l.getType());
                }
            }
        } else {
            double s = (now - this.t.feedStart()) / 20.0;
            Entity e = sl.getEntity(id);
            Vec3 mouth = this.mouth();
            if (s >= 6.5) {
                this.endFeed();
            } else if (e instanceof LivingEntity prey && allowed(prey)) {
                if (s < 1.9) {
                    if (prey instanceof ServerPlayer p) {
                        Aloft.hold(p);
                        if (s > 0.5 && this.swung(p) && this.repelled.add(p.getUUID())) {
                            sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SLIME_HURT, SoundSource.HOSTILE, 2.0F, 0.5F);
                            sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.5F, 0.7F);
                            this.caged.add(p.getUUID());
                            this.endFeed();
                            this.nextFeed = now + feedEvery / 2;
                            LOG.debug("HARVEST {} sent the tentacle back", p.getName().getString());
                        }
                    } else {
                        hold(prey, this.feedFrom);
                    }
                } else if (s < 5.0 && this.shot(sl, prey)) {
                    free(prey);
                    if (prey instanceof ServerPlayer px) {
                        this.spare(px);
                    }

                    this.endFeed();
                } else {
                    if (this.feedTaken == null) {
                        this.feedTaken = prey.position();
                        sl.playSound(null, this.feedTaken.x, this.feedTaken.y, this.feedTaken.z, SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 2.0F, 0.5F);
                    }

                    if (s < 4.0) {
                        double u = (s - 1.9) / 2.1;
                        u = u * u * (3.0 - 2.0 * u);
                        Vec3 under = mouth.add(0.0, -5.0, 0.0);
                        Vec3 out = new Vec3(this.feedTaken.x - mouth.x, 0.0, this.feedTaken.z - mouth.z).normalize();
                        Vec3 ctrl = this.feedTaken.add(out.scale(3.0)).add(0.0, -9.0, 0.0);
                        hold(prey, this.feedTaken.scale((1.0 - u) * (1.0 - u)).add(ctrl.scale(2.0 * u * (1.0 - u))).add(under.scale(u * u)));
                        if (s >= 3.4 && s < 3.45) {
                            sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.IRON_DOOR_OPEN, SoundSource.HOSTILE, 8.0F, 0.35F);
                            sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 8.0F, 0.4F);
                        }
                    } else if (s < 5.0) {
                        double u = (s - 4.0) / 1.0;
                        hold(prey, mouth.add(0.0, -5.0 + 5.5 * u * u, 0.0));
                    } else {
                        if (!this.ground) {
                            this.ground = true;
                            sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 8.0F, 0.5F);
                            sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 8.0F, 0.4F);
                            sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 8.0F, 0.5F);
                            this.mistUntil = this.t.feedStart() + 234L;
                            this.t.setMistAt(this.t.feedStart() + 124);
                            LOG.debug("HARVEST ground up {}", prey.getType());
                            if (prey instanceof ServerPlayer px) {
                                Aloft.release(px);
                                px.hurt(TripodEntity.taken(sl, this.t, this.t), Float.MAX_VALUE);
                            } else {
                                prey.discard();
                            }

                            sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 8.0F, 0.35F);
                        }
                    }
                }
            } else {
                if (!this.ground) {
                    if (e instanceof LivingEntity invalid) free(invalid);
                    this.endFeed();
                }
            }
        }
    }

    private void endFeed() {
        this.t.setFeed(-1, 0);
        this.feeding = null;
        this.feedTaken = null;
    }

    private void mist(ServerLevel sl, long now) {
        double r = Math.toRadians(this.t.getYRot());
        Vec3 fwd = new Vec3(-Math.sin(r), 0.0, Math.cos(r));
        Vec3 left = new Vec3(0.0, 1.0, 0.0).cross(fwd);
        Vec3 back = this.t.hullCenter().add(0.0, this.t.bodyLift() + 23.5, 0.0).add(fwd.scale(-38.0));
        long start = this.mistUntil - 110L;
        if (now >= start) {
            if (now - start < 2L) {
                sl.playSound(null, back.x, back.y, back.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 10.0F, 0.4F);
                sl.playSound(null, back.x, back.y, back.z, SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE, 10.0F, 0.5F);
            }

            double age = (now - start) / 20.0;
            if (age > 0.4 && (now - start) % 11L == 0L && age < 4.4) {
                sl.playSound(null, back.x, back.y, back.z, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.HOSTILE, 6.0F, 0.5F + 0.1F * (float)Math.random());
            }
        }
    }

    private int busyCaught() {
        int n = 0;

        for (Vec3 v : this.caughtAt) {
            if (v != null) {
                n++;
            }
        }

        return n - 1;
    }

    private double across(Entity e) {
        Vec3 h = this.t.hullCenter();
        return Math.hypot(e.getX() - h.x, e.getZ() - h.z);
    }

    private boolean allowed(LivingEntity victim) {
        return !victim.getPersistentData().hasUUID(PilotSystems.CARRIED)
            && (t.personal() ? TripodSafety.legal(t, victim) : victim.isAlive());
    }

    static boolean capturable(LivingEntity l) {
        return !(l instanceof ArmorStand || l instanceof EnderDragon || l instanceof WitherBoss
            || l instanceof TripodEntity)
            && !l.isPassenger() && !l.isVehicle() && !l.isInvulnerable();
    }

    private boolean reachable(LivingEntity prey) {
        return TripodControl.close(across(prey)) && visible(prey);
    }

    boolean visible(LivingEntity prey) {
        Vec3 from = t.hullCenter().add(0, -12, 0);
        return t.level().clip(new ClipContext(from, prey.getBoundingBox().getCenter(), Block.COLLIDER, Fluid.NONE, t))
            .getType() == Type.MISS;
    }

    void withdraw(LivingEntity prey) {
        for (int k = 0; k < HUNTERS; k++) {
            if (t.huntId(k) == prey.getId() && caughtAt[k] == null) end(k, null);
        }
    }

    private boolean takes(LivingEntity l) {
        if (!allowed(l) || !capturable(l) || holds(l) || t.grabVictimId() == l.getId()
            || l instanceof Player p && (p.isCreative() || p.isSpectator())
            || spared.getOrDefault(l.getUUID(), 0L) > l.level().getGameTime()) return false;
        for (int k = 0; k < HUNTERS; k++) if (t.huntId(k) == l.getId()) return false;
        return l == t.priority() || !(l instanceof ProbeEntity || l instanceof CrawlerEntity
            || l instanceof StalkerEntity || l instanceof MechEntity) && open(l);
    }

    private static boolean open(LivingEntity l) {
        int top = l.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, l.getBlockX(), l.getBlockZ());
        return l.getBlockY() + 1 >= top;
    }

    private static void hold(LivingEntity l, Vec3 at) {
        if (l instanceof ServerPlayer p) {
            Aloft.hold(p);
            p.setDeltaMovement(Vec3.ZERO);
            p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
        } else {
            l.setNoGravity(true);
            if (l instanceof Mob m) {
                m.setNoAi(true);
            }

            l.setDeltaMovement(Vec3.ZERO);
            l.moveTo(at.x, at.y, at.z, l.getYRot(), l.getXRot());
            l.resetFallDistance();
        }
    }

    private static void free(LivingEntity l) {
        if (l instanceof ServerPlayer p) {
            Aloft.release(p);
        } else {
            l.setNoGravity(false);
            if (l instanceof Mob m) {
                m.setNoAi(false);
            }
        }
    }

    private void end(int k, LivingEntity prey) {
        if (prey != null && this.caughtAt[k] != null && !this.caged.contains(prey.getUUID())) {
            free(prey);
        }

        this.t.setHunt(k, -1, 0);
        this.caughtAt[k] = null;
    }

    private boolean swung(ServerPlayer p) {
        long tick = p.level().getGameTime();
        long seen = this.swingSeen.getOrDefault(p.getUUID(), -9L);
        if (seen == tick) {
            return this.swingNew.getOrDefault(p.getUUID(), false);
        } else {
            int now = p.swinging ? p.swingTime : 999;
            int before = seen < tick - 1L ? 999 : this.lastSwing.getOrDefault(p.getUUID(), 999);
            this.lastSwing.put(p.getUUID(), now);
            boolean fresh = p.swinging && (before == 999 || now < before);
            this.swingSeen.put(p.getUUID(), tick);
            this.swingNew.put(p.getUUID(), fresh);
            return fresh;
        }
    }

    private boolean beat(ServerLevel sl, int k, LivingEntity prey, double s) {
        Vec3 head = watch(prey, prey.position(), this.around[k], s);
        Vec3 chest = prey.position().add(0.0, prey.getBbHeight() * 0.55, 0.0);
        Vec3 nose = head.lerp(chest, 0.45);
        Vec3 neck = head.add(0.0, 4.0, 0.0);

        for (ServerPlayer p : sl.players()) {
            if (!p.isSpectator() && p.isAlive() && !(p.getEyePosition().distanceTo(head) > 6.5) && this.swung(p)) {
                Vec3 eye = p.getEyePosition();
                Vec3 look = p.getLookAngle();
                boolean hit = false;

                for (int i = 0; i <= 16 && !hit; i++) {
                    Vec3 at = i <= 4 ? nose.lerp(head, i / 4.0) : head.lerp(neck, (i - 4) / 12.0);
                    double along = Math.max(0.0, Math.min(5.5, at.subtract(eye).dot(look)));
                    hit = eye.add(look.scale(along)).distanceTo(at) < 1.1;
                }

                if (hit && sl.clip(new ClipContext(eye, head, Block.COLLIDER, Fluid.NONE, p)).getType() != Type.BLOCK) {
                    this.beaten[k] = true;
                    this.spared.put(prey.getUUID(), sl.getGameTime() + 200L);
                    this.t.setHunt(k, prey.getId(), (int)(sl.getGameTime() - 146L));
                    sl.playSound(null, head.x, head.y, head.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.2F, 0.8F);
                    sl.playSound(null, head.x, head.y, head.z, SoundEvents.SLIME_BLOCK_BREAK, SoundSource.HOSTILE, 2.0F, 0.5F);
                    sl.playSound(null, head.x, head.y, head.z, SoundEvents.WARDEN_HURT, SoundSource.HOSTILE, 1.4F, 1.7F);
                    sl.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState()),
                        head.x,
                        head.y,
                        head.z,
                        26,
                        0.3,
                        0.3,
                        0.3,
                        0.12
                    );
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, head.x, head.y, head.z, 14, 0.25, 0.25, 0.25, 0.3);
                    return true;
                }
            }
        }

        return false;
    }

    public Vec3 headForTests(int k, Entity prey) {
        return watch(prey, prey.position(), this.around[k], (this.t.level().getGameTime() - this.t.huntStart(k)) / 20.0);
    }

    public boolean beatenForTests(int k) {
        return this.beaten[k];
    }

    private boolean hack(ServerLevel sl, ServerPlayer p) {
        double dmg = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double chance = Math.min(0.45, Math.max(0.04, dmg * 0.035));
        boolean cut = sl.random.nextDouble() < chance;
        sl.playSound(
            null, p.getX(), p.getY(), p.getZ(), cut ? SoundEvents.SLIME_BLOCK_BREAK : SoundEvents.SLIME_HURT, SoundSource.HOSTILE, 2.0F, cut ? 0.6F : 0.8F
        );
        sl.sendParticles(
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState()),
            p.getX(),
            p.getY() + 0.5,
            p.getZ(),
            cut ? 30 : 8,
            0.4,
            0.4,
            0.4,
            0.1
        );
        if (cut) {
            LOG.debug("HARVEST {} cut themself free", p.getName().getString());
        }

        return cut;
    }

    private boolean shot(ServerLevel sl, LivingEntity prey) {
        Vec3 a = prey.position().add(0.0, prey.getBbHeight() * 0.5, 0.0);
        Vec3 b = this.t.hullCenter().add(0.0, this.t.bodyLift() - 12.0, 0.0);
        AABB box = new AABB(a, b).inflate(2.5);
        boolean letGo = false;

        for (Projectile pr : sl.getEntitiesOfClass(Projectile.class, box, x -> x.isAlive() && x.getOwner() != prey && x.getDeltaMovement().lengthSqr() > 0.25)) {
            if (!(along(a, b, pr.position()) > 1.6)) {
                Vec3 at = pr.position();
                pr.discard();
                sl.playSound(null, at.x, at.y, at.z, SoundEvents.SLIME_HURT, SoundSource.HOSTILE, 3.0F, 0.5F);
                sl.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState()), at.x, at.y, at.z, 14, 0.3, 0.3, 0.3, 0.1
                );
                if (sl.random.nextDouble() < 0.4) {
                    letGo = true;
                }
            }
        }

        if (letGo) {
            LOG.debug("HARVEST shot loose: {}", prey.getType());
        }

        return letGo;
    }

    private static double along(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 ab = b.subtract(a);
        double u = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / Math.max(1.0E-6, ab.lengthSqr())));
        return p.distanceTo(a.add(ab.scale(u)));
    }

    private void pry(ServerLevel sl, ServerPlayer p, Vec3 cg) {
        ItemStack tool = p.getMainHandItem();
        float speed = tool.getDestroySpeed(Blocks.IRON_BARS.defaultBlockState());
        if (tool.getItem() instanceof PickaxeItem && !(speed <= 1.0F)) {
            double r = Math.toRadians(this.t.getYRot());
            Vec3 fwd = new Vec3(-Math.sin(r), 0.0, Math.cos(r));
            Vec3 left = new Vec3(0.0, 1.0, 0.0).cross(fwd);
            Vec3 look = p.getLookAngle();
            double a = Math.atan2(look.dot(fwd), look.dot(left));
            int bar = Math.floorMod((int)Math.round(a / (Math.PI / 8)), 16);
            double done = this.pried.getOrDefault(p.getUUID(), 0.0) + speed;
            Vec3 at = cg.add(left.scale(Math.cos(a) * 4.2 * 0.9)).add(fwd.scale(Math.sin(a) * 4.2 * 0.9)).add(0.0, p.getEyeHeight() - 3.25, 0.0);
            sl.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.2, 0.3, 0.2, 0.1);
            if (done < 60.0) {
                this.pried.put(p.getUUID(), done);
                sl.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.2F, 0.6F + 0.4F * (float)(done / 60.0));
            } else {
                this.pried.remove(p.getUUID());
                this.t.setCageBroken(this.t.cageBroken() | 1 << bar);
                this.mendAt = sl.getGameTime() + 1200L;
                sl.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 2.0F, 0.7F);
                sl.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8F, 1.3F);
                double ga = bar * Math.PI * 2.0 / 16.0;
                Vec3 outside = cg.add(left.scale(Math.cos(ga) * 6.0)).add(fwd.scale(Math.sin(ga) * 6.0)).add(0.0, -2.95, 0.0);
                this.caged.remove(p.getUUID());
                free(p);
                p.connection.teleport(outside.x, outside.y, outside.z, p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
                this.spare(p);
                LOG.debug("HARVEST {} broke out of the cage", p.getName().getString());
            }
        } else {
            sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.6F, 1.4F);
        }
    }

    void spare(LivingEntity p) {
        this.spared.put(p.getUUID(), p.level().getGameTime() + 400L);
        this.repelled.remove(p.getUUID());
        this.pried.remove(p.getUUID());
    }

    void letGo(ServerPlayer p) {
        boolean had = this.caged.remove(p.getUUID());

        for (int k = 0; k < 4; k++) {
            if (this.t.huntId(k) == p.getId() && !this.beaten[k]) {
                had = true;
                this.t.setHunt(k, -1, 0);
                this.caughtAt[k] = null;
            }
        }

        if (this.t.feedId() == p.getId()) {
            had = true;
            this.endFeed();
        }

        if (had) {
            free(p);
            this.spare(p);
            LOG.debug("HARVEST {} got away", p.getName().getString());
        }
    }

    void releaseAll(ServerLevel sl) {
        for (UUID u : this.caged) {
            if (sl.getEntity(u) instanceof LivingEntity l) {
                free(l);
            }
        }

        if (this.feeding != null && sl.getEntity(this.feeding) instanceof LivingEntity l && l.isAlive()) {
            free(l);
        }

        endFeed();
        mistUntil = -1L;
        this.t.setMistAt(-100000);
        this.caged.clear();

        for (int k = 0; k < 4; k++) {
            if (this.t.huntId(k) >= 0 && sl.getEntity(this.t.huntId(k)) instanceof LivingEntity l) {
                free(l);
            }

            this.caughtAt[k] = null;
            this.beaten[k] = false;
            this.t.setHunt(k, -1, 0);
        }
    }

    public int inCage() {
        return this.caged.size();
    }

    void save(CompoundTag tag) {
        ListTag list = new ListTag();

        for (UUID u : this.caged) {
            list.add(NbtUtils.createUUID(u));
        }

        if (this.feeding != null && !this.ground) {
            list.add(NbtUtils.createUUID(this.feeding));
        }

        tag.put("Caged", list);
    }

    void load(CompoundTag tag) {
        this.caged.clear();

        for (Tag u : tag.getList("Caged", 11)) {
            UUID captive = NbtUtils.loadUUID(u);
            if (t.autonomous() && !t.protects(captive)) this.caged.add(captive);
        }
    }
}
