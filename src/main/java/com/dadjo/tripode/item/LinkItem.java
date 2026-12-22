package com.dadjo.tripode.item;

import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.entity.TripodLift;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;

public class LinkItem extends Item {
    public LinkItem(Properties p) {
        super(p.stacksTo(1));
    }

    public static TripodEntity piloted(ServerPlayer p) {
        return TripodLift.piloted(p);
    }

    public static boolean matches(ItemStack stack, TripodEntity t) {
        return !stack.isEmpty() && stack.getItem() instanceof LinkItem && (!(stack.getItem() instanceof TripodController)
            || t.getUUID().equals(TripodController.selected(stack)));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getPlayer() == null) return InteractionResult.PASS;
        return use(ctx.getLevel(), ctx.getPlayer(), ctx.getHand()).getResult();
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp && TripodLift.occupied(sp)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer sp) {
            TripodController.interact(sp, stack);
            refresh(stack, sp);
            sp.getCooldowns().addCooldown(this, 10);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (holder instanceof ServerPlayer p && (p.tickCount + slot) % 10 == 0) refresh(stack, p);
    }

    // Display cache only. Selection and permissions always come from the live machine.
    private static void refresh(ItemStack stack, ServerPlayer p) {
        var id = TripodController.selected(stack);
        if (id == null) return;
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String name = data.getString("LinkOwner");
        int distance = -1;
        if (p.serverLevel().getEntity(id) instanceof TripodEntity machine && machine.isAlive() && !machine.dying()) {
            var owner = machine.ownerUUID();
            var player = owner == null ? null : p.serverLevel().getServer().getPlayerList().getPlayer(owner);
            name = owner == null ? "" : player == null ? owner.toString() : player.getGameProfile().getName();
            if (owner != null) distance = (int)Math.round(machine.linkDistance(p));
        }
        if (data.contains("LinkDistance") && distance == data.getInt("LinkDistance") && name.equals(data.getString("LinkOwner"))) return;
        data.putString("LinkOwner", name);
        data.putInt("LinkDistance", distance);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String name = data.getString("LinkOwner");
        Component unknown = Component.translatable("tripode.link.unknown");
        lines.add(Component.translatable("tripode.link.owner", name.isEmpty() ? unknown : Component.literal(name))
            .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tripode.link.distance", data.contains("LinkDistance") && data.getInt("LinkDistance") >= 0
            ? Component.literal(Integer.toString(data.getInt("LinkDistance"))) : unknown).withStyle(ChatFormatting.GRAY));
    }

    @EventBusSubscriber(modid = "tripode")
    public static final class Leave {
        private Leave() {}

        @SubscribeEvent
        public static void onDeath(LivingDeathEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) TripodLift.disconnect(p);
        }

        @SubscribeEvent
        public static void onLogin(PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) TripodLift.restore(p, true);
        }

        @SubscribeEvent
        public static void onDimensionChange(PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) TripodLift.disconnect(p);
        }

        @SubscribeEvent
        public static void onLeave(PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) TripodLift.disconnect(p);
        }
    }
}
