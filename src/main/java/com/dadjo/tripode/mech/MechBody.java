package com.dadjo.tripode.mech;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.entity.PartEntity;

public final class MechBody extends PartEntity<MechEntity> {
    static final float WIDTH = 3.6F;
    static final float HEIGHT = 2.2F;
    private static final EntityDimensions SIZE = EntityDimensions.scalable(3.6F, 2.2F);

    MechBody(MechEntity parent) {
        super(parent);
        this.refreshDimensions();
    }

    public EntityDimensions getDimensions(Pose pose) {
        return SIZE;
    }

    public boolean isPickable() {
        return ((MechEntity)this.getParent()).isAlive();
    }

    public boolean hurt(DamageSource source, float amount) {
        return !this.isInvulnerableTo(source) && ((MechEntity)this.getParent()).hurt(source, amount);
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        return ((MechEntity)this.getParent()).interact(player, hand);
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
