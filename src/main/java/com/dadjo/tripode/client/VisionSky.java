package com.dadjo.tripode.client;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;

final class VisionSky {
    private static final float R = 55.0F;
    private static final double SIZE = 0.27;
    private static final double RISE_FOR = 35.0;
    private static double az;
    private static double born;
    private static double nextFall;
    private static final List<double[]> FALLS = new ArrayList<>();
    private static final RandomSource RND = RandomSource.create();
    private static final int RINGS = 18;
    private static final int SEG = 72;
    private static final double[] COS = new double[73];
    private static final double[] SIN = new double[73];
    private static final float[] PLANET = new float[4161];
    private static double planetAt = Double.NaN;
    private static final double[] SUN = norm(new double[]{-0.62, 0.45, 0.64});

    private VisionSky() {
    }

    static double az() {
        return az;
    }

    static void begin(RandomSource r) {
        az = r.nextDouble() * Math.PI * 2.0;
        born = clock();
        nextFall = born + 2.0 + r.nextDouble() * 3.0;
        FALLS.clear();
    }

    private static double clock() {
        return System.nanoTime() / 1.0E9 % 100000.0;
    }

    static void draw(Matrix4f m) {
        double now = clock();
        double t = now - born;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        double el = Math.toRadians(4.0 + 20.0 * smooth(Math.min(1.0, t / 35.0)));
        double[] d = dir(az, el);
        double[] e = norm(cross(d, new double[]{0.0, 1.0, 0.0}));
        double[] n = cross(e, d);
        double tan = Math.tan(0.27);
        RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
        BufferBuilder bb = begin();
        planetNow(t);

        for (int i = 0; i < 10; i++) {
            double r0 = 1.0 + 0.08 * i;
            double r1 = 1.0 + 0.08 * (i + 1);
            float a0 = (float)(0.38 * Math.pow(1.0 - i / 10.0, 2.0));
            float a1 = (float)(0.38 * Math.pow(1.0 - (i + 1) / 10.0, 2.0));

            for (int k = 0; k < 72; k++) {
                disk(bb, m, d, e, n, tan, r0 * COS[k], r0 * SIN[k], 0.95F, 0.28F, 0.12F, a0);
                disk(bb, m, d, e, n, tan, r0 * COS[k + 1], r0 * SIN[k + 1], 0.95F, 0.28F, 0.12F, a0);
                disk(bb, m, d, e, n, tan, r1 * COS[k + 1], r1 * SIN[k + 1], 0.95F, 0.28F, 0.12F, a1);
                disk(bb, m, d, e, n, tan, r1 * COS[k], r1 * SIN[k], 0.95F, 0.28F, 0.12F, a1);
            }
        }

        end(bb);
        RenderSystem.defaultBlendFunc();
        bb = begin();

        for (int i = 0; i < 18; i++) {
            for (int k = 0; k < 72; k++) {
                planet(bb, m, d, e, n, tan, i, k);
                planet(bb, m, d, e, n, tan, i, k + 1);
                planet(bb, m, d, e, n, tan, i + 1, k + 1);
                planet(bb, m, d, e, n, tan, i + 1, k);
            }
        }

        end(bb);
        if (now >= nextFall) {
            nextFall = now + 2.5 + RND.nextDouble() * 4.5;
            FALLS.add(
                new double[]{
                    RND.nextDouble() * Math.PI * 2.0,
                    Math.toRadians(48.0 + RND.nextDouble() * 30.0),
                    (RND.nextDouble() - 0.5) * 0.12,
                    0.11 + RND.nextDouble() * 0.06,
                    now,
                    -1.0
                }
            );
        }

        RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
        bb = begin();
        boolean any = false;

        for (int i = FALLS.size() - 1; i >= 0; i--) {
            double[] f = FALLS.get(i);
            double age = now - f[4];
            if (f[5] < 0.0) {
                double headEl = f[1] - f[3] * age;
                if (headEl <= 0.005) {
                    f[5] = now;
                } else {
                    any = true;
                    streak(bb, m, f, age);
                }
            }

            if (f[5] >= 0.0) {
                double since = now - f[5];
                if (since > 3.5) {
                    FALLS.remove(i);
                } else {
                    any = true;
                    glowAt(bb, m, f[0] + f[2] * (f[1] / f[3]), since);
                }
            }
        }

        end(bb);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void planetNow(double t) {
        if (!(Math.abs(t - planetAt) < 0.25)) {
            planetAt = t;

            for (int i = 0; i <= 18; i++) {
                for (int k = 0; k <= 72; k++) {
                    surface((i * 73 + k) * 3, i / 18.0, k, t);
                }
            }
        }
    }

    private static void planet(BufferBuilder bb, Matrix4f m, double[] d, double[] e, double[] n, double tan, int i, int k) {
        double rr = i / 18.0;
        int at = (i * 73 + k) * 3;
        disk(bb, m, d, e, n, tan, rr * COS[k], rr * SIN[k], PLANET[at], PLANET[at + 1], PLANET[at + 2], 1.0F);
    }

    private static void surface(int at, double rr, int k, double t) {
        double x = rr * COS[k];
        double y = rr * SIN[k];
        double z = Math.sqrt(Math.max(0.0, 1.0 - rr * rr));
        double[] l = SUN;
        double lambert = Math.max(0.0, x * l[0] + y * l[1] + z * l[2]);
        double lon = Math.atan2(x, z) + t * 0.004;
        double lat = Math.asin(Math.max(-1.0, Math.min(1.0, y)));
        double bands = 0.5 + 0.5 * Math.sin(lat * 7.0 + Math.sin(lon * 3.0) * 0.9);
        double patch = Math.sin(lon * 5.0 + 1.3) * Math.sin(lat * 4.0 - 0.4) + 0.35 * Math.sin(lon * 11.0 + lat * 9.0);
        double base = 0.78 + 0.22 * bands - (patch > 0.55 ? 0.25 : 0.0);
        double lit = 0.1 + 0.95 * lambert;
        double rim = Math.pow(1.0 - z, 3.0) * 0.55;
        PLANET[at] = (float)Math.min(1.0, 1.0 * base * lit + rim * 0.95);
        PLANET[at + 1] = (float)Math.min(1.0, 0.36 * base * lit + rim * 0.4);
        PLANET[at + 2] = (float)Math.min(1.0, 0.16 * base * lit + rim * 0.2);
    }

    private static void streak(BufferBuilder bb, Matrix4f m, double[] f, double age) {
        int N = 26;
        double step = 0.07;

        for (int k = 0; k < N; k++) {
            double a0 = Math.max(0.0, age - k * step);
            double a1 = Math.max(0.0, age - (k + 1) * step);
            double[] p0 = dir(f[0] + f[2] * a0, f[1] - f[3] * a0);
            double[] p1 = dir(f[0] + f[2] * a1, f[1] - f[3] * a1);
            double[] along = norm(sub(p0, p1));
            if (!Double.isNaN(along[0])) {
                double[] side0 = norm(cross(along, p0));
                double w0 = 0.32 * (1.0 - (double)k / N) + 0.02;
                double w1 = 0.32 * (1.0 - (double)(k + 1) / N) + 0.02;
                float al0 = (float)Math.pow(1.0 - (double)k / N, 1.6);
                float al1 = (float)Math.pow(1.0 - (double)(k + 1) / N, 1.6);
                float g0 = (float)(0.75 - 0.5 * k / N);
                float g1 = (float)(0.75 - 0.5 * (k + 1) / N);
                v(bb, m, p0[0] * 55.0 + side0[0] * w0, p0[1] * 55.0 + side0[1] * w0, p0[2] * 55.0 + side0[2] * w0, 1.0F, g0, 0.35F * g0, al0);
                v(bb, m, p0[0] * 55.0 - side0[0] * w0, p0[1] * 55.0 - side0[1] * w0, p0[2] * 55.0 - side0[2] * w0, 1.0F, g0, 0.35F * g0, al0);
                v(bb, m, p1[0] * 55.0 - side0[0] * w1, p1[1] * 55.0 - side0[1] * w1, p1[2] * 55.0 - side0[2] * w1, 1.0F, g1, 0.35F * g1, al1);
                v(bb, m, p1[0] * 55.0 + side0[0] * w1, p1[1] * 55.0 + side0[1] * w1, p1[2] * 55.0 + side0[2] * w1, 1.0F, g1, 0.35F * g1, al1);
            }
        }

        double[] h = dir(f[0] + f[2] * age, f[1] - f[3] * age);
        double[] e = norm(cross(h, new double[]{0.0, 1.0, 0.0}));
        double[] n = cross(e, h);
        double s = 0.35;
        float fl = (float)(0.8 + 0.2 * Math.sin(age * 40.0));
        v(bb, m, h[0] * 55.0 - e[0] * s - n[0] * s, h[1] * 55.0 - e[1] * s - n[1] * s, h[2] * 55.0 - e[2] * s - n[2] * s, 1.0F, 0.95F, 0.8F, fl);
        v(bb, m, h[0] * 55.0 + e[0] * s - n[0] * s, h[1] * 55.0 + e[1] * s - n[1] * s, h[2] * 55.0 + e[2] * s - n[2] * s, 1.0F, 0.95F, 0.8F, fl);
        v(bb, m, h[0] * 55.0 + e[0] * s + n[0] * s, h[1] * 55.0 + e[1] * s + n[1] * s, h[2] * 55.0 + e[2] * s + n[2] * s, 1.0F, 0.95F, 0.8F, fl);
        v(bb, m, h[0] * 55.0 - e[0] * s + n[0] * s, h[1] * 55.0 - e[1] * s + n[1] * s, h[2] * 55.0 - e[2] * s + n[2] * s, 1.0F, 0.95F, 0.8F, fl);
    }

    private static void glowAt(BufferBuilder bb, Matrix4f m, double a, double since) {
        double grow = Math.min(1.0, since / 0.4);
        double fade = since < 0.4 ? grow : Math.max(0.0, 1.0 - (since - 0.4) / 3.1);
        double w = 0.05 + 0.13 * grow;
        double h = 0.03 + 0.09 * grow;
        int N = 12;

        for (int k = 0; k < N; k++) {
            double p0 = Math.PI * k / N;
            double p1 = Math.PI * (k + 1) / N;
            double[] c = dir(a, 0.0);
            double[] q0 = dir(a + Math.cos(p0) * w, Math.sin(p0) * h);
            double[] q1 = dir(a + Math.cos(p1) * w, Math.sin(p1) * h);
            float al = (float)(0.75 * fade);
            v(bb, m, c[0] * 55.0, c[1] * 55.0, c[2] * 55.0, 1.0F, 0.55F, 0.2F, al);
            v(bb, m, q0[0] * 55.0, q0[1] * 55.0, q0[2] * 55.0, 1.0F, 0.3F, 0.08F, 0.0F);
            v(bb, m, q1[0] * 55.0, q1[1] * 55.0, q1[2] * 55.0, 1.0F, 0.3F, 0.08F, 0.0F);
            v(bb, m, c[0] * 55.0, c[1] * 55.0, c[2] * 55.0, 1.0F, 0.55F, 0.2F, al);
        }
    }

    private static void disk(
        BufferBuilder bb, Matrix4f m, double[] d, double[] e, double[] n, double tan, double x, double y, float r, float g, float b, float a
    ) {
        double px = (d[0] + (e[0] * x + n[0] * y) * tan) * 55.0;
        double py = (d[1] + (e[1] * x + n[1] * y) * tan) * 55.0;
        double pz = (d[2] + (e[2] * x + n[2] * y) * tan) * 55.0;
        v(bb, m, px, py, pz, r, g, b, a);
    }

    private static double[] dir(double a, double el) {
        return new double[]{Math.cos(el) * Math.cos(a), Math.sin(el), Math.cos(el) * Math.sin(a)};
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] sub(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double[] norm(double[] a) {
        double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return new double[]{a[0] / l, a[1] / l, a[2] / l};
    }

    private static double smooth(double u) {
        return u * u * (3.0 - 2.0 * u);
    }

    private static BufferBuilder begin() {
        return Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void end(BufferBuilder bb) {
        MeshData data = bb.build();
        if (data != null) {
            BufferUploader.drawWithShader(data);
        }
    }

    private static void v(BufferBuilder bb, Matrix4f m, double x, double y, double z, float r, float g, float b, float a) {
        bb.addVertex(m, (float)x, (float)y, (float)z).setColor(r, g, b, a);
    }

    static {
        for (int k = 0; k <= 72; k++) {
            COS[k] = Math.cos((Math.PI * 2) * k / 72.0);
            SIN[k] = Math.sin((Math.PI * 2) * k / 72.0);
        }
    }
}
