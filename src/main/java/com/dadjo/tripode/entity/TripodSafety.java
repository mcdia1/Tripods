package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.crawler.CrawlerEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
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
        if (source instanceof PartEntity<?> part) return owner(part.getParent());
        if (!(source instanceof TripodPod || source instanceof CrawlerEntity || source instanceof ProbeEntity
            || source instanceof Projectile || source instanceof FallingBlockEntity)) return null;
        CompoundTag data = source.getPersistentData();
        return data.hasUUID(OWNER) && data.hasUUID(MACHINE) ? data.getUUID(OWNER) : null;
    }

    private static UUID principal(Entity entity) {
        if (entity instanceof Player) return entity.getUUID();
        if (entity instanceof OwnableEntity pet && pet.getOwnerUUID() != null) return pet.getOwnerUUID();
        return owner(entity);
    }

    // Evaluate teams at use time. An inherited UUID conveys protection, never command authority.
    static boolean friendly(UUID id, Entity other) {
        if (id == null || other == null) return false;
        if (other instanceof PartEntity<?> part) other = part.getParent();
        UUID otherId = principal(other);
        if (id.equals(otherId) || id.equals(other.getUUID())) return true;
        if (!(other.level() instanceof ServerLevel sl)) return false;
        ServerPlayer player = sl.getServer().getPlayerList().getPlayer(id);
        ServerPlayer peer = otherId == null ? null : sl.getServer().getPlayerList().getPlayer(otherId);
        boolean team = player != null && (player.isAlliedTo(other) || peer != null && player.isAlliedTo(peer));
        boolean pvp = sl.getServer().isPvpAllowed() && (player == null || peer == null || player.canHarmPlayer(peer));
        return TripodControl.sameSide(id, otherId, team, pvp);
    }

    public static boolean allied(Entity source, Entity other) {
        return source != null && other != null && (source == other || friendly(owner(source), other));
    }

    public static boolean legal(Entity source, LivingEntity target) {
        return target != null && target.isAlive() && !target.isRemoved() && target.level() == source.level()
            && !target.isSpectator() && !target.isInvulnerable() && !allied(source, target)
            && !(target instanceof ServerPlayer p && (p.isCreative() || p.hasDisconnected() || TripodLift.occupied(p)))
            && !(target instanceof TripodEntity machine && machine.dying());
    }

    public static boolean enemy(Entity source, LivingEntity target) {
        if (!legal(source, target) || target.getPersistentData().hasUUID(PilotSystems.CARRIED)) return false;
        if (target instanceof Player || target instanceof Enemy || owner(target) != null) return true;
        return target instanceof Mob mob && mob.getTarget() != null && allied(source, mob.getTarget());
    }

    public static boolean belongs(TripodEntity parent, CrawlerEntity unit) {
        return TripodControl.commands(parent.getUUID(), parent.ownerUUID(), unit.ownerId, owner(unit))
            && unit.isAlive() && !unit.isRemoved()
            && unit.burrowTime(0) < 0 && !recalled(unit);
    }

    static void inherit(Entity from, Entity child) {
        if (from instanceof PartEntity<?> part) from = part.getParent();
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
        if (player == null || owner(source) == null) return false;
        return player.equals(owner(source)) || source.level() instanceof ServerLevel sl
            && sl.getEntity(player) instanceof LivingEntity victim && !legal(source, victim);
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
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity v
            && v.getPersistentData().hasUUID(PilotSystems.CARRIED) && event.getLevel() instanceof ServerLevel sl) {
            // Run after entity insertion. Reading a heightmap in a chunk load callback can deadlock.
            sl.getServer().tell(new net.minecraft.server.TickTask(sl.getServer().getTickCount() + 1, () -> PilotSystems.recover(v)));
        }
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Projectile p) {
            Entity parent = p.getOwner();
            if (owner(parent) != null && owner(p) == null) inherit(parent, p);
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && owner(event.getProjectile()) != null
            && allied(event.getProjectile(), hit.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        var damage = event.getSource();
        LivingEntity victim = event.getEntity();
        if (friendly(owner(damage.getDirectEntity()), victim) || friendly(owner(damage.getEntity()), victim)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void assist(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof ServerPlayer player)
            || TripodLift.occupied(player) || player.isSpectator() || !player.isAlive()) return;
        var direct = event.getSource().getDirectEntity();
        if (direct != player && (!(direct instanceof Projectile) || owner(direct) != null)) return;
        LivingEntity victim = event.getEntity();
        if (!victim.isAlive() || victim.level() != player.level() || victim == player) return;
        // One victim cannot be carried to several cages. Prefer the closest eligible machine.
        player.serverLevel().getEntities(Tripode.TRIPOD.get(), t -> t.autonomous() && t.isOwner(player)
            && t.available(player) && legal(t, victim)).stream()
            .min(java.util.Comparator.comparingDouble(t -> t.linkDistance(victim)))
            .ifPresent(t -> t.prioritize(victim));
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) return;
        UUID direct = owner(event.getExplosion().getDirectSourceEntity());
        UUID id = direct != null ? direct : owner(event.getExplosion().getIndirectSourceEntity());
        if (id == null) return;
        // The explosion applies knockback separately from damage. Remove the player before either runs.
        event.getAffectedEntities().removeIf(e -> friendly(id, e));
        Player player = sl.getPlayerByUUID(id);
        event.getAffectedBlocks().removeIf(pos -> supports(player, pos) || sl.getBlockState(pos).is(Blocks.TNT));
    }
}
