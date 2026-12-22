package com.dadjo.tripode.entity;

import com.dadjo.tripode.TripodeConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class Traces {
    private static final double CRATER_R = 3.5;
    private static final double CRATER_MORE = 1.5;
    private static final double CRATER_DEEP_R = 2.8;
    private static final double CRATER_FOOT_R = 1.2;

    private Traces() {
    }

    public static boolean on(ServerLevel sl) {
        if (!sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return false;
        } else {
            try {
                return (Boolean)TripodeConfig.TRACES.get();
            } catch (IllegalStateException var2) {
                return true;
            }
        }
    }

    static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT)
            || s.is(BlockTags.SAND)
            || s.is(BlockTags.BASE_STONE_OVERWORLD)
            || s.is(Blocks.GRAVEL)
            || s.is(Blocks.GRASS_BLOCK)
            || s.is(Blocks.DIRT_PATH)
            || s.is(Blocks.FARMLAND)
            || s.is(Blocks.SNOW_BLOCK)
            || s.is(Blocks.CLAY);
    }

    private static BlockState trodden(BlockState s, RandomSource r) {
        if (!s.is(Blocks.GRASS_BLOCK)
            && !s.is(Blocks.PODZOL)
            && !s.is(Blocks.MYCELIUM)
            && !s.is(Blocks.DIRT_PATH)
            && !s.is(Blocks.FARMLAND)
            && !s.is(Blocks.MOSS_BLOCK)) {
            if (s.is(Blocks.DIRT) && r.nextFloat() < 0.5F) {
                return Blocks.COARSE_DIRT.defaultBlockState();
            } else if (s.is(Blocks.DEEPSLATE)) {
                return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
            } else {
                return s.is(BlockTags.BASE_STONE_OVERWORLD) && r.nextFloat() < 0.7F ? Blocks.COBBLESTONE.defaultBlockState() : null;
            }
        } else {
            return r.nextFloat() < 0.55F ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.DIRT.defaultBlockState();
        }
    }

    private static BlockPos ground(ServerLevel sl, int x, int y, int z) {
        MutableBlockPos p = new MutableBlockPos(x, y + 2, z);
        int k = 0;

        while (k < 6) {
            BlockState s = sl.getBlockState(p);
            if (!s.isAir() && !s.canBeReplaced()) {
                return natural(s) && sl.getBlockEntity(p) == null ? p.immutable() : null;
            }

            k++;
            p.move(0, -1, 0);
        }

        return null;
    }

    static int crater(ServerLevel sl, Vec3 foot, RandomSource r) {
        int cx = (int)Math.floor(foot.x);
        int cz = (int)Math.floor(foot.z);
        int cy = (int)Math.floor(foot.y - 0.5);
        double R = 3.5 + r.nextDouble() * 1.5;
        int sank = 0;
        int reach = (int)Math.ceil(5.0);

        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz) + r.nextDouble() * 0.9 - 0.3;
                if (!(d > R)) {
                    BlockPos top = ground(sl, cx + dx, cy, cz + dz);
                    if (top != null) {
                        double flat = Math.sqrt(dx * dx + dz * dz);
                        int depth = flat > 1.2 && d <= 2.8 ? 1 : 0;
                        if (depth > 0 && sl.getBlockState(top.above()).isSolid()) {
                            depth = 0;
                        }

                        int pressed = 0;

                        BlockPos at;
                        for (at = top; pressed < depth && natural(sl.getBlockState(at.below())); pressed++) {
                            sl.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                            at = at.below();
                        }

                        if (pressed > 0 || r.nextFloat() < 0.85F) {
                            BlockState t = trodden(sl.getBlockState(at), r);
                            if (t != null) {
                                sl.setBlock(at, t, 3);
                            }
                        }
                    }
                }
            }
        }

        return sank;
    }

    static boolean fell(ServerLevel sl, BlockPos log, BlockState s, Vec3 way, TripodEntity source) {
        if (!s.is(BlockTags.LOGS)) {
            return false;
        } else {
            MutableBlockPos base = log.mutable();

            for (int k = 0; k < 32 && sl.getBlockState(base.below()).is(BlockTags.LOGS); k++) {
                base.move(0, -1, 0);
            }

            int h = log.getY() - base.getY();
            boolean alongX = Math.abs(way.x) >= Math.abs(way.z);
            int sx = alongX ? (way.x >= 0.0 ? 1 : -1) : 0;
            int sz = alongX ? 0 : (way.z >= 0.0 ? 1 : -1);
            int x = base.getX() + sx * (h + 1);
            int z = base.getZ() + sz * (h + 1);
            MutableBlockPos p = new MutableBlockPos(x, base.getY() + 3, z);
            int k = 0;

            while (k < 8) {
                BlockState at = sl.getBlockState(p);
                BlockState below = sl.getBlockState(p.below());
                if ((at.isAir() || at.canBeReplaced()) && below.isSolid()) {
                    BlockState lying = s.hasProperty(RotatedPillarBlock.AXIS) ? (BlockState)s.setValue(RotatedPillarBlock.AXIS, alongX ? Axis.X : Axis.Z) : s;
                    if (TripodSafety.supports(source, p)) return false;
                    sl.setBlock(log, Blocks.AIR.defaultBlockState(), 3);
                    sl.setBlock(p, lying, 3);
                    return true;
                }

                k++;
                p.move(0, -1, 0);
            }

            return false;
        }
    }

    static boolean rubble(ServerLevel sl, BlockPos p, BlockState s, RandomSource r) {
        if (!natural(s) && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS)) {
            return s.isCollisionShapeFullBlock(sl, p) ? r.nextInt(4) == 0 : r.nextInt(16) == 0;
        } else {
            return r.nextInt(16) == 0;
        }
    }

    public static void scorch(ServerLevel sl, Vec3 at, RandomSource r) {
        scorch(sl, at, r, null);
    }

    static void scorch(ServerLevel sl, Vec3 at, RandomSource r, TripodEntity source) {
        int cx = (int)Math.floor(at.x);
        int cy = (int)Math.floor(at.y);
        int cz = (int)Math.floor(at.z);
        double R = 1.6 + r.nextDouble() * 0.8;

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (!(d > R) && !(r.nextFloat() < 0.25F)) {
                    BlockPos top = ground(sl, cx + dx, cy, cz + dz);
                    if (top != null) {
                        BlockState s = sl.getBlockState(top);
                        BlockState t = null;
                        if (s.is(BlockTags.SAND)) {
                            t = d < 1.2 ? Blocks.GLASS.defaultBlockState() : null;
                        } else if (!s.is(BlockTags.DIRT) && !s.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.DIRT_PATH) && !s.is(Blocks.FARMLAND)) {
                            if (s.is(BlockTags.BASE_STONE_OVERWORLD) && d < 1.2) {
                                t = Blocks.BLACKSTONE.defaultBlockState();
                            }
                        } else {
                            t = d < 1.2 ? Blocks.SOUL_SOIL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
                        }

                        if (t != null && !TripodSafety.supports(source, top)) {
                            sl.setBlock(top, t, 3);
                        }
                    }
                }
            }
        }
    }
}
