package com.dadjo.tripode.world;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.dadjo.tripode.stalker.StalkerMind;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
public final class StalkerSpawns {
    private static final Logger LOG = LogUtils.getLogger();
    private static final double ROAM_MIN = 50.0;
    private static final double ROAM_MAX = 110.0;
    private static final double WRECK_MIN = 40.0;
    private static final double WRECK_MAX = 90.0;
    private static final float ROAM_CHANCE = 0.06666667F;
    private static final float WRECK_CHANCE = 0.022222223F;

    private StalkerSpawns() {
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        if (event.getLevel() instanceof ServerLevel sl && Invasion.roams(sl)) {
            if (sl.getGameTime() % 20L == 0L && !(sl.getServer() instanceof GameTestServer)) {
                if (sl.getDifficulty() != Difficulty.PEACEFUL) {
                    StalkerMind.wakeChance = (Double)TripodeConfig.STALKER_WAKE.get();
                    RandomSource r = sl.getRandom();
                    boolean night = !Invasion.isDay(sl);

                    for (ServerPlayer p : sl.players()) {
                        if (!p.isSpectator() && !p.isCreative() && p.isAlive()) {
                            if (night && (Boolean)TripodeConfig.STALKER_ROAM.get() && r.nextFloat() < 0.06666667F) {
                                roam(sl, p, r);
                            }

                            if ((Boolean)TripodeConfig.STALKER_WRECKS.get() && r.nextFloat() < 0.022222223F) {
                                wreck(sl, p, r);
                            }
                        }
                    }
                }
            }
        }
    }

    static void roam(ServerLevel sl, ServerPlayer p, RandomSource r) {
        int most = (Integer)TripodeConfig.STALKER_MAX.get() + (Invasion.visitOn(sl) ? 1 : 0);
        int about = sl.getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(128.0), sx -> !sx.mindForTests().wrecked()).size();
        if (about < most) {
            Vec3 at = ground(sl, p, 50.0, 110.0, true, r);
            if (at != null) {
                StalkerEntity s = (StalkerEntity)((EntityType)Tripode.STALKER.get()).create(sl);
                if (s != null) {
                    s.moveTo(at.x, at.y, at.z, r.nextFloat() * 360.0F, 0.0F);
                    sl.addFreshEntity(s);
                    LOG.debug("Tripode: a Stalker roams up at {} ({} about {})", new Object[]{at, about + 1, p.getName().getString()});
                }
            }
        }
    }

    static void wreck(ServerLevel sl, ServerPlayer p, RandomSource r) {
        StalkerSpawns.Data d = StalkerSpawns.Data.get(sl);
        Vec3 at = ground(sl, p, 40.0, 90.0, false, r);
        if (at != null) {
            int spacing = (Integer)TripodeConfig.STALKER_WRECK_SPACING.get();
            if (!d.near(BlockPos.containing(at), spacing)) {
                StalkerEntity s = (StalkerEntity)((EntityType)Tripode.STALKER.get()).create(sl);
                if (s != null) {
                    s.moveTo(at.x, at.y, at.z, r.nextFloat() * 360.0F, 0.0F);
                    s.makeWreck();
                    sl.addFreshEntity(s);
                    scar(sl, BlockPos.containing(at), r);
                    d.add(BlockPos.containing(at));
                    LOG.debug("Tripode: a Stalker wreck lies at {}", at);
                }
            }
        }
    }

    public static void scar(ServerLevel sl, BlockPos at, RandomSource r) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (!(d > 2.2 + r.nextDouble() * 1.2)) {
                    for (int dy = 1; dy >= -2; dy--) {
                        BlockPos p = at.offset(dx, dy - 1, dz);
                        BlockState s = sl.getBlockState(p);
                        if (!s.isAir() && s.getFluidState().isEmpty()) {
                            if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.PODZOL)) {
                                float k = r.nextFloat();
                                sl.setBlock(
                                    p,
                                    (k < 0.5F ? Blocks.COARSE_DIRT : (k < 0.85F ? Blocks.ROOTED_DIRT : (k < 0.9F ? Blocks.GRAVEL : Blocks.DIRT)))
                                        .defaultBlockState(),
                                    2
                                );
                            }
                            break;
                        }
                    }
                }
            }
        }
    }

    static Vec3 ground(ServerLevel sl, ServerPlayer p, double min, double max, boolean unseen, RandomSource r) {
        Vec3 look = p.getViewVector(1.0F);

        for (int tries = 0; tries < 6; tries++) {
            double a = r.nextDouble() * Math.PI * 2.0;
            double dist = min + r.nextDouble() * (max - min);
            double x = p.getX() + Math.cos(a) * dist;
            double z = p.getZ() + Math.sin(a) * dist;
            if (!unseen || !((x - p.getX()) * look.x + (z - p.getZ()) * look.z > 0.2 * dist)) {
                BlockPos col = BlockPos.containing(x, 0.0, z);
                if (sl.hasChunk(col.getX() >> 4, col.getZ() >> 4)) {
                    int y = sl.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, col.getX(), col.getZ());
                    BlockPos on = new BlockPos(col.getX(), y - 1, col.getZ());
                    if (sl.getFluidState(on).isEmpty() && sl.getFluidState(on.above()).isEmpty() && sl.getBlockState(on).isFaceSturdy(sl, on, Direction.UP)) {
                        boolean room = true;

                        for (int k = 0; k < 3 && room; k++) {
                            room = sl.getBlockState(on.above(k + 1)).getCollisionShape(sl, on.above(k + 1)).isEmpty();
                        }

                        if (room) {
                            return new Vec3(col.getX() + 0.5, y, col.getZ() + 0.5);
                        }
                    }
                }
            }
        }

        return null;
    }

    public static final class Data extends SavedData {
        private final List<Long> sites = new ArrayList<>();

        static StalkerSpawns.Data get(ServerLevel sl) {
            return (StalkerSpawns.Data)sl.getDataStorage()
                .computeIfAbsent(new Factory<>(StalkerSpawns.Data::new, StalkerSpawns.Data::load, null), "tripode_stalkers");
        }

        boolean near(BlockPos at, int spacing) {
            long sq = (long)spacing * spacing;

            for (long s : this.sites) {
                BlockPos q = BlockPos.of(s);
                long dx = q.getX() - at.getX();
                long dz = q.getZ() - at.getZ();
                if (dx * dx + dz * dz < sq) {
                    return true;
                }
            }

            return false;
        }

        void add(BlockPos at) {
            this.sites.add(at.asLong());
            this.setDirty();
        }

        static StalkerSpawns.Data load(CompoundTag tag, Provider lookup) {
            StalkerSpawns.Data d = new StalkerSpawns.Data();

            for (long s : tag.getLongArray("Wrecks")) {
                d.sites.add(s);
            }

            return d;
        }

        public CompoundTag save(CompoundTag tag, Provider lookup) {
            tag.put("Wrecks", new LongArrayTag(this.sites));
            return tag;
        }
    }
}
