package com.dadjo.tripode.crawler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

public final class CrawlerBody extends PartEntity<CrawlerEntity> {
    static final float WIDTH = 2.4F;
    static final float HEIGHT = 1.9F;
    private static final EntityDimensions SIZE = EntityDimensions.scalable(2.4F, 1.9F);

    CrawlerBody(CrawlerEntity parent) {
        super(parent);
        this.refreshDimensions();
    }

    public EntityDimensions getDimensions(Pose pose) {
        return SIZE;
    }

    public boolean isPickable() {
        return ((CrawlerEntity)this.getParent()).isAlive();
    }

    public boolean hurt(DamageSource source, float amount) {
        return !this.isInvulnerableTo(source) && ((CrawlerEntity)this.getParent()).hurt(source, amount);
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
