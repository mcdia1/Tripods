package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.dadjo.tripode.weed.RedRootBlock;
import com.dadjo.tripode.weed.RootShape;
import com.dadjo.tripode.weed.RootSnapshot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class ClassicLight {
    static final ResourceLocation BEAM = Ids.of("tripode", "textures/entity/stalker_beam.png");
    static final ResourceLocation BLOOM = Ids.of("tripode", "textures/entity/stalker_bloom.png");
    static final float WHITE_R = 0.92F;
    static final float WHITE_G = 0.96F;
    static final float WHITE_B = 1.0F;
    private static float R = 0.92F;
    private static float G = 0.96F;
    private static float B = 1.0F;
    private static final int STEPS = 28;
    private static final int MOTES = 70;
    static double shaftScale = 1.0;
    static boolean noGlass;
    static boolean hazeOnly;
    static boolean noSpot;
    private static final double[][] HAZE_ONLY = new double[][]{{1.0, 1.0}};
    private static final double[][] HAZE_CORE = new double[][]{{1.1, 1.0}, {0.4, 1.1}};
    private static Vec3 camNow = Vec3.ZERO;
    private static final double[] RELIGHT_FAR = new double[]{0.0, 260.0, 400.0};
    private static int qualityNow;
    private static long keyNow;
    private static BeamLight.Face[][] near = new BeamLight.Face[3][256];
    private static int[] nearN = new int[3];
    private static final Vector3f UP_TURNED = new Vector3f();
    private static final Vector3f FACE_TURNED = new Vector3f();
    private static final double LIGHT_GAIN = 3.2;
    private static final int LIGHT_PASSES = 3;
    private static final RandomSource QUAD_RANDOM = RandomSource.create();
    private static final ClassicLight.RelitQuad[] NONE = new ClassicLight.RelitQuad[0];
    private static Vec3 lookNow = new Vec3(0.0, 0.0, 1.0);
    private static double viewCos2;
    private static double viewHalf;

    static void color(float r, float g, float b) {
        R = r;
        G = g;
        B = b;
    }

    private ClassicLight() {
    }

    static double power(StalkerEntity e, float pt) {
        if (!e.isAlive()) {
            return 0.0;
        } else {
            double on = e.tickCount + pt;
            double st = e.stateTime(pt);
            switch (e.state()) {
                case WRECK:
                    return 0.0;
                case KO:
                    if (st > 16.0) {
                        return 0.0;
                    }

                    double s = Math.sin(st * 3.1) * Math.sin(st * 1.3 + 0.5);
                    return s > st / 16.0 - 0.4 ? 0.9 * (1.0 - st / 16.0) : 0.02;
                case REBOOT:
                    return stutter(st, 24.0);
                default:
                    if (on < 45.0) {
                        return stutter(on, 45.0);
                    } else {
                        double p = 1.0 - 0.035 * Math.max(0.0, Math.sin(on * 1.7) * Math.sin(on * 0.37 + 2.0) * Math.sin(on * 5.3));
                        switch (e.state()) {
                            case PATROL:
                                if (Math.sin(on * 0.53 + e.getId()) * Math.sin(on * 0.071) > 0.93) {
                                    p *= 0.3;
                                }
                                break;
                            case SPOT:
                                p *= 1.15;
                                break;
                            case FLASH:
                                p *= 1.0 + 3.5 * Math.sin(Math.PI * Mth.clamp(st / 10.0, 0.0, 1.0));
                        }

                        return p;
                    }
            }
        }
    }

    private static double stutter(double t, double over) {
        if (t >= over) {
            return 1.0;
        } else {
            double s = Math.sin(t * 2.3) * Math.sin(t * 0.9 + 1.0);
            return s > (over - t) / (over * 1.33) ? 0.6 + 0.4 * t / over : 0.04;
        }
    }

    static double ambient(Entity e, float pt, Vec3 eye, boolean projected) {
        if (!projected) {
            double day = Mth.clamp(1.0 - e.level().getSkyDarken() / 11.0, 0.0, 1.0);
            return day * e.level().getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15.0;
        } else {
            double sun = e.level() instanceof ClientLevel cl ? cl.getSkyDarken(pt) : 1.0;
            double day = Mth.clamp((sun - 0.2) / 0.8, 0.0, 1.0);
            double sky = e.level().getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15.0;
            return day * sky;
        }
    }

    static void render(
        Entity e, float pt, PoseStack ps, MultiBufferSource buffers, Vec3 o, ClassicLight.Lamp[] lamps, double power, EntityRenderDispatcher dispatcher
    ) {
        if (!(power <= 0.01)) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = dispatcher.camera.getPosition();
            Vector3f lv = dispatcher.camera.getLookVector();
            Vec3 look = new Vec3(lv.x(), lv.y(), lv.z());
            double time = e.tickCount + pt;
            double amb = ambient(e, pt, lamps[0].eye, lamps[0].projected);
            double rain = e.level().getRainLevel(pt) * (e.level().canSeeSky(BlockPos.containing(lamps[0].eye)) ? 1 : 0);
            double shaft = power * (1.0 - 0.94 * amb) * (1.0 + 0.6 * rain) * shaftScale;
            double spot = power * (0.12 + 0.88 * (1.0 - amb));
            camNow = cam;
            lookNow = look;
            qualityNow = TripodeConfig.quality();
            keyNow = litKeyNow();
            double fov = Math.toRadians(((Integer)mc.options.fov().get()).intValue()) * 0.5;
            double aspect = (double)mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
            double half = Math.min(Math.toRadians(85.0), Math.atan(Math.tan(fov) * Math.sqrt(1.0 + aspect * aspect)) + Math.toRadians(8.0));
            viewCos2 = Math.cos(half) * Math.cos(half);
            viewHalf = half;
            boolean merged = lamps.length > 1 && lamps[0].projected && TripodeConfig.quality() < 2;
            double spotAll = merged ? spot * 1.6 : spot;
            long t0 = Perf.start();

            for (int k = 0; k < (merged ? 1 : lamps.length); k++) {
                gather(k, lamps[k], spotAll);
            }

            Perf.add("light.cull", t0);

            for (int k = 0; k < (merged ? 1 : lamps.length); k++) {
                if (lamps[k].projected && !noSpot) {
                    SpotLights.add(lamps[k], spotAll, R, G, B);
                }
            }

            t0 = Perf.start();
            VertexConsumer vc = Late.glow(buffers, RenderType.eyes(BEAM));

            for (ClassicLight.Lamp l : lamps) {
                beam(ps, vc, o, l, cam, shaft, time);
            }

            Perf.add("light.beam", t0);
            vc = Late.glow(buffers, RenderType.eyes(BLOOM));

            for (int kx = 0; kx < lamps.length; kx++) {
                ClassicLight.Lamp l = lamps[kx];
                t0 = Perf.start();
                if ((!merged || kx == 0) && !l.projected) {
                    pool(ps, vc, o, l, kx, spotAll);
                }

                Perf.add("light.pool", t0);
                t0 = Perf.start();
                if (cam.distanceToSqr(l.eye) < 1600.0 * l.scale * l.scale) {
                    motes(ps, vc, o, l, cam, shaft, time, e.getId());
                }

                glass(ps, vc, o, l, cam, look, power, amb, e, dispatcher);
                Perf.add("light.glass", t0);
            }
        }
    }

    private static double along(ClassicLight.Lamp l, double d) {
        double fall = 1.0 / (1.0 + d / (9.0 * l.scale));
        double end = l.lands ? 1.0 - smooth(l.len - 1.6 * l.scale, l.len, d) : 1.0 - smooth(l.len * 0.45, l.len, d);
        double start = 0.55 + 0.45 * smooth(0.0, 0.4 * l.scale, d);
        return fall * end * start;
    }

    private static void beam(PoseStack ps, VertexConsumer vc, Vec3 o, ClassicLight.Lamp l, Vec3 cam, double strength, double time) {
        if (!(strength < 0.01)) {
            ps.pushPose();
            ps.translate(-o.x, -o.y, -o.z);
            Pose pose = ps.last();
            Vec3 fallbackSide = TripodRenderer.perp(new Vec3(0.0, 1.0, 0.0), l.aim);
            double ax = l.aim.x;
            double ay = l.aim.y;
            double az = l.aim.z;
            double ex = l.eye.x;
            double ey = l.eye.y;
            double ez = l.eye.z;
            double cx = cam.x;
            double cy = cam.y;
            double cz = cam.z;
            double tcx = cx - ex;
            double tcy = cy - ey;
            double tcz = cz - ez;
            double alongC = tcx * ax + tcy * ay + tcz * az;
            double ox = tcx - ax * alongC;
            double oy = tcy - ay * alongC;
            double oz = tcz - az * alongC;
            boolean inside = alongC > 0.0 && Math.sqrt(ox * ox + oy * oy + oz * oz) < (l.mouth + alongC * l.cone) * 1.3;
            double[][] layers = hazeOnly ? HAZE_ONLY : HAZE_CORE;
            double camFar = Math.sqrt(tcx * tcx + tcy * tcy + tcz * tcz) / l.scale;
            int steps = camFar < 8.0 ? 28 : (camFar < 18.0 ? 18 : 14);

            for (double[] layer : layers) {
                boolean first = true;
                double pax = 0.0;
                double pay = 0.0;
                double paz = 0.0;
                double pbx = 0.0;
                double pby = 0.0;
                double pbz = 0.0;
                double ca = 0.0;
                double va = 0.0;

                for (int i = 0; i <= steps; i++) {
                    double d = Math.pow((double)i / steps, 1.35) * l.len;
                    double px = ex + ax * d;
                    double py = ey + ay * d;
                    double pz = ez + az * d;
                    double r = (l.mouth + d * l.cone) * layer[0];
                    double tx = cx - px;
                    double ty = cy - py;
                    double tz = cz - pz;
                    double t2 = tx * tx + ty * ty + tz * tz;
                    double sx = ay * tz - az * ty;
                    double sy = az * tx - ax * tz;
                    double sz = ax * ty - ay * tx;
                    double s2 = sx * sx + sy * sy + sz * sz;
                    if (s2 < 1.0E-8) {
                        sx = fallbackSide.x;
                        sy = fallbackSide.y;
                        sz = fallbackSide.z;
                    } else {
                        double k = 1.0 / Math.sqrt(s2);
                        sx *= k;
                        sy *= k;
                        sz *= k;
                    }

                    double sin = t2 < 1.0E-6 ? 1.0 : Math.sqrt(s2 / t2);
                    double thick = Math.min(2.6, 0.55 + 0.45 / Math.max(0.17, sin));
                    double near = inside ? smooth(0.6 * Math.sqrt(l.scale), 2.8 * Math.sqrt(l.scale), Math.sqrt(t2)) : 1.0;
                    double raw = 255.0 * strength * l.bright * layer[1] * along(l, d) * thick * near;
                    double c = l.projected ? 255.0 * (1.0 - Math.exp(-raw / (1.0 + 0.13 * l.scale) / 210.0)) : raw;
                    double v = d / (3.0 * l.scale) + time * 0.012;
                    double qax = px - sx * r;
                    double qay = py - sy * r;
                    double qaz = pz - sz * r;
                    double qbx = px + sx * r;
                    double qby = py + sy * r;
                    double qbz = pz + sz * r;
                    if (!first) {
                        quad(vc, pose, pax, pay, paz, pbx, pby, pbz, qbx, qby, qbz, qax, qay, qaz, 0.0F, va, 1.0F, v, ca, c);
                    }

                    first = false;
                    pax = qax;
                    pay = qay;
                    paz = qaz;
                    pbx = qbx;
                    pby = qby;
                    pbz = qbz;
                    ca = c;
                    va = v;
                }
            }

            ps.popPose();
        }
    }

    private static boolean mayLight(ClassicLight.Lamp l, double[] d, int o) {
        double tx = d[o + 6] - l.eye.x;
        double ty = d[o + 7] - l.eye.y;
        double tz = d[o + 8] - l.eye.z;
        double along = tx * l.aim.x + ty * l.aim.y + tz * l.aim.z;
        if (along <= 0.0) {
            return false;
        } else {
            double ox = tx - l.aim.x * along;
            double oy = ty - l.aim.y * along;
            double oz = tz - l.aim.z * along;
            double reach = (along * l.cone + l.mouth) * 1.12 + d[o + 9] + 0.1;
            return ox * ox + oy * oy + oz * oz < reach * reach;
        }
    }

    private static boolean facesLamp(ClassicLight.Lamp l, double[] d, int o) {
        return d[o + 3] * (l.eye.x - d[o]) + d[o + 4] * (l.eye.y - d[o + 1]) + d[o + 5] * (l.eye.z - d[o + 2]) > 0.0;
    }

    private static double projectedGone(Vec3 at) {
        double far = RELIGHT_FAR[qualityNow];
        if (far <= 0.0) {
            return 1.0;
        } else {
            double d2 = camNow.distanceToSqr(at);
            return d2 < far * far * 0.64 ? 0.0 : Mth.clamp((Math.sqrt(d2) - far * 0.8) / (far * 0.2), 0.0, 1.0);
        }
    }

    private static int grid(BeamLight.Face f) {
        double dx = f.x0 - camNow.x;
        double dy = f.y0 - camNow.y;
        double dz = f.z0 - camNow.z;
        double d2 = dx * dx + dy * dy + dz * dz;
        int q = qualityNow;
        double near = q == 2 ? 48.0 : (q == 1 ? 20.0 : 12.0);
        double mid = q == 2 ? 140.0 : (q == 1 ? 60.0 : 36.0);
        return d2 < near * near ? 4 : (d2 < mid * mid ? 2 : 1);
    }

    private static double spotAt(ClassicLight.Lamp l, Vec3 p, Vec3 normal) {
        return spotAt(l, p.x, p.y, p.z, normal.x, normal.y, normal.z);
    }

    private static double spotAt(ClassicLight.Lamp l, double px, double py, double pz, double nx, double ny, double nz) {
        double tx = px - l.eye.x;
        double ty = py - l.eye.y;
        double tz = pz - l.eye.z;
        double along = tx * l.aim.x + ty * l.aim.y + tz * l.aim.z;
        if (along <= 0.05) {
            return 0.0;
        } else {
            double ox = tx - l.aim.x * along;
            double oy = ty - l.aim.y * along;
            double oz = tz - l.aim.z * along;
            double off = Math.sqrt(ox * ox + oy * oy + oz * oz) / (along * l.cone + l.mouth);
            if (off >= 1.12) {
                return 0.0;
            } else {
                double edge = Mth.clamp(1.0 - off / 1.12, 0.0, 1.0);
                edge = edge * edge * (3.0 - 2.0 * edge);
                double hot = Math.exp(-off * off * 5.0);
                double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
                double facing = Math.max(0.0, -(nx * tx + ny * ty + nz * tz) / len);
                double far = along / (11.0 * l.scale);
                return (0.55 * edge + 0.45 * hot) * (0.25 + 0.75 * facing) / (1.0 + far * far);
            }
        }
    }

    private static long litKey() {
        return keyNow;
    }

    private static long litKeyNow() {
        if (TripodeConfig.quality() == 2) {
            return System.nanoTime();
        } else {
            ClientLevel level = Minecraft.getInstance().level;
            return level == null ? 0L : level.getGameTime();
        }
    }

    private static void gather(int k, ClassicLight.Lamp l, double strength) {
        if (k >= near.length) {
            near = Arrays.copyOf(near, k + 1);
            nearN = Arrays.copyOf(nearN, k + 1);
        }

        BeamLight.Face[] out = near[k];
        if (out == null) {
            out = new BeamLight.Face[256];
        }

        int n = 0;
        if (strength >= 0.01) {
            BeamLight.Face[] all = l.pool.faces();
            double[] d = l.pool.data();
            if (Perf.on) {
                Perf.count("n.allFaces", all.length);
            }

            if (all.length > 0 && mayBeSeen(l.pool.bx, l.pool.by, l.pool.bz, l.pool.br)) {
                int f = 0;

                for (int o = 0; f < all.length; o += 10) {
                    if (facesLamp(l, d, o) && seen(d[o], d[o + 1], d[o + 2]) && mayLight(l, d, o)) {
                        if (n == out.length) {
                            out = Arrays.copyOf(out, n * 2);
                        }

                        out[n++] = all[f];
                    }

                    f++;
                }
            }

            if (Perf.on) {
                Perf.count("n.nearFaces", n);
            }
        }

        for (int i = n; i < out.length && out[i] != null; i++) {
            out[i] = null;
        }

        near[k] = out;
        nearN[k] = n;
    }

    private static void lightUp(PoseStack ps, VertexConsumer vc, Vec3 o, ClassicLight.Lamp l, int lamp, double strength) {
        if (!(strength < 0.01)) {
            ps.pushPose();
            ps.translate(-o.x, -o.y, -o.z);
            Pose pose = ps.last();
            float[][] cr = new float[5][5];
            float[][] cg = new float[5][5];
            float[][] cb = new float[5][5];
            long key = litKey();
            BeamLight.Face[] all = near[lamp];
            int f = 0;

            for (int count = nearN[lamp]; f < count; f++) {
                BeamLight.Face face = all[f];
                Vec3[] c = face.corners();
                double kept = 1.0 - projectedGone(c[0]);
                if (!(kept <= 0.01)) {
                    int n = grid(face);
                    boolean fresh = face.poolKey != key || face.poolN != n || face.poolSpot == null;
                    if (fresh) {
                        if (face.poolSpot == null) {
                            face.poolSpot = new double[25];
                        }

                        face.poolKey = key;
                        face.poolN = n;
                    }

                    if (face.poolAtN != n) {
                        if (face.poolAt == null) {
                            face.poolAt = new float[75];
                        }

                        for (int i = 0; i <= n; i++) {
                            for (int j = 0; j <= n; j++) {
                                double a = (double)i / n;
                                double b = (double)j / n;
                                double w0 = (1.0 - a) * (1.0 - b);
                                double w1 = a * (1.0 - b);
                                double w2 = a * b;
                                double w3 = (1.0 - a) * b;
                                int k = (i * 5 + j) * 3;
                                face.poolAt[k] = (float)(c[0].x * w0 + c[1].x * w1 + c[2].x * w2 + c[3].x * w3);
                                face.poolAt[k + 1] = (float)(c[0].y * w0 + c[1].y * w1 + c[2].y * w2 + c[3].y * w3);
                                face.poolAt[k + 2] = (float)(c[0].z * w0 + c[1].z * w1 + c[2].z * w2 + c[3].z * w3);
                            }
                        }

                        face.poolAtN = n;
                    }

                    Vec3 nrm = face.normal();
                    float[] at = face.poolAt;
                    boolean any = false;

                    for (int i = 0; i <= n; i++) {
                        for (int j = 0; j <= n; j++) {
                            int k = (i * 5 + j) * 3;
                            if (fresh) {
                                face.poolSpot[i * 5 + j] = spotAt(l, at[k], at[k + 1], at[k + 2], nrm.x, nrm.y, nrm.z);
                            }

                            double a = Mth.clamp(strength * l.bright * 1.7 * face.poolSpot[i * 5 + j], 0.0, 1.0) * kept;
                            cr[i][j] = (float)(Math.pow(1.0 + 3.2 * a * R, 0.3333333333333333) - 1.0);
                            cg[i][j] = (float)(Math.pow(1.0 + 3.2 * a * G, 0.3333333333333333) - 1.0);
                            cb[i][j] = (float)(Math.pow(1.0 + 3.2 * a * B, 0.3333333333333333) - 1.0);
                            any |= a > 0.005;
                        }
                    }

                    if (any) {
                        float sx = (float)(-nrm.x * 0.03);
                        float sy = (float)(-nrm.y * 0.03);
                        float sz = (float)(-nrm.z * 0.03);

                        for (int pass = 0; pass < 3; pass++) {
                            for (int i = 0; i < n; i++) {
                                for (int j = 0; j < n; j++) {
                                    if (!(Math.max(cr[i][j], cb[i][j]) < 0.002F)
                                        || !(Math.max(cr[i + 1][j], cb[i + 1][j]) < 0.002F)
                                        || !(Math.max(cr[i + 1][j + 1], cb[i + 1][j + 1]) < 0.002F)
                                        || !(Math.max(cr[i][j + 1], cb[i][j + 1]) < 0.002F)) {
                                        lightCorner(vc, pose, at, i, j, cr, cg, cb, sx, sy, sz);
                                        lightCorner(vc, pose, at, i + 1, j, cr, cg, cb, sx, sy, sz);
                                        lightCorner(vc, pose, at, i + 1, j + 1, cr, cg, cb, sx, sy, sz);
                                        lightCorner(vc, pose, at, i, j + 1, cr, cg, cb, sx, sy, sz);
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ps.popPose();
        }
    }

    private static void lightCorner(
        VertexConsumer vc, Pose pose, float[] at, int i, int j, float[][] cr, float[][] cg, float[][] cb, float sx, float sy, float sz
    ) {
        int k = (i * 5 + j) * 3;
        GroundLight.vertex(vc, pose, at[k] + sx, at[k + 1] + sy, at[k + 2] + sz, cr[i][j], cg[i][j], cb[i][j]);
    }

    private static void pool(PoseStack ps, VertexConsumer vc, Vec3 o, ClassicLight.Lamp l, int lamp, double strength) {
        if (!(strength < 0.01)) {
            BeamLight.Face[] all = near[lamp];
            int count = nearN[lamp];
            ps.pushPose();
            ps.translate(-o.x, -o.y, -o.z);
            Pose pose = ps.last();
            Vector3f up = Vtx.turned(pose, 0.0F, 1.0F, 0.0F, UP_TURNED);
            double[][] lit = new double[5][5];
            long key = litKey();

            for (int f = 0; f < count; f++) {
                BeamLight.Face face = all[f];
                Vec3[] c = face.corners();
                int n = grid(face);
                boolean fresh = face.poolKey != key || face.poolN != n || face.poolSpot == null;
                if (fresh) {
                    if (face.poolSpot == null || face.poolSpot.length < (n + 1) * (n + 1)) {
                        face.poolSpot = new double[25];
                    }

                    face.poolKey = key;
                    face.poolN = n;
                }

                Vec3 nrm = face.normal();
                double bloom = l.projected ? 45.0 + 70.0 * projectedGone(c[0]) : 150.0;
                if (face.poolAtN != n) {
                    if (face.poolAt == null) {
                        face.poolAt = new float[75];
                    }

                    for (int i = 0; i <= n; i++) {
                        for (int j = 0; j <= n; j++) {
                            double a = (double)i / n;
                            double b = (double)j / n;
                            double w0 = (1.0 - a) * (1.0 - b);
                            double w1 = a * (1.0 - b);
                            double w2 = a * b;
                            double w3 = (1.0 - a) * b;
                            int k = (i * 5 + j) * 3;
                            face.poolAt[k] = (float)(c[0].x * w0 + c[1].x * w1 + c[2].x * w2 + c[3].x * w3);
                            face.poolAt[k + 1] = (float)(c[0].y * w0 + c[1].y * w1 + c[2].y * w2 + c[3].y * w3);
                            face.poolAt[k + 2] = (float)(c[0].z * w0 + c[1].z * w1 + c[2].z * w2 + c[3].z * w3);
                        }
                    }

                    face.poolAtN = n;
                }

                float[] at = face.poolAt;
                boolean any = false;

                for (int i = 0; i <= n; i++) {
                    for (int j = 0; j <= n; j++) {
                        int k = (i * 5 + j) * 3;
                        if (fresh) {
                            face.poolSpot[i * 5 + j] = spotAt(l, at[k], at[k + 1], at[k + 2], nrm.x, nrm.y, nrm.z);
                        }

                        lit[i][j] = bloom * strength * l.bright * face.poolSpot[i * 5 + j];
                        any |= lit[i][j] > 1.0;
                    }
                }

                if (any) {
                    for (int i = 0; i < n; i++) {
                        for (int j = 0; j < n; j++) {
                            if (!(lit[i][j] < 1.0) || !(lit[i + 1][j] < 1.0) || !(lit[i + 1][j + 1] < 1.0) || !(lit[i][j + 1] < 1.0)) {
                                vertex(vc, pose, up, at, i, j, lit[i][j]);
                                vertex(vc, pose, up, at, i + 1, j, lit[i + 1][j]);
                                vertex(vc, pose, up, at, i + 1, j + 1, lit[i + 1][j + 1]);
                                vertex(vc, pose, up, at, i, j + 1, lit[i][j + 1]);
                            }
                        }
                    }
                }
            }

            ps.popPose();
        }
    }

    static ClassicLight.RelitQuad[] quadsOf(BeamLight.Face face, Level level) {
        if (face.relit instanceof ClassicLight.RelitQuad[] q) {
            return q;
        } else {
            Minecraft mc = Minecraft.getInstance();
            BlockPos pos = face.pos();
            BlockState state = level.getBlockState(pos);
            ClassicLight.RelitQuad[] out = NONE;
            if (!state.isAir()) {
                BakedModel model = mc.getBlockRenderer().getBlockModel(state);
                QUAD_RANDOM.setSeed(42L);
                List<BakedQuad> quads = model.getQuads(state, face.side(), QUAD_RANDOM);
                out = new ClassicLight.RelitQuad[quads.size()];

                for (int qi = 0; qi < quads.size(); qi++) {
                    BakedQuad quad = quads.get(qi);
                    int[] v = quad.getVertices();
                    int stride = v.length / 4;
                    Vec3[] p = new Vec3[4];
                    float[] us = new float[4];
                    float[] vs = new float[4];

                    for (int k = 0; k < 4; k++) {
                        p[k] = new Vec3(
                            pos.getX() + Float.intBitsToFloat(v[k * stride]),
                            pos.getY() + Float.intBitsToFloat(v[k * stride + 1]),
                            pos.getZ() + Float.intBitsToFloat(v[k * stride + 2])
                        );
                        us[k] = Float.intBitsToFloat(v[k * stride + 4]);
                        vs[k] = Float.intBitsToFloat(v[k * stride + 5]);
                    }

                    int tint = quad.isTinted() ? mc.getBlockColors().getColor(state, level, pos, quad.getTintIndex()) : -1;
                    float tr = tint == -1 ? 1.0F : (tint >> 16 & 0xFF) / 255.0F;
                    float tg = tint == -1 ? 1.0F : (tint >> 8 & 0xFF) / 255.0F;
                    float tb = tint == -1 ? 1.0F : (tint & 0xFF) / 255.0F;
                    out[qi] = new ClassicLight.RelitQuad(p, us, vs, (int)(tr * 255.0F * R), (int)(tg * 255.0F * G), (int)(tb * 255.0F * B));
                }
            }

            face.underRoot = 0;
            if (face.side() == Direction.UP) {
                List<ClassicLight.RelitQuad> stain = new ArrayList<>();

                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos rp = pos.offset(dx, 1, dz);
                        BlockState rs = level.getBlockState(rp);
                        if (rs.getBlock() instanceof RedRootBlock) {
                            face.underRoot = 1;
                            RootSnapshot snap = RootSnapshot.of(level, rp, 0);
                            TextureAtlasSprite sprite = mc.getModelManager()
                                .getAtlas(InventoryMenu.BLOCK_ATLAS)
                                .getSprite(Ids.of("tripode", RootSnapshot.dry(rs) ? "block/racine_tache_seche" : "block/racine_tache"));

                            for (float[] q : RootShape.stain(snap, rp)) {
                                Vec3[] p = new Vec3[4];
                                float[] us = new float[4];
                                float[] vs = new float[4];
                                double cx = 0.0;
                                double cz = 0.0;

                                for (int k = 0; k < 4; k++) {
                                    int o8 = k * 8;
                                    p[k] = new Vec3(rp.getX() + q[o8], rp.getY() + q[o8 + 1], rp.getZ() + q[o8 + 2]);
                                    us[k] = sprite.getU(q[o8 + 3]);
                                    vs[k] = sprite.getV(q[o8 + 4]);
                                    cx += p[k].x / 4.0;
                                    cz += p[k].z / 4.0;
                                }

                                if (Math.floor(cx) == pos.getX() && Math.floor(cz) == pos.getZ()) {
                                    ClassicLight.RelitQuad rq = new ClassicLight.RelitQuad(p, us, vs, (int)(255.0F * R), (int)(255.0F * G), (int)(255.0F * B));
                                    rq.stain = true;
                                    stain.add(rq);
                                }
                            }
                        }
                    }
                }

                if (!stain.isEmpty()) {
                    ClassicLight.RelitQuad[] both = Arrays.copyOf(out, out.length + stain.size());

                    for (int k = 0; k < stain.size(); k++) {
                        both[out.length + k] = stain.get(k);
                    }

                    out = both;
                }
            }

            face.relit = out;
            return out;
        }
    }

    private static void relight(PoseStack ps, VertexConsumer vc, Vec3 o, ClassicLight.Lamp l, int lamp, double strength, Level level, boolean stains) {
        if (!(strength < 0.01)) {
            ps.pushPose();
            ps.translate(-o.x, -o.y, -o.z);
            Pose pose = ps.last();
            double[][] a = new double[5][5];
            float[][] ax = new float[5][5];
            float[][] ay = new float[5][5];
            float[][] az = new float[5][5];
            float[][] gu = new float[5][5];
            float[][] gv = new float[5][5];
            long key = litKey();
            BeamLight.Face[] all = near[lamp];
            int f = 0;

            for (int count = nearN[lamp]; f < count; f++) {
                BeamLight.Face face = all[f];
                double kept = 1.0 - projectedGone(face.corners()[0]);
                if (!(kept <= 0.01)) {
                    ClassicLight.RelitQuad[] quads = quadsOf(face, level);
                    if (quads.length != 0 && (!stains || face.underRoot == 1)) {
                        int n = grid(face);
                        Vec3 nrm = face.normal();
                        Vector3f fn = Vtx.turned(pose, (float)nrm.x, (float)nrm.y, (float)nrm.z, FACE_TURNED);
                        double lift = 0.004 + 4.0E-4 * Math.sqrt(l.eye.distanceToSqr(face.corners()[0]));
                        if (face.underRoot == 1 && !stains) {
                            lift = Math.min(lift, 0.009000000000000001);
                        }

                        double lx = nrm.x * lift;
                        double ly = nrm.y * lift;
                        double lz = nrm.z * lift;

                        for (ClassicLight.RelitQuad quad : quads) {
                            if (quad.stain == stains) {
                                boolean fresh = quad.key != key || quad.n != n;
                                quad.key = key;
                                quad.n = n;
                                if (quad.gridN != n) {
                                    for (int i = 0; i <= n; i++) {
                                        for (int j = 0; j <= n; j++) {
                                            double fu = (double)i / n;
                                            double fv = (double)j / n;
                                            double w0 = (1.0 - fu) * (1.0 - fv);
                                            double w1 = fu * (1.0 - fv);
                                            double w2 = fu * fv;
                                            double w3 = (1.0 - fu) * fv;
                                            Vec3[] p = quad.p;
                                            int k = i * 5 + j;
                                            quad.gx[k] = (float)(p[0].x * w0 + p[1].x * w1 + p[2].x * w2 + p[3].x * w3);
                                            quad.gy[k] = (float)(p[0].y * w0 + p[1].y * w1 + p[2].y * w2 + p[3].y * w3);
                                            quad.gz[k] = (float)(p[0].z * w0 + p[1].z * w1 + p[2].z * w2 + p[3].z * w3);
                                            quad.gu[k] = (float)bilerp(quad.us, fu, fv);
                                            quad.gv[k] = (float)bilerp(quad.vs, fu, fv);
                                        }
                                    }

                                    quad.gridN = n;
                                }

                                boolean any = false;

                                for (int i = 0; i <= n; i++) {
                                    for (int j = 0; j <= n; j++) {
                                        int k = i * 5 + j;
                                        double qx = quad.gx[k];
                                        double qy = quad.gy[k];
                                        double qz = quad.gz[k];
                                        ax[i][j] = (float)(qx + lx);
                                        ay[i][j] = (float)(qy + ly);
                                        az[i][j] = (float)(qz + lz);
                                        gu[i][j] = quad.gu[k];
                                        gv[i][j] = quad.gv[k];
                                        if (fresh) {
                                            quad.spot[i * 5 + j] = spotAt(l, qx, qy, qz, nrm.x, nrm.y, nrm.z);
                                        }

                                        a[i][j] = Mth.clamp(strength * l.bright * 1.7 * quad.spot[i * 5 + j], 0.0, 0.93) * kept;
                                        any |= a[i][j] > 0.01;
                                    }
                                }

                                if (any) {
                                    for (int i = 0; i < n; i++) {
                                        for (int j = 0; j < n; j++) {
                                            if (!(a[i][j] < 0.01) || !(a[i + 1][j] < 0.01) || !(a[i + 1][j + 1] < 0.01) || !(a[i][j + 1] < 0.01)) {
                                                relitVertex(vc, pose, ax, ay, az, i, j, gu, gv, quad, a, fn);
                                                relitVertex(vc, pose, ax, ay, az, i + 1, j, gu, gv, quad, a, fn);
                                                relitVertex(vc, pose, ax, ay, az, i + 1, j + 1, gu, gv, quad, a, fn);
                                                relitVertex(vc, pose, ax, ay, az, i, j + 1, gu, gv, quad, a, fn);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ps.popPose();
        }
    }

    private static void relitVertex(
        VertexConsumer vc,
        Pose pose,
        float[][] ax,
        float[][] ay,
        float[][] az,
        int i,
        int j,
        float[][] gu,
        float[][] gv,
        ClassicLight.RelitQuad quad,
        double[][] a,
        Vector3f n
    ) {
        Vtx.putTurned(
            vc,
            pose,
            ax[i][j],
            ay[i][j],
            az[i][j],
            (int)(a[i][j] * 255.0) << 24 | quad.r << 16 | quad.g << 8 | quad.b,
            gu[i][j],
            gv[i][j],
            OverlayTexture.NO_OVERLAY,
            15728880,
            n
        );
    }

    private static boolean seen(double x, double y, double z) {
        double dx = x - camNow.x;
        double dy = y - camNow.y;
        double dz = z - camNow.z;
        double d2 = dx * dx + dy * dy + dz * dz;
        if (d2 < 36.0) {
            return true;
        } else {
            double along = dx * lookNow.x + dy * lookNow.y + dz * lookNow.z;
            return along > 0.0 && along * along > d2 * viewCos2;
        }
    }

    private static boolean mayBeSeen(double x, double y, double z, double r) {
        double dx = x - camNow.x;
        double dy = y - camNow.y;
        double dz = z - camNow.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist - r < 6.5) {
            return true;
        } else {
            double cos = Mth.clamp((dx * lookNow.x + dy * lookNow.y + dz * lookNow.z) / dist, -1.0, 1.0);
            return Math.acos(cos) - Math.asin(r / dist) < viewHalf + 0.02;
        }
    }

    private static Vec3 bilerp(Vec3[] p, double s, double t) {
        return p[0].scale((1.0 - s) * (1.0 - t)).add(p[1].scale(s * (1.0 - t))).add(p[2].scale(s * t)).add(p[3].scale((1.0 - s) * t));
    }

    private static double bilerp(float[] p, double s, double t) {
        return p[0] * (1.0 - s) * (1.0 - t) + p[1] * s * (1.0 - t) + p[2] * s * t + p[3] * (1.0 - s) * t;
    }

    private static double hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) >>> 0 & 2147483647) / 2.147483647E9;
    }

    private static void motes(PoseStack ps, VertexConsumer vc, Vec3 o, ClassicLight.Lamp l, Vec3 cam, double strength, double time, int seed) {
        if (!(strength < 0.03)) {
            Vec3 u = TripodRenderer.perp(new Vec3(0.0, 1.0, 0.0), l.aim);
            Vec3 v = l.aim.cross(u);
            double reach = Math.min(l.len, 14.0 * l.scale);
            Quaternionf q = LampFlare.toCamera(Minecraft.getInstance().getEntityRenderDispatcher());

            for (int j = 0; j < 70; j++) {
                double h1 = hash(seed, j * 4);
                double h2 = hash(seed, j * 4 + 1);
                double h3 = hash(seed, j * 4 + 2);
                double h4 = hash(seed, j * 4 + 3);
                double t = (h1 + time * 0.0016 * (0.4 + h2)) % 1.0;
                double d = 0.3 + t * (reach - 0.3);
                double r = (l.mouth + d * l.cone) * Math.sqrt(h4) * 0.95;
                double a = h3 * Math.PI * 2.0 + time * 0.006 * (h2 - 0.5);
                Vec3 p = l.eye
                    .add(l.aim.scale(d))
                    .add(u.scale(Math.cos(a) * r))
                    .add(v.scale(Math.sin(a) * r))
                    .add(0.0, 0.06 * l.scale * Math.sin(time * 0.05 + j * 1.3), 0.0);
                double inCone = 1.0 - h4;
                double toward = Math.max(0.0, l.aim.dot(cam.subtract(p).normalize()));
                double scatter = 0.3 + 0.7 * toward * toward;
                double twinkle = 0.55 + 0.45 * Math.sin(time * (0.2 + h2 * 0.3) + j * 7.1);
                double fadeIn = Math.min(1.0, Math.min(t * 8.0, (1.0 - t) * 8.0));
                double c = 255.0 * strength * l.bright * along(l, d) * inCone * scatter * twinkle * fadeIn * 1.4;
                if (!(c < 3.0)) {
                    float size = (float)((0.014 + 0.014 * h2) * Math.sqrt(l.scale));
                    ps.pushPose();
                    ps.translate(p.x - o.x, p.y - o.y, p.z - o.z);
                    ps.mulPose(q);
                    ps.scale(size, size, size);
                    square(vc, ps.last(), c);
                    ps.popPose();
                }
            }
        }
    }

    private static void glass(
        PoseStack ps,
        VertexConsumer vc,
        Vec3 o,
        ClassicLight.Lamp l,
        Vec3 cam,
        Vec3 look,
        double power,
        double amb,
        Entity e,
        EntityRenderDispatcher dispatcher
    ) {
        if (!noGlass && e != PilotClient.piloted()) {
            Vec3 toCam = cam.subtract(l.eye);
            double dist = toCam.length();
            if (!(dist < 0.3)) {
                Vec3 dir = toCam.scale(1.0 / dist);
                double cos = l.aim.dot(dir);
                if (!(cos <= 0.0)) {
                    double angle = Math.acos(Mth.clamp(cos, -1.0, 1.0));
                    double cone = Math.atan(l.cone);
                    double inBeam = Math.exp(-Math.pow(angle / (cone * 1.3), 2.0));
                    double surge = Math.max(0.0, power - 1.2) / 3.3;
                    inBeam = Math.max(inBeam, surge * cos * cos);
                    double side = Math.sqrt(cos) * 0.18;
                    double c = 255.0 * power * Math.min(1.0, side + 0.9 * inBeam);
                    double size = (0.16 * l.scale + inBeam * (0.55 * l.scale + dist * 0.06)) * (1.0 + 0.6 * surge);
                    Vec3 at = l.eye.add(dir.scale(Math.min(0.35 * l.scale, dist * 0.5)));
                    Quaternionf q = LampFlare.toCamera(dispatcher);
                    ps.pushPose();
                    ps.translate(at.x - o.x, at.y - o.y, at.z - o.z);
                    ps.mulPose(q);
                    ps.scale((float)size, (float)size, (float)size);
                    square(vc, ps.last(), c);
                    ps.popPose();
                    if (inBeam > 0.04) {
                        ps.pushPose();
                        ps.translate(at.x - o.x, at.y - o.y, at.z - o.z);
                        ps.mulPose(q);
                        ps.scale((float)(size * 2.3), (float)(size * 0.045), 1.0F);
                        square(vc, ps.last(), 170.0 * power * inBeam * inBeam);
                        ps.popPose();
                    }

                    if (inBeam > 0.02 && e.level().clip(new ClipContext(l.eye, cam, Block.VISUAL, Fluid.NONE, e)).getType() != Type.BLOCK) {
                        double facing = Math.max(0.0, look.dot(dir.scale(-1.0)));
                        double wash = B < 0.5 * R ? 0.25 - 0.21 * amb : 0.25;
                        double glare = power
                            * inBeam
                            * (wash + (1.0 - wash) * Math.pow(facing, 6.0))
                            / (1.0 + dist / (28.0 * l.scale))
                            * (0.5 + 0.5 * (1.0 - amb));
                        Glare.report(Math.min(1.0, glare), R, G, B);
                    }
                }
            }
        }
    }

    private static void vertex(VertexConsumer vc, Pose pose, Vector3f up, float[] at, int i, int j, double c) {
        int k = (i * 5 + j) * 3;
        int g = (int)Mth.clamp(c, 0.0, 255.0);
        Vtx.putTurned(
            vc,
            pose,
            at[k],
            at[k + 1],
            at[k + 2],
            0xFF000000 | (int)(g * R) << 16 | (int)(g * G) << 8 | (int)(g * B),
            0.5F,
            0.5F,
            OverlayTexture.NO_OVERLAY,
            15728880,
            up
        );
    }

    private static void vertex(VertexConsumer vc, Pose pose, Vec3 p, float u, float v, double c) {
        int k = (int)Mth.clamp(c, 0.0, 255.0);
        Vtx.put(
            vc,
            pose,
            (float)p.x,
            (float)p.y,
            (float)p.z,
            0xFF000000 | (int)(k * R) << 16 | (int)(k * G) << 8 | (int)(k * B),
            u,
            v,
            OverlayTexture.NO_OVERLAY,
            15728880,
            0.0F,
            1.0F,
            0.0F
        );
    }

    private static void quad(
        VertexConsumer vc,
        Pose pose,
        double ax,
        double ay,
        double az,
        double bx,
        double by,
        double bz,
        double cx,
        double cy,
        double cz,
        double dx,
        double dy,
        double dz,
        float u0,
        double v0,
        float u1,
        double v1,
        double c0,
        double c1
    ) {
        if (!(c0 < 0.5) || !(c1 < 0.5)) {
            vertex(vc, pose, dx, dy, dz, u0, (float)v1, c1);
            vertex(vc, pose, cx, cy, cz, u1, (float)v1, c1);
            vertex(vc, pose, bx, by, bz, u1, (float)v0, c0);
            vertex(vc, pose, ax, ay, az, u0, (float)v0, c0);
            vertex(vc, pose, ax, ay, az, u0, (float)v0, c0);
            vertex(vc, pose, bx, by, bz, u1, (float)v0, c0);
            vertex(vc, pose, cx, cy, cz, u1, (float)v1, c1);
            vertex(vc, pose, dx, dy, dz, u0, (float)v1, c1);
        }
    }

    private static void vertex(VertexConsumer vc, Pose pose, double x, double y, double z, float u, float v, double c) {
        int k = (int)Mth.clamp(c, 0.0, 255.0);
        Vtx.put(
            vc,
            pose,
            (float)x,
            (float)y,
            (float)z,
            0xFF000000 | (int)(k * R) << 16 | (int)(k * G) << 8 | (int)(k * B),
            u,
            v,
            OverlayTexture.NO_OVERLAY,
            15728880,
            0.0F,
            1.0F,
            0.0F
        );
    }

    private static void square(VertexConsumer vc, Pose pose, double c) {
        vertex(vc, pose, new Vec3(-1.0, -1.0, 0.0), 0.0F, 1.0F, c);
        vertex(vc, pose, new Vec3(1.0, -1.0, 0.0), 1.0F, 1.0F, c);
        vertex(vc, pose, new Vec3(1.0, 1.0, 0.0), 1.0F, 0.0F, c);
        vertex(vc, pose, new Vec3(-1.0, 1.0, 0.0), 0.0F, 0.0F, c);
    }

    private static double smooth(double a, double b, double x) {
        double t = Mth.clamp((x - a) / (b - a), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    record Lamp(Vec3 eye, Vec3 aim, double len, boolean lands, BeamLight pool, double cone, double mouth, double bright, double scale, boolean projected) {
        Lamp(Vec3 eye, Vec3 aim, double len, boolean lands, BeamLight pool) {
            this(eye, aim, len, lands, pool, 0.2, 0.09375, 1.0, 1.0, false);
        }
    }

    static final class RelitQuad {
        final Vec3[] p;
        final float[] us;
        final float[] vs;
        final int r;
        final int g;
        final int b;
        boolean stain;
        final double[] spot = new double[25];
        long key = Long.MIN_VALUE;
        int n;
        final float[] gx = new float[25];
        final float[] gy = new float[25];
        final float[] gz = new float[25];
        final float[] gu = new float[25];
        final float[] gv = new float[25];
        int gridN = -1;

        RelitQuad(Vec3[] p, float[] us, float[] vs, int r, int g, int b) {
            this.p = p;
            this.us = us;
            this.vs = vs;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }
}
