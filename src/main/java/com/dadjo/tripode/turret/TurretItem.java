package com.dadjo.tripode.turret;

import com.dadjo.tripode.Tripode;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public class TurretItem extends Item {
    public TurretItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        } else {
            BlockPos var6 = ctx.getClickedPos().relative(ctx.getClickedFace());
            TurretEntity turret = (TurretEntity)((EntityType)Tripode.TURRET.get()).create(level);
            if (turret == null) {
                return InteractionResult.FAIL;
            } else {
                Vec3 at = Vec3.atBottomCenterOf(var6);
                turret.moveTo(at.x, at.y, at.z, ctx.getRotation(), 0.0F);
                if (!level.noCollision(turret)) {
                    return InteractionResult.FAIL;
                } else {
                    level.addFreshEntity(turret);
                    level.playSound(null, var6, SoundEvents.ANVIL_PLACE, SoundSource.NEUTRAL, 0.8F, 0.8F);
                    if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) {
                        ctx.getItemInHand().shrink(1);
                    }

                    return InteractionResult.CONSUME;
                }
            }
        }
    }
}
