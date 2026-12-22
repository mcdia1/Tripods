package com.dadjo.tripode.item;

import com.dadjo.tripode.entity.TripodEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;

public class LinkItem extends Item {
    private static final Map<UUID, TripodEntity> links = new HashMap<>();
    private static final Map<UUID, LinkItem.Origin> origins = new HashMap<>();

    public LinkItem(Properties p) {
        super(p.stacksTo(1));
    }

    public static TripodEntity piloted(ServerPlayer p) {
        TripodEntity t = links.get(p.getUUID());
        if (t == null || !t.isRemoved() && t.isAlive() && t.pilot() == p) {
            return t;
        } else {
            links.remove(p.getUUID());
            return null;
        }
    }

    public static void link(ServerPlayer p, TripodEntity t) {
        links.put(p.getUUID(), t);
        origins.put(p.getUUID(), new LinkItem.Origin(p.serverLevel(), p.position(), p.getYRot(), p.getXRot(), p.isInvisible(), p.isNoGravity()));
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8F, 1.6F);
        p.setInvisible(true);
        p.setNoGravity(true);
        t.setPilot(p);
        p.displayClientMessage(Component.translatable("tripode.liaison.etablie"), true);
    }

    public static void unlink(ServerPlayer p, TripodEntity t) {
        links.remove(p.getUUID());
        if (t != null && t.pilot() == p) {
            t.setPilot(null);
        }

        LinkItem.Origin o = origins.remove(p.getUUID());
        if (o != null) {
            p.setInvisible(o.invisible);
            p.setNoGravity(o.noGravity);
            p.fallDistance = 0.0F;
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(o.level, o.at.x, o.at.y, o.at.z, o.yRot, o.xRot);
        }

        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.4F);
        p.displayClientMessage(Component.translatable("tripode.liaison.coupee"), true);
    }

    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            TripodEntity now = piloted(sp);
            if (now != null) {
                unlink(sp, now);
            } else {
                TripodEntity best = null;
                double bestD = 112.0;

                for (TripodEntity t : level.getEntitiesOfClass(TripodEntity.class, player.getBoundingBox().inflate(112.0))) {
                    if (t.isAlive() && !t.dying() && !t.deploying() && t.pilot() == null) {
                        double d = t.linkDistance(player);
                        if (d < bestD) {
                            bestD = d;
                            best = t;
                        }
                    }
                }

                if (best != null) {
                    link(sp, best);
                } else {
                    sp.displayClientMessage(Component.translatable("tripode.liaison.aucun"), true);
                }
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tripode.terminal.desc").withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC}));
    }

    @EventBusSubscriber(
        modid = "tripode"
    )
    public static final class Leave {
        private Leave() {
        }

        @SubscribeEvent
        public static void onLeave(PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) {
                if (LinkItem.links.containsKey(p.getUUID())) {
                    LinkItem.unlink(p, LinkItem.links.get(p.getUUID()));
                }
            }
        }
    }

    private record Origin(ServerLevel level, Vec3 at, float yRot, float xRot, boolean invisible, boolean noGravity) {
    }
}
