package com.dadjo.tripode.stalker;

import com.dadjo.tripode.Tripode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class StalkerEntity extends Monster {
    private static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_STATE_AT = SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.INT);
    public Object legs;
    public double struckAt = -1.0;
    public double twitchedAt = -1.0;
    static final byte EVENT_STRIKE = 84;
    static final byte EVENT_TWITCH = 85;
    private final StalkerMind mind = new StalkerMind(this);
    private boolean searched;
    public static float PLATE_CHANCE = 0.5F;

    public StalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new StalkerEntity.Drive(this);
    }

    protected void registerGoals() {
    }

    protected int decreaseAirSupply(int air) {
        return air;
    }

    public boolean isPushedByFluid() {
        return false;
    }

    public static Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 60.0)
            .add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.ATTACK_DAMAGE, 6.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
            .add(Attributes.FOLLOW_RANGE, 48.0)
            .add(Attributes.STEP_HEIGHT, 1.6);
    }

    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, (byte)0);
        builder.define(DATA_STATE_AT, 0);
    }

    public StalkerMind.State state() {
        return StalkerMind.State.values()[this.entityData.get(DATA_STATE)];
    }

    public double stateTime(float partialTick) {
        return (float)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_STATE_AT)).intValue()) + partialTick;
    }

    void showState(StalkerMind.State s) {
        this.entityData.set(DATA_STATE, (byte)s.ordinal());
        this.entityData.set(DATA_STATE_AT, (int)this.level().getGameTime());
    }

    public boolean lampsOn() {
        return this.isAlive() && this.state() != StalkerMind.State.KO && this.state() != StalkerMind.State.WRECK;
    }

    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.level() instanceof ServerLevel sl) {
            this.mind.tick(sl);
        }
    }

    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.isInWater()) {
            Vec3 v = this.getDeltaMovement();
            if (this.horizontalCollision && Math.abs(this.mind.speed) > 1.0E-4) {
                this.setDeltaMovement(v.x, Math.max(v.y, 0.2), v.z);
            } else if (!this.onGround()) {
                this.setDeltaMovement(v.x, Math.min(v.y, v.y - 0.03), v.z);
            }
        }
    }

    public boolean hurt(DamageSource source, float amount) {
        if (this.state() == StalkerMind.State.KO) {
            amount *= 1.6F;
        }

        boolean hit = super.hurt(source, amount);
        if (hit && source.getEntity() instanceof Player p && !p.isCreative()) {
            this.mind.hurtBy(p);
        }

        return hit;
    }

    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
    }

    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    public boolean removeWhenFarAway(double distance) {
        return !this.mind.wrecked() && distance > 10000.0;
    }

    public void makeWreck() {
        this.mind.makeWreck();
        this.setPersistenceRequired();
    }

    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.mind.wrecked() || hand != InteractionHand.MAIN_HAND) {
            return super.mobInteract(player, hand);
        } else if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        } else if (this.searched) {
            player.displayClientMessage(Component.translatable("tripode.epave.fouillee"), true);
            return InteractionResult.CONSUME;
        } else {
            this.searched = true;
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.NEUTRAL, 1.0F, 0.7F);
            boolean found = this.random.nextFloat() < PLATE_CHANCE;
            if (found) {
                this.spawnAtLocation(new ItemStack((ItemLike)Tripode.PLATE.get()), 0.6F);
            }

            player.displayClientMessage(Component.translatable(found ? "tripode.epave.blindage" : "tripode.epave.rien"), true);
            this.mind.searchedBy(player);
            return InteractionResult.CONSUME;
        }
    }

    public boolean searched() {
        return this.searched;
    }

    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Wreck", this.mind.wrecked());
        tag.putBoolean("Searched", this.searched);
    }

    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Wreck")) {
            this.mind.makeWreck();
        }

        this.searched = tag.getBoolean("Searched");
    }

    public void handleEntityEvent(byte id) {
        if (id == 84) {
            this.struckAt = this.level().getGameTime();
        } else if (id == 85) {
            this.twitchedAt = this.level().getGameTime();
        } else {
            super.handleEntityEvent(id);
        }
    }

    public StalkerMind mindForTests() {
        return this.mind;
    }

    private static final class Drive extends MoveControl {
        private final StalkerEntity s;

        Drive(StalkerEntity s) {
            super(s);
            this.s = s;
        }

        public void tick() {
            StalkerMind m = this.s.mind;
            this.s.setYRot((float)m.heading);
            this.s.yBodyRot = this.s.getYRot();
            double v = m.speed;
            if (Math.abs(v) < 1.0E-4) {
                this.s.setSpeed(0.0F);
                this.s.setZza(0.0F);
            } else {
                this.s.setSpeed((float)Math.abs(v));
                this.s.setZza(v > 0.0 ? 1.0F : -1.0F);
            }
        }
    }
}
