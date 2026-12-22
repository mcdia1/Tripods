package com.dadjo.tripode.mech;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.crawler.CrawlerRig;
import com.dadjo.tripode.crawler.SurfaceCrawler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.MoveFunction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.entity.PartEntity;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

public class MechEntity extends Mob implements CrawlerRig.Host {
    private static final EntityDataAccessor<Byte> DATA_SURFACE = SynchedEntityData.defineId(MechEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Quaternionf> DATA_FRAME = SynchedEntityData.defineId(MechEntity.class, EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Boolean> DATA_TOO_NARROW = SynchedEntityData.defineId(MechEntity.class, EntityDataSerializers.BOOLEAN);
    public static final float MAX_HEALTH = 120.0F;
    public static final double EYE_UP = 0.1;
    public static final double EYE_FORWARD = 1.08;
    private static final double EYE_CLEAR = 0.3;
    private static final int REPAIR_EVERY = 40;
    private static final int REPAIR_AFTER = 200;
    private static final double VIEW_TILT_RATE = 5.0;
    private static final double VIEW_TILT_MAX = 1.7;
    private static final double VIEW_ALIGN_RATE = 3.0;
    private static final double EYE_SMOOTHING = 0.55;
    public CrawlerRig rig;
    private final Quaternionf shownFrame = new Quaternionf();
    private long shownAt;
    public int pilotedFor;
    private final MechDrive drive = new MechDrive(this);
    private int stepIn;
    private Vec3 lastAt = Vec3.ZERO;
    private boolean falling;
    private Vec3 shownEye;
    private final MechBody body;
    private final PartEntity<?>[] parts;
    public float testForward;
    public float testYaw;
    public boolean testJump;

    public MechEntity(EntityType<? extends MechEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.body = new MechBody(this);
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

    public MechBody body() {
        return this.body;
    }

    public void tick() {
        super.tick();
        Vec3 n = SurfaceCrawler.normal(this.getSurface());
        Vec3 c = this.position().add(0.0, 0.45, 0.0).add(n.scale(1.41));
        this.body.setPos(c.x, c.y - 1.1F, c.z);
    }

    public static Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 120.0)
            .add(Attributes.ARMOR, 8.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.MOVEMENT_SPEED, 0.33)
            .add(Attributes.STEP_HEIGHT, 1.1);
    }

    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SURFACE, (byte)Direction.UP.get3DDataValue());
        builder.define(DATA_FRAME, new Quaternionf());
        builder.define(DATA_TOO_NARROW, false);
    }

    @Override
    public Direction getSurface() {
        return Direction.from3DDataValue((Byte)this.entityData.get(DATA_SURFACE));
    }

    public void placedOn(Direction face) {
        this.drive.turnTo(face);
        this.surfaceChanged();
    }

    void surfaceChanged() {
        this.entityData.set(DATA_SURFACE, (byte)this.drive.face.get3DDataValue());
        this.entityData.set(DATA_FRAME, new Quaternionf(this.drive.frame));
    }

    void setBlockedByNarrow(boolean blocked) {
        if ((Boolean)this.entityData.get(DATA_TOO_NARROW) != blocked) {
            this.entityData.set(DATA_TOO_NARROW, blocked);
        }
    }

    public boolean blockedByNarrow() {
        return (Boolean)this.entityData.get(DATA_TOO_NARROW);
    }

    void leapt() {
        this.falling = true;
        this.playSound(SoundEvents.PISTON_EXTEND, 1.0F, 0.6F);
    }

    boolean isFalling() {
        return this.falling;
    }

    public Player pilot() {
        return this.getFirstPassenger() instanceof Player p ? p : null;
    }

    private static Vec3 lookIn(Quaternionf frame, float yaw, float pitch) {
        float y = yaw * (float) (Math.PI / 180.0);
        float p = pitch * (float) (Math.PI / 180.0);
        Vector3f f = new Vector3f(-Mth.sin(y) * Mth.cos(p), -Mth.sin(p), Mth.cos(y) * Mth.cos(p));
        frame.transform(f);
        return new Vec3(f);
    }

    public Quaternionf frame() {
        return this.level().isClientSide ? new Quaternionf((Quaternionfc)this.entityData.get(DATA_FRAME)) : new Quaternionf(this.drive.frame);
    }

    public Quaternionf shownFrame() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - this.shownAt) / 1.0E9);
        this.shownAt = now;
        Quaternionf real = (Quaternionf)this.entityData.get(DATA_FRAME);
        Vector3f wantUp = this.rig != null && this.rig.up != null ? this.rig.up.toVector3f() : real.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        wantUp.normalize();
        Vector3f up = this.shownFrame.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        float angle = up.angle(wantUp);
        if (angle > 1.0E-4F) {
            double step = Math.min(angle * (1.0 - Math.exp(-5.0 * dt)), 1.7 * dt);
            Vector3f axis = up.cross(wantUp, new Vector3f());
            if (axis.lengthSquared() < 1.0E-6F) {
                axis = this.shownFrame.transform(new Vector3f(1.0F, 0.0F, 0.0F));
            }

            this.shownFrame.premul(new Quaternionf().rotationAxis((float)step, axis.normalize())).normalize();
        }

        up = this.shownFrame.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f realUp = real.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        if (up.dot(realUp) > 0.85F) {
            Vector3f a = this.shownFrame.transform(new Vector3f(0.0F, 0.0F, 1.0F));
            Vector3f b = real.transform(new Vector3f(0.0F, 0.0F, 1.0F));
            a.sub(new Vector3f(up).mul(a.dot(up)));
            b.sub(new Vector3f(up).mul(b.dot(up)));
            if (a.lengthSquared() > 0.01F && b.lengthSquared() > 0.01F) {
                float twist = (float)Math.atan2(a.cross(b, new Vector3f()).dot(up), a.dot(b));
                this.shownFrame.premul(new Quaternionf().rotationAxis((float)(twist * (1.0 - Math.exp(-3.0 * dt))), up)).normalize();
            }
        }

        return new Quaternionf(this.shownFrame);
    }

    @Override
    public double surfaceGuide() {
        return 0.7;
    }

    @Override
    public Vec3 rigHeading(float pt) {
        Player p = this.pilot();
        return p == null ? null : lookIn(this.level().isClientSide ? this.shownFrame : this.drive.frame, p.getViewYRot(pt), 0.0F);
    }

    public Quaternionf lastShownFrame() {
        return new Quaternionf(this.shownFrame);
    }

    @Override
    public Vec3 rigLook(float pt) {
        Player p = this.pilot();
        return p == null ? null : lookIn(this.level().isClientSide ? this.shownFrame : this.drive.frame, p.getViewYRot(pt), p.getViewXRot(pt));
    }

    protected void customServerAiStep() {
        super.customServerAiStep();
        Player p = this.pilot();
        float forward = this.testForward == 0.0F && p != null ? p.zza : this.testForward;
        float strafe = p != null ? p.xxa : 0.0F;
        float yaw = p != null ? p.getYRot() : this.testYaw;
        float pitch = p != null ? p.getXRot() : 0.0F;
        boolean jump = p != null ? p.jumping : this.testJump;
        Vec3 heading = lookIn(this.drive.frame, yaw, 0.0F);
        Vec3 left = lookIn(this.drive.frame, yaw - 90.0F, 0.0F);
        Vec3 wish = heading.scale(forward).add(left.scale(strafe));
        if (wish.lengthSqr() > 1.0) {
            wish = wish.normalize();
        }

        if (this.falling && (this.onGround() || this.horizontalCollision || this.verticalCollision)) {
            this.falling = false;
        }

        this.drive.tick(wish, jump, lookIn(this.drive.frame, yaw, pitch));
        if (!this.isNoGravity() && this.getDeltaMovement().y < -0.3) {
            this.falling = true;
        }

        if (this.isNoGravity()) {
            this.falling = false;
        }

        this.fallDistance = 0.0F;
        this.steps();
        if (this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth() && this.tickCount - this.getLastHurtByMobTimestamp() > 200 && this.hurtTime == 0
            )
         {
            this.heal(1.0F);
        }
    }

    private void steps() {
        double speed = this.position().distanceTo(this.lastAt);
        this.lastAt = this.position();
        if (--this.stepIn <= 0 && !(speed < 0.03)) {
            this.stepIn = speed > 0.2 ? 5 : 8;
            this.level()
                .playSound(
                    null, this.getX(), this.getY(), this.getZ(), SoundEvents.IRON_GOLEM_STEP, SoundSource.NEUTRAL, 0.5F, 1.3F + this.random.nextFloat() * 0.2F
                );
        }
    }

    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.isVehicle()) {
            return InteractionResult.PASS;
        } else if (player.isSecondaryUseActive()) {
            if (!this.level().isClientSide) {
                ItemStack stack = MechItem.of(this);
                if (!player.addItem(stack)) {
                    this.spawnAtLocation(stack);
                }

                this.playSound(SoundEvents.PISTON_CONTRACT, 1.0F, 0.7F);
                this.discard();
            }

            return InteractionResult.sidedSuccess(this.level().isClientSide);
        } else {
            if (!this.level().isClientSide) {
                player.startRiding(this);
                this.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.2F, 0.6F);
            }

            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
    }

    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty() && passenger instanceof Player;
    }

    public boolean shouldRiderSit() {
        return false;
    }

    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        this.pilotedFor = 0;
        if (passenger instanceof Player p) {
            this.shownFrame.set((Quaternionfc)this.entityData.get(DATA_FRAME));
            Quaternionf inverse = this.frame().invert();
            Vector3f look = p.getLookAngle().toVector3f();
            inverse.transform(look);
            setLook(p, new Vec3(look));
        }
    }

    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof Player p) {
            setLook(p, lookIn(this.frame(), p.getYRot(), p.getXRot()));
            p.fallDistance = 0.0F;
        }
    }

    private static void setLook(Player p, Vec3 look) {
        float yaw = (float)(Mth.atan2(-look.x, look.z) * (180.0F / (float)Math.PI));
        float pitch = (float)(-Math.asin(Mth.clamp(look.y, -1.0, 1.0)) * (180.0F / (float)Math.PI));
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
        p.setYHeadRot(yaw);
        p.yBodyRot = yaw;
    }

    private Vec3 eyeAt() {
        Quaternionf frame = this.level().isClientSide ? this.shownFrame : this.drive.frame;
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        frame.transform(up);
        Vec3 n = new Vec3(up);
        Vec3 c = this.position().add(0.0, 0.45, 0.0);
        Vec3 want = this.level().isClientSide && this.rig != null && this.rig.center != null
            ? this.rig.center.add(this.rig.up.scale(0.1)).add(this.rig.fwd.scale(1.08))
            : c.add(n.scale(1.41));
        Vec3 to = want.subtract(c);
        double dist = to.length();
        if (dist < 0.001) {
            return c;
        } else {
            BlockHitResult hit = this.level().clip(new ClipContext(c, want.add(to.scale(0.3 / dist)), Block.COLLIDER, Fluid.NONE, this));
            return hit.getType() == Type.MISS ? want : c.add(to.scale(Math.max(0.0, hit.getLocation().distanceTo(c) - 0.3) / dist));
        }
    }

    protected void positionRider(Entity passenger, MoveFunction move) {
        Vec3 eye = this.eyeAt();
        if (this.level().isClientSide) {
            this.shownEye = this.shownEye != null && !(this.shownEye.distanceToSqr(eye) > 9.0) ? this.shownEye.lerp(eye, 0.55) : eye;
            eye = this.shownEye;
        }

        move.accept(passenger, eye.x, eye.y - passenger.getEyeHeight(), eye.z);
    }

    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        Vec3 n = SurfaceCrawler.normal(this.getSurface());
        Vec3[] tries = new Vec3[]{
            n,
            new Vec3(1.0, 0.0, 0.0),
            new Vec3(-1.0, 0.0, 0.0),
            new Vec3(0.0, 0.0, 1.0),
            new Vec3(0.0, 0.0, -1.0),
            new Vec3(0.0, 1.0, 0.0),
            new Vec3(0.0, -1.0, 0.0)
        };

        for (double r : new double[]{1.0, 2.0}) {
            for (Vec3 dir : tries) {
                Vec3 at = this.position().add(dir.scale(r));
                BlockPos below = BlockPos.containing(at);
                double floor = this.level().getBlockFloorHeight(below);
                if (!DismountHelper.isBlockFloorValid(floor)) {
                    floor = 0.0;
                }

                Vec3 feet = new Vec3(at.x, below.getY() + floor, at.z);
                AABB box = rider.getLocalBoundsForPose(rider.getPose()).move(feet);
                if (DismountHelper.canDismountTo(this.level(), rider, box)) {
                    return feet;
                }
            }
        }

        return this.position();
    }

    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 40, 0.8, 0.5, 0.8, 0.05);
            sl.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0, this.getZ(), 3, 0.5, 0.3, 0.5, 0.0);
        }

        super.die(source);
        this.ejectPassengers();
    }

    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        this.spawnAtLocation(new ItemStack((ItemLike)Tripode.PLATE.get(), 2));
        this.spawnAtLocation(new ItemStack((ItemLike)Tripode.SERVO.get(), 1));
    }

    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Surface", (byte)this.drive.face.get3DDataValue());
        tag.putFloat("FrameX", this.drive.frame.x);
        tag.putFloat("FrameY", this.drive.frame.y);
        tag.putFloat("FrameZ", this.drive.frame.z);
        tag.putFloat("FrameW", this.drive.frame.w);
    }

    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Surface")) {
            this.drive.face = Direction.from3DDataValue(tag.getByte("Surface"));
            this.drive.frame.set(tag.getFloat("FrameX"), tag.getFloat("FrameY"), tag.getFloat("FrameZ"), tag.getFloat("FrameW"));
            this.surfaceChanged();
        }
    }

    public boolean isPushable() {
        return false;
    }

    protected void doPush(Entity other) {
    }

    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(3.9000000000000004);
    }

    protected SoundEvent getAmbientSound() {
        return null;
    }

    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    protected void playStepSound(BlockPos pos, BlockState state) {
    }
}
