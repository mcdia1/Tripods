package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.client.GroundShake;
import com.dadjo.tripode.crawler.CrawlerEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector3f;

public class TripodPod extends Entity {
    private static final double SPEED = 6.0;
    private static final double GRAVITY = 0.012;
    public static final float SCALE = 1.15F;
    public static final double NOSE = 4.35;
    private static final double SINK = 3.2;
    private static final int SMOKES_FOR = 1200;
    private static final EntityDataAccessor<Vector3f> DATA_DIR = SynchedEntityData.defineId(TripodPod.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> DATA_LANDED = SynchedEntityData.defineId(TripodPod.class, EntityDataSerializers.BOOLEAN);
    public static final float HINGE_Y = 0.6F;
    public static final float HINGE_R = 1.3F;
    private static final double PETALS_OPEN = 1.92;
    private static final int OPEN_AFTER = 40;
    private static final int[] BANGS = new int[]{10, 20, 27, 32, 36, 38};
    public static final int BURST = 40;
    private static final int COMES_OUT = 48;
    private static final EntityDataAccessor<Integer> DATA_OPEN_AT = SynchedEntityData.defineId(TripodPod.class, EntityDataSerializers.INT);
    private boolean burstShook;
    private final SimpleContainer loot = new SimpleContainer(9);
    private boolean filled;
    private int destructIn = -1;
    private static final int DESTRUCT_TICKS = 60;
    private int landedFor = -1;
    private boolean hatched;
    private UUID ownerId;
    private UUID targetId;
    private boolean shook;

    public TripodPod(EntityType<? extends TripodPod> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public void launch(Vec3 from, Vec3 at, UUID owner, UUID target) {
        this.ownerId = owner;
        this.targetId = TripodSafety.protects(this, target) ? null : target;
        this.setPos(from.x, from.y, from.z);
        Vec3 dir = at.subtract(from).normalize();
        this.setDeltaMovement(dir.scale(6.0));
        this.setDirection(dir);
    }

    private void setDirection(Vec3 dir) {
        this.entityData.set(DATA_DIR, new Vector3f((float)dir.x, (float)dir.y, (float)dir.z));
    }

    public UUID owner() {
        return this.ownerId;
    }

    public Vec3 direction() {
        return new Vec3((Vector3f)this.entityData.get(DATA_DIR));
    }

    public boolean hatched() {
        return this.hatched;
    }

    public boolean landed() {
        return (Boolean)this.entityData.get(DATA_LANDED);
    }

    public float openTicks(float partialTick) {
        int at = (Integer)this.entityData.get(DATA_OPEN_AT);
        return at < 0 ? -1.0F : (float)(this.level().getGameTime() - at) + partialTick;
    }

    public static double petalAngle(double t, int petal) {
        if (t < 0.0) {
            return 0.0;
        } else if (t >= 40.0) {
            double u = t - 40.0 - petal;
            return u <= 0.0 ? 0.1 : 1.92 * (1.0 - Math.exp(-0.45 * u) * Math.cos(0.7 * u));
        } else {
            double a = 0.012 * (t / 40.0) * (1.0 + Math.sin(t * 9.0 + petal * 2));

            for (int i = 0; i < BANGS.length; i++) {
                if (i % 3 == petal && t >= BANGS[i]) {
                    a += 0.14 * Math.exp(-(t - BANGS[i]) * 0.6);
                }
            }

            return a;
        }
    }

    public static double shudder(double t) {
        double s = 0.0;

        for (int bang : BANGS) {
            if (t >= bang) {
                s += 0.05 * Math.exp(-(t - bang) * 0.5) * Math.sin((t - bang) * 2.2);
            }
        }

        return t >= 52.0 ? 0.0 : s;
    }

    public boolean open() {
        return this.landed() && this.openTicks(0.0F) >= 40.0F;
    }

    public SimpleContainer loot() {
        return this.loot;
    }

    public boolean isPickable() {
        return !this.isRemoved() && this.open() && this.destructIn < 0;
    }

    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.open() && this.destructIn < 0) {
            if (!this.level().isClientSide) {
                player.openMenu(new SimpleMenuProvider((id, inv, who) -> new ChestMenu(MenuType.GENERIC_9x1, id, inv, this.loot, 1), this.getDisplayName()));
                this.playSound(SoundEvents.IRON_TRAPDOOR_OPEN, 1.0F, 0.7F);
            }

            return InteractionResult.sidedSuccess(this.level().isClientSide);
        } else {
            return InteractionResult.PASS;
        }
    }

    protected AABB makeBoundingBox() {
        return this.entityData != null && this.landed() ? AABB.ofSize(this.rim(), 3.4, 3.4, 3.4) : super.makeBoundingBox();
    }

    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == DATA_LANDED || key == DATA_DIR) {
            this.setBoundingBox(this.makeBoundingBox());
        }
    }

    private void fill() {
        this.filled = true;
        int slot = 0;
        if (this.random.nextFloat() < 0.4F) {
            this.loot.setItem(slot++, new ItemStack((ItemLike)Tripode.CORE.get()));
        }

        this.loot.setItem(slot++, new ItemStack((ItemLike)Tripode.SERVO.get(), 1 + this.random.nextInt(2)));
        this.loot.setItem(slot++, new ItemStack((ItemLike)Tripode.PLATE.get(), 2 + this.random.nextInt(2)));
        this.loot.setItem(slot, new ItemStack(Items.IRON_INGOT, 1 + this.random.nextInt(4)));
    }

    private void selfDestruct(ServerLevel sl) {
        if (this.destructIn < 0) {
            if (!this.hatched || !this.filled || !this.loot.isEmpty()) {
                return;
            }

            for (ServerPlayer p : sl.players()) {
                if (p.containerMenu instanceof ChestMenu m && m.getContainer() == this.loot) {
                    return;
                }
            }

            this.destructIn = 60;
        }

        Vec3 rim = this.rim();
        int beepEvery = this.destructIn > 30 ? 12 : 5;
        if (this.destructIn % beepEvery == 0) {
            sl.playSound(null, rim.x, rim.y, rim.z, (SoundEvent)Tripode.CLICK.get(), SoundSource.BLOCKS, 2.0F, 1.1F);
        }

        if (this.destructIn % 4 == 0) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, rim.x, rim.y, rim.z, 4, 0.8, 0.4, 0.8, 0.03);
        }

        if (--this.destructIn <= 0) {
            sl.explode(this, rim.x, rim.y, rim.z, 3.0F, ExplosionInteraction.NONE);
            this.discard();
        }
    }

    private Vec3 rim() {
        Vec3 up = this.direction().normalize().scale(-1.0);
        return this.position().add(up.scale(5.692499909400939));
    }

    private void opening(ServerLevel sl) {
        if (!this.hatched) {
            int at = (Integer)this.entityData.get(DATA_OPEN_AT);
            if (at < 0) {
                if (this.landedFor >= 40) {
                    this.entityData.set(DATA_OPEN_AT, (int)sl.getGameTime());
                }
            } else {
                int t = (int)sl.getGameTime() - at;
                Vec3 rim = this.rim();

                for (int bang : BANGS) {
                    if (t == bang) {
                        sl.playSound(
                            null, rim.x, rim.y, rim.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 1.2F, 1.6F + this.random.nextFloat() * 0.2F
                        );
                        sl.sendParticles(ParticleTypes.LARGE_SMOKE, rim.x, rim.y, rim.z, 8, 0.9, 0.1, 0.9, 0.04);
                    }
                }

                if (t == 6) {
                    sl.playSound(null, rim.x, rim.y, rim.z, (SoundEvent)Tripode.PROWL.get(), SoundSource.HOSTILE, 1.5F, 0.85F);
                }

                if (t < 40 && this.random.nextInt(46 - t) < 4) {
                    sl.playSound(null, rim.x, rim.y, rim.z, (SoundEvent)Tripode.CLICK.get(), SoundSource.HOSTILE, 1.1F, 1.0F + this.random.nextFloat() * 0.15F);
                }

                if (t == 40) {
                    Vec3 up = this.direction().normalize().scale(-1.0);
                    sl.playSound(null, rim.x, rim.y, rim.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 4.0F, 1.4F);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, rim.x + up.x, rim.y + up.y, rim.z + up.z, 60, 1.0, 1.0, 1.0, 0.1);
                }

                if (t >= 48) {
                    this.hatch(sl);
                }
            }
        }
    }

    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) {
            if (this.landed() && !this.shook) {
                this.shook = true;
                GroundShake.impact(this.position(), 5.5);
            }

            float t = this.openTicks(0.0F);
            if (t >= 40.0F && !this.burstShook) {
                this.burstShook = true;
                if (t < 46.0F) {
                    GroundShake.impact(this.position(), 2.0);
                }
            }
        } else if (!this.hatched && TripodSafety.recalled(this)) {
            discard();
        } else if (this.landedFor >= 0) {
            this.opening(sl);
            this.selfDestruct(sl);
            if (this.landedFor < 1200) {
                if (this.landedFor % 6 == 0) {
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 2, 0.3, 0.3, 0.3, 0.01);
                }

                this.landedFor++;
            }
        } else {
            Vec3 now = this.position();
            Vec3 v = this.getDeltaMovement();
            Vec3 next = now.add(v);
            BlockHitResult hit = sl.clip(new ClipContext(now, next, Block.COLLIDER, Fluid.ANY, this));
            if (hit.getType() == Type.BLOCK) {
                this.crash(sl, hit);
            } else {
                for (int i = 0; i < 4; i++) {
                    Vec3 p = now.lerp(next, i / 4.0);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 1, 0.15, 0.15, 0.15, 0.005);
                }

                this.setPos(next.x, next.y, next.z);
                Vec3 nv = new Vec3(v.x, v.y - 0.012, v.z);
                this.setDeltaMovement(nv);
                this.setDirection(nv.normalize());
                if (this.tickCount > 200) {
                    this.discard();
                }
            }
        }
    }

    private void hatch(ServerLevel sl) {
        this.hatched = true;
        if (!this.filled) {
            this.fill();
        }

        Vec3 out = this.position().subtract(this.direction().scale(3.8000000000000003));
        CrawlerEntity c = (CrawlerEntity)((EntityType)Tripode.CRAWLER.get()).create(sl);
        if (c != null) {
            double a = this.random.nextDouble() * Math.PI * 2.0;
            double x = out.x + Math.cos(a) * 1.5;
            double z = out.z + Math.sin(a) * 1.5;
            double y = TripodEntity.groundAt(sl, x, z, out.y + 3.0);
            Vec3 exit = new Vec3(x, Double.isNaN(y) ? out.y : y, z);
            if (TripodSafety.protects(this, this.targetId)) this.targetId = null;
            TripodSafety.inherit(this, c);
            c.send(this.ownerId, this.targetId, null);
            Vec3 axis = this.direction().normalize().scale(-1.0);
            Vec3 toward = this.targetId != null && sl.getPlayerByUUID(this.targetId) != null
                ? sl.getPlayerByUUID(this.targetId).position().subtract(this.rim())
                : new Vec3(Math.cos(a), 0.0, Math.sin(a));
            c.clamberOut(this.rim(), axis, toward, exit);
            sl.addFreshEntity(c);
        }
    }

    private void crash(ServerLevel sl, BlockHitResult hit) {
        Vec3 dir = this.direction();
        Vec3 at = hit.getLocation().add(dir.scale(3.2));
        this.setPos(at.x, at.y, at.z);
        this.setDeltaMovement(Vec3.ZERO);
        this.landedFor = 0;
        this.entityData.set(DATA_LANDED, true);
        Vec3 surface = hit.getLocation();
        sl.playSound(null, surface.x, surface.y, surface.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 12.0F, 1.1F);
        BlockState on = sl.getBlockState(BlockPos.containing(surface.add(dir.scale(0.1))));
        if (!on.isAir()) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, on), surface.x, surface.y + 0.5, surface.z, 90, 1.8, 0.6, 1.8, 0.25);
        }

        sl.sendParticles(ParticleTypes.LARGE_SMOKE, surface.x, surface.y + 0.5, surface.z, 40, 1.6, 0.9, 1.6, 0.06);
    }

    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = 256.0 * getViewScale();
        return distance < max * max;
    }

    protected void defineSynchedData(Builder builder) {
        builder.define(DATA_DIR, new Vector3f(0.0F, -1.0F, 0.0F));
        builder.define(DATA_LANDED, false);
        builder.define(DATA_OPEN_AT, -1);
    }

    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }

        if (tag.hasUUID("Hunted")) {
            this.targetId = tag.getUUID("Hunted");
        }

        if (tag.getBoolean("Landed")) {
            this.hatched = tag.getBoolean("Hatched");
            this.filled = tag.getBoolean("Filled");
            this.loot.fromTag(tag.getList("Loot", 10), this.registryAccess());
            if (this.hatched && !this.filled) {
                this.fill();
            }

            this.landedFor = this.hatched ? 1200 : 0;
            this.shook = true;
            if (this.hatched) {
                this.entityData.set(DATA_OPEN_AT, 0);
            }

            this.entityData.set(DATA_LANDED, true);
            this.setDeltaMovement(Vec3.ZERO);
        }

        this.entityData.set(DATA_DIR, new Vector3f(tag.getFloat("DirX"), tag.getFloat("DirY"), tag.getFloat("DirZ")));
    }

    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Landed", this.landed());
        tag.putBoolean("Hatched", this.hatched);
        tag.putBoolean("Filled", this.filled);
        tag.put("Loot", this.loot.createTag(this.registryAccess()));
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }

        if (this.targetId != null) {
            tag.putUUID("Hunted", this.targetId);
        }

        Vector3f dir = (Vector3f)this.entityData.get(DATA_DIR);
        tag.putFloat("DirX", dir.x);
        tag.putFloat("DirY", dir.y);
        tag.putFloat("DirZ", dir.z);
    }
}
