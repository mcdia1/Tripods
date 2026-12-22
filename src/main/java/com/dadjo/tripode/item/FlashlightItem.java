package com.dadjo.tripode.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class FlashlightItem extends Item {
    public static final double REACH = 32.0;
    public static final double CONE = 0.36;
    private static final double NEAR = 9.0;
    private static final double PER_BLOCK = 0.15;
    private static final int LEAST = 4;

    public FlashlightItem(Properties p) {
        super(p.stacksTo(1));
    }

    public static boolean isOn(ItemStack stack) {
        if (!(stack.getItem() instanceof FlashlightItem)) {
            return false;
        } else {
            CustomData d = (CustomData)stack.get(DataComponents.CUSTOM_DATA);
            return d != null && d.copyTag().getBoolean("On");
        }
    }

    public static void setOn(ItemStack stack, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putBoolean("On", on));
    }

    public static InteractionHand litHand(Player p) {
        if (isOn(p.getMainHandItem())) {
            return InteractionHand.MAIN_HAND;
        } else {
            return isOn(p.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
        }
    }

    public static boolean rightSide(Player p, InteractionHand hand) {
        return p.getMainArm() == HumanoidArm.RIGHT == (hand == InteractionHand.MAIN_HAND);
    }

    public static Vec3 glass(Player p, InteractionHand hand, Vec3 eye, Vec3 look) {
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
        Vec3 up = right.cross(look).normalize();
        return eye.add(right.scale(rightSide(p, hand) ? 0.1 : -0.1)).add(up.scale(-0.3)).add(look.scale(0.75));
    }

    public static Vec3 aim(Player p, Vec3 eye, Vec3 look, Vec3 glass) {
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(32.0)), Block.VISUAL, Fluid.NONE, p));
        Vec3 at = hit.getType() == Type.MISS ? eye.add(look.scale(32.0)) : hit.getLocation();
        Vec3 d = at.subtract(glass);
        return d.lengthSqr() < 1.0 ? look : d.normalize();
    }

    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            boolean on = !isOn(stack);
            setOn(stack, on);
            level.playSound(
                null,
                player.getX(),
                player.getEyeY(),
                player.getZ(),
                on ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF,
                SoundSource.PLAYERS,
                0.6F,
                on ? 1.6F : 1.3F
            );
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(
            Component.translatable(isOn(stack) ? "item.tripode.lampe_torche.on" : "item.tripode.lampe_torche.off")
                .withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC})
        );
    }
}
