package com.dadjo.tripode.weed;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.vision.Vision;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.joml.Vector3f;

@EventBusSubscriber(
    modid = "tripode"
)
public final class RootStrike {
    public static float chance = 0.015F;
    public static final int EVERY = 6000;
    private static final float DAMAGE = 4.0F;
    public static final int DOWN_TICKS = 170;
    private static final String LAST = "tripode_pierced_at";
    private static final String ONCE = "tripode_pierced_once";

    private RootStrike() {
    }

    @SubscribeEvent
    public static void onPlayerTick(Post event) {
        if (event.getEntity() instanceof ServerPlayer sp && sp.tickCount % 4 == 0) {
            if (!sp.isCreative() && !sp.isSpectator() && sp.isAlive() && !Vision.seeing(sp) && !Vision.pierced(sp) && !sp.isPassenger()) {
                ServerLevel sl = sp.serverLevel();
                long last = sp.getPersistentData().getLong("tripode_pierced_at");
                if (last <= 0L && !sp.getPersistentData().getCompound("PlayerPersisted").getBoolean("tripode_pierced_once")) {
                    BlockPos first = rootUnder(sl, sp, 0.85);
                    if (first != null) {
                        strike(sl, sp, first);
                    }
                } else if (sp.tickCount % 20 == 0) {
                    if (last <= 0L || sl.getGameTime() - last >= 6000L || sl.getGameTime() < last) {
                        if (!(sp.getRandom().nextFloat() >= chance)) {
                            BlockPos root = rootUnder(sl, sp);
                            if (root != null) {
                                strike(sl, sp, root);
                            }
                        }
                    }
                }
            }
        }
    }

    public static BlockPos rootUnder(ServerLevel sl, ServerPlayer p) {
        return rootUnder(sl, p, 9.0);
    }

    private static BlockPos rootUnder(ServerLevel sl, ServerPlayer p, double near) {
        BlockPos feet = p.blockPosition();

        for (BlockPos q : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 1, 1))) {
            if (!(Math.hypot(q.getX() + 0.5 - p.getX(), q.getZ() + 0.5 - p.getZ()) > near)) {
                BlockState s = sl.getBlockState(q);
                if (s.getBlock() instanceof RedRootBlock && !(Boolean)s.getValue(RedRootBlock.DRY) && Weed.alive(sl, q)) {
                    return q.immutable();
                }
            }
        }

        return null;
    }

    public static void strike(ServerLevel sl, ServerPlayer p, BlockPos root) {
        p.getPersistentData().putLong("tripode_pierced_at", sl.getGameTime());
        CompoundTag kept = p.getPersistentData().getCompound("PlayerPersisted");
        kept.putBoolean("tripode_pierced_once", true);
        p.getPersistentData().put("PlayerPersisted", kept);
        Vec3 look = p.getLookAngle();
        Vec3 fwd = new Vec3(look.x, 0.0, look.z);
        fwd = fwd.lengthSqr() < 1.0E-4 ? new Vec3(-Math.sin(Math.toRadians(p.getYRot())), 0.0, Math.cos(Math.toRadians(p.getYRot()))) : fwd.normalize();
        Vec3 chest = p.position().add(0.0, p.getBbHeight() * 0.55, 0.0);
        Vec3 base = new Vec3(root.getX() + 0.5, root.getY() + 0.1, root.getZ() + 0.5);
        Vec3 off = new Vec3(base.x - p.getX(), 0.0, base.z - p.getZ());
        if (off.dot(fwd) > -0.3 || off.length() > 2.5) {
            base = new Vec3(p.getX(), p.getY() + 0.05, p.getZ()).subtract(fwd.scale(1.1));
        }

        Vec3 tip = chest.add(fwd.scale(1.6)).add(0.0, 0.45, 0.0);
        RootSpikeEntity spike = (RootSpikeEntity)((EntityType)Tripode.SPIKE.get()).create(sl);
        if (spike != null) {
            spike.moveTo(base.x, base.y, base.z, 0.0F, 0.0F);
            spike.aim(tip, chest, p);
            sl.addFreshEntity(spike);
            p.hurt(sl.damageSources().cactus(), 4.0F);
            p.setDeltaMovement(0.0, 0.0, 0.0);
            p.hurtMarked = true;
            Vision.pierce(p, 170);
            sl.playSound(null, chest.x, chest.y, chest.z, SoundEvents.TRIDENT_HIT, SoundSource.HOSTILE, 1.6F, 0.5F);
            sl.playSound(null, base.x, base.y, base.z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 2.0F, 0.5F);
            sl.playSound(null, chest.x, chest.y, chest.z, SoundEvents.SLIME_BLOCK_BREAK, SoundSource.HOSTILE, 1.2F, 0.5F);
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, ((RedRootBlock)Weed.ROOT.get()).defaultBlockState());
            sl.sendParticles(bits, base.x, base.y + 0.3, base.z, 30, 0.4, 0.2, 0.4, 0.1);
            sl.sendParticles(bits, chest.x, chest.y, chest.z, 20, 0.25, 0.3, 0.25, 0.15);
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.5F, 0.02F, 0.02F), 0.9F), chest.x, chest.y, chest.z, 10, 0.15, 0.2, 0.15, 0.03);
        }
    }
}
