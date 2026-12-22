package com.dadjo.tripode.item;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.client.CarnetScreen;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;

public class CarnetItem extends Item {
    private static final String GIVEN = "tripode_carnet_given";

    public CarnetItem(Properties p) {
        super(p.stacksTo(1));
    }

    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            CarnetScreen.open();
        }

        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tripode.carnet.desc").withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC}));
    }

    @EventBusSubscriber(
        modid = "tripode"
    )
    public static final class Given {
        private Given() {
        }

        @SubscribeEvent
        public static void onJoin(PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer p) {
                CompoundTag data = p.getPersistentData();
                if (!data.getBoolean("tripode_carnet_given")) {
                    data.putBoolean("tripode_carnet_given", true);
                    ItemStack book = new ItemStack((ItemLike)Tripode.CARNET.get());
                    if (!p.getInventory().add(book)) {
                        p.drop(book, false);
                    }
                }
            }
        }
    }
}
