package com.dadjo.tripode.crawler;

import com.dadjo.tripode.entity.TripodSafety;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.net.PilotCommand;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.vision.Vision;
import com.mojang.logging.LogUtils;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.joml.Vector3f;

public class CrawlerEntity extends Monster implements CrawlerRig.Host {
    private static final EntityDataAccessor<Byte> DATA_SURFACE = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_CLAMBER_AT = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_RIM = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_AXIS = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_OUT = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_CAPTIVE = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_STRUGGLE = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_BURROW_AT = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_QUIET = SynchedEntityData.defineId(CrawlerEntity.class, EntityDataSerializers.BOOLEAN);
    static final double CHASE = 1.0;
    private static final int EMERGE = 30;
    private static final int LOST_TIMEOUT = 300;
    public CrawlerRig rig;
    public final SurfaceCrawler crawler = new SurfaceCrawler(this);
    public UUID ownerId;
    private UUID targetId;
    private byte command;
    private UUID focus;
    private Vec3 post;
    private long strikeAt;
    final CrawlerMind mind = new CrawlerMind(this);
    final Capture capture = new Capture(this);
    private int captiveSeenAt;
    public String debugName;
    private int age;
    private int noTarget;
    private Vec3 clamberExit;
    private static final byte CRY_EVENT = 61;
    private static final int CRY_TICKS = 26;
    private final CrawlerBody body;
    private final PartEntity<?>[] parts;
    private int voiceIn;
    private boolean sawTarget;
    private long criedAt = -4611686018427387904L;
    private int leaveIn = -1;

    public CrawlerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.body = new CrawlerBody(this);
        this.parts = new PartEntity[]{this.body};
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
    }

    public void setId(int id) {
        super.setId(id);
        if (this.body != null) {
            this.body.setId(id + 1);
        }
    }

    public boolean isMultipartEntity() {
        return true;
    }

    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    public CrawlerBody body() {
        return this.body;
    }

    public void tick() {
        super.tick();
        double t = this.clamberTime(0.0F);
        Vec3 c = t >= 0.0
            ? Clamber.center(this.clamberRim(), this.clamberAxis(), this.clamberHeading(), t)
            : this.position().add(0.0, 0.45, 0.0).add(SurfaceCrawler.normal(this.getSurface()).scale(0.79));
        this.body.setPos(c.x, c.y - 0.95F, c.z);
    }

    @Override
    public double cryJaw(float partialTick) {
        double t = (float)(this.level().getGameTime() - this.criedAt) + partialTick;
        return !(t < 0.0) && !(t > 26.0) ? Math.sin(Math.PI * t / 26.0) * (0.7 + 0.1 * Math.sin(t * 2.6)) : 0.0;
    }

    public void handleEntityEvent(byte event) {
        if (event == 61) {
            this.criedAt = this.level().getGameTime();
        } else {
            super.handleEntityEvent(event);
        }
    }

    void cry() {
        this.level()
            .playSound(
                null, this.getX(), this.getY(), this.getZ(), (SoundEvent)Tripode.CRY.get(), SoundSource.HOSTILE, 5.0F, 0.97F + this.random.nextFloat() * 0.12F
            );
        this.level().broadcastEntityEvent(this, (byte)61);
        this.voiceIn = 70 + this.random.nextInt(70);
    }

    void shriek() {
        this.level()
            .playSound(
                null,
                this.getX(),
                this.getY(),
                this.getZ(),
                (SoundEvent)Tripode.SCREAM.get(),
                SoundSource.HOSTILE,
                6.0F,
                1.05F + this.random.nextFloat() * 0.1F
            );
        this.level().broadcastEntityEvent(this, (byte)61);
        this.voiceIn = 70 + this.random.nextInt(70);
    }

    public boolean quiet() {
        return (Boolean)this.entityData.get(DATA_QUIET);
    }

    void voiceOnStrike() {
        if (this.voiceIn < 50) {
            this.cry();
        }
    }

    private void voice(boolean sees, boolean quiet) {
        if (quiet) {
            this.sawTarget = false;
            if (this.voiceIn > 0) {
                this.voiceIn--;
            }
        } else {
            boolean spotted = sees && !this.sawTarget;
            this.sawTarget = sees;
            this.voiceIn--;
            if (sees) {
                if (this.voiceIn <= 0 || spotted && this.voiceIn < 60) {
                    this.cry();
                }
            } else if (this.voiceIn <= 0) {
                this.level()
                    .playSound(
                        null,
                        this.getX(),
                        this.getY(),
                        this.getZ(),
                        (SoundEvent)Tripode.PROWL.get(),
                        SoundSource.HOSTILE,
                        3.0F,
                        0.95F + this.random.nextFloat() * 0.15F
                    );
                this.voiceIn = 120 + this.random.nextInt(120);
            }
        }
    }

    public void send(UUID owner, UUID target, Vec3 startingGuess) {
        this.ownerId = owner;
        this.targetId = TripodSafety.protects(this, target) ? null : target;
        this.mind.guess(startingGuess);
    }

    public void clamberOut(Vec3 rim, Vec3 axis, Vec3 toward, Vec3 exit) {
        Vec3 out = toward.subtract(axis.scale(toward.dot(axis)));
        if (out.lengthSqr() < 1.0E-4) {
            out = Math.abs(axis.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0).subtract(axis.scale(axis.y));
        }

        out = out.normalize();
        this.entityData.set(DATA_RIM, rim.toVector3f());
        this.entityData.set(DATA_AXIS, axis.toVector3f());
        this.entityData.set(DATA_OUT, out.toVector3f());
        this.entityData.set(DATA_CLAMBER_AT, (int)this.level().getGameTime());
        this.clamberExit = exit;
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setYRot((float)(Math.atan2(out.z, out.x) * (180.0F / (float)Math.PI)) - 90.0F);
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
        this.placeOnClamber(0.0);
    }

    @Override
    public double clamberTime(float partialTick) {
        int at = (Integer)this.entityData.get(DATA_CLAMBER_AT);
        if (at < 0) {
            return -1.0;
        } else {
            double t = (float)(this.level().getGameTime() - at) + partialTick;
            return t >= 66.0 ? -1.0 : t;
        }
    }

    public Vec3 clamberRim() {
        return new Vec3((Vector3f)this.entityData.get(DATA_RIM));
    }

    public Vec3 clamberAxis() {
        return new Vec3((Vector3f)this.entityData.get(DATA_AXIS));
    }

    public Vec3 clamberHeading() {
        return new Vec3((Vector3f)this.entityData.get(DATA_OUT));
    }

    private void placeOnClamber(double t) {
        Vec3 c = Clamber.center(this.clamberRim(), this.clamberAxis(), this.clamberHeading(), t);
        this.setPos(c.x, c.y - 1.24, c.z);
    }

    private void clamberStep() {
        int t = (int)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_CLAMBER_AT)).intValue());
        if (t >= 66) {
            this.jumpOff();
        } else {
            this.placeOnClamber(t);
            this.setDeltaMovement(Vec3.ZERO);
            if (t == 44) {
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(), (SoundEvent)Tripode.SCREAM.get(), SoundSource.HOSTILE, 8.0F, 1.0F);
            }
        }
    }

    private void jumpOff() {
        Vec3 out = this.clamberHeading();
        this.entityData.set(DATA_CLAMBER_AT, -1);
        this.noPhysics = false;
        this.setNoGravity(false);
        if (!this.level().noCollision(this) && this.clamberExit != null) {
            this.setPos(this.clamberExit.x, this.clamberExit.y, this.clamberExit.z);
        }

        this.setDeltaMovement(out.x * 0.42, 0.42, out.z * 0.42);
        this.age = 18;
        this.voiceIn = 50;
    }

    public boolean isPushable() {
        return (Integer)this.entityData.get(DATA_CLAMBER_AT) < 0 && super.isPushable();
    }

    public static Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.3806)
            .add(Attributes.ATTACK_DAMAGE, 5.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
            .add(Attributes.FOLLOW_RANGE, 64.0)
            .add(Attributes.STEP_HEIGHT, 1.3);
    }

    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SURFACE, (byte)Direction.UP.get3DDataValue());
        builder.define(DATA_CLAMBER_AT, -1);
        builder.define(DATA_RIM, new Vector3f());
        builder.define(DATA_AXIS, new Vector3f(0.0F, 1.0F, 0.0F));
        builder.define(DATA_OUT, new Vector3f(1.0F, 0.0F, 0.0F));
        builder.define(DATA_CAPTIVE, -1);
        builder.define(DATA_STRUGGLE, 0.0F);
        builder.define(DATA_QUIET, false);
        builder.define(DATA_BURROW_AT, -1);
    }

    @Override
    public Direction getSurface() {
        return Direction.from3DDataValue((Byte)this.entityData.get(DATA_SURFACE));
    }

    void setSurface(Direction face) {
        if (this.getSurface() != face) {
            this.entityData.set(DATA_SURFACE, (byte)face.get3DDataValue());
        }
    }

    @Override
    public double strikeTime(float partialTick) {
        double t = this.captureTime(partialTick);
        return t < 3.5 ? t : 1.55;
    }

    @Override
    public int strikeVictimId() {
        return (Integer)this.entityData.get(DATA_CAPTIVE);
    }

    public double captureTime(float partialTick) {
        return this.strikeVictimId() < 0 ? -1.0 : (this.tickCount - this.captiveSeenAt + partialTick) / 20.0;
    }

    public float struggleGauge() {
        return (Float)this.entityData.get(DATA_STRUGGLE);
    }

    void setCaptive(int id) {
        this.entityData.set(DATA_CAPTIVE, id);
        this.captiveSeenAt = this.tickCount;
    }

    void setStruggle(float gauge) {
        this.entityData.set(DATA_STRUGGLE, gauge);
    }

    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_CAPTIVE.equals(key)) {
            this.captiveSeenAt = this.tickCount;
        }
    }

    public void struggle(ServerPlayer p) {
        this.capture.struggle(p);
    }

    public int heaves() {
        return this.capture.heaves;
    }

    public boolean carrying() {
        return this.capture.active();
    }

    public static boolean holding(LivingEntity v) {
        return v instanceof ServerPlayer
            && !v.level().getEntitiesOfClass(CrawlerEntity.class, v.getBoundingBox().inflate(12.0), c -> c.capture.victim == v).isEmpty();
    }

    public void delivered() {
        this.crawler.stop();
        this.entityData.set(DATA_BURROW_AT, (int)this.level().getGameTime());
        this.setInvulnerable(true);
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public double burrowTime(float partialTick) {
        int at = (Integer)this.entityData.get(DATA_BURROW_AT);
        return at < 0 ? -1.0 : (float)(this.level().getGameTime() - at) + partialTick;
    }

    private void burrowStep(ServerLevel sl) {
        int t = (int)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_BURROW_AT)).intValue());
        this.crawler.stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (t >= 80) {
            this.discard();
        } else {
            double yaw = Math.toRadians(this.getYRot());
            Vec3 hole = this.position().add(-Math.sin(yaw) * 0.6, 0.0, Math.cos(yaw) * 0.6);
            BlockPos below = BlockPos.containing(hole.x, hole.y - 0.5, hole.z);
            BlockState ground = sl.getBlockState(below);
            if (ground.isAir()) {
                ground = Blocks.DIRT.defaultBlockState();
            }

            if (t % 2 == 0 && t < 72) {
                sl.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, ground), hole.x, hole.y + 0.2, hole.z, 6 + this.random.nextInt(6), 0.5, 0.15, 0.5, 0.15
                );
            }

            if (t % 5 == 0 && t < 70) {
                SoundType snd = ground.getSoundType();
                sl.playSound(null, hole.x, hole.y, hole.z, snd.getBreakSound(), SoundSource.HOSTILE, 1.2F, 0.7F + this.random.nextFloat() * 0.2F);
            }
        }
    }

    void stunned(int ticks) {
        this.mind.stun(ticks);
    }

    protected void customServerAiStep() {
        super.customServerAiStep();
        if (TripodSafety.recalled(this)) {
            this.capture.end();
            this.leave();
            return;
        }
        if ((Integer)this.entityData.get(DATA_CLAMBER_AT) >= 0) {
            this.clamberStep();
        } else if ((Integer)this.entityData.get(DATA_BURROW_AT) >= 0) {
            if (this.level() instanceof ServerLevel sl) {
                this.burrowStep(sl);
            }
        } else {
            if (command != PilotCommand.NONE) {
                executeOrder((ServerLevel)level());
            } else if (this.leaveIn > 0) {
                this.crawler.stop();
                if (--this.leaveIn == 0) {
                    this.leave();
                }
            } else {
                this.hunt();
            }

            this.crawler.tick();
        }
    }

    public boolean issue(TripodEntity machine, byte next, LivingEntity target) {
        if (!TripodSafety.belongs(machine, this) || !machine.validPilot(machine.pilot())
            || next < PilotCommand.FOLLOW || next > PilotCommand.RECALL
            || next == PilotCommand.FOCUS && !TripodSafety.enemy(this, target)) return false;
        capture.end();
        targetId = null;
        setTarget(null);
        setLastHurtByMob(null);
        leaveIn = noTarget = 0;
        crawler.stop();
        command = next;
        focus = next == PilotCommand.FOCUS ? target.getUUID() : null;
        post = next == PilotCommand.GUARD ? position() : null;
        return true;
    }

    private void executeOrder(ServerLevel sl) {
        if (ownerId == null || !(sl.getEntity(ownerId) instanceof TripodEntity parent)
            || !TripodSafety.belongs(parent, this) || !parent.validPilot(parent.pilot())) {
            crawler.stop();
            return;
        }
        if (command == PilotCommand.FOLLOW || command == PilotCommand.RECALL) {
            boolean recall = command == PilotCommand.RECALL;
            if (parent.linkDistance(this) > (recall ? 9 : 17)) {
                crawler.moveTo(new Vec3(parent.getX(), getY() + 0.5, parent.getZ()), 1.25, 3);
            } else if (recall) delivered();
            else crawler.stop();
            return;
        }
        if (command == PilotCommand.GUARD && post != null) {
            if (distanceToSqr(post) > 144) {
                crawler.moveTo(post, 1, 1);
                return;
            }
            if (tickCount % 10 == 0) {
                var nearby = sl.getEntitiesOfClass(LivingEntity.class, new AABB(post, post).inflate(10),
                    v -> TripodSafety.enemy(this, v) && hasLineOfSight(v));
                focus = nearby.stream().min(java.util.Comparator.comparingDouble(v -> distanceToSqr(v)))
                    .map(LivingEntity::getUUID).orElse(null);
            }
        }
        if (focus != null && sl.getEntity(focus) instanceof LivingEntity victim && TripodSafety.enemy(this, victim)
            && (post == null || victim.distanceToSqr(post) <= 100)) {
            Vec3 center = crawler.center();
            getLookControl().setLookAt(victim, 60, 60);
            if (victim.getBoundingBox().distanceToSqr(center) < 9 && CrawlerMind.reaches(this, victim, center)) {
                crawler.stop();
                if (sl.getGameTime() >= strikeAt) {
                    doHurtTarget(victim);
                    strikeAt = sl.getGameTime() + 20;
                }
            } else {
                crawler.moveTo(victim.position().add(0, 0.5, 0), 1.35, 0.6);
            }
        } else {
            focus = null;
            if (command == PilotCommand.FOCUS) command = PilotCommand.CEASE;
            if (post != null && distanceToSqr(post) > 4) crawler.moveTo(post, 1, 1);
            else crawler.stop();
        }
    }

    private ServerPlayer target() {
        if (this.targetId == null || TripodSafety.protects(this, targetId) || !(this.level() instanceof ServerLevel sl)) {
            return null;
        } else {
            return sl.getPlayerByUUID(this.targetId) instanceof ServerPlayer p && !p.isSpectator() && p.isAlive() && !Vision.seeing(p) ? p : null;
        }
    }

    private void hunt() {
        this.age++;
        if (this.age >= 30) {
            ServerPlayer t = this.target();
            if (t == null) {
                if (capture.active()) capture.end();
                this.crawler.stop();
                if (++this.noTarget > 300) {
                    this.leave();
                }
            } else {
                this.noTarget = 0;
                this.mind.tick(t);
                if (this.debugName != null && this.age % 40 == 0) {
                    LogUtils.getLogger()
                        .info(
                            "TRIPOD-HUNT {} age={} monstre {} joueur {} | {}",
                            new Object[]{this.debugName, this.age, this.blockPosition().toShortString(), t.blockPosition().toShortString(), this.huntState()}
                        );
                }

                if ((Boolean)this.entityData.get(DATA_QUIET) != this.mind.quiet) {
                    this.entityData.set(DATA_QUIET, this.mind.quiet);
                }

                this.voice(this.mind.fresh(this.level().getGameTime()), this.mind.quiet);
            }
        }
    }

    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide && this.capture.hurtWhileCarrying(amount)) {
            this.mind.letGoHurt();
        }

        return hurt;
    }

    public void die(DamageSource source) {
        if (!this.level().isClientSide) {
            this.capture.release();
        }

        super.die(source);
    }

    public String huntState() {
        ServerPlayer t = this.target();
        return this.mind.describe(this.level().getGameTime()) + " | target " + (t == null ? "NONE" : String.format(Locale.ROOT, "%.1f", t.distanceTo(this)));
    }

    public boolean hasHunted(String mode) {
        return this.mind.hasBeen(CrawlerMind.Mode.valueOf(mode));
    }

    public String knownBy() {
        return this.mind.knownBy;
    }

    public int dodges() {
        return this.mind.dodges;
    }

    public int ambushes() {
        return this.mind.ambushes;
    }

    public int pounces() {
        return this.mind.pounces;
    }

    public int blocksBroken() {
        return this.mind.blocksBroken;
    }

    void leave() {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.5, this.getZ(), 30, 0.5, 0.4, 0.5, 0.03);
        }

        this.discard();
    }

    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("PilotCommand", command);
        if (focus != null) tag.putUUID("PilotFocus", focus);
        if (post != null) {
            tag.putDouble("PostX", post.x);
            tag.putDouble("PostY", post.y);
            tag.putDouble("PostZ", post.z);
        }
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }

        if (this.targetId != null) {
            tag.putUUID("Hunted", this.targetId);
        }
    }

    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        command = tag.getByte("PilotCommand");
        if (tag.hasUUID("PilotFocus")) focus = tag.getUUID("PilotFocus");
        if (tag.contains("PostX")) post = new Vec3(tag.getDouble("PostX"), tag.getDouble("PostY"), tag.getDouble("PostZ"));
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }

        if (tag.hasUUID("Hunted")) {
            this.targetId = tag.getUUID("Hunted");
        }
    }

    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(2.4);
    }

    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = 160.0 * getViewScale();
        return distance < max * max;
    }

    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    protected SoundEvent getAmbientSound() {
        return null;
    }

    protected SoundEvent getHurtSound(DamageSource source) {
        return (SoundEvent)Tripode.HURT.get();
    }

    protected SoundEvent getDeathSound() {
        return (SoundEvent)Tripode.DEATH.get();
    }

    protected void playStepSound(BlockPos pos, BlockState state) {
    }

    protected float getSoundVolume() {
        return 3.5F;
    }
}
