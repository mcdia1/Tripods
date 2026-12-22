package com.dadjo.tripode.item;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.entity.TripodEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class StandbyTripodSpawner extends Item {
    public StandbyTripodSpawner(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.FAIL;
        ServerLevel level = p.serverLevel();
        BlockPos pos = ctx.getClickedPos().above();
        if (!p.mayUseItemAt(pos, Direction.UP, ctx.getItemInHand()) || !level.mayInteract(p, pos)
            || !clear(level, pos)) {
            p.displayClientMessage(Component.translatable("tripode.control.clear"), true);
            return InteractionResult.FAIL;
        }
        TripodEntity t = Tripode.TRIPOD.get().create(level);
        if (t == null) return InteractionResult.FAIL;
        t.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        t.initializeStandby();
        if (!level.addFreshEntity(t)) return InteractionResult.FAIL;
        ctx.getItemInHand().consume(1, p);
        return InteractionResult.CONSUME;
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        BlockPos low = pos.offset(-55, -8, -55);
        BlockPos high = pos.offset(55, 126, 55);
        if (high.getY() >= level.getMaxBuildHeight() || !level.hasChunksAt(low, high)
            || !level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)
            || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
            || !level.getEntitiesOfClass(TripodEntity.class, AABB.encapsulatingFullBlocks(low, high).inflate(50, 10, 50)).isEmpty()) return false;

        // Check every column across the hull and the full 50-block leg spread without loading terrain.
        for (int dx = -55; dx <= 55; dx++) {
            for (int dz = -55; dz <= 55; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 55 * 55) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX() + dx, pos.getZ() + dz);
                if (top > pos.getY() + (r2 <= 9 ? 0 : 6)) return false;
            }
        }
        for (int i = 0; i < 3; i++) {
            BlockPos foot = BlockPos.containing(TripodEntity.footHome(Vec3.atBottomCenterOf(pos), 0, i));
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, foot).below();
            if (ground.getY() < pos.getY() - 7 || !level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) return false;
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
    }
}
