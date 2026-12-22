package com.dadjo.tripode.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

public final class TripodPart extends PartEntity<TripodEntity> {
    private final EntityDimensions size;
    final boolean shield;
    boolean leg;

    TripodPart(TripodEntity parent, float width, float height) {
        this(parent, width, height, false);
    }

    TripodPart(TripodEntity parent, float width, float height, boolean shield) {
        super(parent);
        this.shield = shield;
        this.size = EntityDimensions.scalable(width, height);
        this.refreshDimensions();
    }

    void centreOn(Vec3 c) {
        this.xo = this.xOld = this.getX();
        this.yo = this.yOld = this.getY();
        this.zo = this.zOld = this.getZ();
        this.setPos(c.x, c.y - this.size.height() / 2.0F, c.z);
    }

    public EntityDimensions getDimensions(Pose pose) {
        return this.size;
    }

    public boolean isPickable() {
        return ((TripodEntity)this.getParent()).isAlive() && (!this.shield || Shield.has((TripodEntity)this.getParent()));
    }

    public boolean hurt(DamageSource source, float amount) {
        if (this.shield) {
            if (Shield.has((TripodEntity)this.getParent())) {
                Shield.struckShield((TripodEntity)this.getParent(), this, source);
            }

            return false;
        } else if (this.leg) {
            if (!this.level().isClientSide && !this.isInvulnerableTo(source)) {
                Shield.struck((TripodEntity)this.getParent(), source);
            }

            return false;
        } else {
            return !this.isInvulnerableTo(source) && ((TripodEntity)this.getParent()).hurt(source, amount);
        }
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        return ((TripodEntity)this.getParent()).wreck() && hand == InteractionHand.MAIN_HAND
            ? ((TripodEntity)this.getParent()).searchWreck(player)
            : super.interact(player, hand);
    }

    public boolean is(Entity other) {
        return this == other || this.getParent() == other;
    }

    public boolean shouldBeSaved() {
        return false;
    }

    protected void defineSynchedData(Builder builder) {
    }

    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
