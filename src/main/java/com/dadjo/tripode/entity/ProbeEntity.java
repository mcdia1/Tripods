package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.vision.Vision;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;

public class ProbeEntity extends Mob {
    public static final double MOUTH_DOWN = 16.720000249147414;
    private static final double FLY = 0.55;
    private static final double CREEP = 0.16;
    private static final double PULL = 0.7;
    private static final double PULL_FOUND = 1.0;
    public static final double MAX_LENGTH = 170.0;
    public static final double SEARCH_RADIUS = 14.0;
    private static final double SEE = 16.0;
    private static final double SEE_HIDDEN = 5.0;
    private static final int DARK = 5;
    private static final int SEARCH_TICKS = 900;
    private static final int STARE_TICKS = 60;
    private static final EntityDataAccessor<Integer> DATA_OWNER = SynchedEntityData.defineId(ProbeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ALERT = SynchedEntityData.defineId(ProbeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_BACK = SynchedEntityData.defineId(ProbeEntity.class, EntityDataSerializers.BOOLEAN);
    private ProbeEntity.Phase phase = ProbeEntity.Phase.DEPLOY;
    private int phaseT;
    private final List<Vec3> way = new ArrayList<>();
    private int wayAt;
    private final List<Vec3> taken = new ArrayList<>();
    private final Set<BlockPos> inside = new HashSet<>();
    private Vec3 target = Vec3.ZERO;
    private UUID after;
    private Vec3 look = new Vec3(0.0, -1.0, 0.0);
    private int scanT;
    private double scanBase;
    private ServerPlayer seen;
    private final Set<BlockPos> looked = new HashSet<>();
    private static final double LOOK_FAR = 5.0;
    private static final double HEAR = 14.0;
    private static final double HEAR_ERROR = 2.5;
    private final Map<UUID, Vec3> heardAt = new HashMap<>();
    private int heardT = -999;
    private Vec3 lastSaw;
    private int lostT;
    private int chases;
    private static final int LOST_TICKS = 15;
    private static final int MAX_CHASES = 3;
    private static final int OUT_TICKS = 2400;
    public final List<Vec3> trail = new ArrayList<>();
    private static final int SKY_CHECK = 64;
    public static String why = "";

    public ProbeEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.noCulling = true;
    }

    public static Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_OWNER, -1);
        builder.define(DATA_ALERT, false);
        builder.define(DATA_BACK, false);
    }

    public int ownerId() {
        return (Integer)this.entityData.get(DATA_OWNER);
    }

    public boolean alert() {
        return (Boolean)this.entityData.get(DATA_ALERT);
    }

    public boolean back() {
        return (Boolean)this.entityData.get(DATA_BACK);
    }

    public ProbeEntity.Phase phase() {
        return this.phase;
    }

    public int backFor() {
        return this.phase == ProbeEntity.Phase.RETRACT ? this.phaseT : -1;
    }

    public Vec3 target() {
        return this.target;
    }

    public static Vec3 mouth(TripodEntity t) {
        return t.hullCenter().add(0.0, t.bodyLift() - 16.720000249147414, 0.0);
    }

    private static boolean open(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }

    static boolean skyOver(Level level, BlockPos p) {
        MutableBlockPos q = p.mutable();
        int top = Math.min(p.getY() + 64, level.getMaxBuildHeight() - 1);

        for (int y = p.getY() + 1; y <= top; y++) {
            q.setY(y);
            if (!open(level, q)) {
                return false;
            }
        }

        return true;
    }

    public static boolean covered(Level level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 1.0, at.z);

        for (int dy = 0; dy < 24; dy++) {
            if (!open(level, p.above(dy))) {
                return true;
            }
        }

        return false;
    }

    static List<Vec3> plan(ServerLevel level, Vec3 from, Vec3 hiding, Set<BlockPos> insideOut) {
        BlockPos start = BlockPos.containing(hiding);
        BlockPos goal = null;

        label154:
        for (int r = 0; r <= 2; r++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos q = start.offset(dx, dy, dz);
                        if (open(level, q)) {
                            goal = q;
                            break label154;
                        }
                    }
                }
            }
        }

        if (goal == null) {
            why = "no air at the hiding place";
            return null;
        } else {
            Map<BlockPos, BlockPos> parent = new HashMap<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            parent.put(goal, goal);
            queue.add(goal);
            BlockPos outside = null;
            int R = 24;

            while (!queue.isEmpty() && parent.size() < 8000) {
                BlockPos c = queue.poll();
                if (skyOver(level, c)) {
                    outside = c;
                    break;
                }

                insideOut.add(c);

                for (Direction d : Direction.values()) {
                    BlockPos n = c.relative(d);
                    if (!parent.containsKey(n)
                        && Math.abs(n.getX() - goal.getX()) <= R
                        && Math.abs(n.getY() - goal.getY()) <= R
                        && Math.abs(n.getZ() - goal.getZ()) <= R
                        && level.isLoaded(n)
                        && open(level, n)) {
                        parent.put(n, c);
                        queue.add(n);
                    }
                }
            }

            if (outside == null) {
                BlockPos far = goal;

                for (BlockPos c : parent.keySet()) {
                    if (c.distSqr(goal) > far.distSqr(goal)) {
                        far = c;
                    }
                }

                String over = "nothing";

                for (int y = far.getY() + 1; y <= far.getY() + 64; y++) {
                    BlockPos q = new BlockPos(far.getX(), y, far.getZ());
                    if (!open(level, q)) {
                        over = level.getBlockState(q).getBlock() + " " + (y - far.getY()) + " up";
                        break;
                    }
                }

                why = "no opening: the air there doesn't reach the open sky within "
                    + R
                    + " blocks ("
                    + parent.size()
                    + " cells of air, furthest "
                    + far.subtract(goal)
                    + " from the hiding place, over it "
                    + over
                    + ")";
                return null;
            } else {
                List<Vec3> in = new ArrayList<>();
                BlockPos cx = outside;

                while (true) {
                    in.add(Vec3.atCenterOf(cx));
                    if (cx.equals(goal)) {
                        Vec3 door = in.get(0);
                        Vec3 over = new Vec3(door.x, from.y, door.z);
                        if (level.clip(new ClipContext(from, over, Block.COLLIDER, Fluid.NONE, CollisionContext.empty())).getType() == Type.BLOCK) {
                            why = "something in the way across to over the opening at " + door;
                            return null;
                        } else {
                            List<Vec3> way = new ArrayList<>();
                            way.add(over);

                            for (double yx = over.y - 2.0; yx > door.y + 1.0; yx -= 2.0) {
                                way.add(new Vec3(door.x, yx, door.z));
                            }

                            way.addAll(in);
                            double length = from.distanceTo(over) + over.y - door.y;

                            for (int i = 1; i < in.size(); i++) {
                                length += in.get(i).distanceTo(in.get(i - 1));
                            }

                            why = length > 170.0 ? "too far: " + (int)length + " blocks" : "";
                            return length > 170.0 ? null : way;
                        }
                    }

                    cx = parent.get(cx);
                }
            }
        }
    }

    public static ProbeEntity send(ServerLevel level, TripodEntity owner, Vec3 hiding, UUID after) {
        if (!owner.autonomous() || owner.protects(after)) return null;
        Set<BlockPos> inside = new HashSet<>();
        Vec3 from = mouth(owner);
        List<Vec3> way = plan(level, from, hiding, inside);
        if (way == null) {
            return null;
        } else {
            ProbeEntity p = (ProbeEntity)((EntityType)Tripode.PROBE.get()).create(level);
            if (p == null) {
                return null;
            } else {
                p.moveTo(from.x, from.y, from.z, 0.0F, 90.0F);
                p.entityData.set(DATA_OWNER, owner.getId());
                p.way.addAll(way);
                p.inside.addAll(inside);
                p.target = hiding;
                TripodSafety.inherit(owner, p);
                p.after = after;
                p.taken.add(from);
                level.addFreshEntity(p);
                level.playSound(null, from.x, from.y, from.z, SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 4.0F, 0.5F);
                return p;
            }
        }
    }

    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        if (this.level() instanceof ServerLevel sl) {
            TripodEntity owner = sl.getEntity(this.ownerId()) instanceof TripodEntity t && t.isAlive() ? t : null;
            if (owner == null || !owner.autonomous() || owner.dying()) {
                this.discard();
            } else {
                this.phaseT++;
                switch (this.phase) {
                    case DEPLOY:
                        if (this.follow(this.deploySpeed())) {
                            this.setPhase(ProbeEntity.Phase.SEARCH);
                        }

                        this.moving(sl);
                        break;
                    case SEARCH:
                        if (this.tickCount % 10 == 0) {
                            this.listen(sl, owner);
                        }

                        if (this.wayAt >= this.way.size()) {
                            if (this.scanT == 0) {
                                this.scanBase = Math.atan2(this.look.x, this.look.z);
                            }

                            if (this.scanT++ > 70) {
                                this.scanT = 0;
                                if (!this.nextPlace(sl)) {
                                    this.setPhase(ProbeEntity.Phase.RETRACT);
                                }
                            } else {
                                double a = this.scanBase + Math.sin(this.scanT * 0.09) * 1.2;
                                this.look = new Vec3(Math.sin(a), -0.15 + 0.1 * Math.sin(this.scanT * 0.05), Math.cos(a)).normalize();
                            }
                        } else {
                            this.follow(this.tickCount - this.heardT >= 80 && this.lastSaw == null ? 0.16 : 0.28800000000000003);
                        }

                        if (this.wayAt < this.way.size()) {
                            this.moving(sl);
                        } else if (this.tickCount % 7 == 0) {
                            sl.playSound(
                                null,
                                this.getX(),
                                this.getY(),
                                this.getZ(),
                                (SoundEvent)Tripode.CLICK.get(),
                                SoundSource.HOSTILE,
                                0.7F,
                                1.15F + this.random.nextFloat() * 0.2F
                            );
                        }

                        if (this.tickCount % 5 == 0) {
                            this.watch(sl, owner);
                        }

                        if (this.tickCount % 10 == 0) {
                            this.see();
                        }

                        if (this.phase == ProbeEntity.Phase.SEARCH && (this.phaseT > 900 || this.tickCount > 2400)) {
                            this.setPhase(ProbeEntity.Phase.RETRACT);
                        }
                        break;
                    case FOUND:
                        boolean sees = this.seen != null && this.sees(sl, this.seen);
                        if (sees) {
                            this.look = this.seen.getEyePosition().subtract(this.position()).normalize();
                            this.lastSaw = this.seen.position();
                            this.lostT = 0;
                            if (this.tickCount % 5 == 0) {
                                owner.brain.probeFound(this.seen);
                            }
                        } else if (this.seen != null
                            && ++this.lostT > 15
                            && this.lastSaw != null
                            && this.chases < 3
                            && this.tickCount < 2400
                            && this.seen.isAlive()) {
                            this.chases++;
                            this.entityData.set(DATA_ALERT, false);
                            this.setPhase(ProbeEntity.Phase.SEARCH);
                            Vec3 went = this.seen.position().subtract(this.lastSaw);
                            this.target = this.lastSaw.add(went.normalize().scale(Math.min(4.0, went.length())));
                            this.goTo(sl, this.lastSaw);
                            sl.playSound(null, this.getX(), this.getY(), this.getZ(), (SoundEvent)Tripode.CLICK.get(), SoundSource.HOSTILE, 1.2F, 0.8F);
                            break;
                        }

                        if (this.phaseT > 60) {
                            this.setPhase(ProbeEntity.Phase.RETRACT);
                        }
                        break;
                    case RETRACT:
                        double left = this.alert() ? 1.0 : 0.7;

                        while (left > 0.0 && !this.taken.isEmpty()) {
                            Vec3 to = this.taken.get(this.taken.size() - 1);
                            Vec3 d = to.subtract(this.position());
                            double l = d.length();
                            if (l <= left) {
                                this.setPos(to);
                                left -= l;
                                this.taken.remove(this.taken.size() - 1);
                            } else {
                                this.setPos(this.position().add(d.scale(left / l)));
                                left = 0.0;
                            }

                            if (l > 0.001) {
                                this.look = d.scale(-1.0 / l);
                            }
                        }

                        if (this.taken.isEmpty()) {
                            owner.brain.probeDone();
                            this.discard();
                        }
                }

                float yaw = (float)Math.toDegrees(Math.atan2(-this.look.x, this.look.z));
                float pitch = (float)(-Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, this.look.y)))));
                this.setYRot(turn(this.getYRot(), yaw, 8.0F));
                this.setXRot(turn(this.getXRot(), pitch, 6.0F));
                this.yHeadRot = this.getYRot();
                this.yBodyRot = this.getYRot();
            }
        }
    }

    private static float turn(float from, float to, float most) {
        return from + Mth.clamp(Mth.wrapDegrees(to - from), -most, most);
    }

    private double deploySpeed() {
        return this.wayAt < this.way.size() && skyOver(this.level(), BlockPos.containing((Position)this.way.get(this.wayAt))) ? 0.55 : 0.16;
    }

    private void moving(ServerLevel sl) {
        if (this.tickCount % 9 == 0) {
            sl.playSound(
                null, this.getX(), this.getY(), this.getZ(), (SoundEvent)Tripode.CLICK.get(), SoundSource.HOSTILE, 0.9F, 0.55F + this.random.nextFloat() * 0.1F
            );
        }

        if (this.tickCount % 70 == 0) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 0.8F, 1.7F);
        }
    }

    private boolean follow(double speed) {
        double left = speed;

        while (left > 0.0 && this.wayAt < this.way.size()) {
            Vec3 to = this.way.get(this.wayAt);
            Vec3 d = to.subtract(this.position());
            double l = d.length();
            if (l > 0.001) {
                this.look = this.look.lerp(d.scale(1.0 / l), 0.25).normalize();
            }

            if (l <= left) {
                this.setPos(to);
                left -= l;
                this.wayAt++;
            } else {
                this.setPos(this.position().add(d.scale(left / l)));
                left = 0.0;
            }
        }

        if (this.taken.isEmpty() || this.taken.get(this.taken.size() - 1).distanceTo(this.position()) > 0.5) {
            this.taken.add(this.position());
        }

        return this.wayAt >= this.way.size();
    }

    private boolean nextPlace(ServerLevel sl) {
        BlockPos from = BlockPos.containing(this.position());

        for (double radius : new double[]{14.0, 28.0}) {
            List<BlockPos> unseen = new ArrayList<>();

            for (BlockPos c : this.inside) {
                if (!this.looked.contains(c) && c.distToCenterSqr(this.target) < radius * radius) {
                    unseen.add(c);
                }
            }

            if (unseen.size() >= 3) {
                Map<BlockPos, Integer> steps = new HashMap<>();
                ArrayDeque<BlockPos> queue = new ArrayDeque<>();
                steps.put(from, 0);
                queue.add(from);

                while (!queue.isEmpty() && steps.size() < 4000) {
                    BlockPos cx = queue.poll();

                    for (Direction d : Direction.values()) {
                        BlockPos n = cx.relative(d);
                        if (!steps.containsKey(n) && this.inside.contains(n)) {
                            steps.put(n, steps.get(cx) + 1);
                            queue.add(n);
                        }
                    }
                }

                BlockPos best = null;
                double bestScore = -1.0E9;

                for (int k = 0; k < 24; k++) {
                    BlockPos cx = unseen.get(this.random.nextInt(unseen.size()));
                    Integer s = steps.get(cx);
                    if (s != null) {
                        int around = 0;

                        for (BlockPos u : unseen) {
                            if (u.distSqr(cx) < 16.0) {
                                around++;
                            }
                        }

                        double score = around - s.intValue() * 0.6 - Math.sqrt(cx.distToCenterSqr(this.target)) * 0.3;
                        if (score > bestScore) {
                            bestScore = score;
                            best = cx;
                        }
                    }
                }

                if (best != null && this.goTo(sl, Vec3.atCenterOf(best))) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean goTo(ServerLevel sl, Vec3 spot) {
        BlockPos to = null;
        double bestD = Double.MAX_VALUE;

        for (BlockPos c : this.inside) {
            double d = c.distToCenterSqr(spot);
            if (d < bestD) {
                bestD = d;
                to = c;
            }
        }

        if (to == null) {
            return false;
        } else {
            BlockPos from = BlockPos.containing(this.position());
            Map<BlockPos, BlockPos> parent = new HashMap<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            parent.put(from, from);
            queue.add(from);

            while (!queue.isEmpty() && !parent.containsKey(to) && parent.size() < 4000) {
                BlockPos cx = queue.poll();

                for (Direction d : Direction.values()) {
                    BlockPos n = cx.relative(d);
                    if (!parent.containsKey(n) && this.inside.contains(n)) {
                        parent.put(n, cx);
                        queue.add(n);
                    }
                }
            }

            if (!parent.containsKey(to)) {
                return false;
            } else {
                List<Vec3> back = new ArrayList<>();

                for (BlockPos cx = to; !cx.equals(from); cx = parent.get(cx)) {
                    back.add(0, Vec3.atCenterOf(cx));
                }

                this.way.clear();
                this.way.addAll(back);
                this.wayAt = 0;
                this.scanT = 0;
                return true;
            }
        }
    }

    private void see() {
        Vec3 eye = this.position();

        for (BlockPos c : this.inside) {
            if (!this.looked.contains(c)) {
                Vec3 at = Vec3.atCenterOf(c);
                Vec3 to = at.subtract(eye);
                double d = to.length();
                if (!(d > 5.0)
                    && (!(d > 1.8) || !(to.scale(1.0 / d).dot(this.look) < 0.35))
                    && (!(d > 1.8) || this.level().clip(new ClipContext(eye, at, Block.VISUAL, Fluid.NONE, this)).getType() != Type.BLOCK)) {
                    this.looked.add(c);
                }
            }
        }
    }

    private void listen(ServerLevel sl, TripodEntity owner) {
        for (ServerPlayer p : sl.players()) {
            if (owner.friendly(p)) continue;
            if (!p.isSpectator() && p.isAlive() && !Vision.seeing(p)) {
                Vec3 was = this.heardAt.put(p.getUUID(), p.position());
                if (was != null
                    && !p.isCrouching()
                    && !(p.distanceTo(this) > 14.0)
                    && !(p.position().distanceTo(was) < 0.6)
                    && this.tickCount - this.heardT >= 40) {
                    this.heardT = this.tickCount;
                    double a = this.random.nextDouble() * Math.PI * 2.0;
                    double r = this.random.nextDouble() * 2.5;
                    Vec3 guess = p.position().add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
                    this.target = guess;
                    this.looked.removeIf(c -> c.distToCenterSqr(guess) < 36.0);
                    if (this.goTo(sl, guess)) {
                        this.look = guess.subtract(this.position()).normalize();
                        sl.playSound(null, this.getX(), this.getY(), this.getZ(), (SoundEvent)Tripode.CLICK.get(), SoundSource.HOSTILE, 1.2F, 1.6F);
                    }

                    return;
                }
            }
        }
    }

    private void watch(ServerLevel sl, TripodEntity owner) {
        for (ServerPlayer p : sl.players()) {
            if (owner.friendly(p)) continue;
            if (this.sees(sl, p)) {
                this.seen = p;
                this.entityData.set(DATA_ALERT, true);
                this.setPhase(ProbeEntity.Phase.FOUND);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 3.0F, 0.6F);
                owner.startle();
                owner.brain.probeFound(p);
                return;
            }
        }
    }

    private boolean sees(ServerLevel sl, ServerPlayer p) {
        if (!p.isSpectator() && p.isAlive() && !p.isInvisible() && !Vision.seeing(p)) {
            Vec3 eye = this.position();
            Vec3 at = p.getEyePosition();
            Vec3 to = at.subtract(eye);
            double d = to.length();
            boolean hidden = p.isCrouching() && sl.getBrightness(LightLayer.BLOCK, p.blockPosition()) < 5 && !skyOver(sl, p.blockPosition());
            if (d > (hidden ? 5.0 : 16.0)) {
                return false;
            } else {
                return d > 2.5 && to.scale(1.0 / d).dot(this.look) < 0.35
                    ? false
                    : sl.clip(new ClipContext(eye, at, Block.VISUAL, Fluid.NONE, this)).getType() != Type.BLOCK;
            }
        } else {
            return false;
        }
    }

    private void setPhase(ProbeEntity.Phase p) {
        this.phase = p;
        this.phaseT = 0;
        if (p == ProbeEntity.Phase.RETRACT) {
            this.entityData.set(DATA_BACK, true);
            this.playSound(SoundEvents.PISTON_CONTRACT, 2.0F, 0.5F);
        }
    }

    public boolean hurt(DamageSource source, float amount) {
        if (!source.is(DamageTypes.IN_WALL) && !source.is(DamageTypes.FALL) && !source.is(DamageTypes.FLY_INTO_WALL)) {
            boolean hurt = super.hurt(source, amount);
            if (hurt
                && this.level() instanceof ServerLevel sl
                && source.getEntity() instanceof ServerPlayer p
                && sl.getEntity(this.ownerId()) instanceof TripodEntity t && t.autonomous() && !t.friendly(p)) {
                this.entityData.set(DATA_ALERT, true);
                t.brain.probeFound(p);
            }

            if (hurt && !this.level().isClientSide && this.phase != ProbeEntity.Phase.RETRACT) {
                this.setPhase(ProbeEntity.Phase.RETRACT);
                this.playSound(SoundEvents.IRON_GOLEM_HURT, 1.5F, 1.6F);
            }

            return hurt;
        } else {
            return false;
        }
    }

    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY(), this.getZ(), 20, 0.4, 0.4, 0.4, 0.05);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY(), this.getZ(), 30, 0.4, 0.4, 0.4, 0.3);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.5F, 1.6F);
            if (sl.getEntity(this.ownerId()) instanceof TripodEntity t) {
                t.brain.probeDone();
            }
        }
    }

    protected void tickDeath() {
        if (!this.level().isClientSide) {
            this.discard();
        }
    }

    public boolean shouldBeSaved() {
        return false;
    }

    public boolean isPushable() {
        return false;
    }

    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    public String describe() {
        return "probe "
            + this.phase
            + " t="
            + this.phaseT
            + " way "
            + this.wayAt
            + "/"
            + this.way.size()
            + " taken "
            + this.taken.size()
            + " inside "
            + this.inside.size();
    }

    public static enum Phase {
        DEPLOY,
        SEARCH,
        FOUND,
        RETRACT;
    }
}
