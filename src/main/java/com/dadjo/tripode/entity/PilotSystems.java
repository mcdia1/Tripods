package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.net.PilotCommand;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** Only the server picks targets. The scan and the manual tentacle never set an AI target. */
final class PilotSystems {
    static final String CARRIED = "tripode:carried";
    private final TripodEntity t;
    private LivingEntity mark, held;
    private long expires;
    private final long[] nextAction = new long[PilotCommand.RECALL + 1];
    private Vec3 start, last;
    private int age;

    PilotSystems(TripodEntity t) {
        this.t = t;
    }

    private List<? extends CrawlerEntity> units(ServerLevel sl) {
        return sl.getEntities(Tripode.CRAWLER.get(), c -> TripodSafety.belongs(t, c));
    }

    void tick(ServerLevel sl) {
        if (t.tickCount % 10 == 0) {
            t.setUnits(units(sl).stream().mapToInt(Entity::getId).sorted().limit(3).toArray());
        }
        if (mark != null) {
            if (sl.getGameTime() >= expires || !mark.isAlive() || mark.level() != sl || mark.isSpectator()
                || mark.isRemoved()) clearMark();
            else if (t.tickCount % 4 == 0) updateMark(sl);
        }
        if (held != null) carry(sl);
    }

    void reset() {
        java.util.Arrays.fill(nextAction, 0);
        clearMark();
        release();
        t.setUnits(new int[0]);
    }

    void accept(ServerLevel sl, byte action, int unit) {
        if (action == 0 || sl.getGameTime() < nextAction[action]) return;
        nextAction[action] = sl.getGameTime() + 2;
        boolean accepted = switch (action) {
            case PilotCommand.LIGHT_ON, PilotCommand.LIGHT_OFF -> {
                t.setLamps(action == PilotCommand.LIGHT_ON);
                yield true;
            }
            case PilotCommand.SHIELD_ON, PilotCommand.SHIELD_OFF -> {
                t.setShieldEnabled(action == PilotCommand.SHIELD_ON);
                yield true;
            }
            case PilotCommand.STOMP -> {
                var hit = t.pilotHit();
                yield hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP
                    && t.stomp(hit.getLocation());
            }
            case PilotCommand.SCAN -> {
                mark = aimed(sl);
                expires = sl.getGameTime() + 160;
                updateMark(sl);
                yield mark != null;
            }
            case PilotCommand.GRAB -> grab(sl, aimed(sl));
            case PilotCommand.RELEASE -> {
                release();
                yield true;
            }
            default -> {
                LivingEntity focus = action == PilotCommand.FOCUS ? aimed(sl) : null;
                boolean any = false;
                for (CrawlerEntity c : units(sl)) {
                    if (unit == 0 || unit == c.getId()) any |= c.issue(t, action, focus);
                }
                yield any;
            }
        };
        if (!accepted) t.pilot().displayClientMessage(Component.translatable("tripode.pilot.rejected"), true);
    }

    private LivingEntity aimed(ServerLevel sl) {
        Vec3 eye = t.pilotEye();
        Vec3 end = t.pilotHit().getLocation();
        double nearest = eye.distanceToSqr(end);
        LivingEntity result = null;
        for (Entity e : sl.getEntities(t, new AABB(eye, end).inflate(1), e -> e instanceof LivingEntity || e instanceof PartEntity<?>)) {
            Entity root = e instanceof PartEntity<?> part ? part.getParent() : e;
            if (!(root instanceof LivingEntity l) || l == t || l == t.pilot() || l.isSpectator() || !l.isAlive()
                || e instanceof PartEntity<?> && !e.isPickable()) continue;
            var hit = e.getBoundingBox().inflate(0.35).clip(eye, end);
            if (hit.isPresent() && hit.get().distanceToSqr(eye) < nearest) {
                nearest = hit.get().distanceToSqr(eye);
                result = l;
            }
        }
        return result;
    }

    private void clearMark() {
        mark = null;
        t.mark(Component.empty(), Vec3.ZERO);
    }

    private void updateMark(ServerLevel sl) {
        if (mark == null) {
            clearMark();
            return;
        }
        Vec3 eye = t.pilotEye(), pos = mark.getBoundingBox().getCenter();
        if (eye.distanceToSqr(pos) > 260 * 260 || sl.clip(new ClipContext(eye, pos,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t)).getType() == HitResult.Type.BLOCK) {
            clearMark();
            return;
        }
        String side = t.friendly(mark) ? "ally" : TripodSafety.enemy(t, mark) ? "enemy" : "neutral";
        t.mark(Component.translatable("tripode.scan." + side, mark.getName(), Math.round(eye.distanceTo(pos))), pos);
    }

    boolean safeStomp(Vec3 at) {
        var sl = (ServerLevel)t.level();
        BlockPos floor = BlockPos.containing(at.add(0, -0.01, 0));
        if (!sl.getWorldBorder().isWithinBounds(floor) || !sl.hasChunksAt(floor.offset(-8, 0, -8), floor.offset(8, 0, 8))) return false;
        var state = sl.getBlockState(floor);
        if (!state.isFaceSturdy(sl, floor, Direction.UP) || TripodLift.hazard(state)
            || TripodLift.hazard(sl.getBlockState(floor.above()))
            || !sl.getBlockState(floor.above()).getCollisionShape(sl, floor.above()).isEmpty()) return false;
        return sl.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(8, 6, 8),
            v -> v != t && (t.friendly(v) || v == held || v instanceof ServerPlayer p && TripodLift.occupied(p))).isEmpty();
    }

    private boolean grab(ServerLevel sl, LivingEntity victim) {
        if (held != null || !TripodSafety.legal(t, victim) || !Harvest.capturable(victim)
            || t.linkDistance(victim) > 120 || t.harvest.holds(victim) || CrawlerEntity.holding(victim)
            || victim.getPersistentData().contains(CARRIED) || !sl.hasChunkAt(victim.blockPosition())) return false;
        t.harvest.withdraw(victim);
        held = victim;
        age = 0;
        start = last = victim.position();
        victim.getPersistentData().putUUID(CARRIED, t.getUUID());
        t.setHeldId(victim.getId());
        return true;
    }

    // Position is constrained each tick. Never persist no-AI, no-gravity or flight flags on the victim.
    private void carry(ServerLevel sl) {
        if (!TripodSafety.legal(t, held) || !Harvest.capturable(held) || held.distanceToSqr(last) > 36 || !held.getPersistentData().hasUUID(CARRIED)
            || !sl.hasChunkAt(held.blockPosition()) || sl.getEntity(held.getUUID()) != held) {
            release();
            return;
        }
        Vec3 rest = t.hullCenter().add(TripodEntity.forward(t.getYRot()).scale(10)).add(0, -30, 0);
        Vec3 next = start.lerp(rest, PilotCommand.smooth(++age / 70.0));
        if (!TripodLift.clearStep(held, held.position(), next)) {
            release();
            return;
        }
        last = next;
        if (held instanceof Mob m) m.getNavigation().stop();
        held.resetFallDistance();
        held.setDeltaMovement(Vec3.ZERO);
        if (held instanceof ServerPlayer p) TripodLift.move(p, next);
        else held.moveTo(next.x, next.y, next.z, held.getYRot(), held.getXRot());
    }

    private void release() {
        if (held == null) return;
        LivingEntity victim = held;
        held = null;
        t.setHeldId(-1);
        t.harvest.spare(victim);
        recover(victim);
    }

    static void recover(LivingEntity victim) {
        if (!victim.getPersistentData().hasUUID(CARRIED)) return;
        if (!victim.isAlive() || victim.isRemoved() || !(victim.level() instanceof ServerLevel)) return;
        victim.getPersistentData().remove(CARRIED);
        victim.resetFallDistance();
        victim.setDeltaMovement(Vec3.ZERO);
        Vec3 pad = TripodLift.findGround(victim, victim.position(), false);
        if (pad != null) victim.teleportTo(pad.x, pad.y, pad.z);
        else victim.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false));
    }
}
