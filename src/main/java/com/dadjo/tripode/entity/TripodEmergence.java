package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.net.EmergenceSignal;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

public class TripodEmergence extends Entity {
    public static final int STORM = 220;
    public static final int QUAKE = 160;
    public static final int RISE_AT = 380;
    public static final int GONE = 1400;
    static final double CRACK_REACH = 42.0;
    private static final int CRACKS = 7;
    public static final int[] STRIKES = strikes();
    private static final EntityDataAccessor<Integer> DATA_START = SynchedEntityData.defineId(TripodEmergence.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_SURFACE = SynchedEntityData.defineId(TripodEmergence.class, EntityDataSerializers.VECTOR3);
    private boolean risen;
    public boolean invader;
    public boolean standby;
    public long leaveAt;
    public UUID prowlFor;
    private final double[] crackAngle = new double[7];
    private final double[] crackPhase = new double[7];
    private final double[] crackDone = new double[7];
    public static String rejected = "";

    public TripodEmergence(EntityType<? extends TripodEmergence> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;

        for (int k = 0; k < 7; k++) {
            this.crackAngle[k] = k * Math.PI * 2.0 / 7.0 + (this.random.nextDouble() - 0.5) * 0.6;
            this.crackPhase[k] = this.random.nextDouble() * 10.0;
        }
    }

    private static int[] strikes() {
        List<Integer> l = new ArrayList<>();
        int t = 14;
        int k = 0;

        while (t < 640) {
            l.add(t);
            double gap = t < 220 ? Mth.lerp(t / 220.0, 36.0, 5.0) : (t < 380 ? 6.0 : 13.0);
            t += (int)Math.max(3L, Math.round(gap + k++ * 37 % 5 - 2.0));
        }

        return l.stream().mapToInt(Integer::intValue).toArray();
    }

    public static boolean strikesAt(int t) {
        for (int s : STRIKES) {
            if (s == t) {
                return true;
            }
        }

        return false;
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT)
            || s.is(BlockTags.SAND)
            || s.is(BlockTags.BASE_STONE_OVERWORLD)
            || s.is(BlockTags.TERRACOTTA)
            || s.is(Blocks.GRAVEL)
            || s.is(Blocks.SNOW_BLOCK)
            || s.is(Blocks.SANDSTONE)
            || s.is(Blocks.RED_SANDSTONE)
            || s.is(Blocks.CLAY)
            || s.is(Blocks.PACKED_ICE)
            || s.is(Blocks.POWDER_SNOW);
    }

    private static boolean passThrough(BlockState s) {
        return s.isAir()
            || s.is(BlockTags.LOGS)
            || s.is(BlockTags.LEAVES)
            || s.canBeReplaced()
            || s.is(BlockTags.FLOWERS)
            || s.is(Blocks.BAMBOO)
            || s.is(Blocks.CACTUS)
            || s.is(Blocks.SUGAR_CANE)
            || s.is(Blocks.PUMPKIN)
            || s.is(Blocks.MELON);
    }

    private static TripodEmergence.Column column(ServerLevel sl, int x, int z) {
        sl.getChunk(x >> 4, z >> 4);
        int y = sl.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        MutableBlockPos p = new MutableBlockPos(x, y, z);

        for (int k = 0; k < 40 && p.getY() > sl.getMinBuildHeight(); k++) {
            BlockState s = sl.getBlockState(p);
            if (!s.getFluidState().isEmpty()) {
                return null;
            }

            if (!passThrough(s)) {
                if (natural(s)) {
                    return new TripodEmergence.Column((double)(p.getY() + 1), false, false);
                }

                boolean roofed = false;
                MutableBlockPos q = p.mutable();

                for (int d = 1; d <= 10 && !roofed && p.getY() - d >= sl.getMinBuildHeight(); d++) {
                    q.setY(p.getY() - d);
                    BlockState u = sl.getBlockState(q);
                    if (natural(u)) {
                        break;
                    }

                    roofed = u.isAir() || !u.getFluidState().isEmpty() || u.getCollisionShape(sl, q).isEmpty();
                }

                return new TripodEmergence.Column((double)(p.getY() + 1), true, roofed);
            }

            p.move(0, -1, 0);
        }

        return null;
    }

    public static double naturalGround(ServerLevel sl, int x, int z) {
        TripodEmergence.Column c = column(sl, x, z);
        return c == null ? Double.NaN : c.top;
    }

    public static boolean suitable(ServerLevel sl, double x, double z) {
        TripodEmergence.Column c = column(sl, Mth.floor(x), Mth.floor(z));
        if (c != null && (!c.built || !c.roofed)) {
            double y = c.top;
            double[] rings = new double[]{6.0, 12.0, 18.0, 24.0, 30.0, 36.0, 40.0};
            int outer = 0;
            int outerBad = 0;

            for (double r : rings) {
                int n = (int)Math.ceil(r * Math.PI * 2.0 / 4.0);

                for (int k = 0; k < n; k++) {
                    double a = k * Math.PI * 2.0 / n + r;
                    TripodEmergence.Column o = column(sl, Mth.floor(x + Math.cos(a) * r), Mth.floor(z + Math.sin(a) * r));
                    if (r <= 24.0) {
                        String why = o == null
                            ? "water"
                            : (!o.built || !o.roofed && !(o.top > y + 2.5) ? (!o.built && Math.abs(o.top - y) > 10.0 ? "too steep" : null) : "a building");
                        if (why != null) {
                            rejected = why + " in the hole at " + (int)r;
                            return false;
                        }
                    } else {
                        outer++;
                        if (o == null || !o.built && Math.abs(o.top - y) > 18.0) {
                            outerBad++;
                        }
                    }
                }
            }

            if (outerBad > outer * 0.15) {
                rejected = "feet ring " + outerBad + "/" + outer;
                return false;
            } else {
                return true;
            }
        } else {
            rejected = c == null ? "water at the centre" : "a building at the centre";
            return false;
        }
    }

    public static Vec3 findSpot(ServerLevel sl, double x, double z, double within) {
        for (double r = 0.0; r <= within; r += 8.0) {
            int n = r == 0.0 ? 1 : (int)Math.ceil(r * Math.PI * 2.0 / 8.0);

            for (int k = 0; k < n; k++) {
                double a = k * Math.PI * 2.0 / n;
                double px = x + Math.cos(a) * r;
                double pz = z + Math.sin(a) * r;
                if (suitable(sl, px, pz)) {
                    return new Vec3(Mth.floor(px) + 0.5, naturalGround(sl, Mth.floor(px), Mth.floor(pz)), Mth.floor(pz) + 0.5);
                }
            }
        }

        return null;
    }

    public static TripodEmergence wake(ServerLevel sl, Vec3 surface) {
        TripodEmergence a = (TripodEmergence)((EntityType)Tripode.EMERGENCE.get()).create(sl);
        if (a == null) {
            return null;
        } else {
            a.setPos(surface.x, surface.y, surface.z);
            a.entityData.set(DATA_SURFACE, surface.toVector3f());
            a.entityData.set(DATA_START, (int)sl.getGameTime());
            if (!sl.addFreshEntity(a)) return null;
            a.keepAwake(sl);
            EmergenceSignal signal = new EmergenceSignal(surface.x, surface.y, surface.z, sl.getGameTime());

            for (ServerPlayer pl : sl.players()) {
                if (pl.position().distanceTo(surface) < 1200.0 && pl.connection.hasChannel(EmergenceSignal.TYPE)) {
                    PacketDistributor.sendToPlayer(pl, signal, new CustomPacketPayload[0]);
                }
            }

            return a;
        }
    }

    void keepAwake(ServerLevel sl) {
        sl.getChunkSource().addRegionTicket(TripodBrain.AWAKE, this.chunkPosition(), 6, this.getId());
    }

    public Vec3 surface() {
        return new Vec3((Vector3f)this.entityData.get(DATA_SURFACE));
    }

    public long start() {
        return ((Integer)this.entityData.get(DATA_START)).intValue();
    }

    public double age(float partialTick) {
        return (float)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_START)).intValue()) + partialTick;
    }

    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel sl) {
            int var8 = (int)this.age(0.0F);
            Vec3 s = this.surface();
            if (var8 % 20 == 0) {
                this.keepAwake(sl);
            }

            if (strikesAt(var8)) {
                this.strike(sl, s, var8);
            }

            if (var8 < 640 && var8 % 23 == 0 && this.random.nextFloat() < 0.6F) {
                this.strikeAround(sl, s);
            }

            if (var8 == 220) {
                for (ServerPlayer pl : sl.players()) {
                    double d = pl.position().distanceTo(s);
                    if (d < 1200.0) {
                        pl.playNotifySound(SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, (float)Mth.clamp(1.1 - d / 500.0, 0.25, 1.0), 0.45F);
                    }
                }
            }

            if (var8 >= 220 && var8 < 380) {
                this.quake(sl, s, var8);
            }

            // A restored standby event may resume after the exact trigger tick.
            if (!this.risen && (var8 == RISE_AT || this.standby && var8 > RISE_AT)) {
                this.rise(sl, s);
            }

            if (var8 > 1400) {
                this.discard();
            }
        }
    }

    private void strike(ServerLevel sl, Vec3 s, int t) {
        LightningBolt bolt = (LightningBolt)EntityType.LIGHTNING_BOLT.create(sl);
        if (bolt != null) {
            bolt.moveTo(s.x + (this.random.nextDouble() - 0.5) * 3.0, s.y, s.z + (this.random.nextDouble() - 0.5) * 3.0);
            bolt.setVisualOnly(true);
            sl.addFreshEntity(bolt);
        }

        for (ServerPlayer pl : sl.players()) {
            double d = pl.position().distanceTo(s);
            if (d > 120.0 && d < 1200.0 && this.random.nextFloat() < 0.6F) {
                pl.playNotifySound(
                    SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, (float)Mth.clamp(1.1 - d / 600.0, 0.2, 0.9), 0.6F + this.random.nextFloat() * 0.3F
                );
            }
        }

        if (t >= 180) {
            for (ServerPlayer plx : sl.players()) {
                sl.sendParticles(plx, ParticleTypes.LARGE_SMOKE, true, s.x, s.y + 0.5, s.z, 10, 1.5, 0.3, 1.5, 0.03);
            }
        }
    }

    private void strikeAround(ServerLevel sl, Vec3 s) {
        LightningBolt bolt = (LightningBolt)EntityType.LIGHTNING_BOLT.create(sl);
        if (bolt != null) {
            double a = this.random.nextDouble() * Math.PI * 2.0;
            double r = 25.0 + this.random.nextDouble() * 70.0;
            double x = s.x + Math.cos(a) * r;
            double z = s.z + Math.sin(a) * r;
            double y = TripodEntity.groundAt(sl, x, z, s.y + 40.0);
            bolt.moveTo(x, Double.isNaN(y) ? s.y : y, z);
            bolt.setVisualOnly(true);
            sl.addFreshEntity(bolt);
        }
    }

    private void quake(ServerLevel sl, Vec3 s, int t) {
        double reach = 42.0 * Math.pow((t - 220 + 1) / 160.0, 0.7);

        for (int k = 0; k < 7; k++) {
            for (double r = this.crackDone[k] + 0.6; r <= reach; r += 0.6) {
                double a = this.crackAngle[k] + 0.22 * Math.sin(r * 0.35 + this.crackPhase[k]);
                this.crack(sl, s.x + Math.cos(a) * r, s.z + Math.sin(a) * r, s.y, r);
                this.crackDone[k] = r;
            }
        }

        int pops = 1 + (t - 220) / 40;

        for (int i = 0; i < pops; i++) {
            double a = this.random.nextDouble() * Math.PI * 2.0;
            double r = Math.sqrt(this.random.nextDouble()) * 20.0;
            BlockPos p = top(sl, s.x + Math.cos(a) * r, s.z + Math.sin(a) * r, s.y);
            if (p != null) {
                BlockState st = sl.getBlockState(p);
                if (sl.getBlockState(p.above()).isAir() || sl.getBlockState(p.above()).canBeReplaced()) {
                    sl.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);
                    FallingBlockEntity f = FallingBlockEntity.fall(sl, p, st);
                    f.setDeltaMovement((this.random.nextDouble() - 0.5) * 0.1, 0.25 + this.random.nextDouble() * 0.3, (this.random.nextDouble() - 0.5) * 0.1);
                    f.dropItem = false;
                }
            }
        }

        if (t % 6 == 0) {
            for (ServerPlayer pl : sl.players()) {
                sl.sendParticles(pl, ParticleTypes.CAMPFIRE_COSY_SMOKE, true, s.x, s.y + 0.5, s.z, 3, 6.0, 0.2, 6.0, 0.01);
            }
        }

        if (t % 18 == 0) {
            sl.playSound(null, s.x, s.y, s.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 10.0F, 0.35F + this.random.nextFloat() * 0.15F);
        }
    }

    private static BlockPos top(ServerLevel sl, double x, double z, double near) {
        double y = TripodEntity.groundAt(sl, x, z, near + 12.0);
        if (Double.isNaN(y)) {
            return null;
        } else {
            BlockPos p = BlockPos.containing(x, Math.floor(y) - 1.0, z);
            BlockState s = sl.getBlockState(p);
            return !s.isAir() && !s.hasBlockEntity() && !(s.getDestroySpeed(sl, p) < 0.0F) && s.getFluidState().isEmpty() ? p : null;
        }
    }

    private void crack(ServerLevel sl, double x, double z, double near, double r) {
        BlockPos p = top(sl, x, z, near);
        if (p != null) {
            BlockState was = sl.getBlockState(p);
            int depth = r < 21.0 ? 3 : (r < 33.6 ? 2 : 1);
            BlockState above = sl.getBlockState(p.above());
            if (!above.isAir() && above.canBeReplaced()) {
                sl.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);
            }

            for (int d = 0; d < depth; d++) {
                BlockPos q = p.below(d);
                BlockState s = sl.getBlockState(q);
                if (s.hasBlockEntity() || s.getDestroySpeed(sl, q) < 0.0F) {
                    break;
                }

                sl.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
            }

            for (int i = 0; i < 2; i++) {
                BlockPos side = p.offset(this.random.nextInt(3) - 1, 0, this.random.nextInt(3) - 1);
                BlockState s = sl.getBlockState(side);
                if (!s.isAir() && !s.hasBlockEntity() && s.getDestroySpeed(sl, side) >= 0.0F && s.getFluidState().isEmpty() && this.random.nextFloat() < 0.5F) {
                    sl.setBlock(side, (this.random.nextBoolean() ? Blocks.COARSE_DIRT : Blocks.GRAVEL).defaultBlockState(), 2);
                }
            }

            for (ServerPlayer pl : sl.players()) {
                sl.sendParticles(
                    pl, new BlockParticleOption(ParticleTypes.BLOCK, was), true, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 8, 0.4, 0.3, 0.4, 0.15
                );
            }

            if (this.random.nextFloat() < 0.15F) {
                sl.playSound(null, p, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 4.0F, 0.5F);
            }
        }
    }

    private void rise(ServerLevel sl, Vec3 s) {
        this.risen = true;
        TripodEntity tripod = (TripodEntity)((EntityType)Tripode.TRIPOD.get()).create(sl);
        LogUtils.getLogger().info("Tripode: one wakes and comes up at {}", BlockPos.containing(s));
        if (tripod != null) {
            ServerPlayer near = this.prowlFor != null && sl.getPlayerByUUID(this.prowlFor) instanceof ServerPlayer sp ? sp : null;
            if (near == null) {
                double best = 360000.0;

                for (ServerPlayer pl : sl.players()) {
                    if (!pl.isSpectator() && pl.isAlive()) {
                        double d = pl.distanceToSqr(s);
                        if (d < best) {
                            best = d;
                            near = pl;
                        }
                    }
                }
            }

            float yaw = near == null ? this.random.nextFloat() * 360.0F : (float)Math.toDegrees(Math.atan2(-(near.getX() - s.x), near.getZ() - s.z));
            tripod.moveTo(s.x, s.y - 40.0, s.z, yaw, 0.0F);
            if (this.standby) {
                tripod.initializeStandby();
            } else {
                tripod.invader = this.invader;
                tripod.leaveAt = this.leaveAt;
                tripod.brain.prowlFor = this.prowlFor;
                if (near != null) tripod.brain.closeInFirst(near);
            }

            if (!sl.addFreshEntity(tripod)) return;
            tripod.keepAwake(sl);
            tripod.startDeploy(s, s.y);
        }
    }

    public boolean shouldRenderAtSqrDistance(double distance) {
        return false;
    }

    protected void defineSynchedData(Builder builder) {
        builder.define(DATA_START, 0);
        builder.define(DATA_SURFACE, new Vector3f());
    }

    protected void readAdditionalSaveData(CompoundTag tag) {
        this.risen = tag.getBoolean("Risen");
        this.standby = tag.getBoolean("Standby");
        if (this.standby && !this.risen && tag.contains("CrackAngle0")) {
            for (int i = 0; i < CRACKS; i++) {
                crackAngle[i] = tag.getDouble("CrackAngle" + i);
                crackPhase[i] = tag.getDouble("CrackPhase" + i);
                crackDone[i] = tag.getDouble("CrackDone" + i);
            }
        }
        this.invader = tag.getBoolean("Invader");
        this.leaveAt = tag.getLong("LeaveAt");
        if (tag.hasUUID("ProwlFor")) {
            this.prowlFor = tag.getUUID("ProwlFor");
        }

        this.entityData.set(DATA_SURFACE, new Vector3f(tag.getFloat("SurfX"), tag.getFloat("SurfY"), tag.getFloat("SurfZ")));
        this.entityData.set(DATA_START, (int)(this.level().getGameTime() - tag.getInt("Age")));
    }

    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Risen", this.risen);
        tag.putBoolean("Standby", this.standby);
        // Continue the existing fissures on reload instead of opening another random set.
        if (this.standby && !this.risen) {
            for (int i = 0; i < CRACKS; i++) {
                tag.putDouble("CrackAngle" + i, crackAngle[i]);
                tag.putDouble("CrackPhase" + i, crackPhase[i]);
                tag.putDouble("CrackDone" + i, crackDone[i]);
            }
        }
        tag.putBoolean("Invader", this.invader);
        tag.putLong("LeaveAt", this.leaveAt);
        if (this.prowlFor != null) {
            tag.putUUID("ProwlFor", this.prowlFor);
        }

        Vector3f s = (Vector3f)this.entityData.get(DATA_SURFACE);
        tag.putFloat("SurfX", s.x);
        tag.putFloat("SurfY", s.y);
        tag.putFloat("SurfZ", s.z);
        tag.putInt("Age", (int)this.age(0.0F));
    }

    private record Column(double top, boolean built, boolean roofed) {
    }
}
