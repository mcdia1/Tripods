package com.dadjo.tripode.item;

import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.entity.TripodLift;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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
            sp.getCooldowns().addCooldown(this, 10);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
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
