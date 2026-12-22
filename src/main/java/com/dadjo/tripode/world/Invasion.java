package com.dadjo.tripode.world;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.entity.TripodEmergence;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent.Post;
import org.slf4j.Logger;

@EventBusSubscriber(
    modid = "tripode"
)
public final class Invasion {
    private static final Logger LOG = LogUtils.getLogger();
    public static final int NIGHT_START = 13000;
    public static final int NIGHT_END = 22600;
    private static final int LEAVE_HOUR = 1000;
    private static final double HIDDEN_MIN = 115.0;
    private static final double HIDDEN_MAX = 150.0;
    public static Boolean forceDay;
    private static final float REINFORCE_CHANCE = 0.25F;
    private static final double[] FIRST_TURNS = new double[]{0.0, 50.0, -50.0, 100.0, -100.0, 150.0, -150.0, 180.0};
    private static final double[] FIRST_FARS = new double[]{140.0, 185.0, 105.0, 230.0, 80.0, 280.0};
    private static final int FIRST_NIGHTS = 2;
    private static final Map<ResourceKey<Level>, Integer> searching = new HashMap<>();

    private Invasion() {
    }

    public static boolean visitOn(ServerLevel sl) {
        return sl.getDayTime() < Invasion.Data.get(sl).visitUntil;
    }

    public static boolean roams(ServerLevel sl) {
        if (sl.dimension() == Level.OVERWORLD) {
            return true;
        } else {
            DimensionType type = sl.dimensionType();
            return type.natural() && type.hasSkyLight() && !type.hasCeiling() && !type.ultraWarm();
        }
    }

    public static boolean isDay(Level level) {
        if (forceDay != null) {
            return forceDay;
        } else {
            long t = level.getDayTime() % 24000L;
            return t < 12800L || t >= 23200L;
        }
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        if (event.getLevel() instanceof ServerLevel sl && roams(sl)) {
            if (sl.getGameTime() % 20L == 0L && !(sl.getServer() instanceof GameTestServer)) {
                String shots = System.getProperty("tripode.shots");
                if (shots == null || shots.isEmpty() || shots.equals("premiere")) {
                    if ((Boolean)TripodeConfig.INVASIONS.get() && sl.getDifficulty() != Difficulty.PEACEFUL) {
                        Invasion.Data d = Invasion.Data.get(sl);
                        RandomSource rnd = sl.getRandom();
                        long day = sl.getDayTime() / 24000L;
                        long tod = sl.getDayTime() % 24000L;
                        if (d.nextNight < 0L) {
                            d.nextNight = between(rnd, (Integer)TripodeConfig.FIRST_NIGHT_MIN.get(), (Integer)TripodeConfig.FIRST_NIGHT_MAX.get()) - 1;
                            d.setDirty();
                        }

                        if (day > d.nextNight) {
                            d.nextNight = day;
                            d.setDirty();
                        }

                        long most = day + ((Integer)TripodeConfig.STAY_MAX.get()).intValue() + 1L + ((Integer)TripodeConfig.AWAY_MAX.get()).intValue();
                        if (d.nextNight > most) {
                            d.nextNight = day + between(rnd, (Integer)TripodeConfig.AWAY_MIN.get(), (Integer)TripodeConfig.AWAY_MAX.get());
                            d.setDirty();
                        }

                        if (d.visitUntil > (most + 1L) * 24000L) {
                            d.visitUntil = 0L;
                            d.setDirty();
                        }

                        reinforce(sl, d, rnd, day, tod);
                        if (day == d.nextNight) {
                            if (tod > 22600L) {
                                searching.remove(sl.dimension());
                                d.nextNight = day + 1L;
                                d.setDirty();
                            } else if (tod >= 13000L) {
                                if (d.whenDay != day) {
                                    d.whenDay = day;
                                    d.when = 13200 + rnd.nextInt(3600);
                                    d.setDirty();
                                }

                                if (tod >= d.when) {
                                    ServerPlayer p = pick(sl);
                                    int stay = between(rnd, (Integer)TripodeConfig.STAY_MIN.get(), (Integer)TripodeConfig.STAY_MAX.get());
                                    long leaveAt = (day + stay + 1L) * 24000L + 1000L;
                                    boolean done = false;
                                    if (p != null) {
                                        if (!d.firstDone && d.firstMissed < 2) {
                                            int step = searching.getOrDefault(sl.dimension(), 0);
                                            TripodEmergence woke = firstAt(sl, p, step);
                                            if (woke != null) {
                                                searching.remove(sl.dimension());
                                                woke.leaveAt = leaveAt;
                                                done = true;
                                            } else {
                                                if (step + 1 < FIRST_FARS.length * FIRST_TURNS.length) {
                                                    searching.put(sl.dimension(), step + 1);
                                                    return;
                                                }

                                                searching.remove(sl.dimension());
                                                if (d.missedDay != day) {
                                                    d.missedDay = day;
                                                    d.firstMissed++;
                                                }

                                                LOG.info("Tripode: the first can't wake near {} (no open ground), trying again later", p.getName().getString());
                                            }
                                        } else {
                                            List<TripodEntity> came = hunt(sl, p, d.hunts);

                                            for (TripodEntity t : came) {
                                                t.leaveAt = leaveAt;
                                            }

                                            done = !came.isEmpty();
                                        }
                                    }

                                    if (done) {
                                        LOG.info(
                                            "Tripode: visit {} (night {} of the world), for {}, staying {} days",
                                            new Object[]{d.hunts + 1, day + 1L, p.getName().getString(), stay}
                                        );
                                        d.firstDone = true;
                                        d.hunts++;
                                        d.nextNight = day
                                            + stay
                                            + 1L
                                            + between(rnd, (Integer)TripodeConfig.AWAY_MIN.get(), (Integer)TripodeConfig.AWAY_MAX.get());
                                        d.visitUntil = leaveAt;
                                        d.cameDay = day;
                                    } else {
                                        d.when = tod + (d.firstDone ? 200 : 600);
                                    }

                                    d.setDirty();
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void reinforce(ServerLevel sl, Invasion.Data d, RandomSource rnd, long day, long tod) {
        if (visitOn(sl) && d.hunts >= 2 && d.reinforcedFor != d.hunts && day != d.cameDay) {
            if (tod >= 13000L && tod <= 22600L) {
                if (d.reinforceDay != day) {
                    d.reinforceDay = day;
                    d.reinforceAt = rnd.nextFloat() < 0.25F ? 13600 + rnd.nextInt(6000) : -1L;
                    d.setDirty();
                }

                if (d.reinforceAt >= 0L && tod >= d.reinforceAt) {
                    int about = sl.getEntities(Tripode.TRIPOD.get(), tx -> tx.invader && !tx.dying()).size();
                    if (about != 0 && about < (Integer)TripodeConfig.MAX_AT_ONCE.get()) {
                        ServerPlayer p = pick(sl);
                        Vec3 at = p == null ? null : hiddenSpot(sl, p, 0.0);
                        if (at == null) {
                            d.reinforceAt = tod + 200L;
                            d.setDirty();
                        } else {
                            TripodEntity t = (TripodEntity)((EntityType)Tripode.TRIPOD.get()).create(sl);
                            if (t != null) {
                                float yaw = (float)Math.toDegrees(Math.atan2(-(p.getX() - at.x), p.getZ() - at.z));
                                t.moveTo(at.x, at.y, at.z, yaw, 0.0F);
                                t.invader = true;
                                t.brain.prowlFor = p.getUUID();
                                t.leaveAt = d.visitUntil;
                                sl.addFreshEntity(t);
                                t.keepAwake(sl);
                                t.sound();
                                d.reinforcedFor = d.hunts;
                                d.reinforceAt = -1L;
                                d.setDirty();
                                LOG.info("Tripode: one more comes to join visit {}, for {}", d.hunts, p.getName().getString());
                            }
                        }
                    } else {
                        d.reinforceAt = -1L;
                        d.setDirty();
                    }
                }
            }
        }
    }

    public static void defeated(ServerLevel sl, TripodEntity down) {
        if (roams(sl)) {
            Iterator d = sl.getEntities(Tripode.TRIPOD.get(), t -> t != down && t.invader && !t.dying()).iterator();
            if (d.hasNext()) {
                TripodEntity t = (TripodEntity)d.next();
            } else {
                Invasion.Data dx = Invasion.Data.get(sl);
                long day = sl.getDayTime() / 24000L;
                long next = day + 1L + between(sl.getRandom(), (Integer)TripodeConfig.AWAY_MIN.get(), (Integer)TripodeConfig.AWAY_MAX.get());
                if (dx.nextNight > next) {
                    dx.nextNight = next;
                }

                dx.visitUntil = Math.min(dx.visitUntil, sl.getDayTime());
                dx.setDirty();
                LOG.info("Tripode: the visit's last tripod is down; the next comes on night {}", dx.nextNight + 1L);
            }
        }
    }

    private static int between(RandomSource r, int a, int b) {
        return Math.min(a, b) + r.nextInt(Math.abs(b - a) + 1);
    }

    private static ServerPlayer pick(ServerLevel sl) {
        List<ServerPlayer> all = new ArrayList<>();

        for (ServerPlayer p : sl.players()) {
            if (!p.isSpectator() && p.isAlive()) {
                all.add(p);
            }
        }

        return all.isEmpty() ? null : all.get(sl.getRandom().nextInt(all.size()));
    }

    public static TripodEmergence first(ServerLevel sl, ServerPlayer p) {
        for (int step = 0; step < FIRST_FARS.length * FIRST_TURNS.length; step++) {
            TripodEmergence e = firstAt(sl, p, step);
            if (e != null) {
                return e;
            }
        }

        return null;
    }

    private static TripodEmergence firstAt(ServerLevel sl, ServerPlayer p, int step) {
        Vec3 look = p.getViewVector(1.0F);
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0E-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        }

        flat = flat.normalize();
        double far = FIRST_FARS[step / FIRST_TURNS.length];
        double a = Math.toRadians(FIRST_TURNS[step % FIRST_TURNS.length]);
        Vec3 dir = new Vec3(flat.x * Math.cos(a) - flat.z * Math.sin(a), 0.0, flat.x * Math.sin(a) + flat.z * Math.cos(a));
        Vec3 at = p.position().add(dir.scale(far));
        Vec3 spot = TripodEmergence.findSpot(sl, at.x, at.z, 48.0);
        if (spot == null) {
            return null;
        } else {
            TripodEmergence e = TripodEmergence.wake(sl, spot);
            if (e == null) {
                return null;
            } else {
                e.invader = true;
                e.prowlFor = p.getUUID();
                return e;
            }
        }
    }

    public static Vec3 hiddenSpot(ServerLevel sl, ServerPlayer p, double turn) {
        Vec3 look = p.getViewVector(1.0F);
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0E-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        }

        flat = flat.normalize().scale(-1.0);
        RandomSource r = sl.getRandom();

        for (int tries = 0; tries < 12; tries++) {
            double a = Math.toRadians(turn + (r.nextDouble() - 0.5) * 70.0);
            double dist = 115.0 + r.nextDouble() * 35.0;
            Vec3 dir = new Vec3(flat.x * Math.cos(a) - flat.z * Math.sin(a), 0.0, flat.x * Math.sin(a) + flat.z * Math.cos(a));
            double x = p.getX() + dir.x * dist;
            double z = p.getZ() + dir.z * dist;
            BlockPos col = BlockPos.containing(x, 0.0, z);
            sl.getChunk(col.getX() >> 4, col.getZ() >> 4);
            int top = sl.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, col.getX(), col.getZ());
            double y = TripodEntity.floorAt(sl, x, z, top + 1);
            if (!Double.isNaN(y)) {
                Vec3 at = new Vec3(x, y, z);
                Vec3 to = at.add(0.0, 96.0, 0.0).subtract(p.getEyePosition()).normalize();
                if (!(to.dot(look) > 0.2)) {
                    return at;
                }
            }
        }

        return null;
    }

    public static List<TripodEntity> hunt(ServerLevel sl, ServerPlayer p, int huntsSoFar) {
        RandomSource r = sl.getRandom();
        int n = 1;
        if (huntsSoFar >= 1 && r.nextFloat() < 0.5F) {
            n++;
        }

        if (huntsSoFar >= 6 && r.nextFloat() < 0.3F) {
            n++;
        }

        n = Math.min(n, (Integer)TripodeConfig.MAX_AT_ONCE.get());
        List<TripodEntity> came = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            double turn = n == 1 ? 0.0 : (i - (n - 1) / 2.0) * 70.0;
            Vec3 at = hiddenSpot(sl, p, turn);
            if (at != null) {
                TripodEntity t = (TripodEntity)((EntityType)Tripode.TRIPOD.get()).create(sl);
                if (t != null) {
                    float yaw = (float)Math.toDegrees(Math.atan2(-(p.getX() - at.x), p.getZ() - at.z));
                    t.moveTo(at.x, at.y, at.z, yaw, 0.0F);
                    t.invader = true;
                    t.brain.prowlFor = p.getUUID();
                    sl.addFreshEntity(t);
                    t.keepAwake(sl);
                    if (came.isEmpty()) {
                        t.sound();
                    }

                    came.add(t);
                }
            }
        }

        return came;
    }

    public static String describe(ServerLevel sl) {
        Invasion.Data d = Invasion.Data.get(sl);
        long day = sl.getDayTime() / 24000L;
        String next = d.nextNight < 0L ? "not drawn yet" : (d.nextNight <= day ? "tonight" : "in " + (d.nextNight - day) + " night(s)");
        return "Visits: "
            + (TripodeConfig.INVASIONS.get() ? "on" : "off")
            + ", day "
            + (day + 1L)
            + " of the world, "
            + (d.firstDone ? d.hunts + " so far" : "the first awakening hasn't happened yet")
            + ", next comes: "
            + next
            + ".";
    }

    public static final class Data extends SavedData {
        long nextNight = -1L;
        long whenDay = -1L;
        long when;
        long visitUntil;
        boolean firstDone;
        int hunts;
        int firstMissed;
        long cameDay = -1L;
        long reinforceDay = -1L;
        long reinforceAt = -1L;
        int reinforcedFor = -1;
        long missedDay = -1L;

        static Invasion.Data get(ServerLevel sl) {
            return (Invasion.Data)sl.getDataStorage().computeIfAbsent(new Factory<>(Invasion.Data::new, Invasion.Data::load, null), "tripode_invasion");
        }

        static Invasion.Data load(CompoundTag tag, Provider lookup) {
            Invasion.Data d = new Invasion.Data();
            d.nextNight = tag.getLong("NextNight");
            d.whenDay = tag.getLong("WhenDay");
            d.when = tag.getLong("When");
            d.firstDone = tag.getBoolean("FirstDone");
            d.hunts = tag.getInt("Hunts");
            d.visitUntil = tag.getLong("VisitUntil");
            d.firstMissed = tag.getInt("FirstMissed");
            if (tag.contains("CameDay")) {
                d.cameDay = tag.getLong("CameDay");
            }

            if (tag.contains("ReinforceDay")) {
                d.reinforceDay = tag.getLong("ReinforceDay");
            }

            if (tag.contains("ReinforceAt")) {
                d.reinforceAt = tag.getLong("ReinforceAt");
            }

            if (tag.contains("ReinforcedFor")) {
                d.reinforcedFor = tag.getInt("ReinforcedFor");
            }

            return d;
        }

        public CompoundTag save(CompoundTag tag, Provider lookup) {
            tag.putLong("NextNight", this.nextNight);
            tag.putLong("WhenDay", this.whenDay);
            tag.putLong("When", this.when);
            tag.putBoolean("FirstDone", this.firstDone);
            tag.putInt("Hunts", this.hunts);
            tag.putLong("VisitUntil", this.visitUntil);
            tag.putInt("FirstMissed", this.firstMissed);
            tag.putLong("CameDay", this.cameDay);
            tag.putLong("ReinforceDay", this.reinforceDay);
            tag.putLong("ReinforceAt", this.reinforceAt);
            tag.putInt("ReinforcedFor", this.reinforcedFor);
            return tag;
        }
    }
}
