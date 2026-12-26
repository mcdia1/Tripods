package com.dadjo.tripode.item;

import com.dadjo.tripode.entity.TripodEmergence;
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
import net.minecraft.world.phys.Vec3;

public final class StandbyTripodSpawner extends Item {
    public StandbyTripodSpawner(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        if (ctx.getLevel().isClientSide) {
            return ctx.getPlayer() != null && ctx.getPlayer().isCreative() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.FAIL;
        if (!p.isCreative()) return InteractionResult.FAIL;
        ServerLevel level = p.serverLevel();
        BlockPos pos = ctx.getClickedPos().above();
        if (!p.mayUseItemAt(pos, Direction.UP, ctx.getItemInHand()) || !level.mayInteract(p, pos)) {
            p.displayClientMessage(Component.translatable("tripode.control.clear"), true);
            return InteractionResult.FAIL;
        }
        TripodEmergence e = TripodEmergence.wake(level, Vec3.atBottomCenterOf(pos));
        if (e == null) return InteractionResult.FAIL;
        e.standby = true;
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
    }
}
