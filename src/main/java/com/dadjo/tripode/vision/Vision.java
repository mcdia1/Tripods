package com.dadjo.tripode.vision;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(
    modid = "tripode"
)
public final class Vision {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, "tripode");
    public static final DeferredHolder<MobEffect, MobEffect> PARANOIA = EFFECTS.register("paranoia", () -> new HallucinationEffect(7016218));
    public static final DeferredHolder<MobEffect, MobEffect> VISION = EFFECTS.register("vision", () -> new HallucinationEffect(2753800));
    public static final DeferredHolder<MobEffect, MobEffect> PIERCED = EFFECTS.register("transperce", () -> new HallucinationEffect(9048080));
    private static final int EVERY = 900;
    private static final int SHORTEST = 120;
    private static final int LONGEST = 240;

    private Vision() {
    }

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }

    public static boolean paranoid(LivingEntity e) {
        return e.hasEffect(PARANOIA);
    }

    public static boolean seeing(LivingEntity e) {
        return e.hasEffect(VISION);
    }

    public static boolean pierced(LivingEntity e) {
        return e.hasEffect(PIERCED);
    }

    public static void pierce(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(PIERCED, ticks, 0, false, false, false));
    }

    public static void start(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(VISION, ticks, 0, false, false, false));

        for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64.0), mx -> mx.getTarget() == p)) {
            m.setTarget(null);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(Post event) {
        if (event.getEntity() instanceof ServerPlayer sp && paranoid(sp) && !seeing(sp)) {
            int strength = sp.getEffect(PARANOIA).getAmplifier() + 1;
            if (sp.getRandom().nextInt(Math.max(60, 900 / strength)) == 0) {
                start(sp, 120 + sp.getRandom().nextInt(121));
            }
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (seeing(event.getEntity())) {
            Entity by = event.getSource().getEntity();
            if (by != null && by != event.getEntity()) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity to = event.getNewAboutToBeSetTarget();
        if (to != null && seeing(to)) {
            event.setCanceled(true);
        }
    }
}
