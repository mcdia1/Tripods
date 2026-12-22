package com.dadjo.tripode.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class LegSolver {
    public static final int LINKS = 10;
    public static final double LINK = 10.56;
    public static final double LENGTH = 105.60000000000001;
    public static final double LEG_RADIUS = 1.9;
    public static final float WIDTH = 1.55F;
    public static final float FOOT_WIDTH = 1.3F;
    public static final double REACH = 105.10000000000001;
    private static final double[] TRY = new double[]{0.0, 20.0, -20.0, 40.0, -40.0, 60.0, -60.0, 80.0, -80.0, 90.0, -90.0};
    public static final double FOOT_BELOW_HIP = 30.0;
    public static final double SWING_BELOW_HIP = 12.0;
    public static final int BARREL_LINKS = 6;

    private LegSolver() {
    }

    public static double highestUnder(Level level, Vec3 from, Vec3 to, double top) {
        double highest = Double.NaN;

        for (int i = 1; i < 10; i++) {
            Vec3 p = from.lerp(to, i / 10.0);
            double g = TripodEntity.floorAt(level, p.x, p.z, top);
            if (Double.isNaN(g)) {
                g = hard(level, BlockPos.containing(p.x, top, p.z)) ? top : g;
            }

            if (!Double.isNaN(g) && (Double.isNaN(highest) || g > highest)) {
                highest = g;
            }
        }

        return highest;
    }

    public static double stepLift(Level level, Vec3 from, Vec3 to, double hipY) {
        double base = Math.max(from.y, to.y);
        double ceiling = hipY - 12.0;
        double highest = highestUnder(level, from, to, ceiling);
        double wanted = Math.max(16.0, (Double.isNaN(highest) ? base : Math.max(base, highest)) - base + 10.0);
        return Math.max(0.0, Math.min(wanted, ceiling - base));
    }

    public static Vec3 outward(Vec3 hull, Vec3 foot) {
        Vec3 o = new Vec3(foot.x - hull.x, 0.0, foot.z - hull.z);
        return o.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : o.normalize();
    }

    public static Vec3 solve(Vec3 hip, Vec3 foot, Vec3 outward, double angle, Vec3[] joints) {
        return arc(hip, foot, outward, angle, 10, 10.56, joints);
    }

    public static Vec3 solve(Vec3 hip, Vec3 foot, Vec3 outward, double angle, int links, double link, Vec3[] joints) {
        return arc(hip, foot, outward, angle, links, link, joints);
    }

    private static Vec3 arc(Vec3 hip, Vec3 foot, Vec3 outward, double angle, int links, double LINK, Vec3[] joints) {
        double LENGTH = links * LINK;
        double REACH_LIMIT = LENGTH - 0.02;
        Vec3 d = foot.subtract(hip);
        double chord = d.length();
        Vec3 axis = chord < 0.001 ? new Vec3(0.0, -1.0, 0.0) : d.scale(1.0 / chord);
        Vec3 pole = outward.add(0.0, 0.6, 0.0);
        Vec3 u = pole.subtract(axis.scale(pole.dot(axis)));
        u = u.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : u.normalize();
        Vec3 v = axis.cross(u);
        double a = Math.toRadians(angle);
        Vec3 bow = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
        Vec3 normal = axis.cross(bow);
        if (chord >= REACH_LIMIT) {
            for (int i = 0; i <= links; i++) {
                joints[i] = hip.add(axis.scale(LINK * i));
            }

            joints[links] = foot;
            return normal;
        } else {
            double ratio = Math.max(0.05, chord / LENGTH);
            double t = Math.sqrt(6.0 * (1.0 - ratio));

            for (int i = 0; i < 10; i++) {
                double f = Math.sin(t) / t - ratio;
                double df = (t * Math.cos(t) - Math.sin(t)) / (t * t);
                t = Math.min(2.9845130209103035, Math.max(0.001, t - f / df));
            }

            double radius = LENGTH / (2.0 * t);
            Vec3 center = hip.add(foot).scale(0.5).subtract(bow.scale(radius * Math.cos(t)));

            for (int i = 0; i <= links; i++) {
                double phi = -t + 2.0 * t * i / links;
                joints[i] = center.add(bow.scale(radius * Math.cos(phi))).add(axis.scale(radius * Math.sin(phi)));
            }

            joints[0] = hip;
            joints[links] = foot;
            return normal;
        }
    }

    public static Vec3 aim(Vec3 hip, Vec3 target, Vec3[] joints) {
        Vec3 out = outward(hip, target);
        Vec3 elbow = hip.add(out.scale(20.0)).add(0.0, 15.0, 0.0);
        int arcLinks = 4;
        Vec3 normal = arc(hip, elbow, out, 0.0, arcLinks, 10.56, joints);
        Vec3 dir = target.subtract(elbow).normalize();

        for (int i = 1; i <= 6; i++) {
            joints[arcLinks + i] = elbow.add(dir.scale(10.56 * i));
        }

        return normal;
    }

    public static double clearAngle(BlockGetter level, Vec3 hip, Vec3 foot, Vec3 outward, double from) {
        if (hip.distanceTo(foot) > 105.10000000000001) {
            return Double.NaN;
        } else {
            Vec3[] joints = new Vec3[11];
            if (legClear(level, hip, foot, outward, 0.0, joints)) {
                return 0.0;
            } else if (from != 0.0 && Math.abs(from) <= 90.0 && legClear(level, hip, foot, outward, from, joints)) {
                return from;
            } else {
                for (double a : TRY) {
                    if (legClear(level, hip, foot, outward, a, joints)) {
                        return a;
                    }
                }

                return Double.NaN;
            }
        }
    }

    public static boolean clearAt(BlockGetter level, Vec3 hip, Vec3 foot, Vec3 outward, double angle) {
        return legClear(level, hip, foot, outward, angle, new Vec3[11]);
    }

    private static boolean legClear(BlockGetter level, Vec3 hip, Vec3 foot, Vec3 outward, double angle, Vec3[] joints) {
        solve(hip, foot, outward, angle, joints);

        for (int i = 0; i < 10; i++) {
            if (!clear(level, joints[i], joints[i + 1], i == 9 ? 2.5 : 0.0)) {
                return false;
            }
        }

        return true;
    }

    public static boolean clear(BlockGetter level, Vec3 a, Vec3 b, double skipEnd) {
        return clear(level, a, b, skipEnd, 1.9);
    }

    public static boolean clear(BlockGetter level, Vec3 a, Vec3 b, double skipEnd, double radius) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < 0.001) {
            return true;
        } else {
            Vec3 dir = d.scale(1.0 / len);
            MutableBlockPos p = new MutableBlockPos();

            for (double s = 0.0; s <= len - skipEnd; s++) {
                Vec3 c = a.add(dir.scale(s));

                for (int k = 0; k < 5; k++) {
                    double ox = k == 1 ? radius : (k == 2 ? -radius : 0.0);
                    double oz = k == 3 ? radius : (k == 4 ? -radius : 0.0);
                    p.set(c.x + ox, c.y, c.z + oz);
                    if (hard(level, p)) {
                        return false;
                    }
                }
            }

            return true;
        }
    }

    public static boolean hard(BlockGetter level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.getCollisionShape(level, p).isEmpty() && !s.is(BlockTags.LEAVES) && !s.is(Blocks.BARRIER);
    }
}
