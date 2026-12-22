package com.dadjo.tripode.turret;

import com.dadjo.tripode.Tripode;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.Entity.MoveFunction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class TurretEntity extends Entity implements PlayerRideableJumping {
    private static final EntityDataAccessor<Integer> DATA_READY_AT = SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SHOT_AT = SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.INT);
    public static final int RELOAD = 60;
    public static final float PITCH_UP = -55.0F;
    public static final float PITCH_DOWN = 12.0F;
    public static final double BARREL_UP = 1.6875;
    public static final double MUZZLE = 3.125;
    public static final double SEAT_UP = 1.4375;
    public static final double SEAT_BACK = 0.9375;
    public static final float SHELL_SPEED = 4.5F;
    private static final float BREAKS_AT = 60.0F;
    private float damage;
    public static Consumer<TurretEntity> clientTick;

    public TurretEntity(EntityType<? extends TurretEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    protected void defineSynchedData(Builder builder) {
        builder.define(DATA_READY_AT, 0);
        builder.define(DATA_SHOT_AT, -1000);
    }

    public float loaded(float pt) {
        float left = ((Integer)this.entityData.get(DATA_READY_AT)).intValue() - ((float)this.level().getGameTime() + pt);
        return Mth.clamp(1.0F - left / 60.0F, 0.0F, 1.0F);
    }

    public float sinceShot(float pt) {
        return (float)this.level().getGameTime() + pt - ((Integer)this.entityData.get(DATA_SHOT_AT)).intValue();
    }

    public Player gunner() {
        return this.getFirstPassenger() instanceof Player p ? p : null;
    }

    public LivingEntity getControllingPassenger() {
        return this.gunner();
    }

    public void tick() {
        super.tick();
        Vec3 v = this.getDeltaMovement();
        if (this.onGround() && !(v.y > 0.0)) {
            if (v.lengthSqr() > 0.0) {
                this.setDeltaMovement(Vec3.ZERO);
            }
        } else {
            this.setDeltaMovement(0.0, Math.max(-2.0, v.y - 0.08), 0.0);
            this.move(MoverType.SELF, this.getDeltaMovement());
            if (this.onGround()) {
                this.setDeltaMovement(Vec3.ZERO);
            }
        }

        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        Player p = this.gunner();
        if (p != null) {
            this.setYRot(p.getYRot());
            this.setXRot(Mth.clamp(p.getXRot(), -55.0F, 12.0F));
        }

        if (this.damage > 0.0F) {
            this.damage = Math.max(0.0F, this.damage - 0.2F);
        }

        if (this.level().isClientSide && clientTick != null) {
            clientTick.accept(this);
        }
    }

    public Vec3 aim() {
        return Vec3.directionFromRotation(this.getXRot(), this.getYRot());
    }

    public Vec3 muzzle() {
        return this.position().add(0.0, 1.6875, 0.0).add(this.aim().scale(3.125));
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!player.isSecondaryUseActive() && !this.isVehicle()) {
            if (!this.level().isClientSide && player.startRiding(this)) {
                player.displayClientMessage(Component.translatable("tripode.tourelle.aide"), true);
            }

            return InteractionResult.sidedSuccess(this.level().isClientSide);
        } else {
            return InteractionResult.PASS;
        }
    }

    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty() && passenger instanceof Player;
    }

    protected void positionRider(Entity passenger, MoveFunction move) {
        if (this.hasPassenger(passenger)) {
            Vec3 fwd = Vec3.directionFromRotation(0.0F, this.getYRot());
            Vec3 seat = this.position().add(0.0, 1.4375, 0.0).subtract(fwd.scale(0.9375));
            double lift = passenger.getVehicleAttachmentPoint(this).y;
            move.accept(passenger, seat.x, seat.y - lift, seat.z);
        }
    }

    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        Vec3 fwd = Vec3.directionFromRotation(0.0F, this.getYRot());
        return this.position().subtract(fwd.scale(1.9)).add(0.0, 0.1, 0.0);
    }

    public boolean canJump() {
        return this.gunner() != null && this.level().getGameTime() >= ((Integer)this.entityData.get(DATA_READY_AT)).intValue();
    }

    public void onPlayerJump(int power) {
    }

    public void handleStartJump(int power) {
        if (this.level() instanceof ServerLevel sl) {
            this.fire(sl);
        }
    }

    public void handleStopJump() {
    }

    public boolean fire(ServerLevel sl) {
        Player p = this.gunner();
        if (p != null && sl.getGameTime() >= ((Integer)this.entityData.get(DATA_READY_AT)).intValue()) {
            if (!p.getAbilities().instabuild) {
                int slot = -1;

                for (int i = 0; i < p.getInventory().getContainerSize() && slot < 0; i++) {
                    if (p.getInventory().getItem(i).is((Item)Tripode.SHELL_ITEM.get())) {
                        slot = i;
                    }
                }

                if (slot < 0) {
                    p.displayClientMessage(Component.translatable("tripode.tourelle.vide"), true);
                    sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 1.0F, 0.6F);
                    return false;
                }

                p.getInventory().getItem(slot).shrink(1);
            }

            ShellEntity shell = (ShellEntity)((EntityType)Tripode.SHELL.get()).create(sl);
            if (shell == null) {
                return false;
            } else {
                Vec3 dir = this.aim();
                Vec3 at = this.muzzle();
                shell.setOwner(p);
                shell.moveTo(at.x, at.y, at.z, this.getYRot(), this.getXRot());
                shell.shoot(dir.x, dir.y, dir.z, 4.5F, 0.0F);
                sl.addFreshEntity(shell);
                this.entityData.set(DATA_READY_AT, (int)sl.getGameTime() + 60);
                this.entityData.set(DATA_SHOT_AT, (int)sl.getGameTime());
                sl.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 14, 0.4, 0.4, 0.4, 0.04);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 20, 0.3, 0.3, 0.3, 0.4);
                sl.playSound(null, at.x, at.y, at.z, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3.0F, 0.75F);
                sl.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.5F, 1.4F);
                return true;
            }
        } else {
            return false;
        }
    }

    public boolean isPickable() {
        return !this.isRemoved();
    }

    public boolean isPushable() {
        return false;
    }

    public boolean hurt(DamageSource source, float amount) {
        if (!this.isInvulnerableTo(source) && !this.level().isClientSide && !this.isRemoved()) {
            if (source.getEntity() instanceof Player p && p.getAbilities().instabuild) {
                this.discard();
                return true;
            } else {
                this.damage = this.damage + (source.getEntity() instanceof Player ? amount * 6.0F + 10.0F : amount);
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.5F, 1.4F);
                if (this.damage >= 60.0F) {
                    this.spawnAtLocation(new ItemStack((ItemLike)Tripode.TURRET_ITEM.get()), 0.5F);
                    this.discard();
                }

                return true;
            }
        } else {
            return false;
        }
    }

    protected void readAdditionalSaveData(CompoundTag tag) {
        this.damage = tag.getFloat("Damage");
    }

    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Damage", this.damage);
    }
}
