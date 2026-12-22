package com.dadjo.tripode.vision;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

public class HallucinationEffect extends MobEffect {
    public HallucinationEffect(int colour) {
        super(MobEffectCategory.HARMFUL, colour);
    }
}
