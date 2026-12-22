package com.dadjo.tripode.entity;

import com.dadjo.tripode.item.LinkItem;
import com.dadjo.tripode.net.PilotCommand;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server-only reservation. Only the seated phase grants input or starts the HUD. */
public final class TripodLift {
    public static final int REACH = 1, UP = 2, DOWN = 3, RETRACT = 4;
    public static final int REACH_TICKS = 36, RETRACT_TICKS = 28;
    public static final int PICKUP_TICKS = 16;
    private static final int RIDE_TICKS = 84;
    private static final String RECOVERY = "tripode:pilot_return";
    private static final Map<UUID, TripodLift> seats = new HashMap<>();

    private final TripodEntity machine;
    private ServerPlayer passenger;
    private UUID machineId;
    private ItemStack controller;
    private InteractionHand hand;
    private Vec3 ground;
    private Vec3 from;
    private Vec3 last;
    private int phase;
    private int age;
    private long retryAt;

    TripodLift(TripodEntity machine) { this.machine = machine; }

    public boolean busy() { return passenger != null || phase != 0; }

    public static boolean occupied(ServerPlayer p) { return seats.containsKey(p.getUUID()); }

    public static TripodEntity piloted(ServerPlayer p) {
        TripodLift lift = seats.get(p.getUUID());
        return lift != null && lift.phase == 0 && lift.passenger == p && lift.machine.validPilot(p)
            ? lift.machine : null;
    }

    public boolean reserve(ServerPlayer p, ItemStack stack) {
        if (busy() || occupied(p) || p.getPersistentData().hasUUID(PilotSystems.CARRIED) || !machine.canBoard(p) || !LinkItem.matches(stack, machine)) return false;
        InteractionHand requested = stack == p.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (stack != p.getItemInHand(requested) || !clearPath(p, p.position(), machine.seat(p))) return false;
        passenger = p;
        machineId = machine.getUUID();
        hand = requested;
        controller = stack;
        seats.put(p.getUUID(), this);
        ground = p.position();
        change(REACH);
        return true;
    }

    private void change(int next) {
        phase = next;
        age = 0;
        machine.showLift(next, passenger == null ? -1 : passenger.getId(), ground);
    }

    boolean holding(ServerPlayer p) {
        return passenger == p && sameLink();
    }

    private boolean sameLink() {
        return seats.get(passenger.getUUID()) == this && machine.getUUID().equals(machineId)
            && machine.isOwner(passenger) && ItemStack.isSameItemSameComponents(passenger.getItemInHand(hand), controller)
            && LinkItem.matches(passenger.getItemInHand(hand), machine);
    }

    void tick() {
        if (phase == RETRACT) {
            if (++age >= RETRACT_TICKS) change(0);
            return;
        }
        ServerPlayer p = passenger;
        if (p == null) return;
        if (!machine.available(p) || p.hasDisconnected() || p.isPassenger() || !machine.isOwner(p)) {
            abort();
            return;
        }
        if (phase == 0) {
            if (!machine.validPilot(p) || p.distanceToSqr(machine.seat(p)) > 36) {
                abort();
            } else {
                move(p, machine.seat(p));
            }
            return;
        }
        age++;
        if (phase == REACH) {
            if (!sameLink() || !machine.canBoard(p) || p.distanceToSqr(ground) > 2.25) {
                abort();
            } else if (age >= REACH_TICKS) {
                if (!clearPath(p, p.position(), machine.seat(p))) {
                    abort();
                    return;
                }
                saveFlags(p);
                p.setNoGravity(true);
                from = last = ground = p.position();
                change(UP);
            }
            return;
        }
        if ((phase == UP && (!sameLink() || !machine.standby())) || p.distanceToSqr(last) > 9) {
            abort();
            return;
        }
        int progress = phase == DOWN ? age - PICKUP_TICKS : age;
        Vec3 destination = phase == UP ? machine.seat(p) : ground;
        Vec3 next = path(from, destination, (double)progress / RIDE_TICKS);
        if (!clearStep(p, p.position(), next) || phase == DOWN && !safeFooting(p, ground)) {
            abort();
            return;
        }
        move(p, next);
        last = next;
        if (progress < RIDE_TICKS) return;
        if (phase == UP) {
            if (!sameLink() || !machine.beginPilot(p)) {
                abort();
                return;
            }
            change(0);
            p.setInvisible(true);
            feedback(p, true);
        } else {
            finish(false);
        }
    }

    public void descend(ServerPlayer p) {
        if (p != passenger || piloted(p) != machine || machine.level().getGameTime() < retryAt) return;
        Vec3 landing = findGround(p, machine.position(), true);
        if (landing == null) {
            retryAt = machine.level().getGameTime() + 10;
            p.displayClientMessage(Component.translatable("tripode.lift.blocked"), true);
            return;
        }
        from = last = p.position();
        ground = landing;
        machine.endPilot(p);
        p.setInvisible(p.getPersistentData().getCompound(RECOVERY).getBoolean("Invisible"));
        change(DOWN);
        feedback(p, false);
    }

    public static void disconnect(ServerPlayer p) {
        PilotSystems.recover(p);
        TripodLift lift = seats.get(p.getUUID());
        if (lift != null && lift.passenger == p) lift.abort();
    }

    void abort() {
        if (passenger == null) return;
        if (machine.pilot() == passenger) machine.endPilot(passenger);
        if (phase != 0 && phase != DOWN && !passenger.hasDisconnected()) {
            passenger.displayClientMessage(Component.translatable("tripode.lift.cancel"), true);
        }
        finish(true);
    }

    private void finish(boolean interrupted) {
        ServerPlayer p = passenger;
        seats.remove(p.getUUID(), this);
        if (interrupted && p.level() == machine.level() && phase != REACH) ground = p.position();
        passenger = null;
        controller = null;
        machineId = null;
        change(RETRACT);
        restore(p, interrupted);
    }

    private static void feedback(ServerPlayer p, boolean boarding) {
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(),
            boarding ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.5F);
        p.displayClientMessage(Component.translatable(boarding ? "tripode.liaison.etablie" : "tripode.lift.down"), true);
    }

    static void move(ServerPlayer p, Vec3 at) {
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
    }

    private static void saveFlags(ServerPlayer p) {
        CompoundTag saved = new CompoundTag();
        saved.putBoolean("Invisible", p.isInvisible());
        saved.putBoolean("NoGravity", p.isNoGravity());
        saved.putString("Dimension", p.level().dimension().location().toString());
        p.getPersistentData().put(RECOVERY, saved);
    }

    public static void restore(ServerPlayer p, boolean interrupted) {
        if (!p.getPersistentData().contains(RECOVERY, 10)) return;
        CompoundTag saved = p.getPersistentData().getCompound(RECOVERY);
        p.getPersistentData().remove(RECOVERY);
        p.setInvisible(saved.getBoolean("Invisible"));
        p.setNoGravity(saved.getBoolean("NoGravity"));
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        if (!interrupted || !p.isAlive() || p.isRemoved()
            || !p.level().dimension().location().toString().equals(saved.getString("Dimension"))) return;
        Vec3 pad = findGround(p, p.position(), false);
        if (pad != null) {
            p.teleportTo(p.serverLevel(), pad.x, pad.y, pad.z, p.getYRot(), p.getXRot());
        } else if (!p.isNoGravity()) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false));
        }
    }

    // Normal disembarkation requires both a stable pad and a clear swept path to it.
    static Vec3 findGround(LivingEntity p, Vec3 center, boolean requirePath) {
        ServerLevel sl = (ServerLevel)p.level();
        BlockPos origin = BlockPos.containing(center);
        for (int radius : new int[]{0, 2, 4, 6, 8, 10, 13, 16, 20, 25, 30}) {
            int samples = radius == 0 ? 1 : 16;
            for (int i = 0; i < samples; i++) {
                double a = i * Math.PI * 2 / samples;
                BlockPos column = origin.offset((int)Math.round(Math.cos(a) * radius), 0, (int)Math.round(Math.sin(a) * radius));
                if (!sl.hasChunkAt(column)) continue;
                BlockPos top = sl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
                Vec3 at = Vec3.atBottomCenterOf(top);
                if (requirePath && (at.y > p.getY() - 4 || p.distanceToSqr(at) > 170 * 170)) continue;
                if (safeFooting(p, at) && (!requirePath || clearPath(p, p.position(), at))) return at;
            }
        }
        return null;
    }

    private static boolean safeFooting(LivingEntity p, Vec3 at) {
        ServerLevel sl = (ServerLevel)p.level();
        BlockPos floor = BlockPos.containing(at).below();
        if (!sl.hasChunkAt(floor) || sl.isOutsideBuildHeight(floor) || !sl.getWorldBorder().isWithinBounds(floor)) return false;
        BlockState state = sl.getBlockState(floor);
        return state.isFaceSturdy(sl, floor, Direction.UP) && !hazard(state) && clearStep(p, at, at)
            && sl.noCollision(p, p.getBoundingBox().move(at.subtract(p.position())).deflate(1.0E-6));
    }

    static boolean hazard(BlockState block) {
        return !block.getFluidState().isEmpty() || block.is(Blocks.FIRE) || block.is(Blocks.SOUL_FIRE)
            || block.is(Blocks.CACTUS) || block.is(Blocks.MAGMA_BLOCK) || block.is(Blocks.CAMPFIRE)
            || block.is(Blocks.SOUL_CAMPFIRE) || block.is(Blocks.POWDER_SNOW) || block.is(Blocks.SWEET_BERRY_BUSH)
            || block.is(Blocks.NETHER_PORTAL) || block.is(Blocks.END_PORTAL) || block.is(Blocks.END_GATEWAY)
            || block.is(Blocks.WITHER_ROSE) || block.is(Blocks.POINTED_DRIPSTONE) || block.is(RayFire.BLOCK.get());
    }

    // Rise vertically out of uneven ground before moving sideways into the cabin.
    // Use the identical curve for preflight, actual travel and reverse descent.
    private static Vec3 path(Vec3 from, Vec3 to, double progress) {
        double u = PilotCommand.smooth(progress);
        double xz = PilotCommand.lateral(u, from.y < to.y);
        return new Vec3(from.x + (to.x - from.x) * xz, from.y + (to.y - from.y) * u, from.z + (to.z - from.z) * xz);
    }

    private static boolean clearPath(LivingEntity p, Vec3 from, Vec3 to) {
        int steps = RIDE_TICKS;
        Vec3 prev = from;
        for (int i = 1; i <= steps; i++) {
            Vec3 next = path(from, to, (double)i / steps);
            if (!clearStep(p, prev, next)) return false;
            prev = next;
        }
        return true;
    }

    static boolean clearStep(LivingEntity p, Vec3 a, Vec3 b) {
        ServerLevel level = (ServerLevel)p.level();
        double half = Math.max(0.3, p.getBbWidth() * 0.5);
        AABB swept = new AABB(a, b).inflate(half, 0, half).expandTowards(0, Math.max(1.85, p.getBbHeight()), 0);
        if (!level.getWorldBorder().isWithinBounds(swept)
            || !level.hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                                 BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
            || level.getBlockCollisions(p, swept).iterator().hasNext()) return false;
        AABB inside = swept.deflate(1.0E-6);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(inside.minX, inside.minY, inside.minZ),
                BlockPos.containing(inside.maxX, inside.maxY, inside.maxZ))) {
            if (hazard(level.getBlockState(pos))) return false;
        }
        return true;
    }
}
