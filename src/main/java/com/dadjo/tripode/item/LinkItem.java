package com.dadjo.tripode.item;

import com.dadjo.tripode.entity.TripodEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;

public class LinkItem extends Item {
    private static final Map<UUID, TripodEntity> links = new HashMap<>();
    private static final String RETURN = "tripode:pilot_return";

    public LinkItem(Properties p) {
        super(p.stacksTo(1));
    }

    public static TripodEntity piloted(ServerPlayer p) {
        TripodEntity t = links.get(p.getUUID());
        return t != null && t.validPilot(p) ? t : null;
    }

    public static boolean matches(ItemStack stack, TripodEntity t) {
        return stack.getItem() instanceof LinkItem && (!(stack.getItem() instanceof TripodController)
            || t.getUUID().equals(TripodController.selected(stack)));
    }

    public static boolean link(ServerPlayer p, TripodEntity t) {
        if (links.containsKey(p.getUUID()) || !t.beginPilot(p)) return false;
        links.put(p.getUUID(), t);
        // Save only the return point, never a reusable piloting credential.
        CompoundTag origin = new CompoundTag();
        origin.putString("Dimension", p.level().dimension().location().toString());
        origin.putDouble("X", p.getX());
        origin.putDouble("Y", p.getY());
        origin.putDouble("Z", p.getZ());
        origin.putFloat("Yaw", p.getYRot());
        origin.putFloat("Pitch", p.getXRot());
        origin.putBoolean("Invisible", p.isInvisible());
        origin.putBoolean("NoGravity", p.isNoGravity());
        p.getPersistentData().put(RETURN, origin);
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8F, 1.6F);
        p.setInvisible(true);
        p.setNoGravity(true);

        p.displayClientMessage(Component.translatable("tripode.liaison.etablie"), true);
        return true;
    }

    public static void unlink(ServerPlayer p, TripodEntity t) {
        if (t == null || t.pilot() != p || !links.remove(p.getUUID(), t)) return;
        t.endPilot(p);
        restore(p);
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.4F);
        p.displayClientMessage(Component.translatable("tripode.liaison.coupee"), true);
    }

    private static void restore(ServerPlayer p) {
        if (!p.getPersistentData().contains(RETURN, 10)) return;
        CompoundTag origin = p.getPersistentData().getCompound(RETURN);
        p.getPersistentData().remove(RETURN);
        p.setInvisible(origin.getBoolean("Invisible"));
        p.setNoGravity(origin.getBoolean("NoGravity"));
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        if (p.isAlive() && !p.isRemoved() && p.level().dimension().location().toString().equals(origin.getString("Dimension"))) {
            p.teleportTo(p.serverLevel(), origin.getDouble("X"), origin.getDouble("Y"), origin.getDouble("Z"),
                origin.getFloat("Yaw"), origin.getFloat("Pitch"));
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Hold until release, so holding use cannot issue repeated mode changes.
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer sp) {
            TripodEntity now = links.get(sp.getUUID());
            if (now != null) {
                unlink(sp, now);
            } else {
                TripodController.interact(sp, stack);
                sp.getCooldowns().addCooldown(this, 10);
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC}));
    }

    @EventBusSubscriber(
        modid = "tripode"
    )
    public static final class Leave {
        private Leave() {
        }

        @SubscribeEvent
        public static void onDeath(LivingDeathEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) unlink(p, links.get(p.getUUID()));
        }

        @SubscribeEvent
        public static void onLogin(PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) restore(p);
        }

        @SubscribeEvent
        public static void onDimensionChange(PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) unlink(p, links.get(p.getUUID()));
        }

        @SubscribeEvent
        public static void onLeave(PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) unlink(p, links.get(p.getUUID()));
        }
    }
}
