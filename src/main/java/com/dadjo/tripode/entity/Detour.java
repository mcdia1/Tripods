package com.dadjo.tripode.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

final class Detour {
    static final int CELL = 4;
    private static final int MARGIN = 64;
    private static final int MAX_PLAN = 160;
    private static final int CLEAR = 4;
    private static final double NEAR_COST = 4.0;
    private static final double TURN_COST = 8.0;
    private static final double[] PROBE_DY = new double[]{-40.0, -5.0, 0.0, 8.0};
    private static final int[][] STEPS = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    static long plans;
    static long planNanos;
    static long planMax;

    private Detour() {
    }

    static List<Vec3> plan(Level level, Vec3 from, Vec3 to, double hullY, Vec3 facing) {
        long t0 = System.nanoTime();
        List<Vec3> way = planned(level, from, to, hullY, facing);
        long took = System.nanoTime() - t0;
        plans++;
        planNanos += took;
        planMax = Math.max(planMax, took);
        return way;
    }

    static String stats() {
        return plans == 0L
            ? "no plans yet"
            : String.format("%d plans, %.2f ms each on average, %.2f ms at most", plans, planNanos / 1000000.0 / plans, planMax / 1000000.0);
    }

    private static List<Vec3> planned(Level level, Vec3 from, Vec3 to, double hullY, Vec3 facing) {
        Vec3 goal = to;
        Vec3 flat = new Vec3(to.x - from.x, 0.0, to.z - from.z);
        boolean partial = flat.length() > 160.0;
        if (partial) {
            goal = from.add(flat.normalize().scale(160.0));
        }

        int x0 = Math.floorDiv(Mth.floor(Math.min(from.x, goal.x) - 64.0), 4) * 4;
        int z0 = Math.floorDiv(Mth.floor(Math.min(from.z, goal.z) - 64.0), 4) * 4;
        int w = (int)Math.ceil((Math.max(from.x, goal.x) + 64.0 - x0) / 4.0);
        int d = (int)Math.ceil((Math.max(from.z, goal.z) + 64.0 - z0) / 4.0);
        int n = w * d;
        boolean[] tall = new boolean[n];
        MutableBlockPos p = new MutableBlockPos();

        for (int cx = 0; cx < w; cx++) {
            label216:
            for (int cz = 0; cz < d; cz++) {
                int bx = x0 + cx * 4;
                int bz = z0 + cz * 4;
                LevelChunk end = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
                if (end instanceof BlockGetter) {
                    BlockGetter chunk = end;

                    for (int k = 0; k < 4; k++) {
                        for (int[] col : new int[][]{{bx + k, bz + k}, {bx + k, bz + 4 - 1 - k}}) {
                            for (double dy : PROBE_DY) {
                                p.set(col[0], hullY + dy, col[1]);
                                if (LegSolver.hard(chunk, p)) {
                                    tall[cx * d + cz] = true;
                                    continue label216;
                                }
                            }
                        }
                    }
                }
            }
        }

        int[] near = new int[n];
        Arrays.fill(near, 5);
        int[] queue = new int[n];
        int head = 0;
        int tail = 0;

        for (int i = 0; i < n; i++) {
            if (tall[i]) {
                near[i] = 0;
                queue[tail++] = i;
            }
        }

        while (head < tail) {
            int ix = queue[head++];
            int cx = ix / d;
            int czx = ix % d;
            if (near[ix] < 4) {
                for (int[] s : STEPS) {
                    int nx = cx + s[0];
                    int nz = czx + s[1];
                    if (nx >= 0 && nz >= 0 && nx < w && nz < d) {
                        int j = nx * d + nz;
                        if (near[j] > near[ix] + 1) {
                            near[j] = near[ix] + 1;
                            queue[tail++] = j;
                        }
                    }
                }
            }
        }

        int start = cellOf(from, x0, z0, w, d);
        int end = cellOf(goal, x0, z0, w, d);
        int ex = end / d;
        int ez = end % d;
        double[] g = new double[n];
        Arrays.fill(g, Double.MAX_VALUE);
        int[] came = new int[n];
        boolean[] done = new boolean[n];
        PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        g[start] = 0.0;
        came[start] = -1;
        open.add(new double[]{octile(start / d - ex, start % d - ez), start});
        int best = start;
        double bestH = octile(start / d - ex, start % d - ez);

        while (!open.isEmpty()) {
            int ix = (int)open.poll()[1];
            if (!done[ix]) {
                done[ix] = true;
                if (ix == end) {
                    best = end;
                    break;
                }

                int cx = ix / d;
                int czx = ix % d;
                double h = octile(cx - ex, czx - ez);
                if (h < bestH) {
                    bestH = h;
                    best = ix;
                }

                for (int[] sx : STEPS) {
                    int nx = cx + sx[0];
                    int nz = czx + sx[1];
                    if (nx >= 0 && nz >= 0 && nx < w && nz < d) {
                        int j = nx * d + nz;
                        if (!done[j] && !tall[j] && (sx[0] == 0 || sx[1] == 0 || !tall[nx * d + czx] && !tall[cx * d + nz])) {
                            double len = sx[0] != 0 && sx[1] != 0 ? Math.sqrt(2.0) : 1.0;
                            double step = len * (1.0 + 4.0 * Math.max(0, 5 - near[j]) / 5.0);
                            if (ix == start) {
                                step += 8.0 * (1.0 - (sx[0] * facing.x + sx[1] * facing.z) / len) / 2.0;
                            }

                            if (g[ix] + step < g[j]) {
                                g[j] = g[ix] + step;
                                came[j] = ix;
                                open.add(new double[]{g[j] + octile(nx - ex, nz - ez), j});
                            }
                        }
                    }
                }
            }
        }

        List<Integer> cells = new ArrayList<>();

        for (int ix = best; ix != -1; ix = came[ix]) {
            cells.add(0, ix);
        }

        List<Vec3> way = new ArrayList<>();
        int from0 = 0;

        while (from0 < cells.size() - 1) {
            int k = cells.size() - 1;

            while (k > from0 + 1 && !inView(cells.get(from0), cells.get(k), tall, near, d)) {
                k--;
            }

            way.add(centre(cells.get(k), x0, z0, d, to.y));
            from0 = k;
        }

        if (way.isEmpty()) {
            way.add(to);
        } else if (best == end) {
            way.set(way.size() - 1, partial ? goal : to);
        }

        return way;
    }

    private static boolean inView(int a, int b, boolean[] tall, int[] near, int d) {
        int ax = a / d;
        int az = a % d;
        int bx = b / d;
        int bz = b % d;
        int need = Math.min(2, Math.min(near[a], near[b]));
        int steps = Math.max(Math.abs(bx - ax), Math.abs(bz - az)) * 2;

        for (int s = 1; s < steps; s++) {
            double t = (double)s / steps;
            int cx = (int)Math.round(ax + (bx - ax) * t);
            int cz = (int)Math.round(az + (bz - az) * t);
            int i = cx * d + cz;
            if (tall[i] || near[i] < need) {
                return false;
            }
        }

        return true;
    }

    private static int cellOf(Vec3 v, int x0, int z0, int w, int d) {
        int cx = Mth.clamp(Mth.floor((v.x - x0) / 4.0), 0, w - 1);
        int cz = Mth.clamp(Mth.floor((v.z - z0) / 4.0), 0, d - 1);
        return cx * d + cz;
    }

    private static Vec3 centre(int i, int x0, int z0, int d, double y) {
        return new Vec3(x0 + i / d * 4 + 2.0, y, z0 + i % d * 4 + 2.0);
    }

    private static double octile(int dx, int dz) {
        int a = Math.abs(dx);
        int b = Math.abs(dz);
        return Math.max(a, b) + (Math.sqrt(2.0) - 1.0) * Math.min(a, b);
    }
}
