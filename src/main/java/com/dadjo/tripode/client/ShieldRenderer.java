package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.Shield;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class ShieldRenderer {
    private static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/tripode_shield.png");
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_shield_glow.png");
    private static final ResourceLocation STAR = Ids.of("tripode", "textures/entity/tripode_shield_star.png");
    private static final ResourceLocation ARC = Ids.of("tripode", "textures/entity/tripode_shield_arc.png");
    static final int BLOW = 0;
    static final int BROKEN = 1;
    static final int BACK = 2;
    private static final double[] LIFE = new double[]{1.4, 3.4, 2.8};
    private static final double[] REACH = new double[]{0.42, Math.PI, Math.PI};
    private static final double[] RUSH = new double[]{5.5, 2.4, 1.5};
    private static final int[] SPOKES = new int[]{64, 150, 96};
    private static final double[] STEP = new double[]{0.016800000000000002, 0.03, 0.09};
    private static final float[] CRACK = new float[]{0.85F, 0.6F, 1.0F};
    private static final float[] HOT = new float[]{1.0F, 1.0F, 1.0F};
    private static final float[] WAVE = new float[]{0.4F, 0.82F, 1.0F};
    private static final Map<TripodEntity, ShieldRenderer.State> STATES = new WeakHashMap<>();
    static int lastRipples;
    static double lastAge;
    private static final double IMPACT_R0 = 3.5;
    private static final double IMPACT_R1 = 10.0;
    private static final float[] PALE = new float[]{0.82F, 0.9F, 1.0F};
    private static final double ECHO_LAG = 0.16;

    private ShieldRenderer() {
    }

    public static void draw(TripodEntity e, TripodRig r, PoseStack ps, MultiBufferSource buffers, Vec3 o, float pt) {
        if (!e.shieldEnabled()) {
            STATES.remove(e);
            return;
        }
        ShieldRenderer.State st = STATES.computeIfAbsent(e, k -> new ShieldRenderer.State());
        double now = ((float)e.level().getGameTime() + pt) / 20.0;
        int hits = e.shieldHits();
        if (st.seen < 0) {
            st.seen = hits;
        }

        if (hits != st.seen) {
            st.seen = hits;
            Vector3f h = e.shieldHit();
            float len = h.length();
            int kind = len > 2.5F ? 2 : (len > 1.5F ? 1 : 0);
            if (len > 0.01F) {
                st.ripples.add(new ShieldRenderer.Ripple(new Vec3(h.x, h.y, h.z).normalize(), Math.min(1.0F, len), now, kind));
            }

            if (st.ripples.size() > 8) {
                st.ripples.remove(0);
            }
        }

        st.ripples.removeIf(rpx -> now - rpx.born > LIFE[rpx.kind] || now < rpx.born - 1.0);
        lastRipples = st.ripples.size();
        lastAge = st.ripples.isEmpty() ? -1.0 : now - st.ripples.get(st.ripples.size() - 1).born;
        if (!st.ripples.isEmpty() && e != PilotClient.piloted()) {
            Shield.Frame f = Shield.frame(r.hull, r.fwd, Shield.shape(e));
            Pose pose = ps.last();
            List<ShieldRenderer.Ripple> blows = new ArrayList<>();

            for (ShieldRenderer.Ripple rp : st.ripples) {
                if (rp.kind == 0) {
                    blows.add(rp);
                }
            }

            for (ShieldRenderer.Ripple rpx : blows.subList(Math.max(0, blows.size() - 6), blows.size())) {
                impact(e, rpx, f, ps, buffers, o, now);
            }

            List<ShieldRenderer.Ripple> sweeping = new ArrayList<>();

            for (ShieldRenderer.Ripple rpx : st.ripples) {
                if (rpx.kind != 0) {
                    sweeping.add(rpx);
                }
            }

            for (ShieldRenderer.Ripple rpxx : sweeping.subList(Math.max(0, sweeping.size() - 2), sweeping.size())) {
                int kindx = rpxx.kind;
                int spokes = SPOKES[kindx];
                double reach = REACH[kindx];
                double rush = RUSH[kindx];
                double K = reach / 1.25;
                double age = now - rpxx.born;
                double s0 = rpxx.strength;
                double fade = Math.pow(Math.max(0.0, 1.0 - age / LIFE[kindx]), 1.5);
                double front = reach * (1.0 - Math.exp(-age * rush));
                double spent = kindx == 0 ? Math.max(0.0, 1.0 - Math.pow(front / reach, 4.0)) : 1.0;
                double echoAt = age > 0.16 ? reach * 0.8 * (1.0 - Math.exp(-(age - 0.16) * rush)) : -1.0;
                double far = Math.min(Math.PI, front + 0.12 * K);
                double[] rings = rings(far, front, echoAt, STEP[kindx], K);
                Vec3 hx = rpxx.dir;
                Vec3 a = Math.abs(hx.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
                Vec3 b1 = a.subtract(hx.scale(a.dot(hx))).normalize();
                Vec3 b2 = hx.cross(b1);
                int n = rings.length;
                Vec3[][] pat = new Vec3[n][spokes + 1];
                float[][][] pcol = new float[n][spokes + 1][3];
                float[][][] puv = new float[n][spokes + 1][2];

                for (int i = 0; i < n; i++) {
                    double ang = rings[i];
                    double x = ang - front;
                    double y = ang - echoAt;
                    double edge = x > 0.0 ? Math.exp(-(x / (0.03 * K)) * (x / (0.03 * K))) : Math.exp(-(x / (0.08 * K)) * (x / (0.08 * K)));
                    double waves = x < 0.0 ? Math.exp(-(x / (0.7 * K)) * (x / (0.7 * K))) * Math.pow(0.5 + 0.5 * Math.cos(x * 26.0 / K + age * 9.0), 3.0) : 0.0;
                    double echo = echoAt > 0.0 ? Math.exp(-(y / (0.05 * K)) * (y / (0.05 * K))) : 0.0;
                    double thin = kindx == 0 ? Math.exp(-ang / K * 0.55) : 0.55 + 0.45 * Math.exp(-ang * 0.8);
                    double core = Math.exp(-(ang / (0.1 * K)) * (ang / (0.1 * K))) * Math.exp(-age * 8.0);
                    double ringHot = s0 * fade * (1.3 * edge * thin * spent + 1.4 * core);
                    double ringWave = s0 * fade * spent * (0.75 * waves + 0.55 * echo) * thin;
                    if (kindx == 1) {
                        ringWave *= 0.35;
                    }

                    for (int j = 0; j <= spokes; j++) {
                        double az = (Math.PI * 2) * j / spokes;
                        Vec3 d = hx.scale(Math.cos(ang)).add(b1.scale(Math.sin(ang) * Math.cos(az))).add(b2.scale(Math.sin(ang) * Math.sin(az)));
                        pat[i][j] = f.world(d).subtract(o);
                        double vein = ang < front
                            ? Math.pow(Math.max(0.0, Math.cos(7.0 * az + Math.sin(ang / K * 11.0) * 1.4)), 14.0)
                                * Math.exp(-ang / (0.35 * K))
                                * Math.exp(-age * 4.5)
                                * s0
                                * fade
                                * 0.6
                            : 0.0;
                        double hot = ringHot + vein;
                        double crack = kindx == 1 && ang < front ? cracks(ang, az, age, front) * s0 * fade : 0.0;

                        for (int c = 0; c < 3; c++) {
                            pcol[i][j][c] = (float)Math.min(1.0, hot * HOT[c] + ringWave * WAVE[c] + crack * CRACK[c]);
                        }

                        puv[i][j][0] = (float)j / spokes;
                        puv[i][j][1] = (float)(ang / Math.PI);
                    }
                }

                quads(Late.glow(buffers, RenderType.eyes(TEXTURE)), pose, pat, pcol, puv);
            }
        }
    }

    private static void impact(TripodEntity e, ShieldRenderer.Ripple rp, Shield.Frame f, PoseStack ps, MultiBufferSource buffers, Vec3 o, double now) {
        double age = now - rp.born;
        double life = LIFE[0];
        if (!(age < 0.0) && !(age > life)) {
            double s0 = rp.strength;
            double R = 3.5 + 6.5 * s0;
            Vec3 l0 = rp.dir;
            Vec3 at = f.world(l0);
            Vec3 n = f.normal(l0);
            Vec3 a = Math.abs(n.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
            Vec3 t1 = a.subtract(n.scale(a.dot(n))).normalize();
            Vec3 t2 = n.cross(t1);
            long seed = Double.doubleToLongBits(rp.born) * 31L + Double.doubleToLongBits(l0.x + l0.y * 7.0 + l0.z * 13.0);
            Random dice = new Random(seed);
            double turn = dice.nextDouble() * Math.PI * 2.0;
            double uo = dice.nextDouble();
            double vo = dice.nextDouble();
            Pose pose = ps.last();
            double fadeAll = Math.pow(1.0 - age / life, 1.4);
            double spread = R * (0.55 + 0.45 * (1.0 - Math.exp(-age * 9.0)));
            int rings = 8;
            int spokes = 24;
            Vec3[][] pat = new Vec3[rings + 1][spokes + 1];
            float[][][] col = new float[rings + 1][spokes + 1][3];
            float[][][] uv = new float[rings + 1][spokes + 1][2];
            double b = (s0 * 0.5 + 0.5) * fadeAll;

            for (int i = 0; i <= rings; i++) {
                double k = (double)i / rings;
                double rho = spread * k;
                double lit = b * (1.4 * Math.exp(-age * 5.0) + 0.6) * Math.exp(-age * 2.2 * k);
                float[] c = white(k * Math.min(1.0, age * 2.0));

                for (int j = 0; j <= spokes; j++) {
                    double az = (Math.PI * 2) * j / spokes;
                    double x = Math.cos(az) * rho;
                    double y = Math.sin(az) * rho;
                    pat[i][j] = onBubble(f, at.add(t1.scale(x)).add(t2.scale(y)), 0.06).subtract(o);
                    double flick = 0.85 + 0.15 * Math.sin(age * 41.0 + j * 1.9 + i * 0.7);

                    for (int q = 0; q < 3; q++) {
                        col[i][j][q] = (float)Math.min(1.0, lit * flick * c[q]);
                    }

                    double ru = Math.cos(az + turn) * k * 0.5;
                    double rv = Math.sin(az + turn) * k * 0.5;
                    uv[i][j][0] = (float)(0.5 + ru);
                    uv[i][j][1] = (float)(0.5 + rv);
                }
            }

            quads(Late.glow(buffers, RenderType.eyes(GLOW)), pose, pat, col, uv);
            double flash = s0 * 0.5 + 0.5;
            double starB = Math.exp(-age * 6.0) * flash * 1.4;
            double starR = R * (0.7 + 0.3 * s0) * (0.6 + 0.4 * Math.exp(-age * 10.0));
            if (starB > 0.01) {
                VertexConsumer vc = Late.glow(buffers, RenderType.eyes(STAR));
                double sp = turn * 0.5;
                Vec3 su = t1.scale(Math.cos(sp)).add(t2.scale(Math.sin(sp)));
                Vec3 sv = n.cross(su);
                Vec3 c = at.add(n.scale(0.12)).subtract(o);
                Vec3[] pts = new Vec3[]{
                    c.subtract(su.scale(starR)).subtract(sv.scale(starR)),
                    c.add(su.scale(starR)).subtract(sv.scale(starR)),
                    c.add(su.scale(starR)).add(sv.scale(starR)),
                    c.subtract(su.scale(starR)).add(sv.scale(starR))
                };
                float[][] puv = new float[][]{{0.0F, 0.0F}, {1.0F, 0.0F}, {1.0F, 1.0F}, {0.0F, 1.0F}};
                int g = (int)(Math.min(1.0, starB) * 255.0);

                for (int side = 0; side < 2; side++) {
                    for (int k = 0; k < 4; k++) {
                        int q = side == 0 ? k : 3 - k;
                        vertex(vc, pose, pts[q], g, g, g, puv[q][0], puv[q][1]);
                    }
                }
            }

            VertexConsumer vc = Late.glow(buffers, RenderType.eyes(ARC));
            Random cr = new Random(seed ^ 25214903917L);
            double heat = (s0 * 0.5 + 0.6) * Math.pow(1.0 - age / life, 1.1) * (0.75 + 0.25 * Math.exp(-age * 6.0));
            double w = 0.07 + 0.06 * s0;
            double reachK = Math.min(1.0, age * 25.0);
            int main = 5 + (int)(4.0 * s0) + cr.nextInt(2);
            double[] endR = new double[main];
            double[] endA = new double[main];
            double[][] mid = new double[main][];

            for (int c = 0; c < main; c++) {
                double ang = turn + (Math.PI * 2) * (c + 0.3 * (cr.nextDouble() - 0.5)) / main;
                double len = R * (0.6 + 0.5 * cr.nextDouble()) * reachK;
                int legs = 3 + cr.nextInt(3);
                double x = 0.0;
                double y = 0.0;

                for (int m = 0; m < legs; m++) {
                    double ys = ang + (cr.nextDouble() - 0.5) * 0.7;
                    double l = len / legs * (0.7 + 0.6 * cr.nextDouble());
                    double nx = x + Math.cos(ys) * l;
                    double ny = y + Math.sin(ys) * l;
                    double t0 = (double)m / legs;
                    double t1v = (double)(m + 1) / legs;
                    crack(
                        vc,
                        pose,
                        f,
                        at,
                        t1,
                        t2,
                        o,
                        x,
                        y,
                        nx,
                        ny,
                        w * (1.0 - t0 * 0.7),
                        w * (1.0 - t1v * 0.7),
                        heat * (1.0 - t0 * 0.6),
                        heat * (1.0 - t1v * 0.6)
                    );
                    if (m > 0 && cr.nextDouble() < 0.55) {
                        double fa = ys + (cr.nextBoolean() ? 1 : -1) * (0.4 + 0.5 * cr.nextDouble());
                        double fl = l * (0.5 + 0.6 * cr.nextDouble());
                        crack(
                            vc,
                            pose,
                            f,
                            at,
                            t1,
                            t2,
                            o,
                            x,
                            y,
                            x + Math.cos(fa) * fl,
                            y + Math.sin(fa) * fl,
                            w * 0.5 * (1.0 - t0 * 0.6),
                            w * 0.15,
                            heat * 0.7 * (1.0 - t0 * 0.6),
                            heat * 0.2
                        );
                    }

                    if (m == legs / 2) {
                        mid[c] = new double[]{nx, ny, t1v};
                    }

                    x = nx;
                    y = ny;
                }

                endR[c] = Math.sqrt(x * x + y * y);
                endA[c] = Math.atan2(y, x);
            }

            for (int c = 0; c < main; c++) {
                double[] p0 = mid[c];
                double[] p1 = mid[(c + 1) % main];
                if (p0 != null && p1 != null && !(cr.nextDouble() < 0.35)) {
                    double mx = (p0[0] + p1[0]) * 0.5 * (0.85 + 0.2 * cr.nextDouble());
                    double my = (p0[1] + p1[1]) * 0.5 * (0.85 + 0.2 * cr.nextDouble());
                    double hb = heat * 0.6 * (1.0 - p0[2] * 0.5);
                    crack(vc, pose, f, at, t1, t2, o, p0[0], p0[1], mx, my, w * 0.45, w * 0.35, hb, hb * 0.8);
                    crack(vc, pose, f, at, t1, t2, o, mx, my, p1[0], p1[1], w * 0.35, w * 0.45, hb * 0.8, hb);
                }
            }

            int arcs = 4 + (int)(5.0 * s0);

            for (int k = 0; k < arcs; k++) {
                double start = dice.nextDouble() * 0.35;
                double last = 0.12 + dice.nextDouble() * 0.2;
                double dir0 = dice.nextDouble() * Math.PI * 2.0;
                double len = R * (0.55 + 0.5 * dice.nextDouble());
                long arcSeed = dice.nextLong();
                double t = (age - start) / last;
                if (!(t < 0.0) && !(t > 1.0)) {
                    Random jag = new Random(arcSeed + (long)(age / 0.04));
                    double grow = Math.min(1.0, t * 3.0);
                    double bright = Math.sin(Math.PI * Math.min(1.0, t)) * (0.7 + 0.3 * jag.nextDouble()) * (0.5 + 0.5 * s0);
                    int segs = 8;
                    double[] xs = new double[segs + 1];
                    double[] ysx = new double[segs + 1];
                    double ang = dir0;
                    double x = 0.0;
                    double y = 0.0;
                    double step = len * grow / segs;

                    for (int m = 0; m <= segs; m++) {
                        xs[m] = x;
                        ysx[m] = y;
                        ang += (jag.nextDouble() - 0.5) * 1.3;
                        x += Math.cos(ang) * step;
                        y += Math.sin(ang) * step;
                    }

                    double wx = 0.12 + 0.08 * s0;

                    for (int m = 0; m < segs; m++) {
                        double dx = xs[m + 1] - xs[m];
                        double dy = ysx[m + 1] - ysx[m];
                        double dl = Math.sqrt(dx * dx + dy * dy) + 1.0E-6;
                        double px = -dy / dl * wx;
                        double py = dx / dl * wx;
                        double tip0 = 1.0 - (double)m / segs;
                        double tip1 = 1.0 - (double)(m + 1) / segs;
                        Vec3 p0 = onBubble(f, at.add(t1.scale(xs[m] - px * tip0)).add(t2.scale(ysx[m] - py * tip0)), 0.1).subtract(o);
                        Vec3 p1 = onBubble(f, at.add(t1.scale(xs[m + 1] - px * tip1)).add(t2.scale(ysx[m + 1] - py * tip1)), 0.1).subtract(o);
                        Vec3 p2 = onBubble(f, at.add(t1.scale(xs[m + 1] + px * tip1)).add(t2.scale(ysx[m + 1] + py * tip1)), 0.1).subtract(o);
                        Vec3 p3 = onBubble(f, at.add(t1.scale(xs[m] + px * tip0)).add(t2.scale(ysx[m] + py * tip0)), 0.1).subtract(o);
                        float[] c0 = white((double)m / segs);
                        float[] c1 = white((double)(m + 1) / segs);
                        double b0 = bright * (0.4 + 0.6 * tip0);
                        double b1 = bright * (0.4 + 0.6 * tip1);
                        Vec3[] pts = new Vec3[]{p0, p1, p2, p3};
                        double[] bs = new double[]{b0, b1, b1, b0};
                        float[][] cs = new float[][]{c0, c1, c1, c0};
                        float[][] puv = new float[][]{{0.0F, 0.0F}, {1.0F, 0.0F}, {1.0F, 1.0F}, {0.0F, 1.0F}};

                        for (int side = 0; side < 2; side++) {
                            for (int q4 = 0; q4 < 4; q4++) {
                                int q = side == 0 ? q4 : 3 - q4;
                                float[] cc = cs[q];
                                double bb = Math.min(1.0, bs[q]);
                                vertex(vc, pose, pts[q], (int)(bb * cc[0] * 255.0), (int)(bb * cc[1] * 255.0), (int)(bb * cc[2] * 255.0), puv[q][0], puv[q][1]);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void crack(
        VertexConsumer vc,
        Pose pose,
        Shield.Frame f,
        Vec3 at,
        Vec3 t1,
        Vec3 t2,
        Vec3 o,
        double x0,
        double y0,
        double x1,
        double y1,
        double w0,
        double w1,
        double b0,
        double b1
    ) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dl = Math.sqrt(dx * dx + dy * dy) + 1.0E-6;
        double px = -dy / dl;
        double py = dx / dl;
        Vec3[] pts = new Vec3[]{
            onBubble(f, at.add(t1.scale(x0 - px * w0)).add(t2.scale(y0 - py * w0)), 0.09).subtract(o),
            onBubble(f, at.add(t1.scale(x1 - px * w1)).add(t2.scale(y1 - py * w1)), 0.09).subtract(o),
            onBubble(f, at.add(t1.scale(x1 + px * w1)).add(t2.scale(y1 + py * w1)), 0.09).subtract(o),
            onBubble(f, at.add(t1.scale(x0 + px * w0)).add(t2.scale(y0 + py * w0)), 0.09).subtract(o)
        };
        double[] bs = new double[]{b0, b1, b1, b0};
        float[][] uv = new float[][]{{0.0F, 0.0F}, {1.0F, 0.0F}, {1.0F, 1.0F}, {0.0F, 1.0F}};

        for (int side = 0; side < 2; side++) {
            for (int k = 0; k < 4; k++) {
                int q = side == 0 ? k : 3 - k;
                int g = (int)(Mth.clamp(bs[q], 0.0, 1.0) * 255.0);
                vertex(vc, pose, pts[q], g, g, g, uv[q][0], uv[q][1]);
            }
        }
    }

    private static Vec3 onBubble(Shield.Frame f, Vec3 p, double out) {
        Vec3 l = f.local(p).normalize();
        return f.world(l).add(f.normal(l).scale(out));
    }

    private static float[] white(double k) {
        float[] c = new float[3];
        double t = Mth.clamp(k, 0.0, 1.0);

        for (int q = 0; q < 3; q++) {
            c[q] = (float)(1.0 - t + t * PALE[q]);
        }

        return c;
    }

    private static void vertex(VertexConsumer vc, Pose pose, Vec3 p, int r, int g, int b, float u, float v) {
        Vtx.add(vc, pose, (float)p.x, (float)p.y, (float)p.z)
            .setColor(r, g, b, 255)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(15728880)
            .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static double cracks(double ang, double az, double age, double front) {
        double main = Math.cos(9.0 * az + 1.9 * Math.sin(ang * 7.3 + az * 3.0) + 0.9 * Math.sin(ang * 23.0 + az * 11.0));
        double fork = Math.cos(23.0 * az - 2.3 * Math.sin(ang * 13.1 + az * 5.0) + 1.2 * Math.sin(ang * 37.0));
        double lines = Math.pow(Math.max(0.0, main), 48.0) + 0.8 * Math.pow(Math.max(0.0, fork), 70.0) * Math.min(1.0, ang * 1.6);
        double behind = front - ang;
        double heat = 0.45 + 0.9 * Math.exp(-behind * 2.2);
        double flicker = 0.65 + 0.35 * Math.sin(age * 37.0 + az * 5.0 + ang * 9.0) * Math.sin(age * 23.0 - ang * 4.0);
        double flash = 0.22 * Math.exp(-age * 2.5);
        return lines * heat * flicker * 1.6 + flash * Math.exp(-behind * 0.4);
    }

    private static double[] rings(double far, double front, double echo, double step, double K) {
        TreeSet<Double> at = new TreeSet<>();
        double a = 0.0;

        while (a < far) {
            at.add(a);
            a += step;
        }

        for (double c : new double[]{front, echo}) {
            if (!(c <= 0.0)) {
                for (double ax = Math.max(0.0, c - 0.16 * K); ax <= Math.min(far, c + 0.08 * K); ax += 0.008 * K) {
                    at.add(ax);
                }
            }
        }

        at.add(far);
        double[] out = new double[at.size()];
        int k = 0;

        for (double ax : at) {
            out[k++] = ax;
        }

        return out;
    }

    private static void quads(VertexConsumer vc, Pose pose, Vec3[][] at, float[][][] col, float[][][] uv) {
        for (int i = 0; i + 1 < at.length; i++) {
            for (int j = 0; j + 1 < at[i].length; j++) {
                float lit = 0.0F;

                for (float[] c : new float[][]{col[i][j], col[i + 1][j], col[i + 1][j + 1], col[i][j + 1]}) {
                    lit += c[0] + c[1] + c[2];
                }

                if (!(lit < 0.01F)) {
                    int[][] c = new int[][]{{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};

                    for (int side = 0; side < 2; side++) {
                        for (int k = 0; k < 4; k++) {
                            int[] q = c[side == 0 ? k : 3 - k];
                            Vec3 p = at[q[0]][q[1]];
                            float[] l = col[q[0]][q[1]];
                            float[] t = uv[q[0]][q[1]];
                            Vtx.add(vc, pose, (float)p.x, (float)p.y, (float)p.z)
                                .setColor((int)(l[0] * 255.0F), (int)(l[1] * 255.0F), (int)(l[2] * 255.0F), 255)
                                .setUv(t[0], t[1])
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setLight(15728880)
                                .setNormal(pose, 0.0F, 1.0F, 0.0F);
                        }
                    }
                }
            }
        }
    }

    private record Ripple(Vec3 dir, float strength, double born, int kind) {
    }

    private static final class State {
        int seen = -1;
        final List<ShieldRenderer.Ripple> ripples = new ArrayList<>();
    }
}
