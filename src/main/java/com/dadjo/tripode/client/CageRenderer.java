package com.dadjo.tripode.client;

import com.dadjo.tripode.anim.TripodRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

public final class CageRenderer {
    private static final int RIBS = 16;
    private static final int RIB_STEPS = 6;
    private static final int BAND_STEPS = 16;
    private static final int COLLAR_STEPS = 12;
    private static final int FLOOR_SIDES = 16;
    private static final float U0 = 0.05F;
    private static final float V0 = 0.6F;
    private static final float U1 = 0.11F;
    private static final float V1 = 0.66F;
    private static final float SHEET_U = 0.50390625F;
    private static final float SHEET_V = 0.00390625F;
    private static final float A_BLOCK = 0.020751953F;
    private static final double HALF = 3.25;
    private static final double FOOT = -3.75;
    private static final double TOP = 3.35;
    private static final double WIDE = 4.5360000000000005;
    private static final double ELONG = 1.2;
    private static final double COLLAR = 1.4280000000000002;
    private static final double[] PROFILE_T = new double[]{0.0, 0.1, 0.3, 0.55, 0.75, 0.9, 1.0};
    private static final double[] PROFILE_R = new double[]{0.74, 0.9, 1.0, 0.93, 0.72, 0.47, 0.3148148148148148};
    private static final double TWIST = 0.38;
    private static MeshModel.Part whole;
    private static final MeshModel.Part[] RIB = new MeshModel.Part[16];
    private static MeshModel.Part rest;

    private CageRenderer() {
    }

    public static void draw(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r, int light, int broken) {
        if (whole == null) {
            build();
        }

        Vec3 c = r.hull.add(r.left.scale(14.0)).add(r.up.scale(9.65)).add(r.fwd.scale(-10.0));
        if (ViewCone.sees(c.x, c.y, c.z, 11.443200000000001)) {
            ps.pushPose();
            TripodRenderer.place(ps, o, c, r.left, r.up, r.fwd);
            Pose pose = ps.last();
            LinkBuffers.begin(RenderType.entityCutoutNoCull(TripodRenderer.TEXTURE));
            if (broken == 0) {
                part(whole, pose, vc, light);
            } else {
                part(rest, pose, vc, light);

                for (int b = 0; b < 16; b++) {
                    if ((broken & 1 << b) == 0) {
                        part(RIB[b], pose, vc, light);
                    }
                }
            }

            LinkBuffers.end();
            ps.popPose();
        }
    }

    private static void part(MeshModel.Part p, Pose pose, VertexConsumer vc, int light) {
        if (!LinkBuffers.draw(p, 1.0F, 1.0F, 1.0F, pose, light, OverlayTexture.NO_OVERLAY, true)) {
            p.drawShaded(pose, vc, light, OverlayTexture.NO_OVERLAY);
        }
    }

    static double radius(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int k = 0;

        while (k + 2 < PROFILE_T.length && t > PROFILE_T[k + 1]) {
            k++;
        }

        double f = (t - PROFILE_T[k]) / (PROFILE_T[k + 1] - PROFILE_T[k]);
        f = f * f * (3.0 - 2.0 * f);
        return 4.5360000000000005 * (PROFILE_R[k] + (PROFILE_R[k + 1] - PROFILE_R[k]) * f);
    }

    static double height(double t) {
        return -3.75 + t * 7.1;
    }

    static double along(double y) {
        return (y - -3.75) / 7.1;
    }

    private static Vec3 round(double a, double rr, double y) {
        return new Vec3(Math.cos(a) * rr, y, Math.sin(a) * rr * 1.2);
    }

    private static double ribAngle(int b, double t) {
        return b * Math.PI * 2.0 / 16.0 + 0.38 * (t - 0.45);
    }

    private static Vec3 wall(double a, double t) {
        return round(a, radius(t), height(t));
    }

    private static void build() {
        CageRenderer.Mesh all = new CageRenderer.Mesh();
        CageRenderer.Mesh others = new CageRenderer.Mesh();

        for (int b = 0; b < 16; b++) {
            CageRenderer.Mesh one = new CageRenderer.Mesh();
            Vec3[] pts = new Vec3[7];
            double[] w = new double[7];

            for (int k = 0; k <= 6; k++) {
                double t = k / 6.0;
                pts[k] = wall(ribAngle(b, t), t);
                w[k] = 0.16 + 0.24 * Math.sin(Math.PI * (0.1 + 0.85 * Math.pow(t, 0.8)));
            }

            one.tube(pts, w, 4, false);
            double tt = 0.33;
            double a = ribAngle(b, tt);
            Vec3 at = wall(a, tt);
            Vec3 out = round(a, 1.0, 0.0).normalize();
            one.tube(new Vec3[]{at.subtract(out.scale(0.1)), at.add(out.scale(1.05)).add(0.0, -0.45, 0.0)}, new double[]{0.32, 0.02}, 4, false);
            all.add(one);
            RIB[b] = one.part();
        }

        CageRenderer.Mesh rest = new CageRenderer.Mesh();
        double[][] bands = new double[][]{{0.42, 0.35, 0.0}, {0.74, 0.25, 1.3}};

        for (double[] band : bands) {
            Vec3[] pts = new Vec3[17];
            double[] w = new double[17];

            for (int k = 0; k <= 16; k++) {
                double a = k * Math.PI * 2.0 / 16.0;
                double y = height(band[0]) + band[1] * Math.sin(3.0 * a + band[2]);
                pts[k] = round(a, radius(along(y)) + 0.05, y);
                w[k] = 0.2 + 0.06 * Math.sin(5.0 * a + band[2]);
            }

            rest.tube(pts, w, 4, false);
        }

        double fr = radius(along(-3.25)) - 0.12;
        rest.disc(new Vec3(0.0, -3.25, 0.0), fr, 0.3, 16, 1.2);
        Vec3[] col = new Vec3[13];
        double[] cw = new double[13];

        for (int k = 0; k <= 12; k++) {
            double a = k * Math.PI * 2.0 / 12.0;
            col[k] = round(a, 1.4280000000000002, 3.35);
            cw[k] = 0.42;
        }

        rest.tube(col, cw, 4, false);
        double into = 5.25;

        for (int s = 0; s < 3; s++) {
            double a = s * Math.PI * 2.0 / 3.0 + 0.5;
            Vec3[] pts = new Vec3[5];
            double[] w = new double[5];

            for (int k = 0; k < 5; k++) {
                double f = k / 4.0;
                double rr = 1.4280000000000002 * (1.0 - f) + 2.94 * f + 0.9 * Math.sin(Math.PI * f);
                pts[k] = round(a, rr, 3.35 + f * (into - 3.35));
                w[k] = 0.5 - 0.2 * f;
            }

            rest.tube(pts, w, 4, true);
        }

        rest.tube(new Vec3[]{new Vec3(0.0, 2.95, 0.0), new Vec3(0.0, (3.35 + into) / 2.0, 0.0), new Vec3(0.0, into, 0.0)}, new double[]{1.0, 0.7, 0.9}, 6, true);
        all.add(rest);
        others.add(rest);
        CageRenderer.rest = others.part();
        whole = all.part();
        LogUtils.getLogger().debug("Tripode: the cage built, {} faces", whole.quads.length / 4);
    }

    private static final class Mesh {
        final List<float[]> verts = new ArrayList<>();

        void add(CageRenderer.Mesh m) {
            this.verts.addAll(m.verts);
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 from) {
            this.quad(a, b, c, d, from, null);
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 from, float[][] laid) {
            Vec3 n = c.subtract(a).cross(d.subtract(b));
            if (!(n.lengthSqr() < 1.0E-12)) {
                n = n.normalize();
                if (n.dot(a.add(c).scale(0.5).subtract(from)) < 0.0) {
                    n = n.scale(-1.0);
                }

                float s = (float)(0.62 + 0.38 * Math.max(0.0, n.y * 0.5 + 0.5));
                Vec3[] p = new Vec3[]{a, b, c, d};
                float[][] uv = laid != null ? laid : new float[][]{{0.05F, 0.66F}, {0.11F, 0.66F}, {0.11F, 0.6F}, {0.05F, 0.6F}};
                if (laid == null && TripodRenderer.ALIEN) {
                    for (int i = 0; i < 4; i++) {
                        uv[i] = new float[]{
                            0.50390625F + (float)(p[i].z + 8.0) * 0.020751953F,
                            0.00390625F + (float)((Math.abs(n.y) > 0.7 ? p[i].x : p[i].y) + 8.0) * 0.020751953F
                        };
                    }
                }

                for (int i = 0; i < 4; i++) {
                    this.verts.add(new float[]{(float)p[i].x, (float)p[i].y, (float)p[i].z, (float)n.x, (float)n.y, (float)n.z, uv[i][0], uv[i][1], s});
                }
            }
        }

        void tube(Vec3[] pts, double[] w, int sides, boolean caps) {
            int n = pts.length;
            Vec3[][] ring = new Vec3[n][sides];

            for (int k = 0; k < n; k++) {
                Vec3 dir = pts[Math.min(n - 1, k + 1)].subtract(pts[Math.max(0, k - 1)]).normalize();
                Vec3 x = Math.abs(dir.y) < 0.9 ? dir.cross(new Vec3(0.0, 1.0, 0.0)).normalize() : dir.cross(new Vec3(1.0, 0.0, 0.0)).normalize();
                Vec3 z = x.cross(dir);
                double h = w[k] / 2.0 / Math.cos(Math.PI / sides);

                for (int s = 0; s < sides; s++) {
                    double a = (s + 0.5) * Math.PI * 2.0 / sides;
                    ring[k][s] = pts[k].add(x.scale(Math.cos(a) * h)).add(z.scale(Math.sin(a) * h));
                }
            }

            double at = 0.0;

            for (int k = 0; k + 1 < n; k++) {
                double next = at + pts[k].distanceTo(pts[k + 1]);

                for (int s = 0; s < sides; s++) {
                    int t = (s + 1) % sides;
                    float[][] laid = null;
                    if (TripodRenderer.ALIEN) {
                        float u0 = 0.50390625F + (float)at % 11.0F * 0.020751953F;
                        float u1 = u0 + (float)(next - at) * 0.020751953F;
                        float v0 = 0.00390625F + 0.008300781F * (s * 3 + 2);
                        float v1 = v0 + 0.008300781F;
                        laid = new float[][]{{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
                    }

                    this.quad(ring[k][s], ring[k][t], ring[k + 1][t], ring[k + 1][s], pts[k].add(pts[k + 1]).scale(0.5), laid);
                }

                at = next;
            }

            if (caps) {
                this.capFan(ring[0], pts[0], pts[1]);
                this.capFan(ring[n - 1], pts[n - 1], pts[n - 2]);
            }
        }

        private void capFan(Vec3[] ring, Vec3 mid, Vec3 back) {
            int sides = ring.length;

            for (int s = 0; s < sides; s += 2) {
                this.quad(mid, ring[s], ring[(s + 1) % sides], ring[(s + 2) % sides], back);
            }
        }

        void disc(Vec3 top, double rad, double thick, int sides, double elong) {
            Vec3 bottom = top.add(0.0, -thick, 0.0);

            for (int s = 0; s < sides; s += 2) {
                Vec3[] t = new Vec3[3];
                Vec3[] b = new Vec3[3];

                for (int i = 0; i < 3; i++) {
                    double a = (s + i) * Math.PI * 2.0 / sides;
                    t[i] = top.add(Math.cos(a) * rad, 0.0, Math.sin(a) * rad * elong);
                    b[i] = bottom.add(Math.cos(a) * rad, 0.0, Math.sin(a) * rad * elong);
                }

                this.quad(top, t[2], t[1], t[0], bottom);
                this.quad(bottom, b[0], b[1], b[2], top);
            }

            for (int s = 0; s < sides; s++) {
                double a0 = s * Math.PI * 2.0 / sides;
                double a1 = (s + 1) * Math.PI * 2.0 / sides;
                this.quad(
                    top.add(Math.cos(a0) * rad, 0.0, Math.sin(a0) * rad * elong),
                    bottom.add(Math.cos(a0) * rad, 0.0, Math.sin(a0) * rad * elong),
                    bottom.add(Math.cos(a1) * rad, 0.0, Math.sin(a1) * rad * elong),
                    top.add(Math.cos(a1) * rad, 0.0, Math.sin(a1) * rad * elong),
                    top.add(0.0, -thick / 2.0, 0.0)
                );
            }
        }

        MeshModel.Part part() {
            int nv = this.verts.size();
            float[] pos = new float[nv * 3];
            float[] nrm = new float[nv * 3];
            float[] uv = new float[nv * 2];
            float[] shade = new float[nv];
            int[] q = new int[nv];

            for (int i = 0; i < nv; q[i] = i++) {
                float[] v = this.verts.get(i);
                System.arraycopy(v, 0, pos, i * 3, 3);
                System.arraycopy(v, 3, nrm, i * 3, 3);
                uv[i * 2] = v[6];
                uv[i * 2 + 1] = v[7];
                shade[i] = v[8];
            }

            MeshModel.Part p = new MeshModel.Part(pos, nrm, uv, q);
            p.shade = shade;
            return p;
        }
    }
}
