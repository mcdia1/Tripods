package com.dadjo.tripode.crawler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent.Post;

@EventBusSubscriber(
    modid = "tripode"
)
public final class Trails {
    public static final int TRAIL_TICKS = 1800;
    private static final int SAMPLE_EVERY = 3;
    private static final double SAMPLE_SPACING = 0.7;
    private static final double TELEPORT = 8.0;
    static final double SPRINT = 48.0;
    static final double WALK = 16.0;
    static final double SNEAK = 3.0;
    static final double JUMP = 24.0;
    static final double BLOCK = 32.0;
    static final double HIT = 20.0;
    static final double RIDE = 40.0;
    private static final Map<UUID, Trails.Trail> TRAILS = new HashMap<>();

    private Trails() {
    }

    public static Trails.Trail of(UUID player) {
        return TRAILS.computeIfAbsent(player, k -> new Trails.Trail());
    }

    @SubscribeEvent
    public static void onLevelTick(Post event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            long var6 = sl.getGameTime();

            for (ServerPlayer p : sl.players()) {
                if (!p.isSpectator()) {
                    update(of(p.getUUID()), p, var6);
                }
            }
        }
    }

    private static void update(Trails.Trail t, ServerPlayer p, long now) {
        Vec3 pos = p.position();
        Vec3 step = t.lastPos == null ? Vec3.ZERO : pos.subtract(t.lastPos);
        if (step.length() > 8.0) {
            t.segment++;
            step = Vec3.ZERO;
        }

        t.velocity = t.velocity.scale(0.6).add(step.scale(0.4));
        t.lastPos = pos;
        boolean wet = p.level().getFluidState(BlockPos.containing(pos.x, pos.y + 0.2, pos.z)).is(FluidTags.WATER);
        if (wet != t.wet) {
            t.segment++;
            t.wet = wet;
        }

        double speed = step.horizontalDistance();
        boolean sneaking = p.isShiftKeyDown() || p.isCrouching();
        Vec3 moving = p.getVehicle() != null ? p.getVehicle().position().subtract(p.getVehicle().xo, p.getVehicle().yo, p.getVehicle().zo) : null;
        if (moving != null && moving.horizontalDistance() > 0.05) {
            t.noise(pos, 40.0, now);
        } else if (speed > 0.2) {
            t.noise(pos, 48.0, now);
        } else if (speed > 0.05) {
            t.noise(pos, sneaking ? 3.0 : 16.0, now);
        } else if (speed > 0.02 && sneaking) {
            t.noise(pos, 3.0, now);
        }

        boolean rising = step.y > 0.1;
        if (rising && !t.rising) {
            t.noise(pos, 24.0, now);
        }

        t.rising = rising;
        if (!wet && now - t.sampledAt >= 3L) {
            Trails.Point last = t.points.isEmpty() ? null : t.points.get(t.points.size() - 1);
            if (last == null || last.segment() != t.segment || last.pos().distanceTo(pos) > 0.7) {
                t.points.add(new Trails.Point(pos, now, t.segment));
                t.sampledAt = now;
            }

            while (!t.points.isEmpty() && t.points.get(0).tick() < now - 1800L) {
                t.points.remove(0);
            }
        }
    }

    private static void loud(Player p, BlockPos at, double radius) {
        if (p != null && p.level() instanceof ServerLevel sl) {
            of(p.getUUID()).noise(at == null ? p.position() : Vec3.atCenterOf(at), radius, sl.getGameTime());
        }
    }

    @SubscribeEvent
    public static void onBreak(BreakEvent event) {
        loud(event.getPlayer(), event.getPos(), 32.0);
    }

    @SubscribeEvent
    public static void onPlace(EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player p) {
            loud(p, event.getPos(), 32.0);
        }
    }

    @SubscribeEvent
    public static void onHit(AttackEntityEvent event) {
        loud(event.getEntity(), null, 20.0);
    }

    @SubscribeEvent
    public static void onLogout(PlayerLoggedOutEvent event) {
        TRAILS.remove(event.getEntity().getUUID());
    }

    public record Point(Vec3 pos, long tick, int segment) {
    }

    public static final class Trail {
        public final List<Trails.Point> points = new ArrayList<>();
        public int segment;
        public Vec3 velocity = Vec3.ZERO;
        Vec3 lastPos;
        boolean wet;
        boolean rising;
        long sampledAt = -4611686018427387904L;
        public Vec3 noiseAt;
        public long noiseTick = -4611686018427387904L;
        public double noiseRadius;

        void noise(Vec3 at, double radius, long now) {
            if (this.noiseTick != now || !(radius <= this.noiseRadius)) {
                this.noiseAt = at;
                this.noiseTick = now;
                this.noiseRadius = radius;
            }
        }

        public int indexOf(long tick) {
            for (int i = this.points.size() - 1; i >= 0; i--) {
                long t = this.points.get(i).tick();
                if (t == tick) {
                    return i;
                }

                if (t < tick) {
                    return -1;
                }
            }

            return -1;
        }
    }
}
