package com.dadjo.tripode.entity;

import com.dadjo.tripode.crawler.CrawlerEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** A child carries its own attribution in NeoForge's saved entity data, even when its parent unloads. */
@EventBusSubscriber(modid = "tripode")
public final class TripodSafety {
    private static final String MACHINE = "tripode:source_machine";
    private static final String OWNER = "tripode:protected_player";
    private static final String ORDER = "tripode:order";

    private TripodSafety() {}

    private static UUID owner(Entity source) {
        if (source instanceof TripodEntity t) return t.ownerUUID();
        if (source instanceof TripodPart part) return part.getParent().ownerUUID();
        if (!(source instanceof TripodPod || source instanceof CrawlerEntity || source instanceof ProbeEntity
            || source instanceof Projectile || source instanceof FallingBlockEntity)) return null;
        CompoundTag data = source.getPersistentData();
        return data.hasUUID(OWNER) && data.hasUUID(MACHINE) ? data.getUUID(OWNER) : null;
    }

    static void inherit(Entity from, Entity child) {
        if (from instanceof TripodPart part) from = part.getParent();
        UUID id = owner(from);
        if (id == null) return;
        CompoundTag data = child.getPersistentData();
        data.putUUID(OWNER, id);
        if (from instanceof TripodEntity machine) {
            data.putUUID(MACHINE, machine.getUUID());
            data.putLong(ORDER, machine.order());
        } else {
            data.putUUID(MACHINE, from.getPersistentData().getUUID(MACHINE));
            data.putLong(ORDER, from.getPersistentData().getLong(ORDER));
        }
    }

    /** Do not resume a pre-pause attack after a quick pause/resume or a chunk reload. */
    public static boolean recalled(Entity child) {
        CompoundTag data = child.getPersistentData();
        if (!data.hasUUID(MACHINE) || !(child.level() instanceof ServerLevel sl)) return false;
        return sl.getEntity(data.getUUID(MACHINE)) instanceof TripodEntity t
            && (t.standby() || t.dying() || t.order() != data.getLong(ORDER));
    }

    public static boolean protects(Entity source, UUID player) {
        return player != null && player.equals(owner(source));
    }

    public static boolean supports(Entity source, BlockPos block) {
        UUID id = owner(source);
        return id != null && source.level() instanceof ServerLevel sl && supports(sl.getPlayerByUUID(id), block);
    }

    private static boolean supports(Player player, BlockPos block) {
        return player != null && player.getBoundingBox().inflate(0.6, 1.5, 0.6)
            .intersects(block.getX(), block.getY(), block.getZ(), block.getX() + 1, block.getY() + 1, block.getZ() + 1);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Projectile p) {
            Entity parent = p.getOwner();
            if (owner(parent) != null && owner(p) == null) inherit(parent, p);
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer player
            && (protects(event.getProjectile(), player.getUUID()) || protects(event.getProjectile().getOwner(), player.getUUID()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var damage = event.getSource();
        if (protects(damage.getDirectEntity(), p.getUUID()) || protects(damage.getEntity(), p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) return;
        UUID direct = owner(event.getExplosion().getDirectSourceEntity());
        UUID id = direct != null ? direct : owner(event.getExplosion().getIndirectSourceEntity());
        if (id == null) return;
        // The explosion applies knockback separately from damage. Remove the player before either runs.
        event.getAffectedEntities().removeIf(e -> id.equals(e.getUUID()));
        Player player = sl.getPlayerByUUID(id);
        event.getAffectedBlocks().removeIf(pos -> supports(player, pos) || sl.getBlockState(pos).is(Blocks.TNT));
    }
}
