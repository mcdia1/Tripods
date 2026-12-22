package com.dadjo.tripode.entity;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl;

@EventBusSubscriber(
    modid = "tripode"
)
public final class Escape {
    private Escape() {
    }

    @SubscribeEvent
    public static void onPearl(EnderPearl event) {
        ServerPlayer p = event.getPlayer();

        for (TripodEntity t : p.serverLevel().getEntitiesOfClass(TripodEntity.class, p.getBoundingBox().inflate(200.0))) {
            t.harvest.letGo(p);
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof TripodPart part && part.shield) {
            Entity owner = event.getProjectile().getOwner();
            TripodEntity t = (TripodEntity)part.getParent();
            boolean through = !Shield.has(t) || owner != null && Shield.frame(t).local(owner.position()).length() <= 1.0;
            if (through) {
                event.setCanceled(true);
            }
        }
    }
}
