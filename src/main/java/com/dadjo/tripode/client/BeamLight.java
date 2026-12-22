package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

public final class BeamLight {
    public static final double HALF_WIDTH = 0.115;
    private static final int GRID = 13;
    private static final int KEEP_FRAMES = 5;
    private static final int MAX_FACES = 1400;
    private static final int[] SWEEP_R = new int[]{18, 30, 30};
    private static final double SHADOW_REACH = 64.0;
    private static final int[] RAYS = new int[]{16, 40, 135};
    private static final int[] ALL_RAYS = new int[]{100, 260, 2000};
    private static final int[] SWEEP = new int[]{90, 170, 660};
    private static final int[] ALL_SWEEP = new int[]{400, 800, 4000};
    private static long sharedTick = Long.MIN_VALUE;
    private static int beamsNow;
    private static int beamsBefore = 1;
    private long lastLook = Long.MIN_VALUE;
    private long lastSweep = Long.MIN_VALUE;
    private static final double[][] FAN;
    private final Map<Long, BeamLight.Entry> faces = new HashMap<>();
    private BeamLight.Face[] list = new BeamLight.Face[0];
    private boolean listStale;
    private int cursor;
    private int frame;
    private final double width;
    private int maxFaces = 1400;
    private int[][] cells;
    private int cellsR = -1;
    private int sweepCursor;
    private static final Map<Long, int[][]> OVALS;
    static final double FACE_OFF = 0.03;
    static final int DATA = 10;
    private double[] data = new double[0];
    double bx;
    double by;
    double bz;
    double br;

    public BeamLight() {
        this(0.115);
    }

    public BeamLight(double halfWidth) {
        this.width = halfWidth;
    }

    public void sweepGround(Level level, Vec3 eye, Vec3 axis, double len, double radius, Entity source, int ignored) {
        this.sweepAround(level, eye, eye.add(axis.scale(len)), radius, source);
    }

    public void sweepBeam(Level level, Vec3 eye, Vec3 axis, double reach, double axisLen, double scale, Entity source) {
        if (level.getGameTime() != this.lastSweep) {
            Vec3 end = eye.add(axis.scale(reach));
            double spread = reach * this.width * 1.5 + 2.0;
            double ceil = ceiling(
                level, Math.min(eye.x, end.x) - spread, Math.min(eye.z, end.z) - spread, Math.max(eye.x, end.x) + spread, Math.max(eye.z, end.z) + spread
            );
            Vec3 down = new Vec3(axis.x * axis.y, -1.0 + axis.y * axis.y, axis.z * axis.y);
            down = down.lengthSqr() < 1.0E-4 ? Vec3.ZERO : down.normalize();
            Vec3 low = land(level, eye, axis.add(down.scale(this.width * 0.9)).normalize(), reach, ceil, source);
            Vec3 mid = land(level, eye, axis, reach, ceil, source);
            Vec3 high = land(level, eye, axis.subtract(down.scale(this.width * 0.9)).normalize(), reach, ceil, source);
            Vec3 near = low != null ? low : (mid != null ? mid : high);
            if (near != null) {
                Vec3 flat = new Vec3(axis.x, 0.0, axis.z);
                flat = flat.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : flat.normalize();
                Vec3 farEnd = high != null ? high : near.add(flat.scale(SWEEP_R[TripodeConfig.quality()] * 4));
                Vec3 centre = near.add(farEnd).scale(0.5);
                double across = 2.0 + eye.distanceTo(centre) * this.width * 1.15 + 12.0 * scale;
                double along = Math.abs(farEnd.subtract(near).dot(flat)) * 0.5 + 3.0;
                this.sweepAround(level, eye, centre, across, Math.max(across, along), flat, source);
            }
        }
    }

    private static Vec3 land(Level level, Vec3 eye, Vec3 dir, double reach, double ceil, Entity source) {
        Vec3 to = eye.add(dir.scale(reach));
        Vec3 from = below(eye, to, ceil);
        if (from == null) {
            return null;
        } else {
            BlockHitResult hit = level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.ANY, source));
            return hit.getType() == Type.BLOCK ? hit.getLocation() : null;
        }
    }

    private void sweepAround(Level level, Vec3 eye, Vec3 landing, double radius, Entity source) {
        this.sweepAround(level, eye, landing, radius, radius, new Vec3(1.0, 0.0, 0.0), source);
    }

    private static int[][] oval(int across, int along, int heading) {
        long key = (long)across << 32 | (long)along << 16 | heading;
        return OVALS.computeIfAbsent(key, k -> {
            double a = heading * Math.PI * 2.0 / 16.0;
            double fx = Math.cos(a);
            double fz = Math.sin(a);
            List<int[]> all = new ArrayList<>();
            int m = Math.max(across, along);

            for (int x = -m; x <= m; x++) {
                for (int z = -m; z <= m; z++) {
                    double u = (x * fx + z * fz) / along;
                    double v = (-x * fz + z * fx) / across;
                    if (u * u + v * v <= 1.0) {
                        all.add(new int[]{x, z, (int)((u * u + v * v) * 1000000.0)});
                    }
                }
            }

            all.sort(Comparator.comparingInt(c -> c[2]));
            return all.toArray(new int[0][]);
        });
    }

    private void sweepAround(Level level, Vec3 eye, Vec3 landing, double radius, double length, Vec3 dir, Entity source) {
        if (level.getGameTime() != this.lastSweep) {
            this.lastSweep = level.getGameTime();
            int q = TripodeConfig.quality();
            double far = farOff(landing);
            if (!inView(landing, radius)) {
                far *= 0.3;
            }

            if (q != 0 || !(far < 0.5)) {
                int perFrame = (int)Math.max(12.0, Math.min(SWEEP[q], ALL_SWEEP[q] / beamsBefore) * far);
                int r = Math.min(SWEEP_R[q], (int)Math.ceil(radius / 4.0) * 4);
                int rl = Math.min(SWEEP_R[q] * 2, Math.max(r, (int)Math.ceil(length / 4.0) * 4));
                int heading = rl == r ? 0 : Math.floorMod(Math.round((float)(Math.atan2(dir.z, dir.x) / (Math.PI * 2) * 16.0)), 16);
                int key = r | rl << 8 | heading << 16;
                if (key != this.cellsR) {
                    this.cells = oval(r, rl, heading);
                    this.cellsR = key;
                    this.sweepCursor = this.sweepCursor % this.cells.length;
                    this.maxFaces = Math.max(1400, this.cells.length * 3 + 400);
                }

                if (rl > r) {
                    perFrame = (int)(perFrame * Math.min(1.5, (double)rl / r));
                }

                int cycle = this.cells.length / perFrame + 1;
                int hx = (int)Math.floor(landing.x);
                int hy = (int)Math.floor(landing.y);
                int hz = (int)Math.floor(landing.z);
                MutableBlockPos p = new MutableBlockPos();
                double reachOut = rl + 64.0 + 2.0;
                double ceil = ceiling(level, landing.x - reachOut, landing.z - reachOut, landing.x + reachOut, landing.z + reachOut);

                for (int i = 0; i < perFrame && i < this.cells.length; i++) {
                    int[] c = this.cells[this.sweepCursor];
                    this.sweepCursor = (this.sweepCursor + 1) % this.cells.length;
                    int x = hx + c[0];
                    int z = hz + c[1];
                    int top = level.getHeight(Types.MOTION_BLOCKING, x, z) - 1;

                    for (int y = top; y >= top - 24; y--) {
                        p.set(x, y, z);
                        BlockState s = level.getBlockState(p);
                        VoxelShape shape = s.getCollisionShape(level, p);
                        if (!shape.isEmpty()) {
                            BlockPos above = p.above();
                            if (!level.getBlockState(above).isSolidRender(level, above)) {
                                double topY = y + shape.max(Axis.Y);
                                if (seen(level, eye, new Vec3(x + 0.5, topY + 0.02, z + 0.5), ceil, source)) {
                                    this.keep(level, p.immutable(), Direction.UP, cycle * 2 + 6);
                                }

                                for (Direction d : Plane.HORIZONTAL) {
                                    if (!((eye.x - (x + 0.5)) * d.getStepX() + (eye.z - (z + 0.5)) * d.getStepZ() <= 0.0)) {
                                        for (int k = 0; k < 4; k++) {
                                            BlockPos side = new BlockPos(x, y - k, z);
                                            BlockPos front = side.relative(d);
                                            if (level.getBlockState(front).isSolidRender(level, front)
                                                || level.getBlockState(side).getCollisionShape(level, side).isEmpty()) {
                                                break;
                                            }

                                            Vec3 mid = new Vec3(x + 0.5 + d.getStepX() * 0.52, y - k + 0.5, z + 0.5 + d.getStepZ() * 0.52);
                                            if (seen(level, eye, mid, ceil, source)) {
                                                this.keep(level, side, d, cycle * 2 + 6);
                                            }
                                        }
                                    }
                                }
                            }
                            break;
                        }
                    }
                }
            }
        }
    }

    private static boolean seen(Level level, Vec3 eye, Vec3 at, double ceil, Entity source) {
        Vec3 up = eye.subtract(at);
        double toLamp = up.length();
        up = up.scale(1.0 / toLamp);
        Vec3 to = at.add(up.scale(0.35));
        Vec3 from = below(toLamp > 64.0 ? at.add(up.scale(64.0)) : eye, to, ceil);
        return from == null || level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, source)).getType() == Type.MISS;
    }

    public void update(Level level, Vec3 eye, Vec3 axis, Vec3 u, Vec3 v, double reach, Entity source) {
        long now = level.getGameTime();
        if (now != this.lastLook) {
            this.lastLook = now;
            if (now != sharedTick) {
                sharedTick = now;
                beamsBefore = Math.max(1, beamsNow);
                beamsNow = 0;
            }

            beamsNow++;
            this.frame++;
            int q = TripodeConfig.quality();
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vec3 nearest = eye.add(axis.scale(Math.max(0.0, Math.min(reach, cam.subtract(eye).dot(axis)))));
            int rays = (int)Math.max(6.0, Math.min(RAYS[q], ALL_RAYS[q] / beamsBefore) * farOff(nearest));
            double k = this.width / 0.115;
            Vec3 end = eye.add(axis.scale(reach));
            double spread = reach * this.width * k * 1.5 + 2.0;
            double ceil = ceiling(
                level, Math.min(eye.x, end.x) - spread, Math.min(eye.z, end.z) - spread, Math.max(eye.x, end.x) + spread, Math.max(eye.z, end.z) + spread
            );

            for (int i = 0; i < rays; i++) {
                double[] f = FAN[this.cursor];
                this.cursor = (this.cursor + 1) % FAN.length;
                Vec3 dir = axis.add(u.scale(f[0] * k)).add(v.scale(f[1] * k)).normalize();
                Vec3 to = eye.add(dir.scale(reach));
                Vec3 from = below(eye, to, ceil);
                if (from != null) {
                    BlockHitResult hit = level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.ANY, source));
                    if (hit.getType() == Type.BLOCK) {
                        BlockPos p = hit.getBlockPos();
                        Direction d = hit.getDirection();
                        this.keep(level, p, d);

                        for (Direction side : Direction.values()) {
                            if (side.getAxis() != d.getAxis()) {
                                this.keep(level, p.relative(side), d);
                            }
                        }
                    }
                }
            }

            Iterator<BeamLight.Entry> it = this.faces.values().iterator();

            while (it.hasNext()) {
                BeamLight.Entry e = it.next();
                if (this.frame - e.seen > e.keepFor) {
                    it.remove();
                    this.listStale = true;
                }
            }
        }
    }

    private void keep(Level level, BlockPos p, Direction d) {
        this.keep(level, p, d, 5);
    }

    private void keep(Level level, BlockPos p, Direction d, int keepFor) {
        long key = p.asLong() * 6L + d.ordinal();
        BeamLight.Entry e = this.faces.get(key);
        if (e == null) {
            if (this.faces.size() >= this.maxFaces) {
                return;
            }

            BeamLight.Face f = build(level, p, d);
            if (f == null) {
                return;
            }

            e = new BeamLight.Entry();
            e.face = f;
            this.faces.put(key, e);
            this.listStale = true;
        }

        int left = e.face == null ? 0 : e.keepFor - (this.frame - e.seen);
        e.keepFor = Math.max(Math.max(keepFor, 5), left);
        e.seen = this.frame;
    }

    private static BeamLight.Face build(Level level, BlockPos p, Direction d) {
        BlockState s = level.getBlockState(p);
        VoxelShape shape = s.getCollisionShape(level, p);
        if (shape.isEmpty()) {
            return null;
        } else {
            BlockPos front = p.relative(d);
            if (level.getBlockState(front).isSolidRender(level, front)) {
                return null;
            } else {
                AABB b = shape.bounds().move(p);
                Vec3 n = new Vec3(d.getStepX(), d.getStepY(), d.getStepZ());
                Vec3 c = b.getCenter()
                    .add(n.scale(0.03 + Math.abs(n.x) * b.getXsize() / 2.0 + Math.abs(n.y) * b.getYsize() / 2.0 + Math.abs(n.z) * b.getZsize() / 2.0));
                Vec3 uAxis = d.getAxis() == Axis.Y ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
                Vec3 vAxis = n.cross(uAxis);
                double hu = Math.abs(uAxis.x) * b.getXsize() / 2.0 + Math.abs(uAxis.y) * b.getYsize() / 2.0;
                double hv = Math.abs(vAxis.x) * b.getXsize() / 2.0 + Math.abs(vAxis.y) * b.getYsize() / 2.0 + Math.abs(vAxis.z) * b.getZsize() / 2.0;
                Vec3 du = uAxis.scale(hu);
                Vec3 dv = vAxis.scale(hv);
                return new BeamLight.Face(
                    new Vec3[]{c.subtract(du).subtract(dv), c.add(du).subtract(dv), c.add(du).add(dv), c.subtract(du).add(dv)}, n, p.immutable(), d
                );
            }
        }
    }

    static double ceiling(Level level, double x0, double z0, double x1, double z1) {
        int top = level.getMinBuildHeight();
        int cx = Mth.floor(x0) >> 4;

        for (int cx1 = Mth.floor(x1) >> 4; cx <= cx1; cx++) {
            int cz = Mth.floor(z0) >> 4;

            for (int cz1 = Mth.floor(z1) >> 4; cz <= cz1; cz++) {
                top = Math.max(top, level.getChunk(cx, cz).getHighestSectionPosition() + 16);
            }
        }

        return top + 1;
    }

    static Vec3 below(Vec3 a, Vec3 b, double ceil) {
        if (a.y <= ceil) {
            return a;
        } else if (b.y >= ceil) {
            return null;
        } else {
            double t = (a.y - ceil) / (a.y - b.y);
            return new Vec3(a.x + (b.x - a.x) * t, ceil, a.z + (b.z - a.z) * t);
        }
    }

    private static boolean inView(Vec3 at, double radius) {
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 to = at.subtract(cam.getPosition());
        Vector3f look = cam.getLookVector();
        return to.x * look.x() + to.y * look.y() + to.z * look.z() > -radius - 4.0;
    }

    private static double farOff(Vec3 at) {
        double d = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at);
        return d < 120.0 ? 1.0 : (d < 250.0 ? 0.55 : 0.3);
    }

    public int size() {
        return this.faces.size();
    }

    public void forEachFace(Consumer<BeamLight.Face> each) {
        for (BeamLight.Face f : this.faces()) {
            each.accept(f);
        }
    }

    public BeamLight.Face[] faces() {
        if (this.listStale) {
            this.list = new BeamLight.Face[this.faces.size()];
            int i = 0;

            for (BeamLight.Entry e : this.faces.values()) {
                this.list[i++] = e.face;
            }

            this.listStale = false;
            if (this.data.length < this.list.length * 10) {
                this.data = new double[this.list.length * 10 * 5 / 4 + 160];
            }

            double lx = Double.MAX_VALUE;
            double ly = lx;
            double lz = lx;
            double hx = -lx;
            double hy = -lx;
            double hz = -lx;

            for (int k = 0; k < this.list.length; k++) {
                BeamLight.Face f = this.list[k];
                int o = k * 10;
                this.data[o] = f.x0;
                this.data[o + 1] = f.y0;
                this.data[o + 2] = f.z0;
                this.data[o + 3] = f.nx;
                this.data[o + 4] = f.ny;
                this.data[o + 5] = f.nz;
                this.data[o + 6] = f.mx;
                this.data[o + 7] = f.my;
                this.data[o + 8] = f.mz;
                this.data[o + 9] = f.half;
                lx = Math.min(lx, f.x0);
                ly = Math.min(ly, f.y0);
                lz = Math.min(lz, f.z0);
                hx = Math.max(hx, f.x0);
                hy = Math.max(hy, f.y0);
                hz = Math.max(hz, f.z0);
            }

            this.bx = (lx + hx) * 0.5;
            this.by = (ly + hy) * 0.5;
            this.bz = (lz + hz) * 0.5;
            double r2 = 0.0;

            for (BeamLight.Face f : this.list) {
                r2 = Math.max(r2, (f.x0 - this.bx) * (f.x0 - this.bx) + (f.y0 - this.by) * (f.y0 - this.by) + (f.z0 - this.bz) * (f.z0 - this.bz));
            }

            this.br = Math.sqrt(r2) + 0.001;
        }

        return this.list;
    }

    double[] data() {
        this.faces();
        return this.data;
    }

    static {
        List<double[]> all = new ArrayList<>();

        for (int a = 0; a < 13; a++) {
            for (int b = 0; b < 13; b++) {
                double x = a / 12.0 * 2.0 - 1.0;
                double y = b / 12.0 * 2.0 - 1.0;
                if (x * x + y * y <= 1.05) {
                    all.add(new double[]{x * 0.115, y * 0.115});
                }
            }
        }

        Collections.shuffle(all, new Random(7L));
        FAN = all.toArray(new double[0][]);
        OVALS = new ConcurrentHashMap<>();
    }

    private static final class Entry {
        BeamLight.Face face;
        int seen;
        int keepFor = 5;
    }

    public static final class Face {
        private final Vec3[] corners;
        private final Vec3 normal;
        private final BlockPos pos;
        private final Direction side;
        Object relit;
        double[] poolSpot;
        long poolKey = Long.MIN_VALUE;
        int poolN;
        float[] poolAt;
        int poolAtN = -1;
        byte underRoot = -1;
        final double mx;
        final double my;
        final double mz;
        final double half;
        final double x0;
        final double y0;
        final double z0;
        final double nx;
        final double ny;
        final double nz;

        Face(Vec3[] corners, Vec3 normal, BlockPos pos, Direction side) {
            this.corners = corners;
            this.normal = normal;
            this.nx = normal.x;
            this.ny = normal.y;
            this.nz = normal.z;
            this.pos = pos;
            this.side = side;
            this.mx = (corners[0].x + corners[2].x) * 0.5;
            this.my = (corners[0].y + corners[2].y) * 0.5;
            this.mz = (corners[0].z + corners[2].z) * 0.5;
            this.half = corners[0].distanceTo(corners[2]) * 0.5;
            this.x0 = corners[0].x;
            this.y0 = corners[0].y;
            this.z0 = corners[0].z;
        }

        public Vec3[] corners() {
            return this.corners;
        }

        public Vec3 normal() {
            return this.normal;
        }

        public BlockPos pos() {
            return this.pos;
        }

        public Direction side() {
            return this.side;
        }
    }
}
