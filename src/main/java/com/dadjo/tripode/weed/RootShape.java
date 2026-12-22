package com.dadjo.tripode.weed;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class RootShape {
    public static final double STAIN_LIFT = 0.02;
    public static final int[][] DIRS = dirs();
    private static final int SIDES = 6;
    private static final int SEGMENTS = 4;
    private static final int[] SIDES_AT = new int[]{6, 4, 3};
    private static final int[] SEGMENTS_AT = new int[]{4, 3, 2};
    private static final int[] STAIN_AT = new int[]{6, 4, 3};
    private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
    private static final int[] HAIRS = new int[]{2, 4, 6, 8};
    private static final int MAT_GROUND = 12;
    private static final int MAT_WALL = 6;

    private RootShape() {
    }

    private static int[][] dirs() {
        List<int[]> faces = new ArrayList<>();
        List<int[]> edges = new ArrayList<>();
        List<int[]> corners = new ArrayList<>();

        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    int n = Math.abs(x) + Math.abs(y) + Math.abs(z);
                    if (n == 1) {
                        faces.add(new int[]{x, y, z});
                    } else if (n == 2) {
                        edges.add(new int[]{x, y, z});
                    } else if (n == 3) {
                        corners.add(new int[]{x, y, z});
                    }
                }
            }
        }

        List<int[]> all = new ArrayList<>(faces);
        all.addAll(edges);
        all.addAll(corners);
        return all.toArray(new int[0][]);
    }

    static double radius(int age) {
        return 0.028 + age * 0.019;
    }

    private static long hash(long x, long y, long z, long salt) {
        long h = x * -7046029254386353131L ^ y * -4417276706812531889L ^ z * 1609587929392839161L ^ salt * 2870177450012600261L;
        h ^= h >>> 31;
        h *= -7723592293110705685L;
        return h ^ h >>> 29;
    }

    static double rand(BlockPos p, int salt) {
        return (hash(p.getX(), p.getY(), p.getZ(), salt) >>> 11) * 0x1.0p-53 * 2.0 - 1.0;
    }

    static Vec3 node(RootShape.World w, BlockPos p) {
        int age = Math.max(0, w.rootAge(p));
        double r = radius(age);
        double x = 0.5 + rand(p, 1) * 0.28;
        double y = 0.5 + rand(p, 2) * 0.15;
        double z = 0.5 + rand(p, 3) * 0.28;
        if (w.solid(p.below())) {
            y = r + 0.02 - w.sink(p);
        } else if (w.solid(p.west())) {
            x = r + 0.03;
        } else if (w.solid(p.east())) {
            x = 1.0 - r - 0.03;
        } else if (w.solid(p.north())) {
            z = r + 0.03;
        } else if (w.solid(p.south())) {
            z = 1.0 - r - 0.03;
        } else if (w.solid(p.above())) {
            y = 1.0 - r - 0.03;
        }

        return new Vec3(p.getX() + x, p.getY() + y, p.getZ() + z);
    }

    static Vec3 bow(BlockPos p, BlockPos q, Vec3 mid) {
        boolean pFirst = p.getX() != q.getX() ? p.getX() < q.getX() : (p.getY() != q.getY() ? p.getY() < q.getY() : p.getZ() < q.getZ());
        BlockPos lo = pFirst ? p : q;
        BlockPos hi = pFirst ? q : p;
        double dx = hi.getX() - lo.getX();
        double dz = hi.getZ() - lo.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0E-6) {
            return mid;
        } else {
            double side = rand(lo, 40 + hi.hashCode()) * 0.22;
            return mid.add(-dz / flat * side, 0.0, dx / flat * side);
        }
    }

    private static Vec3[] ring(Vec3 t) {
        Vec3 ref = Math.abs(t.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 u = t.cross(ref).normalize();
        return new Vec3[]{u, t.cross(u).normalize()};
    }

    private static Vec3[] circle(Vec3 c, Vec3 t, double r, int sides, double turn) {
        Vec3[] uv = ring(t);
        Vec3[] pts = new Vec3[sides];

        for (int k = 0; k < sides; k++) {
            double a = (Math.PI * 2) * k / sides + turn;
            pts[k] = c.add(uv[0].scale(Math.cos(a) * r)).add(uv[1].scale(Math.sin(a) * r));
        }

        return pts;
    }

    private static void tube(RootShape.Out o, Vec3[] p, Vec3[] t, double[] r, int sides) {
        Vec3[] prev = circle(p[0], t[0], r[0], sides, 0.0);

        for (int i = 1; i < p.length; i++) {
            Vec3[] next = circle(p[i], t[i], r[i], sides, 0.0);
            int shift = 0;
            double best = Double.MAX_VALUE;

            for (int s = 0; s < sides; s++) {
                double d = 0.0;

                for (int k = 0; k < sides; k++) {
                    d += prev[k].distanceToSqr(next[(k + s) % sides]);
                }

                if (d < best) {
                    best = d;
                    shift = s;
                }
            }

            float v0 = (i - 1) % 2 == 0 ? 0.0F : 0.5F;
            float v1 = v0 + 0.5F;

            for (int k = 0; k < sides; k++) {
                int k1 = (k + 1) % sides;
                float u0 = (float)k / sides;
                float u1 = (float)(k + 1) / sides;
                o.quad(prev[k], next[(k + shift) % sides], next[(k1 + shift) % sides], prev[k1], u0, v0, u1, v1, p[i - 1].add(p[i]).scale(0.5));
            }

            prev = next;
        }
    }

    private static void hermite(Vec3 a, Vec3 ta, Vec3 b, Vec3 tb, int n, Vec3[] p, Vec3[] t) {
        for (int i = 0; i <= n; i++) {
            double s = (double)i / n;
            double s2 = s * s;
            double s3 = s2 * s;
            double h00 = 2.0 * s3 - 3.0 * s2 + 1.0;
            double h10 = s3 - 2.0 * s2 + s;
            double h01 = -2.0 * s3 + 3.0 * s2;
            double h11 = s3 - s2;
            p[i] = a.scale(h00).add(ta.scale(h10)).add(b.scale(h01)).add(tb.scale(h11));
            double d00 = 6.0 * s2 - 6.0 * s;
            double d10 = 3.0 * s2 - 4.0 * s + 1.0;
            double d01 = -6.0 * s2 + 6.0 * s;
            double d11 = 3.0 * s2 - 2.0 * s;
            Vec3 d = a.scale(d00).add(ta.scale(d10)).add(b.scale(d01)).add(tb.scale(d11));
            t[i] = d.lengthSqr() < 1.0E-12 ? b.subtract(a).normalize() : d.normalize();
        }
    }

    private static void ball(RootShape.Out o, Vec3 c, double r, int stacks, int slices) {
        Vec3[] prev = null;

        for (int i = 0; i <= stacks; i++) {
            double a = Math.PI * i / stacks - (Math.PI / 2);
            double y = Math.sin(a) * r;
            double rr = Math.cos(a) * r;
            Vec3[] ringPts = new Vec3[slices];

            for (int k = 0; k < slices; k++) {
                double b = (Math.PI * 2) * k / slices;
                ringPts[k] = c.add(Math.cos(b) * rr, y, Math.sin(b) * rr);
            }

            if (prev != null) {
                for (int k = 0; k < slices; k++) {
                    int k1 = (k + 1) % slices;
                    o.quad(prev[k], ringPts[k], ringPts[k1], prev[k1], (float)k / slices, (i - 1.0F) / stacks, (k + 1.0F) / slices, (float)i / stacks, c);
                }
            }

            prev = ringPts;
        }
    }

    private static void tendril(RootShape.Out o, Vec3 c, Vec3 d, Vec3 bendAxis, double length, double r0, double curl, int steps, int sides) {
        Vec3[] p = new Vec3[steps + 1];
        Vec3[] t = new Vec3[steps + 1];
        double[] r = new double[steps + 1];
        Vec3 at = c;
        Vec3 way = d.normalize();
        double step = length / steps;

        for (int i = 0; i <= steps; i++) {
            p[i] = at;
            t[i] = way;
            r[i] = Math.max(0.006, r0 * (1.0 - i / (steps + 0.5)));
            at = at.add(way.scale(step));
            way = rotate(way, bendAxis, curl * (0.6 + 0.8 * i / steps));
        }

        tube(o, p, t, r, sides);
    }

    private static void ribbon(RootShape.Out o, Vec3 c, Vec3 d, Vec3 bendAxis, Vec3 up, double length, double r0, double curl, int steps) {
        Vec3 at = c;
        Vec3 way = d.normalize();
        double step = length / steps;
        Vec3 pl = null;
        Vec3 pr = null;

        for (int i = 0; i <= steps; i++) {
            double r = Math.max(0.006, r0 * (1.0 - i / (steps + 0.5))) * 1.2;
            Vec3 across = way.cross(up);
            double l = across.length();
            across = l < 1.0E-9 ? new Vec3(1.0, 0.0, 0.0) : across.scale(r / l);
            Vec3 nl = at.add(across);
            Vec3 nr = at.subtract(across);
            if (pl != null) {
                float v0 = (i - 1) % 2 == 0 ? 0.0F : 0.5F;
                o.quad(pl, nl, nr, pr, 0.3F, v0, 0.7F, v0 + 0.5F, at.subtract(up));
            }

            pl = nl;
            pr = nr;
            at = at.add(way.scale(step));
            way = rotate(way, bendAxis, curl * (0.6 + 0.8 * i / steps));
        }
    }

    private static Vec3 rotate(Vec3 v, Vec3 axis, double angle) {
        Vec3 k = axis.normalize();
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return v.scale(c).add(k.cross(v).scale(s)).add(k.scale(k.dot(v) * (1.0 - c)));
    }

    private static void hairs(RootShape.Out o, RootShape.World w, BlockPos p, int salt, int age, Vec3[] pts, Vec3[] ways, double[] rs) {
        int n = HAIRS[Math.max(0, Math.min(3, age))];
        boolean onGround = w.solid(p.below());

        for (int k = 0; k < n; k++) {
            int s0 = salt * 31 + k * 7;
            double along = (rand(p, 100 + s0) + 1.0) / 2.0;
            int i = Math.min(pts.length - 2, (int)(along * (pts.length - 1)));
            double f = along * (pts.length - 1) - i;
            Vec3 c = pts[i].lerp(pts[i + 1], f);
            Vec3 t = ways[i].lerp(ways[i + 1], f).normalize();
            double rad = rs[i] + (rs[i + 1] - rs[i]) * f;
            Vec3[] side = ring(t);
            double a = (rand(p, 101 + s0) + 1.0) * Math.PI;
            Vec3 out = side[0].scale(Math.cos(a)).add(side[1].scale(Math.sin(a)));
            if (onGround) {
                out = new Vec3(out.x, Math.min(out.y, 0.15) * 0.5, out.z).normalize();
            }

            Vec3 way = out.add(t.scale(rand(p, 102 + s0) * 0.7)).normalize();
            Vec3 bend = t.cross(way).lengthSqr() < 1.0E-6 ? side[0] : t.cross(way);
            double len = 0.18 + (rand(p, 103 + s0) + 1.0) * 0.1 + age * 0.03 + (onGround ? 0.15 : 0.0);
            double r0 = 0.009 + age * 0.003;
            double curl = rand(p, 104 + s0) * 0.7;
            Vec3 from = c.add(out.scale(rad * 0.7));
            if (onGround) {
                ribbon(o, from, way, bend, UP, len, r0, curl, 3);
            } else {
                tendril(o, from, way, bend, len, r0, curl, 3, 3);
            }

            if (rand(p, 105 + s0) > 0.35) {
                Vec3 mid = from.add(way.scale(len * 0.5));
                Vec3 way2 = rotate(way, t, rand(p, 106 + s0) > 0.0 ? 0.9 : -0.9);
                if (onGround) {
                    way2 = new Vec3(way2.x, Math.min(way2.y, 0.1), way2.z).normalize();
                }

                if (onGround) {
                    ribbon(o, mid, way2, bend, UP, len * 0.55, r0 * 0.7, -curl, 2);
                } else {
                    tendril(o, mid, way2, bend, len * 0.55, r0 * 0.7, -curl, 2, 3);
                }
            }
        }
    }

    private static void mat(RootShape.Out o, RootShape.World w, BlockPos p) {
        int[][] sixFaces = new int[][]{{0, -1, 0}, {-1, 0, 0}, {1, 0, 0}, {0, 0, -1}, {0, 0, 1}, {0, 1, 0}};

        for (int f = 0; f < 6; f++) {
            int[] d = sixFaces[f];
            if (w.solid(p.offset(d[0], d[1], d[2]))) {
                Vec3 toward = new Vec3(d[0], d[1], d[2]);
                Vec3[] plane = ring(toward);
                int n = f == 0 ? 12 : 6;

                for (int k = 0; k < n; k++) {
                    int s = 200 + f * 31 + k * 7;
                    double a = (rand(p, s) + 1.0) / 2.0;
                    double b = (rand(p, s + 1) + 1.0) / 2.0;
                    Vec3 centre = new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
                    Vec3 at = centre.add(toward.scale(0.48)).add(plane[0].scale(a - 0.5)).add(plane[1].scale(b - 0.5));
                    if (f == 0) {
                        at = at.add(0.0, -w.sink(p), 0.0);
                    }

                    double ang = (rand(p, s + 2) + 1.0) * Math.PI;
                    Vec3 way = plane[0].scale(Math.cos(ang)).add(plane[1].scale(Math.sin(ang)));
                    double len = 0.45 + (rand(p, s + 3) + 1.0) * 0.2;
                    double r0 = 0.011 + (rand(p, s + 4) + 1.0) * 0.003;
                    double curl = rand(p, s + 5) * 0.8;
                    Vec3 away = toward.scale(-1.0);
                    ribbon(o, at, way, toward, away, len, r0, curl, 3);
                    if (rand(p, s + 6) > 0.0) {
                        Vec3 mid = at.add(way.scale(len * 0.5));
                        Vec3 way2 = rotate(way, toward, rand(p, s + 7) > 0.0 ? 0.8 : -0.8);
                        ribbon(o, mid, way2, toward, away, len * 0.6, r0 * 0.7, -curl, 2);
                    }
                }
            }
        }
    }

    private static double stainReach(int age) {
        return 0.42 + age * 0.12;
    }

    private static double[] flatNode(BlockPos q) {
        return new double[]{q.getX() + 0.5 + rand(q, 1) * 0.28, q.getZ() + 0.5 + rand(q, 3) * 0.28};
    }

    private static double noise(double x, double z, int salt) {
        double sx = x * 2.1;
        double sz = z * 2.1;
        int ix = (int)Math.floor(sx);
        int iz = (int)Math.floor(sz);
        double fx = sx - ix;
        double fz = sz - iz;
        fx = fx * fx * (3.0 - 2.0 * fx);
        fz = fz * fz * (3.0 - 2.0 * fz);
        double a = (hash(ix, salt, iz, 77L) >>> 11) * 0x1.0p-53;
        double b = (hash(ix + 1, salt, iz, 77L) >>> 11) * 0x1.0p-53;
        double c = (hash(ix, salt, iz + 1, 77L) >>> 11) * 0x1.0p-53;
        double d = (hash(ix + 1, salt, iz + 1, 77L) >>> 11) * 0x1.0p-53;
        return (a + (b - a) * fx) * (1.0 - fz) + (c + (d - c) * fx) * fz;
    }

    private static double toLine(double x, double z, double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double l = dx * dx + dz * dz;
        double t = l < 1.0E-12 ? 0.0 : Math.max(0.0, Math.min(1.0, ((x - a[0]) * dx + (z - a[1]) * dz) / l));
        double px = a[0] + dx * t - x;
        double pz = a[1] + dz * t - z;
        return Math.sqrt(px * px + pz * pz);
    }

    private static BlockPos stainOwner(RootShape.World w, BlockPos c) {
        BlockPos best = null;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    BlockPos q = c.offset(dx, 0, dz);
                    if (w.rootAge(q) >= 0 && (best == null || q.getX() < best.getX() || q.getX() == best.getX() && q.getZ() < best.getZ())) {
                        best = q;
                    }
                }
            }
        }

        return best;
    }

    public static List<float[]> stain(RootShape.World w, BlockPos p) {
        RootShape.Out o = new RootShape.Out(p);
        if (w.rootAge(p) < 0) {
            return o.quads;
        } else {
            List<double[][]> lines = new ArrayList<>();
            List<Double> reach = new ArrayList<>();

            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos q = p.offset(dx, 0, dz);
                    int age = w.rootAge(q);
                    if (age >= 0) {
                        double[] a = flatNode(q);
                        int f = w.from(q);
                        if (f < 0) {
                            lines.add(new double[][]{a, a});
                            reach.add(stainReach(age) * 1.15);
                        } else {
                            int[] d = DIRS[f];
                            BlockPos parent = q.offset(d[0], d[1], d[2]);
                            double[] b = flatNode(parent);
                            Vec3 mid = bow(q, parent, new Vec3((a[0] + b[0]) / 2.0, 0.0, (a[1] + b[1]) / 2.0));
                            double[] m = new double[]{mid.x, mid.z};
                            double rr = stainReach(age);
                            lines.add(new double[][]{a, m});
                            reach.add(rr);
                            lines.add(new double[][]{m, b});
                            reach.add(rr);
                        }
                    }
                }
            }

            for (int dx = -1; dx <= 1; dx++) {
                for (int dzx = -1; dzx <= 1; dzx++) {
                    BlockPos c = p.offset(dx, 0, dzx);
                    if (w.solid(c.below()) && !w.solid(c) && (dx == 0 && dzx == 0 || w.rootAge(c) < 0 && p.equals(stainOwner(w, c)))) {
                        int[] near = new int[lines.size()];
                        int nn = 0;

                        for (int j = 0; j < lines.size(); j++) {
                            double[] a = lines.get(j)[0];
                            double[] b = lines.get(j)[1];
                            double rr = reach.get(j);
                            if (!(Math.max(a[0], b[0]) + rr < c.getX())
                                && !(Math.min(a[0], b[0]) - rr > c.getX() + 1)
                                && !(Math.max(a[1], b[1]) + rr < c.getZ())
                                && !(Math.min(a[1], b[1]) - rr > c.getZ() + 1)) {
                                near[nn++] = j;
                            }
                        }

                        if (nn != 0) {
                            int n = STAIN_AT[Math.min(2, w.detail())];
                            double[][] s = new double[n + 1][n + 1];

                            for (int i = 0; i <= n; i++) {
                                for (int k = 0; k <= n; k++) {
                                    double x = c.getX() + (double)i / n;
                                    double z = c.getZ() + (double)k / n;
                                    double v = 0.0;

                                    for (int jj = 0; jj < nn; jj++) {
                                        int jx = near[jj];
                                        double rr = reach.get(jx);
                                        double dist = toLine(x, z, lines.get(jx)[0], lines.get(jx)[1]);
                                        if (!(dist >= rr)) {
                                            double t = 1.0 - dist / rr;
                                            v = Math.max(v, t * t * (3.0 - 2.0 * t));
                                        }
                                    }

                                    s[i][k] = Math.min(1.0, v * (0.7 + 0.6 * noise(x, z, c.getY())));
                                }
                            }

                            double y = c.getY() + 0.02 - w.sink(c);
                            Vec3 below = new Vec3(c.getX() + 0.5, c.getY() - 1, c.getZ() + 0.5);

                            for (int i = 0; i < n; i++) {
                                for (int k = 0; k < n; k++) {
                                    double s00 = s[i][k];
                                    double s10 = s[i + 1][k];
                                    double s11 = s[i + 1][k + 1];
                                    double s01 = s[i][k + 1];
                                    if (!(s00 < 0.02) || !(s10 < 0.02) || !(s11 < 0.02) || !(s01 < 0.02)) {
                                        double x0 = c.getX() + (double)i / n;
                                        double x1 = c.getX() + (double)(i + 1) / n;
                                        double z0 = c.getZ() + (double)k / n;
                                        double z1 = c.getZ() + (double)(k + 1) / n;
                                        o.film(
                                            new Vec3(x0, y, z0),
                                            new Vec3(x0, y, z1),
                                            new Vec3(x1, y, z1),
                                            new Vec3(x1, y, z0),
                                            new double[]{s00, s01, s11, s10},
                                            (float)((double)k / n),
                                            (float)((double)(k + 1) / n),
                                            below
                                        );
                                    }
                                }
                            }
                        }
                    }
                }
            }

            return o.quads;
        }
    }

    public static List<float[]> build(RootShape.World w, BlockPos p) {
        RootShape.Out o = new RootShape.Out(p);
        int lod = Math.max(0, Math.min(2, w.detail()));
        int sides = SIDES_AT[lod];
        int segs = SEGMENTS_AT[lod];
        int age = Math.max(0, w.rootAge(p));
        double r = radius(age);
        Vec3 me = node(w, p);
        List<BlockPos> links = new ArrayList<>();
        int from = w.from(p);
        if (from >= 0) {
            int[] d = DIRS[from];
            BlockPos q = p.offset(d[0], d[1], d[2]);
            if (w.rootAge(q) >= 0) {
                links.add(q);
            }
        }

        for (int[] d : DIRS) {
            BlockPos q = p.offset(d[0], d[1], d[2]);
            int qf = w.from(q);
            if (qf >= 0 && w.rootAge(q) >= 0) {
                int[] back = DIRS[qf];
                if (q.offset(back[0], back[1], back[2]).equals(p)) {
                    links.add(q);
                }
            }
        }

        boolean lone = from < 0 && links.isEmpty();
        boolean[] face = new boolean[6];

        for (int i = 0; lone && i < DIRS.length; i++) {
            int[] dx = DIRS[i];
            BlockPos q = p.offset(dx[0], dx[1], dx[2]);
            if (w.rootAge(q) >= 0) {
                if (i < 6) {
                    face[i] = true;
                    links.add(q);
                } else {
                    boolean throughFace = false;

                    for (int f = 0; f < 6 && !throughFace; f++) {
                        int[] fd = DIRS[f];
                        if (fd[0] != 0 && fd[0] == dx[0] || fd[1] != 0 && fd[1] == dx[1] || fd[2] != 0 && fd[2] == dx[2]) {
                            throughFace = face[f];
                        }
                    }

                    if (!throughFace) {
                        links.add(q);
                    }
                }
            }
        }

        for (BlockPos q : links) {
            Vec3 other = node(w, q);
            Vec3 mid = bow(p, q, me.add(other).scale(0.5));
            Vec3 through = other.subtract(me).normalize();
            double len = mid.subtract(me).length();
            Vec3[] side = ring(through);
            double wob = 0.55;
            Vec3 leave = through.add(side[0].scale(rand(p, 11 + q.hashCode()) * wob)).add(side[1].scale(rand(p, 12 + q.hashCode()) * wob)).normalize();
            Vec3[] pts = new Vec3[segs + 1];
            Vec3[] ways = new Vec3[segs + 1];
            hermite(me, leave.scale(len * 1.4), mid, through.scale(len * 1.4), segs, pts, ways);
            double rMid = (radius(age) + radius(Math.max(0, w.rootAge(q)))) / 2.0;
            double[] rs = new double[segs + 1];

            for (int ix = 0; ix <= segs; ix++) {
                rs[ix] = r * 1.08 + (rMid - r * 1.08) * ix / segs;
            }

            tube(o, pts, ways, rs, sides);
            if (lod == 0) {
                hairs(o, w, p, q.hashCode(), age, pts, ways, rs);
            }
        }

        int stacks = lod == 0 ? 4 : 3;
        int slices = lod == 0 ? 6 : 4;
        if (links.size() >= 3 || links.isEmpty()) {
            ball(o, me, r * (links.size() >= 3 ? 1.55 : 1.25), stacks, slices);
        } else if (lod < 2) {
            ball(o, me, r * 1.1, stacks, slices);
        }

        if (links.size() <= 1) {
            Vec3 away = links.isEmpty() ? new Vec3(rand(p, 21), 0.4, rand(p, 22)).normalize() : me.subtract(node(w, links.get(0))).normalize();
            Vec3 bend = ring(away)[rand(p, 23) > 0.0 ? 0 : 1];
            tendril(o, me, away, bend, 0.42 + rand(p, 24) * 0.1, r * 0.9, 0.55 + rand(p, 25) * 0.2, lod == 0 ? 6 : (lod == 1 ? 3 : 2), sides);
            if (lod < 2 && (links.isEmpty() || rand(p, 26) > 0.2)) {
                Vec3 away2 = rotate(away, bend, 1.9 + rand(p, 27) * 0.4);
                tendril(o, me, away2, ring(away2)[0], 0.3, r * 0.6, -0.6, 5, 4);
            }
        }

        int[][] sixFaces = new int[][]{{0, -1, 0}, {-1, 0, 0}, {1, 0, 0}, {0, 0, -1}, {0, 0, 1}, {0, 1, 0}};

        for (int fx = 0; fx < 6 && lod == 0; fx++) {
            int[] dx = sixFaces[fx];
            if (w.solid(p.offset(dx[0], dx[1], dx[2]))) {
                Vec3 toward = new Vec3(dx[0], dx[1], dx[2]);
                int n = 1 + (rand(p, 30 + fx) > 0.2 ? 1 : 0);

                for (int k = 0; k < n; k++) {
                    Vec3 along = ring(toward)[0]
                        .scale(Math.cos(k * 2.6 + rand(p, 40 + fx) * 3.0))
                        .add(ring(toward)[1].scale(Math.sin(k * 2.6 + rand(p, 40 + fx) * 3.0)));
                    Vec3 way = along.add(toward.scale(0.8)).normalize();
                    tendril(o, me, way, way.cross(toward), 0.24 + rand(p, 50 + fx * 3 + k) * 0.06, r * 0.4, 0.35, 3, 4);
                }
            }
        }

        if (lod == 0) {
            mat(o, w, p);
        }

        if (lod < 2 && !w.solid(p.below()) && w.rootAge(p.below()) < 0 && rand(p, 60) > 0.1) {
            double drop = Math.min(me.y - p.getY() - 0.03, 0.55 + rand(p, 61) * 0.3);
            if (drop > 0.15) {
                tendril(
                    o,
                    me,
                    new Vec3(rand(p, 62) * 0.15, -1.0, rand(p, 63) * 0.15),
                    new Vec3(1.0, 0.0, 0.0),
                    drop,
                    r * 0.4,
                    0.05,
                    lod == 0 ? 4 : 2,
                    lod == 0 ? 4 : 3
                );
            }
        }

        return o.quads;
    }

    private static final class Out {
        final List<float[]> quads = new ArrayList<>();
        final double ox;
        final double oy;
        final double oz;

        Out(BlockPos p) {
            this.ox = p.getX();
            this.oy = p.getY();
            this.oz = p.getZ();
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, Vec3 inside) {
            Vec3 n = c.subtract(a).cross(d.subtract(b));
            double l = n.length();
            n = l < 1.0E-9 ? new Vec3(0.0, 1.0, 0.0) : n.scale(1.0 / l);
            Vec3 centre = a.add(b).add(c).add(d).scale(0.25);
            float[][] uv = new float[][]{{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
            Vec3[] pts = new Vec3[]{a, b, c, d};
            if (n.dot(centre.subtract(inside)) < 0.0) {
                pts = new Vec3[]{a, d, c, b};
                uv = new float[][]{uv[0], uv[3], uv[2], uv[1]};
                n = n.scale(-1.0);
            }

            float[] q = new float[32];

            for (int i = 0; i < 4; i++) {
                q[i * 8] = (float)(pts[i].x - this.ox);
                q[i * 8 + 1] = (float)(pts[i].y - this.oy);
                q[i * 8 + 2] = (float)(pts[i].z - this.oz);
                q[i * 8 + 3] = uv[i][0];
                q[i * 8 + 4] = uv[i][1];
                q[i * 8 + 5] = (float)n.x;
                q[i * 8 + 6] = (float)n.y;
                q[i * 8 + 7] = (float)n.z;
            }

            this.quads.add(q);
        }

        void film(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double[] strength, float v0, float v1, Vec3 inside) {
            int before = this.quads.size();
            this.quad(a, b, c, d, 0.0F, v0, 1.0F, v1, inside);
            float[] q = this.quads.get(before);
            Vec3[] pts = new Vec3[]{a, b, c, d};

            for (int i = 0; i < 4; i++) {
                double x = q[i * 8] + this.ox;
                double z = q[i * 8 + 2] + this.oz;
                int j = 0;

                for (int k = 1; k < 4; k++) {
                    if (Math.abs(pts[k].x - x) + Math.abs(pts[k].z - z) < Math.abs(pts[j].x - x) + Math.abs(pts[j].z - z)) {
                        j = k;
                    }
                }

                q[i * 8 + 3] = (float)(0.03 + 0.94 * Math.max(0.0, Math.min(1.0, strength[j])));
            }
        }
    }

    public interface World {
        int rootAge(BlockPos var1);

        boolean solid(BlockPos var1);

        int from(BlockPos var1);

        default double sink(BlockPos p) {
            return 0.0;
        }

        default int detail() {
            return 0;
        }
    }
}
