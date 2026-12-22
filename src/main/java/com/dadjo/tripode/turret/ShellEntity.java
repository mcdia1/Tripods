package com.dadjo.tripode.turret;

import com.dadjo.tripode.entity.Shield;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.entity.TripodPart;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class ShellEntity extends Projectile {
    private static final double FALL = 0.012;
    public static final float DAMAGE = 60.0F;
    private static final int LIFE = 160;

    public ShellEntity(EntityType<? extends ShellEntity> type, Level level) {
        super(type, level);
    }

    protected void defineSynchedData(Builder builder) {
    }

    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.tickCount > 160) {
            this.discard();
        } else {
            Vec3 v = this.getDeltaMovement();
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != Type.MISS && !this.level().isClientSide) {
                this.onHit(hit);
            }

            if (!this.isRemoved()) {
                Vec3 at = this.position();
                this.setPos(at.x + v.x, at.y + v.y, at.z + v.z);
                this.setDeltaMovement(v.x, v.y - 0.012, v.z);
                this.updateRotation();
                if (this.level().isClientSide) {
                    for (int k = 0; k < 3; k++) {
                        double f = k / 3.0;
                        this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + v.x * f, at.y + v.y * f, at.z + v.z * f, 0.0, 0.0, 0.0);
                    }

                    if (this.tickCount % 2 == 0) {
                        this.level().addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, 0.0, 0.0, 0.0);
                    }
                }
            }
        }
    }

    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && !(e instanceof TurretEntity);
    }

    protected void onHitEntity(EntityHitResult r) {
        if (this.level() instanceof ServerLevel sl) {
            Entity e = r.getEntity();
            TripodEntity t = e instanceof TripodPart part ? (TripodEntity)part.getParent() : (e instanceof TripodEntity te ? te : null);
            if (t != null && Shield.has(t)) {
                this.burstOn(sl, t, r.getLocation());
            } else {
                e.hurt(this.damageSources().explosion(this, this.getOwner()), 60.0F);
                this.burst(sl, r.getLocation());
            }
        }
    }

    protected void onHitBlock(BlockHitResult r) {
        if (this.level() instanceof ServerLevel sl) {
            this.burst(sl, r.getLocation());
        }
    }

    public void burstOn(ServerLevel sl, TripodEntity t, Vec3 at) {
        Shield.bringDown(sl, t, at, this.getOwner());
        this.discard();
    }

    private void burst(ServerLevel sl, Vec3 at) {
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 30, 0.5, 0.5, 0.5, 0.4);
        sl.explode(this, at.x, at.y, at.z, 2.2F, ExplosionInteraction.NONE);
        this.discard();
    }

    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
    }

    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }
}
