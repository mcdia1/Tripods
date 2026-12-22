package com.dadjo.tripode.mech;

import com.dadjo.tripode.Tripode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;

public class MechItem extends Item {
    private static final String HEALTH = "Health";

    public MechItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    static ItemStack of(MechEntity mech) {
        ItemStack stack = new ItemStack((ItemLike)Tripode.ROBOT.get());
        CompoundTag tag = new CompoundTag();
        tag.putFloat("Health", mech.getHealth());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel() instanceof ServerLevel level) {
            Direction var9 = ctx.getClickedFace();
            BlockPos cell = ctx.getClickedPos().relative(var9);
            MechEntity mech = (MechEntity)((EntityType)Tripode.MECH.get()).create(level);
            if (mech == null) {
                return InteractionResult.FAIL;
            } else {
                Vec3 at = Vec3.atCenterOf(cell).subtract(0.0, 0.45, 0.0);
                mech.moveTo(at.x, at.y, at.z, ctx.getRotation(), 0.0F);
                if (!level.noCollision(mech)) {
                    return InteractionResult.FAIL;
                } else {
                    ItemStack stack = ctx.getItemInHand();
                    CustomData data = (CustomData)stack.get(DataComponents.CUSTOM_DATA);
                    if (data != null && data.copyTag().contains("Health")) {
                        mech.setHealth(data.copyTag().getFloat("Health"));
                    }

                    mech.placedOn(var9);
                    level.addFreshEntity(mech);
                    level.playSound(null, cell, SoundEvents.PISTON_EXTEND, SoundSource.NEUTRAL, 1.0F, 0.7F);
                    stack.shrink(1);
                    return InteractionResult.CONSUME;
                }
            }
        } else {
            return InteractionResult.SUCCESS;
        }
    }
}
