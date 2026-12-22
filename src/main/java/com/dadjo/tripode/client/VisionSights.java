package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class VisionSights {
    private static final ResourceLocation WHITE = Ids.of("tripode", "textures/misc/blanc.png");
    private static final int FULL = 15728880;
    static final List<VisionSights.Ghost> GHOSTS = new ArrayList<>();
    static final List<VisionSights.Echo> ECHOES = new ArrayList<>();
    private static double fleeX;
    private static double fleeZ;
    private static int ticks;
    static boolean drawingGhost;
    private static final ResourceLocation SMOKE = Ids.of("tripode", "textures/entity/tripode_blast_smoke.png");

    private VisionSights() {
    }

    static double clock() {
        return System.nanoTime() / 1.0E9 % 100000.0;
    }

    static void begin(ClientLevel level, LocalPlayer p, RandomSource r) {
        end();
        ticks = 0;
        double a0 = r.nextDouble() * Math.PI * 2.0;
        double ring = r.nextBoolean() ? 1.0 : -1.0;

        for (int i = 0; i < 3; i++) {
            VisionSights.Ghost g = new VisionSights.Ghost();
            g.place(level, p, a0 + i * (Math.PI * 2.0 / 3.0) + (r.nextDouble() - 0.5) * 0.3, ring, r);
            GHOSTS.add(g);
        }

        VisionSights.Ghost first = GHOSTS.get(0);
        double fx = p.getX() - first.x;
        double fz = p.getZ() - first.z;
        double fl = Math.sqrt(fx * fx + fz * fz) + 1.0E-6;
        fleeX = fx / fl;
        fleeZ = fz / fl;

        for (int i = 0; i < 10 && ECHOES.size() < 6; i++) {
            VisionSights.Echo e = VisionSights.Echo.find(level, p, r, 18.0, 40.0);
            if (e != null) {
                ECHOES.add(e);
            }
        }
    }

    static void ready() {
        if (VisionSights.Echo.PLAIN[2] == null) {
            Util.backgroundExecutor().execute(() -> {
                for (int k = 0; k < 3; k++) {
                    VisionSights.Echo.mesh(k);
                    VisionSights.Echo.plain(k);
                }
            });
        }
    }

    static void end() {
        GHOSTS.clear();
        ECHOES.clear();
    }

    static void tick(Minecraft mc, LocalPlayer p) {
        ticks++;
        RandomSource r = p.getRandom();
        double now = clock();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1.0F);

        for (VisionSights.Ghost g : GHOSTS) {
            g.tick(mc, p, eye, look, now, r);
        }

        for (int i = ECHOES.size() - 1; i >= 0; i--) {
            VisionSights.Echo e = ECHOES.get(i);
            if (e.tick(mc, p, now, r)) {
                ECHOES.remove(i);
            }
        }

        if (ECHOES.size() < 6 && ticks % 60 == 0) {
            VisionSights.Echo e = VisionSights.Echo.find(mc.level, p, r, 22.0, 42.0);
            if (e != null && behind(p, e.x, e.z)) {
                ECHOES.add(e);
            }
        }
    }

    static boolean behind(LocalPlayer p, double x, double z) {
        Vec3 l = p.getViewVector(1.0F);
        double dx = x - p.getX();
        double dz = z - p.getZ();
        double d = Math.sqrt(dx * dx + dz * dz) + 1.0E-6;
        double ll = Math.sqrt(l.x * l.x + l.z * l.z) + 1.0E-6;
        return (dx * l.x + dz * l.z) / (d * ll) < Math.cos(Math.toRadians(70.0));
    }

    static int ground(ClientLevel level, double x, double z, double fallback) {
        int y = level.getHeight(Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
        return y <= level.getMinBuildHeight() ? (int)fallback : y;
    }

    static void play(Minecraft mc, SoundEvent s, double x, double y, double z, float volume, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(s, SoundSource.AMBIENT, volume, pitch, RandomSource.create(), x, y, z));
    }

    static void render(RenderLevelStageEvent event) {
        if (!GHOSTS.isEmpty() || !ECHOES.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = event.getCamera().getPosition();
            double now = clock();
            PoseStack ps = new PoseStack();
            BufferSource buffers = mc.renderBuffers().bufferSource();
            buffers.endBatch();
            ViewCone.update(event.getCamera());
            Late.asInWorld(() -> ghosts(ps, buffers, cam, 1.0F));

            for (VisionSights.Echo e : ECHOES) {
                e.draw(ps, buffers, cam, now);
            }
        }
    }

    static boolean ghost(TripodEntity e) {
        if (!drawingGhost) {
            return false;
        } else {
            for (VisionSights.Ghost g : GHOSTS) {
                if (g.body == e) {
                    return true;
                }
            }

            return false;
        }
    }

    private static void ghosts(PoseStack ps, BufferSource buffers, Vec3 cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        double now = clock();
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();

        try {
            for (VisionSights.Ghost g : GHOSTS) {
                if (g.body != null) {
                    double f = g.fogged(now);
                    if (!(f >= 0.999)) {
                        double d = g.hull().subtract(cam).length();
                        RenderSystem.setShaderFogStart((float)(d * (0.1 - 0.1 * f)));
                        RenderSystem.setShaderFogEnd((float)(d * (2.4 - 1.45 * f)));
                        drawingGhost = true;
                        mc.getEntityRenderDispatcher()
                            .render(g.body, g.body.getX() - cam.x, g.body.getY() - cam.y, g.body.getZ() - cam.z, g.body.getYRot(), pt, ps, buffers, 15728880);
                        buffers.endBatch();
                        drawingGhost = false;
                    }
                }
            }
        } finally {
            drawingGhost = false;
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
        }
    }

    private static double smooth(double u) {
        return u * u * (3.0 - 2.0 * u);
    }

    static final class Echo {
        double x;
        double y;
        double z;
        double yaw;
        double phase;
        double born;
        double crumbleAt = -1.0;
        int kind;
        double side;
        double[][] flakes;
        double[] quads;
        double[][] pieces;
        double[][] smoke;
        Vec3 wind;
        static final int FLAKES = 2400;
        static final int PUFFS = 150;
        static final double ACROSS = 3.2;
        static final double FLIGHT = 3.0;
        static final double PIECE = 1.5;
        static final double SCALE = 1.06;
        private static final float[][][] MESH = new float[3][][];
        private static final float[][][] PLAIN = new float[3][][];
        private static final double[][] POSES = new double[][]{{3.0, 10.0, 12.0}, {20.0, 32.0, -6.0}, {-2.0, -4.0, 26.0}};

        static VisionSights.Echo find(ClientLevel level, LocalPlayer p, RandomSource r, double near, double far) {
            double a = r.nextDouble() * Math.PI * 2.0;
            double d = near + r.nextDouble() * (far - near);
            double x = p.getX() + Math.cos(a) * d;
            double z = p.getZ() + Math.sin(a) * d;
            int gy = VisionSights.ground(level, x, z, level.getMinBuildHeight());
            if (gy > level.getMinBuildHeight() && !(Math.abs(gy - p.getY()) > 16.0)) {
                BlockState under = level.getBlockState(new BlockPos(Mth.floor(x), gy - 1, Mth.floor(z)));
                if (under.getFluidState().isEmpty() && !under.is(BlockTags.LEAVES)) {
                    for (VisionSights.Echo e : VisionSights.ECHOES) {
                        if ((e.x - x) * (e.x - x) + (e.z - z) * (e.z - z) < 36.0) {
                            return null;
                        }
                    }

                    VisionSights.Echo ex = new VisionSights.Echo();
                    ex.x = x;
                    ex.y = gy;
                    ex.z = z;
                    ex.kind = r.nextInt(3);
                    ex.phase = r.nextDouble() * 10.0;
                    ex.born = VisionSights.clock();
                    ex.side = r.nextBoolean() ? 1.0 : -1.0;
                    ex.yaw = Math.atan2(p.getZ() - z, p.getX() - x);
                    return ex;
                } else {
                    return null;
                }
            } else {
                return null;
            }
        }

        private static float[][] mesh(int kind) {
            if (MESH[kind] == null) {
                MESH[kind] = build(POSES[kind], true);
            }

            return MESH[kind];
        }

        private static float[][] plain(int kind) {
            if (PLAIN[kind] == null) {
                PLAIN[kind] = build(POSES[kind], false);
            }

            return PLAIN[kind];
        }

        private static float[][] build(double[] pose, boolean fine) {
            List<float[]> out = new ArrayList<>();

            for (int s = -1; s <= 1; s += 2) {
                tube(
                    out,
                    pose,
                    fine,
                    new double[][]{{s * 0.1, 0.97, 0.0}, {s * 0.105, 0.74, 0.01}, {s * 0.11, 0.5, 0.025}, {s * 0.105, 0.28, 0.0}, {s * 0.1, 0.08, -0.01}},
                    new double[]{0.09, 0.08, 0.062, 0.052, 0.042},
                    14
                );
                ellipsoid(out, pose, fine, s * 0.1, 0.05, 0.05, 0.05, 0.045, 0.12);
            }

            ellipsoid(out, pose, fine, 0.0, 0.98, 0.0, 0.17, 0.1, 0.11);
            ellipsoid(out, pose, fine, 0.0, 1.13, 0.005, 0.145, 0.15, 0.1);
            ellipsoid(out, pose, fine, 0.0, 1.35, 0.0, 0.19, 0.16, 0.115);

            for (int s = -1; s <= 1; s += 2) {
                ellipsoid(out, pose, fine, s * 0.19, 1.45, -0.005, 0.075, 0.06, 0.07);
            }

            for (int s = -1; s <= 1; s += 2) {
                tube(
                    out,
                    pose,
                    fine,
                    new double[][]{{s * 0.215, 1.46, 0.0}, {s * 0.235, 1.3, -0.005}, {s * 0.245, 1.16, 0.0}, {s * 0.25, 1.02, 0.025}, {s * 0.255, 0.89, 0.04}},
                    new double[]{0.058, 0.05, 0.043, 0.039, 0.032},
                    12
                );
                ellipsoid(out, pose, fine, s * 0.258, 0.81, 0.045, 0.03, 0.075, 0.048);
            }

            tube(out, pose, fine, new double[][]{{0.0, 1.5, -0.005}, {0.0, 1.58, 0.0}, {0.0, 1.63, 0.005}}, new double[]{0.058, 0.05, 0.052}, 12);
            ellipsoid(out, pose, fine, 0.0, 1.735, 0.012, 0.088, 0.118, 0.103);
            return out.toArray(new float[0][]);
        }

        private static double[] posed(double[] pose, double x, double y, double z, double nx, double ny, double nz) {
            double[] p = new double[]{x, y, z};
            double[] n = new double[]{nx, ny, nz};
            if (y > 1.55) {
                double w = Mth.clamp((y - 1.55) / 0.06, 0.0, 1.0);
                rot(p, n, 0.0, 1.58, Math.toRadians(pose[1]) * w, Math.toRadians(pose[2]) * w);
            }

            if (y > 0.95) {
                double w = Mth.clamp((y - 0.95) / 0.25, 0.0, 1.0);
                rot(p, n, 0.0, 0.98, Math.toRadians(pose[0]) * w, 0.0);
            }

            return new double[]{p[0], p[1], p[2], n[0], n[1], n[2]};
        }

        private static void rot(double[] p, double[] n, double px, double py, double fwd, double tilt) {
            double c = Math.cos(tilt);
            double s = Math.sin(tilt);
            double x = p[0] - px;
            double y = p[1] - py;
            p[0] = px + x * c - y * s;
            p[1] = py + x * s + y * c;
            double nx = n[0] * c - n[1] * s;
            double ny = n[0] * s + n[1] * c;
            n[0] = nx;
            n[1] = ny;
            c = Math.cos(fwd);
            s = Math.sin(fwd);
            y = p[1] - py;
            double zz = p[2];
            p[1] = py + y * c - zz * s;
            p[2] = y * s + zz * c;
            ny = n[1] * c - n[2] * s;
            double nz = n[1] * s + n[2] * c;
            n[1] = ny;
            n[2] = nz;
        }

        private static void vert(List<float[]> out, double[] pose, double x, double y, double z, double nx, double ny, double nz) {
            double[] v = posed(pose, x, y, z, nx, ny, nz);
            out.add(new float[]{(float)v[0], (float)v[1], (float)v[2], (float)v[3], (float)v[4], (float)v[5]});
        }

        private static void ellipsoid(List<float[]> out, double[] pose, boolean fine, double cx, double cy, double cz, double rx, double ry, double rz) {
            int lat = fine ? 12 : 7;
            int lon = fine ? 18 : 11;

            for (int i = 0; i < lat; i++) {
                double t0 = (-Math.PI / 2) + Math.PI * i / lat;
                double t1 = (-Math.PI / 2) + Math.PI * (i + 1) / lat;

                for (int j = 0; j < lon; j++) {
                    double p0 = (Math.PI * 2) * j / lon;
                    double p1 = (Math.PI * 2) * (j + 1) / lon;
                    double[][] q = new double[][]{{t0, p0}, {t1, p0}, {t1, p1}, {t0, p1}};

                    for (double[] o : q) {
                        double ex = Math.cos(o[0]) * Math.sin(o[1]);
                        double ey = Math.sin(o[0]);
                        double ez = Math.cos(o[0]) * Math.cos(o[1]);
                        vert(out, pose, cx + ex * rx, cy + ey * ry, cz + ez * rz, ex / rx, ey / ry, ez / rz);
                    }
                }
            }
        }

        private static void tube(List<float[]> out, double[] pose, boolean fine, double[][] joints, double[] radii, int all) {
            int sides = fine ? all : 8;
            int per = fine ? 6 : 3;
            int n = (joints.length - 1) * per + 1;
            Vec3[] pts = new Vec3[n];
            double[] rr = new double[n];

            for (int i = 0; i < n; i++) {
                int seg = Math.min(i / per, joints.length - 2);
                double t = (double)(i - seg * per) / per;
                double[] a = joints[seg];
                double[] b = joints[seg + 1];
                double bulge = 1.0 + 0.08 * Math.sin(t * Math.PI);
                pts[i] = new Vec3(Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]));
                rr[i] = Mth.lerp(t, radii[seg], radii[seg + 1]) * bulge;
            }

            Vec3 ax = null;
            Vec3[][] ring = new Vec3[n][sides + 1];
            Vec3[][] nor = new Vec3[n][sides + 1];

            for (int i = 0; i < n; i++) {
                Vec3 dir = pts[Math.min(i + 1, n - 1)].subtract(pts[Math.max(i - 1, 0)]).normalize();
                if (ax == null) {
                    ax = VisionDraw.across(dir);
                } else {
                    ax = ax.subtract(dir.scale(ax.dot(dir)));
                    ax = ax.lengthSqr() < 1.0E-6 ? VisionDraw.across(dir) : ax.normalize();
                }

                Vec3 bx = dir.cross(ax);

                for (int k = 0; k <= sides; k++) {
                    double ang = (Math.PI * 2) * k / sides;
                    Vec3 nn = ax.scale(Math.cos(ang)).add(bx.scale(Math.sin(ang)));
                    nor[i][k] = nn;
                    ring[i][k] = pts[i].add(nn.scale(rr[i]));
                }
            }

            for (int i = 0; i + 1 < n; i++) {
                for (int k = 0; k < sides; k++) {
                    Vec3[] q = new Vec3[]{ring[i][k], ring[i + 1][k], ring[i + 1][k + 1], ring[i][k + 1]};
                    Vec3[] m = new Vec3[]{nor[i][k], nor[i + 1][k], nor[i + 1][k + 1], nor[i][k + 1]};

                    for (int c = 0; c < 4; c++) {
                        vert(out, pose, q[c].x, q[c].y, q[c].z, m[c].x, m[c].y, m[c].z);
                    }
                }
            }

            for (int e = 0; e < 2; e++) {
                int i = e == 0 ? 0 : n - 1;
                ellipsoid(out, pose, fine, pts[i].x, pts[i].y, pts[i].z, rr[i], rr[i], rr[i]);
            }
        }

        private static double noise(double x, double y, double z) {
            double n = Math.sin(x * 23.1 + y * 7.3) * Math.sin(y * 17.9 - z * 11.7)
                + 0.6 * Math.sin(x * 41.3 - z * 29.1 + y * 5.1) * Math.sin(y * 37.7 + x * 13.3)
                + 0.35 * Math.sin(x * 83.0 + y * 61.0 + z * 47.0);
            return 0.5 + 0.5 * n / 1.95;
        }

        double across(double x, double y, double z) {
            return (this.side * x + 0.32) / 0.64 + 0.15 * (y - 1.0) + 0.38 * (noise(x, y, z) - 0.5);
        }

        static double front(double t) {
            return -0.3 + t / 3.2 * 1.65;
        }

        static double reaches(double e) {
            return (e + 0.3) / 1.65 * 3.2;
        }

        void dust(LocalPlayer p, RandomSource r, double now) {
            this.crumbleAt = now;
            Vec3 away = new Vec3(this.x - p.getX(), 0.0, this.z - p.getZ()).normalize();
            Vec3 aside = new Vec3(-away.z, 0.0, away.x).scale(r.nextBoolean() ? 1.0 : -1.0);
            this.wind = aside.scale(0.85).add(away.scale(0.4)).add(0.0, 0.4, 0.0);
            float[][] mesh = mesh(this.kind);
            int n = mesh.length / 4;
            this.quads = new double[n];
            this.pieces = new double[n][];

            for (int q = 0; q < n; q++) {
                double cx = 0.0;
                double cy = 0.0;
                double cz = 0.0;

                for (int c = 0; c < 4; c++) {
                    cx += mesh[q * 4 + c][0] / 4.0F;
                    cy += mesh[q * 4 + c][1] / 4.0F;
                    cz += mesh[q * 4 + c][2] / 4.0F;
                }

                this.quads[q] = this.across(cx, cy, cz);
                this.pieces[q] = new double[]{cx, cy, cz, 0.7 + r.nextDouble() * 0.6, r.nextDouble() * 6.28, r.nextDouble() * 6.28, 0.9 + r.nextDouble() * 0.9};
            }

            this.flakes = new double[2400][];

            for (int i = 0; i < 2400; i++) {
                int q = r.nextInt(n);
                float[] v = mesh[q * 4 + r.nextInt(4)];
                float[] w = mesh[q * 4 + r.nextInt(4)];
                double u = r.nextDouble();
                boolean heavy = r.nextInt(12) == 0;
                double size = heavy ? 0.03 + r.nextDouble() * 0.03 : 0.008 + r.nextDouble() * 0.018;
                this.flakes[i] = new double[]{
                    Mth.lerp(u, v[0], w[0]),
                    Mth.lerp(u, v[1], w[1]),
                    Mth.lerp(u, v[2], w[2]),
                    0.6 + r.nextDouble() * 0.8,
                    r.nextDouble() * 6.28,
                    r.nextDouble() * 6.28,
                    size,
                    r.nextDouble() * 6.28,
                    reaches(this.quads[q]) + r.nextDouble() * 0.25,
                    heavy ? 1.0 : 0.0,
                    1.3 + r.nextDouble() * 1.6
                };
            }

            this.smoke = new double[150][];

            for (int i = 0; i < 150; i++) {
                int q = r.nextInt(n);
                double[] pc = this.pieces[q];
                this.smoke[i] = new double[]{
                    pc[0],
                    pc[1],
                    pc[2],
                    0.5 + r.nextDouble() * 0.6,
                    r.nextDouble() * 6.28,
                    r.nextDouble() * 6.28,
                    0.35 + r.nextDouble() * 0.45,
                    r.nextDouble() * 6.28,
                    reaches(this.quads[q]) + r.nextDouble() * 0.2,
                    1.6 + r.nextDouble() * 1.2
                };
            }
        }

        private Vec3 drift(double age, double speed, double k1, double k2) {
            double go = (age * 0.12 + age * age * 0.45) * speed;
            double curl = 0.2 * age;
            return this.wind
                .scale(go)
                .add(Math.sin(age * 2.6 + k1) * curl, 0.12 * age + Math.sin(age * 3.1 + k2) * 0.06 * age, Math.cos(age * 2.2 + k1) * curl);
        }

        boolean tick(Minecraft mc, LocalPlayer p, double now, RandomSource r) {
            double dx = p.getX() - this.x;
            double dz = p.getZ() - this.z;
            double d2 = dx * dx + dz * dz;
            if (this.crumbleAt < 0.0) {
                double want = Math.atan2(dz, dx);
                this.yaw = this.yaw + Mth.wrapDegrees(Math.toDegrees(want - this.yaw)) * Math.PI / 180.0 * 0.02;
                Vec3 to = new Vec3(this.x, this.y + 1.1, this.z).subtract(p.getEyePosition());
                boolean seen = to.normalize().dot(p.getViewVector(1.0F)) > Math.cos(Math.toRadians(11.0));
                if (seen && now - this.born > 1.5 || d2 < 36.0) {
                    this.dust(p, r, now);
                }

                return d2 > 4900.0;
            } else {
                return now - this.crumbleAt > 6.6;
            }
        }

        double fogged(double now) {
            return 1.0 - VisionSights.smooth(Math.min(1.0, (now - this.born) / 5.0));
        }

        private Vec3[] frame(Vec3 cam, double now, int copy) {
            double tt = this.crumbleAt >= 0.0 ? this.crumbleAt : now;
            double sway = Math.sin(tt * 0.45 + this.phase) * 0.025 + Math.sin(tt * 1.1 + this.phase * 2.0) * 0.008;
            Vec3 f = new Vec3(Math.cos(this.yaw), 0.0, Math.sin(this.yaw));
            Vec3 rgt = new Vec3(f.z, 0.0, -f.x);
            Vec3 up = VisionDraw.UP.add(rgt.scale(sway)).add(f.scale(sway * 0.5)).normalize();
            double grow = copy == 0 ? 1.0 : 1.0 + 0.035 * copy;
            double jx = copy == 0 ? 0.0 : Math.sin(now * 1.3 + this.phase + copy * 2) * 0.035;
            double jz = copy == 0 ? 0.0 : Math.cos(now * 1.1 + this.phase + copy) * 0.035;
            Vec3 foot = new Vec3(this.x + jx, this.y - 0.05, this.z + jz).subtract(cam);
            double s = 1.06 * grow;
            return new Vec3[]{rgt.scale(s), up.scale(s), f.scale(s), foot};
        }

        void draw(PoseStack ps, BufferSource buffers, Vec3 cam, double now) {
            double f = this.crumbleAt >= 0.0 ? 0.0 : this.fogged(now);
            if (!(f >= 0.999)) {
                double t = this.crumbleAt < 0.0 ? -1.0 : now - this.crumbleAt;
                if (t < 0.0) {
                    double var10000 = -9.0;
                } else {
                    front(t);
                }

                double breathe = this.crumbleAt >= 0.0 ? 0.0 : Math.sin(now * 1.4 + this.phase) * 0.012;
                if (ViewCone.sees(this.x, this.y + 1.0, this.z, t < 0.0 ? 2.5 : 11.0)) {
                    float[][] mesh = t < 0.0 ? plain(this.kind) : mesh(this.kind);
                    double d = new Vec3(this.x, this.y + 1.0, this.z).distanceTo(cam);
                    float start = RenderSystem.getShaderFogStart();
                    float end = RenderSystem.getShaderFogEnd();
                    RenderSystem.setShaderFogStart((float)(-d * 0.1));
                    RenderSystem.setShaderFogEnd((float)(d * (6.0 - 5.1 * f)));

                    try {
                        RenderType body = RenderType.entityTranslucent(VisionSights.WHITE);
                        Pose pose = ps.last();

                        for (int k = 0; k < 3 && (!(t >= 0.0) || k <= 0); k++) {
                            VertexConsumer vc = buffers.getBuffer(body);
                            Vec3[] fr = this.frame(cam, now, k);
                            double base = k == 0 ? 0.94 : 0.2;
                            Vec3 r0 = fr[0];
                            Vec3 r1 = fr[1];
                            Vec3 r2 = fr[2];
                            Vec3 o = fr[3];

                            for (int q = 0; q < mesh.length / 4; q++) {
                                double age = t < 0.0 ? -1.0 : t - reaches(this.quads[q]);
                                double shrink = 1.0;
                                double grey = 0.0;
                                double cx = 0.0;
                                double cy = 0.0;
                                double cz = 0.0;
                                double alpha = base;
                                Vec3 off = Vec3.ZERO;
                                if (age >= 0.0) {
                                    double[] pc = this.pieces[q];
                                    double life = age / 1.5 * pc[6];
                                    if (life >= 1.0) {
                                        continue;
                                    }

                                    shrink = Math.pow(1.0 - life, 1.3);
                                    alpha = 0.1 + (base - 0.1) * Math.pow(1.0 - life, 1.2);
                                    grey = Math.min(1.0, 0.4 + life * 1.5);
                                    off = this.drift(age, pc[3], pc[4], pc[5]);
                                    cx = pc[0];
                                    cy = pc[1];
                                    cz = pc[2];
                                } else if (age > -0.35) {
                                    grey = 1.0 + age / 0.35;
                                }

                                for (int c = 0; c < 4; c++) {
                                    float[] v = mesh[q * 4 + c];
                                    double ch = v[1] > 1.2 && v[1] < 1.5 ? 1.0 + breathe : 1.0;
                                    double vx = v[0] * ch;
                                    double vy = v[1];
                                    double vz = v[2] * ch;
                                    if (age >= 0.0) {
                                        vx = cx + (vx - cx) * shrink;
                                        vy = cy + (vy - cy) * shrink;
                                        vz = cz + (vz - cz) * shrink;
                                    }

                                    float px = (float)(o.x + r0.x * vx + r1.x * vy + r2.x * vz + off.x);
                                    float py = (float)(o.y + r0.y * vx + r1.y * vy + r2.y * vz + off.y);
                                    float pz = (float)(o.z + r0.z * vx + r1.z * vy + r2.z * vz + off.z);
                                    float nx = (float)(r0.x * v[3] + r1.x * v[4] + r2.x * v[5]);
                                    float ny = (float)(r0.y * v[3] + r1.y * v[4] + r2.y * v[5]);
                                    float nz = (float)(r0.z * v[3] + r1.z * v[4] + r2.z * v[5]);
                                    int col = VisionDraw.argb(alpha, (int)(1.0 + 46.0 * grey), (int)(1.0 + 40.0 * grey), (int)(1.0 + 36.0 * grey));
                                    Vtx.put(vc, pose, px, py, pz, col, 0.5F, 0.5F, OverlayTexture.NO_OVERLAY, 15728880, nx, ny, nz);
                                }
                            }

                            buffers.endBatch();
                        }

                        if (t >= 0.0) {
                            Vec3[] fr = this.frame(cam, this.crumbleAt, 0);
                            this.smoke(ps, buffers, fr, t);
                            this.flakes(ps, buffers, fr, t);
                        }
                    } finally {
                        RenderSystem.setShaderFogStart(start);
                        RenderSystem.setShaderFogEnd(end);
                    }
                }
            }
        }

        private static void card(VertexConsumer vc, Pose pose, Vec3 at, double s, double turn, double a, int r, int g, int b) {
            if (!(a <= 0.003) && !(s <= 1.0E-4)) {
                Vec3 to = at.scale(-1.0).normalize();
                Vec3 sd = to.cross(VisionDraw.UP);
                sd = sd.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : sd.normalize();
                Vec3 upv = sd.cross(to);
                Vec3 ax = sd.scale(Math.cos(turn) * s).add(upv.scale(Math.sin(turn) * s));
                Vec3 ay = upv.scale(Math.cos(turn) * s).subtract(sd.scale(Math.sin(turn) * s));
                float fs = RenderSystem.getShaderFogStart();
                float fe = RenderSystem.getShaderFogEnd();
                float[] fc = RenderSystem.getShaderFogColor();
                double k = VisionSights.smooth(Mth.clamp((at.length() - fs) / Math.max(0.001, (double)(fe - fs)), 0.0, 1.0));
                int col = VisionDraw.argb(a, (int)Mth.lerp(k, r, fc[0] * 255.0F), (int)Mth.lerp(k, g, fc[1] * 255.0F), (int)Mth.lerp(k, b, fc[2] * 255.0F));
                Ash.vertex(vc, pose, at.subtract(ax).subtract(ay), 0.0F, 1.0F, col);
                Ash.vertex(vc, pose, at.add(ax).subtract(ay), 1.0F, 1.0F, col);
                Ash.vertex(vc, pose, at.add(ax).add(ay), 1.0F, 0.0F, col);
                Ash.vertex(vc, pose, at.subtract(ax).add(ay), 0.0F, 0.0F, col);
            }
        }

        private void flakes(PoseStack ps, BufferSource buffers, Vec3[] fr, double t) {
            RenderType type = Ash.of(VisionSights.WHITE);
            VertexConsumer vc = Late.inWorld(buffers, type);
            Pose pose = ps.last();

            for (double[] fl : this.flakes) {
                double age = t - fl[8];
                double span = fl[10];
                if (!(age < 0.0) && !(age > span)) {
                    Vec3 at = fr[3].add(fr[0].scale(fl[0])).add(fr[1].scale(fl[1])).add(fr[2].scale(fl[2]));
                    at = fl[9] > 0.0
                        ? at.add(this.wind.scale(age * age * 0.2 * fl[3])).add(0.0, -0.8 * age * age, 0.0)
                        : at.add(this.drift(age, fl[3] * 1.2, fl[4], fl[5]));
                    double life = age / span;
                    int g = (int)(8.0 + 50.0 * Math.min(1.0, life * 1.4));
                    double a = 0.85 * Math.pow(1.0 - life, 1.4) * Math.min(1.0, life / 0.05 + 0.5);
                    card(vc, pose, at, fl[6] * Math.pow(1.0 - life, 0.5), fl[7] + age * 6.0, a, g + 3, g, (int)(g * 0.92));
                }
            }

            buffers.endBatch();
        }

        private void smoke(PoseStack ps, BufferSource buffers, Vec3[] fr, double t) {
            RenderType type = Ash.of(VisionSights.SMOKE);
            VertexConsumer vc = Late.inWorld(buffers, type);
            Pose pose = ps.last();

            for (double[] pf : this.smoke) {
                double age = t - pf[8];
                double span = pf[9];
                if (!(age < 0.0) && !(age > span)) {
                    double life = age / span;
                    Vec3 at = fr[3].add(fr[0].scale(pf[0])).add(fr[1].scale(pf[1])).add(fr[2].scale(pf[2])).add(this.drift(age, pf[3], pf[4], pf[5]));
                    double s = pf[6] * (0.25 + 0.75 * Math.sqrt(life));
                    double a = 0.6 * VisionSights.smooth(Math.min(1.0, life / 0.15)) * Math.pow(1.0 - life, 1.6);
                    card(vc, pose, at, s, pf[7] + age * 0.6, a, 14, 9, 9);
                }
            }

            buffers.endBatch();
        }
    }

    static final class Ghost {
        TripodEntity body;
        double x;
        double z;
        double ground;
        double yaw;
        double born;
        double goneAt = -1.0;
        double nextShot;
        double ring = 1.0;
        static final double RING = 125.0;
        static final double KEEP_OFF = 150.0;
        int arm = -1;
        long rayAt;
        Vec3 rayFrom;
        Vec3 raySweep;
        static final double SPEED = 0.16;
        static final int STEP = 46;

        void place(ClientLevel level, LocalPlayer p, double a, double ring, RandomSource r) {
            double d = 115.0 + r.nextDouble() * 30.0;
            this.x = p.getX() + Math.cos(a) * d;
            this.z = p.getZ() + Math.sin(a) * d;
            this.ground = VisionSights.ground(level, this.x, this.z, p.getY());
            this.ring = ring;
            double across = a + ring * ((Math.PI / 2) + (r.nextDouble() - 0.5) * 0.5);
            this.yaw = Math.toDegrees(across) - 90.0;
            this.body = (TripodEntity)((EntityType)Tripode.TRIPOD.get()).create(level);
            if (this.body != null) {
                this.setHull();
                this.body.xo = this.body.getX();
                this.body.yo = this.body.getY();
                this.body.zo = this.body.getZ();
                this.face(this.yaw);
                this.body.ghostPlace();
                this.ground = this.body.getY() + 6.4 - 96.0;
            }

            this.nextShot = VisionSights.clock() + 2.0 + r.nextDouble() * 6.0;
            this.arm = -1;
            this.born = VisionSights.clock();
            this.goneAt = -1.0;
        }

        private void setHull() {
            this.body.setPos(this.x, this.ground + 96.0 - 6.4, this.z);
        }

        void face(double deg) {
            this.body.setYRot((float)deg);
            this.body.yRotO = (float)deg;
            this.body.setYBodyRot((float)deg);
            this.body.setYHeadRot((float)deg);
        }

        Vec3 forward() {
            double a = Math.toRadians(this.yaw + 90.0);
            return new Vec3(Math.cos(a), 0.0, Math.sin(a));
        }

        Vec3 hull() {
            return new Vec3(this.x, this.ground + 96.0, this.z);
        }

        double fogged(double now) {
            return this.goneAt >= 0.0
                ? VisionSights.smooth(Math.min(1.0, (now - this.goneAt) / 4.0))
                : 1.0 - VisionSights.smooth(Math.min(1.0, (now - this.born) / 4.0));
        }

        void tick(Minecraft mc, LocalPlayer p, Vec3 eye, Vec3 look, double now, RandomSource r) {
            if (this.body != null) {
                ClientLevel level = mc.level;
                double dx = this.x - p.getX();
                double dz = this.z - p.getZ();
                double rd = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
                double tx = -dz / rd * this.ring;
                double tz = dx / rd * this.ring;
                double pull = Mth.clamp((125.0 - rd) / 30.0, -1.0, 1.0);
                Vec3 way = new Vec3(tx + dx / rd * pull, 0.0, tz + dz / rd * pull).normalize();
                double pace = this.arm >= 0 ? 0.25 : 1.0;
                double sx = 0.0;
                double sz = 0.0;

                for (VisionSights.Ghost o : VisionSights.GHOSTS) {
                    if (o != this && o.body != null) {
                        double ox = this.x - o.x;
                        double oz = this.z - o.z;
                        double od = Math.sqrt(ox * ox + oz * oz);
                        if (!(od < 0.001) && !(od > 150.0)) {
                            double w = (150.0 - od) / 150.0;
                            sx += ox / od * w * 1.5;
                            sz += oz / od * w * 1.5;
                            if (-(ox * way.x + oz * way.z) > 0.0 && od < 112.5) {
                                pace *= 0.3;
                            }
                        }
                    }
                }

                way = way.add(sx, 0.0, sz).normalize();
                this.body.ghostWalk(new Vec3(this.x, 0.0, this.z).add(way.scale(30.0)), pace);
                this.x = this.body.getX();
                this.z = this.body.getZ();
                this.ground = this.body.getY() + 6.4 - 96.0;
                this.yaw = this.body.getYRot();
                long gt = level.getGameTime();
                if (this.arm < 0 && now >= this.nextShot && this.goneAt < 0.0) {
                    this.arm = r.nextInt(2);
                    this.rayAt = gt;
                    double a = Math.toRadians(this.yaw + 90.0) + (r.nextDouble() - 0.5) * 1.2;
                    double d = 55.0 + r.nextDouble() * 35.0;
                    double ax = this.x + Math.cos(a) * d;
                    double az = this.z + Math.sin(a) * d;
                    this.rayFrom = new Vec3(ax, VisionSights.ground(level, ax, az, this.ground), az);
                    double s = a + (Math.PI / 2);
                    this.raySweep = new Vec3(Math.cos(s), 0.0, Math.sin(s)).scale(r.nextBoolean() ? 1.0 : -1.0);
                }

                if (this.arm >= 0) {
                    long t = gt - this.rayAt;
                    int c = 40;
                    int fi = 90;
                    int k = 40;
                    double u = Mth.clamp((double)(t - c) / fi, 0.0, 1.0);
                    Vec3 aim = this.rayFrom.add(this.raySweep.scale((u - 0.5) * 2.0 * 11.0 * 1.6));
                    aim = new Vec3(aim.x, VisionSights.ground(level, aim.x, aim.z, aim.y), aim.z);
                    this.body.ghostRay(this.arm, (int)this.rayAt, aim);
                    if (t > c && t < c + fi) {
                        for (int i = 0; i < 3; i++) {
                            level.addAlwaysVisibleParticle(
                                ParticleTypes.FLAME, aim.x + (r.nextDouble() - 0.5) * 3.0, aim.y + 0.5, aim.z + (r.nextDouble() - 0.5) * 3.0, 0.0, 0.08, 0.0
                            );
                        }

                        if (r.nextInt(2) == 0) {
                            level.addAlwaysVisibleParticle(
                                ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                                aim.x + (r.nextDouble() - 0.5) * 3.0,
                                aim.y + 0.5,
                                aim.z + (r.nextDouble() - 0.5) * 3.0,
                                0.0,
                                0.12,
                                0.0
                            );
                        }
                    }

                    if (t > c + fi + k) {
                        this.arm = -1;
                        this.nextShot = now + 9.0 + r.nextDouble() * 12.0;
                    }
                }
            }
        }
    }
}
