package com.dadjo.tripode.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class MeshModel {
    public static final String FILE = "/assets/tripode/mesh/tripode_mesh.json";
    static long cullNanos;
    public static boolean cullBack = true;
    public final Map<String, MeshModel.Part> parts = new HashMap<>();

    private static boolean closed(float[] pos, int[] quads) {
        Map<String, Integer> edges = new HashMap<>();

        for (int i = 0; i + 3 < quads.length; i += 4) {
            for (int j = 0; j < 4; j++) {
                String a = corner(pos, quads[i + j]);
                String b = corner(pos, quads[i + (j + 1) % 4]);
                if (!a.equals(b)) {
                    edges.merge(a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a, 1, Integer::sum);
                }
            }
        }

        for (int n : edges.values()) {
            if (n != 2) {
                return false;
            }
        }

        return !edges.isEmpty();
    }

    private static String corner(float[] pos, int k) {
        return Math.round(pos[k * 3] * 1000.0F) + "," + Math.round(pos[k * 3 + 1] * 1000.0F) + "," + Math.round(pos[k * 3 + 2] * 1000.0F);
    }

    private MeshModel(JsonObject json) {
        for (Entry<String, JsonElement> e : json.getAsJsonObject("parts").entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            JsonArray q = p.getAsJsonArray("q");
            int[] quads = new int[q.size()];

            for (int i = 0; i < quads.length; i += 4) {
                quads[i] = q.get(i).getAsInt();
                quads[i + 1] = q.get(i + 3).getAsInt();
                quads[i + 2] = q.get(i + 2).getAsInt();
                quads[i + 3] = q.get(i + 1).getAsInt();
            }

            MeshModel.Part part = new MeshModel.Part(floats(p.getAsJsonArray("v")), floats(p.getAsJsonArray("n")), floats(p.getAsJsonArray("uv")), quads);
            if (p.has("c")) {
                part.shade = floats(p.getAsJsonArray("c"));
            }

            if (p.has("keep")) {
                part.keep = p.get("keep").getAsInt();
            }

            part.closed = p.has("closed") && p.get("closed").getAsBoolean() || closed(part.pos, quads);
            this.parts.put(e.getKey(), part);
        }
    }

    public static MeshModel load() {
        return load("/assets/tripode/mesh/tripode_mesh.json");
    }

    public static MeshModel load(String file) {
        try {
            MeshModel var2;
            try (InputStream in = MeshModel.class.getResourceAsStream(file)) {
                if (in == null) {
                    throw new IllegalStateException("missing " + file);
                }

                var2 = new MeshModel(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            }

            return var2;
        } catch (Exception var6) {
            throw new RuntimeException("Can't load the Tripod mesh", var6);
        }
    }

    private static float[] floats(JsonArray a) {
        float[] f = new float[a.size()];

        for (int i = 0; i < f.length; i++) {
            f[i] = a.get(i).getAsFloat();
        }

        return f;
    }

    public static final class Part {
        final float[] pos;
        final float[] nrm;
        final float[] uv;
        final int[] quads;
        float[] shade;
        static final float SHEET = 256.0F;
        static final float DENSITY = 34.0F;
        static final int ALONG_X = 0;
        static final int ALONG_Y = 1;
        static final int ALONG_Z = 2;
        static final int ALONG_EDGE = 3;
        private int[] shadeArgb;
        boolean closed;
        int keep;
        private float[] planes;
        private float minX;
        private float minY;
        private float minZ;
        private float maxX;
        private float maxY;
        private float maxZ;
        private float cx;
        private float cy;
        private float cz;
        private static final Matrix4f INV = new Matrix4f();
        private static final Vector3f CAM = new Vector3f();
        private final float[] bent = new float[3];
        float midX;
        float midY;
        float midZ;
        float radius;
        private MeshModel.Part[] chunks;
        private MeshModel.Part[] lods;
        private float[] hingeAt;

        public Part(float[] pos, float[] nrm, float[] uv, int[] quads) {
            this.pos = pos;
            this.nrm = nrm;
            this.uv = uv;
            this.quads = quads;
        }

        MeshModel.Part onSheet(int along, double density, boolean allPlate) {
            float[] t = (float[])this.uv.clone();

            for (int i = 0; i + 3 < this.quads.length; i += 4) {
                float mu = 0.0F;
                float mv = 0.0F;

                for (int j = 0; j < 4; j++) {
                    mu += this.uv[this.quads[i + j] * 2] / 4.0F;
                    mv += this.uv[this.quads[i + j] * 2 + 1] / 4.0F;
                }

                if (allPlate || !(mu > 0.5F) || !(mv > 0.5F)) {
                    double[][] p = new double[4][];

                    for (int j = 0; j < 4; j++) {
                        p[j] = new double[]{this.pos[this.quads[i + j] * 3], this.pos[this.quads[i + j] * 3 + 1], this.pos[this.quads[i + j] * 3 + 2]};
                    }

                    double[] d = minus(p[2], p[0]);
                    double[] e = minus(p[3], p[1]);
                    double[] n = new double[]{d[1] * e[2] - d[2] * e[1], d[2] * e[0] - d[0] * e[2], d[0] * e[1] - d[1] * e[0]};
                    double[][] at = new double[2][3];
                    if (along == 3) {
                        double[] a = minus(p[1], p[0]);
                        double[] b = minus(p[2], p[1]);
                        double[] l = dot(a, a) > dot(b, b) ? a : b;
                        double size = Math.sqrt(dot(l, l));
                        double nn = Math.sqrt(dot(n, n));
                        if (size < 1.0E-6 || nn < 1.0E-9) {
                            continue;
                        }

                        double way = (Math.abs(l[2]) > 0.001 ? l[2] : (Math.abs(l[0]) > 0.001 ? l[0] : l[1])) < 0.0 ? -size : size;

                        for (int k = 0; k < 3; k++) {
                            at[0][k] = l[k] / way;
                        }

                        at[1] = new double[]{
                            (n[1] * at[0][2] - n[2] * at[0][1]) / nn, (n[2] * at[0][0] - n[0] * at[0][2]) / nn, (n[0] * at[0][1] - n[1] * at[0][0]) / nn
                        };
                    } else {
                        int o = (along + 1) % 3;
                        int q = (along + 2) % 3;
                        double na = Math.abs(n[along]);
                        double no = Math.abs(n[o]);
                        double nq = Math.abs(n[q]);
                        at[0][na > no && na > nq ? o : along] = 1.0;
                        at[1][no > nq && no >= na ? q : (na > no && na > nq ? q : o)] = 1.0;
                    }

                    float left = !allPlate && !(mu > 0.5F) ? 4.0F : 516.0F;
                    float top = !allPlate && mv > 0.5F ? 516.0F : 4.0F;

                    for (int c = 0; c < 2; c++) {
                        double lo = Double.MAX_VALUE;
                        double hi = -Double.MAX_VALUE;
                        double[] x = new double[4];

                        for (int j = 0; j < 4; j++) {
                            x[j] = dot(p[j], at[c]) * density;
                            lo = Math.min(lo, x[j]);
                            hi = Math.max(hi, x[j]);
                        }

                        double from = lo - Math.floor(lo / 256.0) * 256.0;
                        double size = hi - lo;
                        if (from + size > 504.0) {
                            from = Math.max(0.0, 504.0 - size);
                        }

                        double fit = Math.min(1.0, 504.0 / Math.max(size, 1.0E-6));

                        for (int j = 0; j < 4; j++) {
                            t[this.quads[i + j] * 2 + c] = (float)(((c == 0 ? left : top) + from + (x[j] - lo) * fit) / 1024.0);
                        }
                    }
                }
            }

            MeshModel.Part out = new MeshModel.Part(this.pos, this.nrm, t, this.quads);
            out.shade = this.shade;
            out.shadeArgb = this.shadeArgb;
            out.closed = this.closed;
            out.keep = this.keep;
            return out;
        }

        private static double[] minus(double[] a, double[] b) {
            return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
        }

        private static double dot(double[] a, double[] b) {
            return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        }

        public void colors(int[] argb) {
            this.shadeArgb = argb;
            if (this.shade == null) {
                this.shade = new float[0];
            }
        }

        private int[] shadeArgb() {
            if (this.shadeArgb == null) {
                int[] c = new int[this.pos.length / 3];

                for (int k = 0; k < c.length; k++) {
                    int g = this.shade == null ? 255 : (int)(this.shade[k] * 255.0F);
                    c[k] = 0xFF000000 | g << 16 | g << 8 | g;
                }

                this.shadeArgb = c;
            }

            return this.shadeArgb;
        }

        public void drawShaded(Pose pose, VertexConsumer vc, int light, int overlay) {
            if (this.shade == null) {
                this.draw(pose, vc, light, overlay, -1);
            } else {
                int[] c = this.shadeArgb();
                boolean cull = this.cullFrom(pose);

                for (int i = 0; i + 3 < this.quads.length; i += 4) {
                    if (!cull || !this.turnedAway(i >> 2)) {
                        for (int j = 0; j < 4; j++) {
                            int k = this.quads[i + j];
                            Vtx.put(
                                vc,
                                pose,
                                this.pos[k * 3],
                                this.pos[k * 3 + 1],
                                this.pos[k * 3 + 2],
                                c[k],
                                this.uv[k * 2],
                                this.uv[k * 2 + 1],
                                overlay,
                                light,
                                this.nrm[k * 3],
                                this.nrm[k * 3 + 1],
                                this.nrm[k * 3 + 2]
                            );
                        }
                    }
                }
            }
        }

        private boolean cullFrom(Pose pose) {
            if (this.closed && MeshModel.cullBack) {
                long t0 = Perf.on ? System.nanoTime() : 0L;

                boolean var4;
                try {
                    var4 = this.cullFrom0(pose);
                } finally {
                    if (Perf.on) {
                        MeshModel.cullNanos = MeshModel.cullNanos + (System.nanoTime() - t0);
                    }
                }

                return var4;
            } else {
                return false;
            }
        }

        private boolean cullFrom0(Pose pose) {
            if (this.planes == null) {
                this.planes();
            }

            Matrix4f m = pose.pose();
            if (Math.abs(m.determinant()) < 1.0E-12F) {
                return false;
            } else {
                m.invert(INV).transformPosition(0.0F, 0.0F, 0.0F, CAM);
                this.cx = CAM.x;
                this.cy = CAM.y;
                this.cz = CAM.z;
                float pad = 0.5F;
                return !(this.cx > this.minX - pad)
                    || !(this.cx < this.maxX + pad)
                    || !(this.cy > this.minY - pad)
                    || !(this.cy < this.maxY + pad)
                    || !(this.cz > this.minZ - pad)
                    || !(this.cz < this.maxZ + pad);
            }
        }

        private boolean turnedAway(int f) {
            int b = f * 4;
            return this.planes[b] * this.cx + this.planes[b + 1] * this.cy + this.planes[b + 2] * this.cz < this.planes[b + 3];
        }

        private void planes() {
            float[] pl = new float[this.quads.length];
            this.minX = this.minY = this.minZ = Float.MAX_VALUE;
            this.maxX = this.maxY = this.maxZ = -Float.MAX_VALUE;

            for (int i = 0; i + 3 < this.quads.length; i += 4) {
                int a = this.quads[i] * 3;
                int b = this.quads[i + 1] * 3;
                int c = this.quads[i + 2] * 3;
                int d = this.quads[i + 3] * 3;
                float ex = this.pos[c] - this.pos[a];
                float ey = this.pos[c + 1] - this.pos[a + 1];
                float ez = this.pos[c + 2] - this.pos[a + 2];
                float fx = this.pos[d] - this.pos[b];
                float fy = this.pos[d + 1] - this.pos[b + 1];
                float fz = this.pos[d + 2] - this.pos[b + 2];
                float nx = ey * fz - ez * fy;
                float ny = ez * fx - ex * fz;
                float nz = ex * fy - ey * fx;
                float sx = 0.0F;
                float sy = 0.0F;
                float sz = 0.0F;
                float mx = 0.0F;
                float my = 0.0F;
                float mz = 0.0F;

                for (int j = 0; j < 4; j++) {
                    int k = this.quads[i + j] * 3;
                    sx += this.nrm[k];
                    sy += this.nrm[k + 1];
                    sz += this.nrm[k + 2];
                    mx += this.pos[k] / 4.0F;
                    my += this.pos[k + 1] / 4.0F;
                    mz += this.pos[k + 2] / 4.0F;
                    this.minX = Math.min(this.minX, this.pos[k]);
                    this.minY = Math.min(this.minY, this.pos[k + 1]);
                    this.minZ = Math.min(this.minZ, this.pos[k + 2]);
                    this.maxX = Math.max(this.maxX, this.pos[k]);
                    this.maxY = Math.max(this.maxY, this.pos[k + 1]);
                    this.maxZ = Math.max(this.maxZ, this.pos[k + 2]);
                }

                if (nx * sx + ny * sy + nz * sz < 0.0F) {
                    nx = -nx;
                    ny = -ny;
                    nz = -nz;
                }

                float l = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1.0E-9F) {
                    pl[i + 3] = -Float.MAX_VALUE;
                } else {
                    nx /= l;
                    ny /= l;
                    nz /= l;
                    float off = Math.max(Math.max(Math.abs(ex), Math.abs(ey)), Math.max(Math.abs(fx), Math.abs(fz))) * 0.02F;
                    float lo = Float.MAX_VALUE;

                    for (int j = 0; j < 4; j++) {
                        int k = this.quads[i + j] * 3;
                        lo = Math.min(lo, nx * this.pos[k] + ny * this.pos[k + 1] + nz * this.pos[k + 2]);
                    }

                    pl[i] = nx;
                    pl[i + 1] = ny;
                    pl[i + 2] = nz;
                    pl[i + 3] = lo - off;
                }
            }

            this.planes = pl;
        }

        public void drawBent(Pose pose, VertexConsumer vc, int light, int overlay, boolean withShade, MeshModel.Part.Bend bend) {
            int[] c = this.shadeArgb();
            float[] p = this.bent;

            for (int k : this.quads) {
                bend.apply(this.pos[k * 3], this.pos[k * 3 + 1], this.pos[k * 3 + 2], p);
                Vtx.put(
                    vc,
                    pose,
                    p[0],
                    p[1],
                    p[2],
                    withShade ? c[k] : -1,
                    this.uv[k * 2],
                    this.uv[k * 2 + 1],
                    overlay,
                    light,
                    this.nrm[k * 3],
                    this.nrm[k * 3 + 1],
                    this.nrm[k * 3 + 2]
                );
            }
        }

        public MeshModel.Part[] chunks() {
            if (this.chunks != null) {
                return this.chunks;
            } else {
                int n = this.quads.length / 4;
                float[] mx = new float[n];
                float[] my = new float[n];
                float[] mz = new float[n];
                float lox = Float.MAX_VALUE;
                float loy = Float.MAX_VALUE;
                float loz = Float.MAX_VALUE;
                float hix = -Float.MAX_VALUE;
                float hiy = -Float.MAX_VALUE;
                float hiz = -Float.MAX_VALUE;

                for (int f = 0; f < n; f++) {
                    for (int j = 0; j < 4; j++) {
                        int k = this.quads[f * 4 + j] * 3;
                        mx[f] += this.pos[k] / 4.0F;
                        my[f] += this.pos[k + 1] / 4.0F;
                        mz[f] += this.pos[k + 2] / 4.0F;
                    }

                    lox = Math.min(lox, mx[f]);
                    hix = Math.max(hix, mx[f]);
                    loy = Math.min(loy, my[f]);
                    hiy = Math.max(hiy, my[f]);
                    loz = Math.min(loz, mz[f]);
                    hiz = Math.max(hiz, mz[f]);
                }

                int GX = 3;
                int GY = 2;
                int GZ = 3;
                List<List<Integer>> cells = new ArrayList<>();

                for (int c = 0; c < 18; c++) {
                    cells.add(new ArrayList<>());
                }

                for (int f = 0; f < n; f++) {
                    int ix = Math.min(2, (int)((mx[f] - lox) / Math.max(1.0E-6F, hix - lox) * 3.0F));
                    int iy = Math.min(1, (int)((my[f] - loy) / Math.max(1.0E-6F, hiy - loy) * 2.0F));
                    int iz = Math.min(2, (int)((mz[f] - loz) / Math.max(1.0E-6F, hiz - loz) * 3.0F));
                    cells.get((ix * 2 + iy) * 3 + iz).add(f);
                }

                List<MeshModel.Part> out = new ArrayList<>();

                for (List<Integer> cell : cells) {
                    if (!cell.isEmpty()) {
                        int[] q = new int[cell.size() * 4];

                        for (int i = 0; i < cell.size(); i++) {
                            System.arraycopy(this.quads, cell.get(i) * 4, q, i * 4, 4);
                        }

                        MeshModel.Part p = new MeshModel.Part(this.pos, this.nrm, this.uv, q);
                        p.shade = this.shade;
                        p.shadeArgb = this.shadeArgb;
                        p.closed = this.closed;
                        float ax = Float.MAX_VALUE;
                        float ay = Float.MAX_VALUE;
                        float az = Float.MAX_VALUE;
                        float bx = -Float.MAX_VALUE;
                        float by = -Float.MAX_VALUE;
                        float bz = -Float.MAX_VALUE;

                        for (int k : q) {
                            ax = Math.min(ax, this.pos[k * 3]);
                            bx = Math.max(bx, this.pos[k * 3]);
                            ay = Math.min(ay, this.pos[k * 3 + 1]);
                            by = Math.max(by, this.pos[k * 3 + 1]);
                            az = Math.min(az, this.pos[k * 3 + 2]);
                            bz = Math.max(bz, this.pos[k * 3 + 2]);
                        }

                        p.midX = (ax + bx) / 2.0F;
                        p.midY = (ay + by) / 2.0F;
                        p.midZ = (az + bz) / 2.0F;
                        float r = 0.0F;

                        for (int k : q) {
                            float dx = this.pos[k * 3] - p.midX;
                            float dy = this.pos[k * 3 + 1] - p.midY;
                            float dz = this.pos[k * 3 + 2] - p.midZ;
                            r = Math.max(r, dx * dx + dy * dy + dz * dz);
                        }

                        p.radius = (float)Math.sqrt(r);
                        out.add(p);
                    }
                }

                this.chunks = out.toArray(new MeshModel.Part[0]);
                return this.chunks;
            }
        }

        public MeshModel.Part at(int level) {
            if (level <= 0) {
                return this;
            } else {
                if (this.lods == null) {
                    this.lods = new MeshModel.Part[]{this, this.withoutSmall(0.06F), this.withoutSmall(0.4F)};
                }

                return this.lods[Math.min(level, 2)];
            }
        }

        private MeshModel.Part withoutSmall(float minArea) {
            List<Integer> kept = new ArrayList<>();

            for (int i = 0; i + 3 < this.quads.length; i += 4) {
                int a = this.quads[i] * 3;
                int b = this.quads[i + 1] * 3;
                int c = this.quads[i + 2] * 3;
                int d = this.quads[i + 3] * 3;
                float ex = this.pos[c] - this.pos[a];
                float ey = this.pos[c + 1] - this.pos[a + 1];
                float ez = this.pos[c + 2] - this.pos[a + 2];
                float fx = this.pos[d] - this.pos[b];
                float fy = this.pos[d + 1] - this.pos[b + 1];
                float fz = this.pos[d + 2] - this.pos[b + 2];
                float cx = ey * fz - ez * fy;
                float cy = ez * fx - ex * fz;
                float cz = ex * fy - ey * fx;
                if (!(0.5F * (float)Math.sqrt(cx * cx + cy * cy + cz * cz) < minArea) || i < this.keep * 4) {
                    for (int j = 0; j < 4; j++) {
                        kept.add(this.quads[i + j]);
                    }
                }
            }

            MeshModel.Part out = new MeshModel.Part(this.pos, this.nrm, this.uv, kept.stream().mapToInt(Integer::intValue).toArray());
            out.shade = this.shade;
            out.shadeArgb = this.shadeArgb;
            out.closed = this.closed;
            return out;
        }

        public MeshModel.Part litBy(NativeImage glow) {
            if (glow == null) {
                return this;
            } else {
                int w = glow.getWidth();
                int h = glow.getHeight();
                List<Integer> kept = new ArrayList<>();

                for (int i = 0; i + 3 < this.quads.length; i += 4) {
                    float u0 = 1.0F;
                    float u1 = 0.0F;
                    float v0 = 1.0F;
                    float v1 = 0.0F;

                    for (int j = 0; j < 4; j++) {
                        int k = this.quads[i + j];
                        u0 = Math.min(u0, this.uv[k * 2]);
                        u1 = Math.max(u1, this.uv[k * 2]);
                        v0 = Math.min(v0, this.uv[k * 2 + 1]);
                        v1 = Math.max(v1, this.uv[k * 2 + 1]);
                    }

                    int x0 = Math.max(0, (int)Math.floor(u0 * w));
                    int x1 = Math.min(w - 1, (int)Math.ceil(u1 * w));
                    int y0 = Math.max(0, (int)Math.floor(v0 * h));
                    int y1 = Math.min(h - 1, (int)Math.ceil(v1 * h));
                    boolean lit = false;

                    for (int y = y0; y <= y1 && !lit; y++) {
                        for (int x = x0; x <= x1 && !lit; x++) {
                            int c = glow.getPixelRGBA(x, y);
                            lit = (c & 0xFF) + (c >> 8 & 0xFF) + (c >> 16 & 0xFF) > 6;
                        }
                    }

                    if (lit) {
                        for (int j = 0; j < 4; j++) {
                            kept.add(this.quads[i + j]);
                        }
                    }
                }

                MeshModel.Part out = new MeshModel.Part(this.pos, this.nrm, this.uv, kept.stream().mapToInt(Integer::intValue).toArray());
                out.shade = this.shade;
                return out;
            }
        }

        public static NativeImage image(ResourceLocation at) {
            try {
                NativeImage var2;
                try (InputStream in = Minecraft.getInstance().getResourceManager().open(at)) {
                    var2 = NativeImage.read(in);
                }

                return var2;
            } catch (Exception var6) {
                return null;
            }
        }

        public int faces() {
            return this.quads.length / 4;
        }

        public MeshModel.Part without(float below) {
            List<Integer> kept = new ArrayList<>();

            for (int i = 0; i < this.quads.length; i += 4) {
                boolean under = true;

                for (int j = 0; j < 4; j++) {
                    under &= this.pos[this.quads[i + j] * 3 + 1] <= below;
                }

                if (!under) {
                    for (int j = 0; j < 4; j++) {
                        kept.add(this.quads[i + j]);
                    }
                }
            }

            return new MeshModel.Part(this.pos, this.nrm, this.uv, kept.stream().mapToInt(Integer::intValue).toArray());
        }

        public MeshModel.Part cutFront(float dropAhead, float face) {
            float[] p = (float[])this.pos.clone();
            List<Integer> kept = new ArrayList<>();

            for (int c = 0; c + 24 <= this.quads.length; c += 24) {
                float minZ = Float.MAX_VALUE;

                for (int i = c; i < c + 24; i++) {
                    minZ = Math.min(minZ, this.pos[this.quads[i] * 3 + 2]);
                }

                if (!(minZ > dropAhead)) {
                    for (int i = c; i < c + 24; i++) {
                        kept.add(this.quads[i]);
                    }
                }
            }

            for (int k : kept) {
                p[k * 3 + 2] = Math.min(p[k * 3 + 2], face);
            }

            MeshModel.Part cut = new MeshModel.Part(p, this.nrm, this.uv, kept.stream().mapToInt(Integer::intValue).toArray());
            cut.shade = this.shade;
            return cut;
        }

        public void draw(Pose pose, VertexConsumer vc, int light, int overlay) {
            this.draw(pose, vc, light, overlay, -1);
        }

        public void drawFlat(Pose pose, VertexConsumer vc, float u, float v, int color, int light, int overlay) {
            for (int k : this.quads) {
                Vtx.put(
                    vc,
                    pose,
                    this.pos[k * 3],
                    this.pos[k * 3 + 1],
                    this.pos[k * 3 + 2],
                    color,
                    u,
                    v,
                    overlay,
                    light,
                    this.nrm[k * 3],
                    this.nrm[k * 3 + 1],
                    this.nrm[k * 3 + 2]
                );
            }
        }

        public void draw(Pose pose, VertexConsumer vc, int light, int overlay, int color) {
            boolean cull = this.cullFrom(pose);

            for (int i = 0; i + 3 < this.quads.length; i += 4) {
                if (!cull || !this.turnedAway(i >> 2)) {
                    for (int j = 0; j < 4; j++) {
                        int k = this.quads[i + j];
                        Vtx.put(
                            vc,
                            pose,
                            this.pos[k * 3],
                            this.pos[k * 3 + 1],
                            this.pos[k * 3 + 2],
                            color,
                            this.uv[k * 2],
                            this.uv[k * 2 + 1],
                            overlay,
                            light,
                            this.nrm[k * 3],
                            this.nrm[k * 3 + 1],
                            this.nrm[k * 3 + 2]
                        );
                    }
                }
            }
        }

        private static int times(int argb, int by) {
            return 0xFF000000 | (argb >> 16 & 0xFF) * by / 255 << 16 | (argb >> 8 & 0xFF) * by / 255 << 8 | (argb & 0xFF) * by / 255;
        }

        public void drawHinged(Pose pose, VertexConsumer vc, int light, int overlay, MeshModel.Part hinges, double[] turn) {
            this.drawHinged(pose, vc, light, overlay, hinges, turn, null);
        }

        public void drawHinged(Pose pose, VertexConsumer vc, int light, int overlay, MeshModel.Part hinges, double[] turn, int[] tint) {
            this.drawHinged(pose, vc, light, overlay, hinges, turn, tint, null);
        }

        public void drawHinged(Pose pose, VertexConsumer vc, int light, int overlay, MeshModel.Part hinges, double[] turn, int[] tint, double[] out) {
            int n = hinges.pos.length / 6;
            int each = this.quads.length / n;
            int[] c = this.shadeArgb();
            if (this.hingeAt == null) {
                this.hingeAt = new float[9];
            }

            float[] m = this.hingeAt;
            float[] h = hinges.pos;

            for (int p = 0; p < n; p++) {
                if (tint == null || (tint[p] & 16579836) != 0) {
                    float far = out == null ? 1.0F : (float)out[p];
                    if (!(far < 0.02F)) {
                        int b = p * 6;
                        float ox = h[b];
                        float oy = h[b + 1];
                        float oz = h[b + 2];
                        float ax = h[b + 3] - ox;
                        float ay = h[b + 4] - oy;
                        float az = h[b + 5] - oz;
                        float l = (float)Math.sqrt(ax * ax + ay * ay + az * az);
                        float s = (float)Math.sin(turn[p]);
                        float k = (float)Math.cos(turn[p]);
                        float v = 1.0F - k;
                        ax /= l;
                        ay /= l;
                        az /= l;
                        m[0] = k + ax * ax * v;
                        m[1] = ax * ay * v - az * s;
                        m[2] = ax * az * v + ay * s;
                        m[3] = ay * ax * v + az * s;
                        m[4] = k + ay * ay * v;
                        m[5] = ay * az * v - ax * s;
                        m[6] = az * ax * v - ay * s;
                        m[7] = az * ay * v + ax * s;
                        m[8] = k + az * az * v;

                        for (int i = p * each; i < (p + 1) * each; i++) {
                            int q = this.quads[i];
                            int a = q * 3;
                            float x = this.pos[a] - ox;
                            float y = this.pos[a + 1] - oy;
                            float z = this.pos[a + 2] - oz;
                            float nx = this.nrm[a];
                            float ny = this.nrm[a + 1];
                            float nz = this.nrm[a + 2];
                            if (far < 1.0F) {
                                float along = (x * ax + y * ay + z * az) * (1.0F - far);
                                x = x * far + ax * along;
                                y = y * far + ay * along;
                                z = z * far + az * along;
                            }

                            Vtx.put(
                                vc,
                                pose,
                                ox + m[0] * x + m[1] * y + m[2] * z,
                                oy + m[3] * x + m[4] * y + m[5] * z,
                                oz + m[6] * x + m[7] * y + m[8] * z,
                                tint == null ? c[q] : times(tint[p], c[q] & 0xFF),
                                this.uv[q * 2],
                                this.uv[q * 2 + 1],
                                overlay,
                                light,
                                m[0] * nx + m[1] * ny + m[2] * nz,
                                m[3] * nx + m[4] * ny + m[5] * nz,
                                m[6] * nx + m[7] * ny + m[8] * nz
                            );
                        }
                    }
                }
            }
        }

        public void drawEach(Pose pose, VertexConsumer vc, int light, int overlay, int[] colors) {
            for (int i = 0; i + 3 < this.quads.length; i += 4) {
                int color = colors[i >> 2];
                if ((color & 16579836) != 0) {
                    for (int j = 0; j < 4; j++) {
                        int k = this.quads[i + j];
                        Vtx.put(
                            vc,
                            pose,
                            this.pos[k * 3],
                            this.pos[k * 3 + 1],
                            this.pos[k * 3 + 2],
                            color,
                            this.uv[k * 2],
                            this.uv[k * 2 + 1],
                            overlay,
                            light,
                            this.nrm[k * 3],
                            this.nrm[k * 3 + 1],
                            this.nrm[k * 3 + 2]
                        );
                    }
                }
            }
        }

        public interface Bend {
            void apply(float var1, float var2, float var3, float[] var4);
        }
    }
}
