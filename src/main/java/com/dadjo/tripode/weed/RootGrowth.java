package com.dadjo.tripode.weed;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class RootGrowth {
    public static final int REACH = 15;
    static final int CROWN = 7;
    static final int CROWN_MORE = 4;
    static final double CROWN_LEN = 10.0;
    static final double CROWN_LEN_MORE = 14.0;
    static final int LINKS = 2;
    static final double LINK = 70.0;
    static final double LINK_PAST = 6.0;
    static final double STEER = 0.06;
    static final double WANDER = 0.09;
    static final double FORK = 0.13;
    static final double FORK_SHARE = 0.55;
    static final double FORK_MOST = 16.0;
    private static final int HEADING_BACK = 4;
    public static BiConsumer<BlockPos, BlockState> beforePut;

    private RootGrowth() {
    }

    static boolean free(Level l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        return (s.isAir() || s.canBeReplaced()) && s.getFluidState().isEmpty() && !(s.getBlock() instanceof RedRootBlock);
    }

    static boolean solid(Level l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        return !s.isAir() && !(s.getBlock() instanceof RedRootBlock) && !s.getCollisionShape(l, p).isEmpty();
    }

    static boolean held(Level l, BlockPos p) {
        for (Direction d : Direction.values()) {
            if (solid(l, p.relative(d))) {
                return true;
            }
        }

        return false;
    }

    private static boolean climbable(Level l, BlockPos p) {
        for (Direction d : Plane.HORIZONTAL) {
            BlockState s = l.getBlockState(p.relative(d));
            if (solid(l, p.relative(d)) && (s.is(BlockTags.LOGS) || solid(l, p.relative(d).above()))) {
                return true;
            }
        }

        return false;
    }

    static int ageFor(int left) {
        return left >= 12 ? 3 : (left >= 8 ? 2 : (left >= 4 ? 1 : 0));
    }

    static int back(BlockPos to, BlockPos from) {
        for (int i = 0; i < RootShape.DIRS.length; i++) {
            int[] d = RootShape.DIRS[i];
            if (to.offset(d[0], d[1], d[2]).equals(from)) {
                return i;
            }
        }

        return 26;
    }

    static BlockPos next(Level l, BlockPos at, RootTips.Tip t, int hanging, RandomSource r) {
        if (t.aim != null) {
            double dx = t.aim.getX() + 0.5 - t.x;
            double dz = t.aim.getZ() + 0.5 - t.z;
            if (dx * dx + dz * dz < 9.0) {
                t.aim = null;
            } else {
                t.yaw = t.yaw + wrap(Math.atan2(dz, dx) - t.yaw) * 0.06;
            }
        }

        t.yaw = t.yaw + r.nextGaussian() * 0.09;
        double wx = t.x + Math.cos(t.yaw);
        double wy = t.y;
        double wz = t.z + Math.sin(t.yaw);
        BlockPos want = BlockPos.containing(wx, wy, wz);
        if (!want.equals(at) && l.getBlockState(want).getBlock() instanceof RedRootBlock && !want.equals(from(l, at))) {
            return null;
        } else {
            BlockPos best = null;
            double bestScore = -1.0E9;
            boolean climb = climbable(l, at);

            for (int[] d : RootShape.DIRS) {
                BlockPos q = at.offset(d[0], d[1], d[2]);
                if (free(l, q)) {
                    boolean hold = held(l, q);
                    boolean hang = !hold && d[1] == -1 && d[0] == 0 && d[2] == 0 && hanging < 4;
                    if (hold || hang) {
                        double ex = q.getX() + 0.5 - wx;
                        double ey = q.getY() + 0.5 - wy;
                        double ez = q.getZ() + 0.5 - wz;
                        double score = -Math.sqrt(ex * ex + ey * ey + ez * ez) * 3.0 + r.nextDouble() * 0.5;
                        int crowd = 0;

                        for (Direction f : Direction.values()) {
                            BlockPos side = q.relative(f);
                            if (!side.equals(at) && l.getBlockState(side).getBlock() instanceof RedRootBlock) {
                                crowd++;
                            }
                        }

                        score -= crowd * 0.5;
                        if (climb && d[1] == 1) {
                            score += 2.2;
                        }

                        if (hang) {
                            score += 0.5;
                        }

                        if (score > bestScore) {
                            bestScore = score;
                            best = q;
                        }
                    }
                }
            }

            if (best == null) {
                return null;
            } else {
                t.left = t.left - Math.sqrt(best.distSqr(at));
                if (best.equals(want)) {
                    t.x = wx;
                    t.z = wz;
                } else {
                    t.x = best.getX() + 0.5;
                    t.z = best.getZ() + 0.5;
                }

                t.y = best.getY() + 0.5;
                return best;
            }
        }
    }

    private static BlockPos from(Level l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        if (s.getBlock() instanceof RedRootBlock && (Integer)s.getValue(RedRootBlock.FROM) != 26) {
            int[] d = RootShape.DIRS[s.getValue(RedRootBlock.FROM)];
            return p.offset(d[0], d[1], d[2]);
        } else {
            return null;
        }
    }

    private static double wrap(double a) {
        a %= Math.PI * 2;
        return a > Math.PI ? a - (Math.PI * 2) : (a < -Math.PI ? a + (Math.PI * 2) : a);
    }

    private static int hanging(Level l, BlockPos p) {
        int n = 0;

        for (BlockPos at = p; n < 5 && !held(l, at); n++) {
            BlockState s = l.getBlockState(at);
            if (!(s.getBlock() instanceof RedRootBlock) || (Integer)s.getValue(RedRootBlock.FROM) == 26) {
                break;
            }

            int[] d = RootShape.DIRS[s.getValue(RedRootBlock.FROM)];
            at = at.offset(d[0], d[1], d[2]);
        }

        return n;
    }

    private static Vec3 heading(Level l, BlockPos p, RandomSource r) {
        BlockPos back = p;

        for (int n = 0; n < 4; n++) {
            BlockState s = l.getBlockState(back);
            if (!(s.getBlock() instanceof RedRootBlock) || (Integer)s.getValue(RedRootBlock.FROM) == 26) {
                break;
            }

            int[] d = RootShape.DIRS[s.getValue(RedRootBlock.FROM)];
            back = back.offset(d[0], d[1], d[2]);
        }

        Vec3 way = new Vec3(p.getX() - back.getX(), p.getY() - back.getY(), p.getZ() - back.getZ());
        if (way.lengthSqr() < 1.0E-6) {
            double a = r.nextDouble() * Math.PI * 2.0;
            way = new Vec3(Math.cos(a), 0.0, Math.sin(a));
        }

        return turn(way.normalize(), (r.nextDouble() - 0.5) * 0.7);
    }

    private static Vec3 turn(Vec3 v, double a) {
        double c = Math.cos(a);
        double s = Math.sin(a);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    private static void put(Level l, BlockPos at, BlockPos from, RootTips.Tip t) {
        if (beforePut != null) {
            beforePut.accept(at.immutable(), l.getBlockState(at));
        }

        int left = t == null ? 15 : (int)Math.ceil(Math.max(0.0, t.left));
        int age = ageFor(Math.min(left, 15));
        if (t != null && t.runner) {
            age = Math.min(age, 2);
        }

        if (t != null && left > 0) {
            RootTips.put(l, at, t);
        }

        l.setBlock(
            at,
            (BlockState)((BlockState)((BlockState)((RedRootBlock)Weed.ROOT.get()).defaultBlockState().setValue(RedRootBlock.AGE, age))
                    .setValue(RedRootBlock.FROM, from == null ? 26 : back(at, from)))
                .setValue(RedRootBlock.LEFT, Math.min(left, 15)),
            3
        );
    }

    private static BlockPos grow(Level l, BlockPos p, RootTips.Tip t, int hang, RandomSource r) {
        BlockPos q = next(l, p, t, hang, r);
        if (q != null) {
            put(l, q, p, t);
        }

        return q;
    }

    static List<BlockPos> step(Level l, BlockPos p, BlockState s, RandomSource r) {
        List<BlockPos> grown = new ArrayList<>();
        if ((Integer)s.getValue(RedRootBlock.LEFT) <= 0) {
            return grown;
        } else {
            RootTips.Tip t = RootTips.take(l, p);
            l.setBlock(p, (BlockState)s.setValue(RedRootBlock.LEFT, 0), 3);
            int hang = hanging(l, p);
            double cx = p.getX() + 0.5;
            double cy = p.getY() + 0.5;
            double cz = p.getZ() + 0.5;
            if ((Integer)s.getValue(RedRootBlock.FROM) == 26) {
                for (BlockPos o : RootTips.nearSeeds(l, p, 70.0, 2)) {
                    double d = Math.hypot(o.getX() - p.getX(), o.getZ() - p.getZ());
                    double yaw = Math.atan2(o.getZ() - p.getZ(), o.getX() - p.getX()) + r.nextGaussian() * 0.3;
                    BlockPos q = grow(l, p, new RootTips.Tip(cx, cy, cz, yaw, d + 6.0, o), hang, r);
                    if (q != null) {
                        grown.add(q);
                    }
                }

                int n = 7 + r.nextInt(4);

                for (int i = 0; i < n; i++) {
                    BlockPos q = grow(l, p, new RootTips.Tip(cx, cy, cz, r.nextDouble() * Math.PI * 2.0, 10.0 + r.nextDouble() * 14.0, null), hang, r);
                    if (q != null) {
                        grown.add(q);
                    }
                }

                return grown;
            } else {
                if (t == null) {
                    Vec3 way = heading(l, p, r);
                    t = new RootTips.Tip(cx, cy, cz, Math.atan2(way.z, way.x), ((Integer)s.getValue(RedRootBlock.LEFT)).intValue(), null);
                }

                RootTips.Tip fork = r.nextDouble() < 0.13 && t.left > 6.0 ? t.copy() : null;
                BlockPos q = grow(l, p, t, hang, r);
                if (q != null) {
                    grown.add(q);
                }

                if (fork != null) {
                    fork.yaw = fork.yaw + (r.nextBoolean() ? 1 : -1) * (0.5 + r.nextDouble() * 0.45);
                    fork.left = Math.min(fork.left * 0.55, 16.0);
                    fork.aim = null;
                    BlockPos q2 = grow(l, p, fork, hang, r);
                    if (q2 != null) {
                        grown.add(q2);
                    }
                }

                return grown;
            }
        }
    }

    public static boolean seed(Level l, BlockPos at) {
        if (free(l, at) && held(l, at)) {
            put(l, at, null, null);
            RootTips.seeded(l, at);
            return true;
        } else {
            return false;
        }
    }

    static boolean clearAround(Level l, BlockPos at, int r) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            if (l.getBlockState(p).getBlock() instanceof RedRootBlock) {
                return false;
            }
        }

        return true;
    }

    public static int grow(Level l, BlockPos start, RandomSource r, int most) {
        if (!free(l, start)) {
            return 0;
        } else {
            put(l, start, null, null);
            RootTips.seeded(l, start);
            List<BlockPos> growing = new ArrayList<>(List.of(start));
            int placed = 1;

            while (!growing.isEmpty() && placed < most) {
                BlockPos p = growing.remove(0);
                BlockState s = l.getBlockState(p);
                if (s.getBlock() instanceof RedRootBlock) {
                    List<BlockPos> grown = step(l, p, s, r);
                    placed += grown.size();
                    growing.addAll(grown);
                }
            }

            for (BlockPos p : growing) {
                BlockState s = l.getBlockState(p);
                RootTips.take(l, p);
                if (s.getBlock() instanceof RedRootBlock) {
                    l.setBlock(p, (BlockState)s.setValue(RedRootBlock.LEFT, 0), 3);
                }
            }

            return placed;
        }
    }
}
