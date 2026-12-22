package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class Nano {
    static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/tripode_nano.png");
    static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_nano_glow.png");
    static final double FULL = Math.PI * 2;
    private static final double[] M = new double[4];
    private static Vec3 eye = Vec3.ZERO;
    private static final Vec3[] AXIS = new Vec3[4];

    private Nano() {
    }

    static double smooth(double u) {
        u = Mth.clamp(u, 0.0, 1.0);
        return u * u * (3.0 - 2.0 * u);
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, Nano.Frame f, Nano.Kit kit, Nano.Move move, Nano.State s) {
        eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(o);
        int own = (int)(11.0 * s.arm * s.dim);
        int lit = LightTexture.pack(Math.max(LightTexture.block(s.light), own), LightTexture.sky(s.light));
        double coreOn = s.coreOn >= 0.0 ? s.coreOn : smooth((s.arm - 0.8) / 0.18);

        for (int pass = 0; pass < 2; pass++) {
            boolean glow = pass == 1;
            if (glow && (s.dim <= 0.01 || s.arm <= 0.001 && coreOn <= 0.001)) {
                return;
            }

            VertexConsumer vc = glow ? Late.glow(buffers, RenderType.eyes(GLOW)) : buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            Pose pose = ps.last();

            for (Nano.Plate p : kit.plates) {
                plate(vc, pose, o, f, kit, move, p, s, glow, lit);
            }

            if (!s.far) {
                swarm(vc, pose, o, f, kit, s, glow, lit);
            }

            if (glow && kit.core != null && coreOn > 0.001) {
                core(vc, pose, o, f, kit, s, coreOn);
            }
        }
    }

    private static void plate(
        VertexConsumer vc, Pose pose, Vec3 o, Nano.Frame f, Nano.Kit kit, Nano.Move move, Nano.Plate p, Nano.State s, boolean glow, int light
    ) {
        double over = 0.24;
        boolean always = p.when < 0.0;
        double w = always ? 9.0 : (s.arm * 1.24 - p.when) / 0.24;
        if (!(w <= 0.0)) {
            double in = Math.min(1.0, w);
            double go = always ? 1.0 : 1.0 - Math.pow(1.0 - in, 2.2);
            M[0] = p.ang;
            M[1] = p.z;
            M[2] = p.r;
            M[3] = p.lean;
            move.now(p, M);
            double ang = M[0];
            double z = M[1];
            double rr = M[2];
            double lean = M[3];
            double size = 1.0;
            if (!always) {
                double back = 1.0 - go;
                z -= kit.swept * back;
                ang += back * 5.5 * (p.tile % 2 == 0 ? 1.0 : 0.7);
                double hop = Math.sin(Math.PI * Math.min(1.0, in * 1.15)) * 0.12;
                rr = Mth.lerp(smooth((in - 0.45) / 0.5), kit.crawl + 0.08 * (p.tile % 3), rr) + (in < 1.0 ? hop : 0.0);
                size = Mth.lerp(smooth((in - 0.35) / 0.6), 0.42, 1.0) * (1.0 + 0.22 * Math.sin(Math.PI * Mth.clamp((w - 0.85) / 0.35, 0.0, 1.0)));
            }

            int tint = s.metal;
            if (glow) {
                double hot = in < 1.0 ? 0.75 + 0.25 * Math.sin(s.time * 40.0 + p.tile) : Math.exp(-(w - 1.0) * 2.6);
                double run = Math.pow(0.5 + 0.5 * Math.sin(z * 1.5 - s.time * (5.0 + 16.0 * s.charge)), 6.0);
                double live = always ? s.arm : 1.0;
                double g = Math.max(hot * 0.95, live * (0.2 + (0.22 + 0.35 * s.charge) * run) + 0.75 * s.flash);
                if (g < 0.02) {
                    return;
                }

                tint = heat(
                    Math.min(1.0, g),
                    (in < 1.0 ? 1.0 : 0.55 + 0.45 * Math.max(hot, s.flash)) * s.dim,
                    always ? s.cold : (in < 1.0 ? 0.0 : s.cold * (1.0 - Math.exp(-(w - 1.0) * 2.6)))
                );
            }

            box(vc, pose, o, f, ang, z, rr, p.across * size, p.thick * size, p.len * size, lean, p.tile, tint, glow, light);
        }
    }

    private static void swarm(VertexConsumer vc, Pose pose, Vec3 o, Nano.Frame f, Nano.Kit kit, Nano.State st, boolean glow, int light) {
        double arm = st.arm;
        double much = Math.sin(Math.PI * Math.min(1.0, arm));
        if (!(arm >= 1.0) && !(much < 0.02)) {
            for (int i = 0; i < kit.grains; i++) {
                double u = (i * 0.6180339 + arm * (2.2 + i % 5 * 0.35)) % 1.0;
                double s = kit.grain * (0.08 + 0.08 * (i * 7 % 4) / 3.0);
                double z = Mth.lerp(u, kit.from, kit.to);
                double rr = kit.crawl + 0.06 + 0.16 * (i * 3 % 5) / 4.0 + 0.35 * smooth((z + 2.0) / 3.0);
                s *= much * Math.min(1.0, (1.0 - u) * 5.0) * Math.min(1.0, u * 6.0);
                if (!(s < 0.01)) {
                    box(
                        vc,
                        pose,
                        o,
                        f,
                        i * 2.39996 + u * 9.0,
                        z,
                        rr,
                        s,
                        s,
                        s * 1.6,
                        0.0,
                        i % 16,
                        glow ? heat(0.75 + 0.25 * Math.sin(st.time * 30.0 + i), st.dim) : st.metal,
                        glow,
                        light
                    );
                }
            }
        }
    }

    private static void core(VertexConsumer vc, Pose pose, Vec3 o, Nano.Frame f, Nano.Kit kit, Nano.State s, double on) {
        double g = Math.min(1.0, on * (0.42 + 0.1 * Math.sin(s.time * 9.0) + 0.4 * s.charge) + s.flash);
        int c = heat(g, s.dim, s.cold);
        int n = 8;
        int last = kit.core.length - 1;

        for (int j = 0; j < last; j++) {
            for (int k = 0; k < n; k++) {
                double a0 = (Math.PI * 2) * k / n;
                double a1 = (Math.PI * 2) * (k + 1) / n;
                double[] p = kit.core[j];
                double[] q = kit.core[j + 1];
                flat(vc, pose, o, c, f.on(a0, p[1], p[0]), f.on(a1, p[1], p[0]), f.on(a1, q[1], q[0]), f.on(a0, q[1], q[0]));
            }
        }

        int hot = heat(Math.min(1.0, g + 0.35), s.dim, s.cold);
        double end = kit.core[last][0];

        for (int k = 0; k < n; k++) {
            double a0 = (Math.PI * 2) * k / n;
            double a1 = (Math.PI * 2) * (k + 1) / n;
            Vec3 mid = f.on(end + 0.3 * kit.lens);
            flat(vc, pose, o, hot, mid, f.on(a0, kit.lens, end), f.on(a1, kit.lens, end), mid);
        }
    }

    static void flat(VertexConsumer vc, Pose pose, Vec3 o, int c, Vec3... q) {
        for (Vec3 p : q) {
            Vtx.put(
                vc,
                pose,
                (float)(p.x - o.x),
                (float)(p.y - o.y),
                (float)(p.z - o.z),
                c,
                0.020833334F,
                0.020833334F,
                OverlayTexture.NO_OVERLAY,
                15728880,
                0.0F,
                1.0F,
                0.0F
            );
        }
    }

    private static void axis(Nano.Frame a, double z, Vec3[] out) {
        double d = z * a.size;
        Vec3 p = a.at.add(a.fwd.scale(d));
        Vec3 f = a.fwd;
        if (d < 0.0 && a.chain != null) {
            double left = -d;

            for (int j = a.last; j > 0 && a.chain[j] != null && a.chain[j - 1] != null; j--) {
                Vec3 seg = a.chain[j].subtract(a.chain[j - 1]);
                double len = seg.length();
                if (!(len < 1.0E-4)) {
                    f = seg.scale(1.0 / len);
                    p = a.chain[j].subtract(f.scale(Math.min(left, len)));
                    left -= len;
                    if (left <= 0.0) {
                        break;
                    }
                }
            }

            double k = smooth(1.0 + z / 1.9);
            if (k > 0.0) {
                p = p.lerp(a.at.add(a.fwd.scale(d)), k);
                f = f.lerp(a.fwd, k).normalize();
            }
        }

        out[0] = p;
        out[1] = f;
        Vec3 side = a.right.subtract(f.scale(a.right.dot(f)));
        out[2] = side.lengthSqr() < 1.0E-4 ? a.right : side.normalize();
        out[3] = out[2].cross(f);
    }

    private static void box(
        VertexConsumer vc,
        Pose pose,
        Vec3 o,
        Nano.Frame a,
        double ang,
        double z,
        double rr,
        double across,
        double thick,
        double len,
        double lean,
        int tile,
        int tint,
        boolean glow,
        int light
    ) {
        axis(a, z, AXIS);
        double size = a.size;
        Vec3 f = AXIS[1];
        double c = Math.cos(ang);
        double s = Math.sin(ang);
        Vec3 out = AXIS[2].scale(c).add(AXIS[3].scale(s));
        Vec3 round = AXIS[3].scale(c).subtract(AXIS[2].scale(s));
        Vec3 at = AXIS[0].add(out.scale(rr * size)).subtract(o);
        double cl = Math.cos(lean);
        double sl = Math.sin(lean);
        Vec3 l = f.scale(cl).add(out.scale(sl));
        Vec3 h = out.scale(cl).subtract(f.scale(sl));
        Vec3 x = round.scale(across * size / 2.0);
        Vec3 y = h.scale(thick * size / 2.0);
        Vec3 q = l.scale(len * size / 2.0);
        int li = glow ? 15728880 : light;
        boolean all = !MeshModel.cullBack;
        Vec3 to = eye.subtract(at);
        double th = to.dot(h);
        double tr = to.dot(round);
        double tl = to.dot(l);
        double hh = thick * size / 2.0;
        double hr = across * size / 2.0;
        double hl = len * size / 2.0;
        if (all || th > hh) {
            face(vc, pose, at.add(y), x, q, h, tile, tint, li);
        }

        if (all || th < -hh) {
            face(vc, pose, at.subtract(y), x, q, h.scale(-1.0), tile, tint, li);
        }

        if (all || tr > hr) {
            face(vc, pose, at.add(x), y, q, round, tile + 5, tint, li);
        }

        if (all || tr < -hr) {
            face(vc, pose, at.subtract(x), y, q, round.scale(-1.0), tile + 5, tint, li);
        }

        if (all || tl > hl) {
            face(vc, pose, at.add(q), x, y, l, tile + 9, tint, li);
        }

        if (all || tl < -hl) {
            face(vc, pose, at.subtract(q), x, y, l.scale(-1.0), tile + 9, tint, li);
        }
    }

    private static void face(VertexConsumer vc, Pose pose, Vec3 c, Vec3 u, Vec3 v, Vec3 n, int tile, int tint, int light) {
        float tu = (tile & 3) * 0.25F;
        float tv = (tile >> 2 & 3) * 0.25F;
        float nx = (float)n.x;
        float ny = (float)n.y;
        float nz = (float)n.z;
        Vtx.put(
            vc, pose, (float)(c.x - u.x - v.x), (float)(c.y - u.y - v.y), (float)(c.z - u.z - v.z), tint, tu, tv, OverlayTexture.NO_OVERLAY, light, nx, ny, nz
        );
        Vtx.put(
            vc,
            pose,
            (float)(c.x + u.x - v.x),
            (float)(c.y + u.y - v.y),
            (float)(c.z + u.z - v.z),
            tint,
            tu + 0.25F,
            tv,
            OverlayTexture.NO_OVERLAY,
            light,
            nx,
            ny,
            nz
        );
        Vtx.put(
            vc,
            pose,
            (float)(c.x + u.x + v.x),
            (float)(c.y + u.y + v.y),
            (float)(c.z + u.z + v.z),
            tint,
            tu + 0.25F,
            tv + 0.25F,
            OverlayTexture.NO_OVERLAY,
            light,
            nx,
            ny,
            nz
        );
        Vtx.put(
            vc,
            pose,
            (float)(c.x - u.x + v.x),
            (float)(c.y - u.y + v.y),
            (float)(c.z - u.z + v.z),
            tint,
            tu,
            tv + 0.25F,
            OverlayTexture.NO_OVERLAY,
            light,
            nx,
            ny,
            nz
        );
    }

    static int heat(double g, double bright) {
        g = Mth.clamp(g, 0.0, 1.0);
        double r = Math.min(1.0, 1.5 * g);
        double gr = 0.1 * g + 0.75 * Math.pow(g, 3.0);
        double b = 0.04 * g + 0.6 * Math.pow(g, 5.0);
        bright *= 255.0;
        return 0xFF000000 | (int)(r * bright) << 16 | (int)(gr * bright) << 8 | (int)(b * bright);
    }

    static int heat(double g, double bright, double cold) {
        if (cold <= 0.001) {
            return heat(g, bright);
        } else {
            g = Mth.clamp(g, 0.0, 1.0);
            double white = 2.2 * cold * (1.0 - cold) * g;
            cold = smooth((cold - 0.4) / 0.2);
            double r = Mth.lerp(cold, Math.min(1.0, 1.5 * g), 0.06 * g + 0.6 * Math.pow(g, 4.0));
            double gr = Mth.lerp(cold, 0.1 * g + 0.75 * Math.pow(g, 3.0), 0.42 * g + 0.5 * Math.pow(g, 3.0));
            double b = Mth.lerp(cold, 0.04 * g + 0.6 * Math.pow(g, 5.0), Math.min(1.0, 1.4 * g));
            bright *= 255.0;
            return 0xFF000000
                | (int)(Math.min(1.0, Mth.lerp(white, r, g)) * bright) << 16
                | (int)(Math.min(1.0, Mth.lerp(white, gr, g)) * bright) << 8
                | (int)(Mth.lerp(white, b, g) * bright);
        }
    }

    static void sounds(Vec3 p, double was, double arm, double far, double pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && p != null && arm != was) {
            float vol = (float)(far / 16.0);
            boolean building = arm > was;
            if (was <= 0.001 && building) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, vol, (float)(1.5 * pitch), false);
            }

            int clicks = 16;
            if ((int)(arm * clicks) != (int)(was * clicks) && arm > 0.03) {
                level.playLocalSound(
                    p.x, p.y, p.z, SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, vol, (float)((building ? 1.1 + 0.8 * arm : 0.8 + 0.7 * arm) * pitch), false
                );
            }

            if (was < 0.9 && arm >= 0.9) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.HOSTILE, vol, (float)(1.5 * pitch), false);
            }

            if (was < 1.0 && arm >= 1.0) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, vol, (float)(1.9 * pitch), false);
            }

            if (was >= 1.0 && arm < 1.0) {
                level.playLocalSound(p.x, p.y, p.z, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.HOSTILE, vol, (float)(1.3 * pitch), false);
            }
        }
    }

    static final class Frame {
        Vec3 at;
        Vec3 fwd;
        Vec3 right;
        Vec3 up;
        Vec3[] chain;
        int last;
        double size;

        Vec3 on(double z) {
            return this.at.add(this.fwd.scale(z * this.size));
        }

        Vec3 on(double ang, double r, double z) {
            return this.on(z).add(this.right.scale(Math.cos(ang) * r * this.size)).add(this.up.scale(Math.sin(ang) * r * this.size));
        }
    }

    static final class Kit {
        final List<Nano.Plate> plates = new ArrayList<>();
        double swept = 11.0;
        double crawl = 0.24;
        int grains = 110;
        double grain = 1.0;
        double from = -16.0;
        double to = 3.5;
        double[][] core;
        double lens;

        Nano.Kit add(double ang, double z, double r, double across, double thick, double len, double lean, double when, int kind, int which) {
            int n = this.plates.size();
            double jitter = (n * 0.6180339 % 1.0 - 0.5) * 0.07;
            this.plates
                .add(
                    new Nano.Plate(
                        ang, z, r, across, thick, len, lean, when < 0.0 ? -1.0 : Mth.clamp(when + jitter, 0.0, 1.0), kind, which, (n * 7 + n / 5) % 16
                    )
                );
            return this;
        }

        Nano.Kit ring(
            int n, double turn, double z, double r, double across, double thick, double len, double lean, double when, double each, int kind, int which
        ) {
            for (int k = 0; k < n; k++) {
                this.add((k + turn) * (Math.PI * 2) / n, z, r, across, thick, len, lean, when < 0.0 ? -1.0 : when + each * k, kind, which);
            }

            return this;
        }
    }

    interface Move {
        void now(Nano.Plate var1, double[] var2);
    }

    static final class Piece {
        private final List<float[]> quads = new ArrayList<>();
        private int n;
        private final List<Float> shades = new ArrayList<>();

        Nano.Piece plate(double ang, double y, double r, double across, double thick, double len, double lean) {
            double c = Math.cos(ang);
            double s = Math.sin(ang);
            double cl = Math.cos(lean);
            double sl = Math.sin(lean);
            Vec3 out = new Vec3(c, 0.0, s);
            Vec3 round = new Vec3(-s, 0.0, c);
            Vec3 f = new Vec3(0.0, 1.0, 0.0);
            return this.box(out.scale(r).add(0.0, y, 0.0), round, out.scale(cl).subtract(f.scale(sl)), f.scale(cl).add(out.scale(sl)), across, thick, len);
        }

        Nano.Piece ring(int k, double turn, double y, double r, double across, double thick, double len, double lean) {
            for (int i = 0; i < k; i++) {
                this.plate((i + turn) * (Math.PI * 2) / k, y, r, across, thick, len, lean);
            }

            return this;
        }

        Nano.Piece block(double x, double y, double z, double w, double h, double d) {
            return this.box(new Vec3(x, y, z), new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 0.0, 1.0), new Vec3(0.0, 1.0, 0.0), w, d, h);
        }

        Nano.Piece wheel(int k, double turn, double x, double y, double z, double r, double wide, double thick, double len) {
            for (int i = 0; i < k; i++) {
                double a = (i + turn) * (Math.PI * 2) / k;
                Vec3 out = new Vec3(0.0, Math.cos(a), Math.sin(a));
                Vec3 round = new Vec3(0.0, -Math.sin(a), Math.cos(a));
                this.box(new Vec3(x, y, z).add(out.scale(r)), new Vec3(1.0, 0.0, 0.0), out, round, wide, thick, len);
            }

            return this;
        }

        Nano.Piece box(Vec3 at, Vec3 x, Vec3 h, Vec3 l, double across, double thick, double len) {
            int tile = (this.n * 7 + this.n / 5) % 16;
            this.n++;
            Vec3 a = x.scale(across / 2.0);
            Vec3 b = h.scale(thick / 2.0);
            Vec3 c = l.scale(len / 2.0);

            for (float s : new float[]{1.0F, 0.5F, 0.7F, 0.7F, 0.55F, 0.55F}) {
                this.shades.add(s);
            }

            this.face(at.add(b), a, c, h, tile);
            this.face(at.subtract(b), a, c, h.scale(-1.0), tile);
            this.face(at.add(a), b, c, x, tile + 5);
            this.face(at.subtract(a), b, c, x.scale(-1.0), tile + 5);
            this.face(at.add(c), a, b, l, tile + 9);
            this.face(at.subtract(c), a, b, l.scale(-1.0), tile + 9);
            return this;
        }

        private void face(Vec3 c, Vec3 u, Vec3 v, Vec3 nn, int tile) {
            float tu = (tile & 3) * 0.25F;
            float tv = (tile >> 2 & 3) * 0.25F;
            int[][] k = new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};

            for (int[] q : k) {
                Vec3 p = c.add(u.scale(q[0])).add(v.scale(q[1]));
                this.quads
                    .add(
                        new float[]{
                            (float)p.x,
                            (float)p.y,
                            (float)p.z,
                            (float)nn.x,
                            (float)nn.y,
                            (float)nn.z,
                            tu + (q[0] > 0 ? 0.25F : 0.0F),
                            tv + (q[1] > 0 ? 0.25F : 0.0F)
                        }
                    );
            }
        }

        MeshModel.Part steel() {
            MeshModel.Part p = this.part();
            p.shade = new float[this.quads.size()];

            for (int i = 0; i < p.shade.length; i++) {
                p.shade[i] = this.shades.get(i / 4);
            }

            return p.onSheet(1, 34.0, true);
        }

        MeshModel.Part part() {
            int v = this.quads.size();
            float[] pos = new float[v * 3];
            float[] nrm = new float[v * 3];
            float[] uv = new float[v * 2];
            int[] q = new int[v];

            for (int i = 0; i < v; q[i] = i++) {
                float[] a = this.quads.get(i);
                System.arraycopy(a, 0, pos, i * 3, 3);
                System.arraycopy(a, 3, nrm, i * 3, 3);
                System.arraycopy(a, 6, uv, i * 2, 2);
            }

            MeshModel.Part out = new MeshModel.Part(pos, nrm, uv, q);
            out.closed = true;
            return out;
        }
    }

    record Plate(double ang, double z, double r, double across, double thick, double len, double lean, double when, int kind, int which, int tile) {
    }

    static final class State {
        double arm;
        double time;
        double charge;
        double flash;
        double coreOn = -1.0;
        double dim = 1.0;
        int light;
        double cold;
        int metal = -1;
        boolean far;
    }
}
