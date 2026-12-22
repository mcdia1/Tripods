package com.dadjo.tripode.weed;

import com.dadjo.tripode.vision.Vision;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class RootSpikeEntity extends Entity {
    public static final int OUT = 3;
    public static final int HELD = 14;
    public static final int BACK = 26;
    public static final int VISION_AT = 50;
    public static final int LIFE = 55;
    public static final int VISION_TICKS = 1200;
    private static final EntityDataAccessor<Vector3f> DATA_TIP = SynchedEntityData.defineId(RootSpikeEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_THROUGH = SynchedEntityData.defineId(RootSpikeEntity.class, EntityDataSerializers.VECTOR3);
    private ServerPlayer through;

    public RootSpikeEntity(EntityType<? extends RootSpikeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public void aim(Vec3 tip, Vec3 chest, ServerPlayer p) {
        this.entityData.set(DATA_TIP, new Vector3f((float)tip.x, (float)tip.y, (float)tip.z));
        this.entityData.set(DATA_THROUGH, new Vector3f((float)chest.x, (float)chest.y, (float)chest.z));
        this.through = p;
    }

    public Vec3 tip() {
        Vector3f v = (Vector3f)this.entityData.get(DATA_TIP);
        return new Vec3(v.x, v.y, v.z);
    }

    public Vec3 through() {
        Vector3f v = (Vector3f)this.entityData.get(DATA_THROUGH);
        return new Vec3(v.x, v.y, v.z);
    }

    public double out(float pt) {
        double t = this.tickCount + pt;
        if (t < 3.0) {
            return t / 3.0;
        } else if (t < 14.0) {
            return 1.0;
        } else if (t < 26.0) {
            double u = (t - 14.0) / 12.0;
            return 1.0 - u * u * (3.0 - 2.0 * u);
        } else {
            return 0.0;
        }
    }

    protected void defineSynchedData(Builder builder) {
        builder.define(DATA_TIP, new Vector3f());
        builder.define(DATA_THROUGH, new Vector3f());
    }

    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            if (this.tickCount == 50 && this.through != null && this.through.isAlive()) {
                Vision.start(this.through, 1200);
            }

            if (this.tickCount >= 55) {
                this.discard();
            }
        } else {
            if (this.tickCount >= 3 && this.tickCount < 26) {
                Vec3 c = this.through();
                Vec3 t = this.tip();
                Vec3 d = t.subtract(c);
                DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.45F, 0.02F, 0.02F), 0.7F);

                for (int k = 0; k < 1; k++) {
                    double u = 0.15 + this.random.nextDouble() * 0.6;
                    Vec3 at = c.add(d.scale(u));
                    this.level().addParticle(blood, at.x + this.random.nextGaussian() * 0.06, at.y, at.z + this.random.nextGaussian() * 0.06, 0.0, -0.05, 0.0);
                }
            }
        }
    }

    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    public boolean isPickable() {
        return false;
    }
}
