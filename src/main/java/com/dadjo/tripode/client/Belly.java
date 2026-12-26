package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class Belly {
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_glow.png");
    private static final float U = 0.75F;
    public static final float MOUTH_Y = -10.45F;
    public static final float THROAT_R = 3.6F;
    public static final float THROAT_TOP = -7.35F;
    private static final float PLATE_R = 6.5F;
    private static final float SKIRT_R = 8.2F;
    private static final float SKIRT_Y = -7.25F;
    private static final int SIDES = 24;
    private static final int BLADES = 10;
    private static final int RIBS = 12;
    private static final int LIGHTS = 12;
    static final float SOCKET_R = 5.1F;
    static final double[] SOCKET_ANGLES = new double[]{0.0, 120.0, -120.0};
    private static final int METAL = TripodRenderer.ALIEN ? -2302756 : -13881548;
    private static final int METAL_DARK = TripodRenderer.ALIEN ? -5723992 : -15000288;
    private static final int METAL_LIGHT = TripodRenderer.ALIEN ? -1 : -12565430;
    private static final int PIT = TripodRenderer.ALIEN ? -12566464 : -16382458;
    private static final ResourceLocation STILL = TripodRenderer.ALIEN ? TripodRenderer.TEXTURE : Ids.of("tripode", "textures/entity/tripode_glow.png");
    private static final float WALL_R = 4.6F;
    private static MeshModel.Part ribs;
    private static MeshModel.Part ribHinges;
    private static final double[] RIB_TURN = new double[18];
    private static MeshModel.Part still;

    private Belly() {
    }

    public static double[] socket(int c) {
        if (c == 5) return com.dadjo.tripode.entity.ManualScanner.mount();
        float s = 1.6F;
        if (c >= SOCKET_ANGLES.length) {
            int k = c - SOCKET_ANGLES.length;
            double a = Math.toRadians(20 + k * 40 + k % 2 * 9);
            double rr = 5.699999904632568 + k % 3 * 0.7;
            return new double[]{Math.sin(a) * rr * s, (-10.849999809265137 + k % 3 * 0.3) * s, Math.cos(a) * rr * s};
        } else {
            double a = Math.toRadians(SOCKET_ANGLES[c]);
            return new double[]{Math.sin(a) * 5.1F * s, (double)-10.95F * s, Math.cos(a) * 5.1F * s};
        }
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, TripodEntity e, int light, float pt) {
        double open = r.iris;
        ps.pushPose();
        TripodRenderer.place(ps, o, r.hull, r.left, r.up, r.fwd);
        if (still == null) {
            still = TripodRenderer.ALIEN ? buildStill().onSheet(2, 34.0, true) : buildStill();
        }

        float sc = 1.6F;
        boolean card = LinkBuffers.begin(RenderType.entityCutoutNoCull(STILL))
            && LinkBuffers.draw(still, sc, sc, sc, ps.last(), light, OverlayTexture.NO_OVERLAY, true);
        LinkBuffers.end();
        boolean shut = r.ribs < 0.004;
        boolean kept = false;
        if (TripodRenderer.ALIEN) {
            if (ribs == null) {
                buildRibs();
            }

            if (shut) {
                kept = LinkBuffers.begin(RenderType.entityCutoutNoCull(STILL))
                    && LinkBuffers.draw(ribs, sc, sc, sc, ps.last(), light, OverlayTexture.NO_OVERLAY, true);
                LinkBuffers.end();
            }
        }

        ps.scale(sc, sc, sc);
        Pose pose = ps.last();
        if (TripodRenderer.ALIEN && !kept) {
            double breath = Math.sin(r.time() * 1.7);

            for (int k = 0; k < RIB_TURN.length; k++) {
                double own = Math.sin(k * 2.4 + 1.0);
                double in = Nano.smooth(Math.max(0.0, Math.min(1.0, r.ribs * 1.35 - 0.35 * (k % 6) / 5.0)));
                RIB_TURN[k] = Math.toRadians(in * (23.0 + 4.0 * own + 2.0 * breath + 1.2 * Math.sin(r.time() * 5.0 + k * 1.9)));
            }

            ribs.drawHinged(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(STILL)), light, OverlayTexture.NO_OVERLAY, ribHinges, RIB_TURN);
        }

        if (!card) {
            still.drawShaded(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(STILL)), light, OverlayTexture.NO_OVERLAY);
        }

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(GLOW));
        double swing = open * 1.12;
        double step = Math.PI / 5;

        for (int k = 0; k < 10 && open < 0.96; k++) {
            double th = k * step;
            float y = -10.33F + k * 0.012F;
            Vec3 pivot = p(3.6999999046325684, th, y);
            Vec3[] blade = new Vec3[]{pivot, p(3.6999999046325684, th + 1.6 * step, y), p(0.25, th + 1.6 * step + 0.9, y), p(1.5, th + 0.35, y)};

            for (int i = 1; i < 4; i++) {
                blade[i] = turn(blade[i], pivot, swing);
            }

            int shade = TripodRenderer.ALIEN ? (k % 2 == 0 ? -15198179 : -15592938) : (k % 2 == 0 ? -11907241 : -12960187);
            quad(vc, pose, light, shade, 0.0F, -1.0F, 0.0F, blade[0], blade[1], blade[2], blade[3]);
            Vec3 edgeIn = blade[2].lerp(blade[1], 0.08).add(0.0, -0.01, 0.0);
            Vec3 edgeOut = blade[1].lerp(blade[2], 0.08).add(0.0, -0.01, 0.0);
            quad(
                vc,
                pose,
                light,
                TripodRenderer.ALIEN ? -13882317 : -8748920,
                0.0F,
                -1.0F,
                0.0F,
                blade[1].add(0.0, -0.01, 0.0),
                edgeOut,
                edgeIn,
                blade[2].add(0.0, -0.01, 0.0)
            );
        }

        VertexConsumer glow = Late.glow(buffers, RenderType.eyes(GLOW));
        if (open > 0.02) {
            double flicker = 0.85 + 0.15 * Math.sin(r.time() * 13.0) * Math.sin(r.time() * 5.3);
            int inside = red(open * flicker);

            for (int k = 0; k < 24; k++) {
                double a0 = k * Math.PI * 2.0 / 24.0;
                double a1 = (k + 1) * Math.PI * 2.0 / 24.0;
                glowQuad(
                    glow,
                    pose,
                    inside,
                    p(0.0, 0.0, -7.369999904632568),
                    p(0.0, 0.0, -7.369999904632568),
                    p(3.5799999046325683, a1, -7.369999904632568),
                    p(3.5799999046325683, a0, -7.369999904632568)
                );
                int low = red(open * flicker * 0.15);
                quadColors(
                    glow,
                    pose,
                    new int[]{low, low, inside, inside},
                    p(3.5799999046325683, a0, -10.249999809265137),
                    p(3.5799999046325683, a1, -10.249999809265137),
                    p(3.5799999046325683, a1, -7.35F),
                    p(3.5799999046325683, a0, -7.35F)
                );
            }
        }

        if (TripodRenderer.ALIEN && !shut) {
            double b = Math.min(1.0, r.ribs * 1.6) * (0.55 + 0.45 * TripodRenderer.beat(r, 0.5));
            int deep = red(b);
            int mid = red(b * 0.5);
            int far = red(b * 0.1);

            for (int k = 0; k < 24; k++) {
                if (open(k)) {
                    double a0 = k * Math.PI * 2.0 / 24.0;
                    double a1 = (k + 1) * Math.PI * 2.0 / 24.0;
                    quadColors(
                        glow,
                        pose,
                        new int[]{far, far, deep, deep},
                        p(4.629999904632569, a0, -10.45F),
                        p(4.629999904632569, a1, -10.45F),
                        p(4.629999904632569, a1, -7.25),
                        p(4.629999904632569, a0, -7.25)
                    );
                    quadColors(glow, pose, new int[]{deep, deep, mid, mid}, p(4.6F, a0, -7.23), p(4.6F, a1, -7.23), p(6.2, a1, -7.23), p(6.2, a0, -7.23));
                    quadColors(
                        glow,
                        pose,
                        new int[]{mid, mid, far, far},
                        p(6.2, a0, -7.23),
                        p(6.2, a1, -7.23),
                        p(7.899999809265137, a1, -7.23),
                        p(7.899999809265137, a0, -7.23)
                    );
                }
            }
        }

        double alarm = e.alarmed() ? 0.6 + 0.4 * Math.max(0.0, Math.sin(r.time() * 4.0)) : 0.3;
        if (e.grabVictimId() >= 0) {
            alarm = 0.7 + 0.3 * Math.sin(r.time() * 9.0);
        }

        for (int kx = 0; kx < 12 && !TripodRenderer.ALIEN; kx++) {
            double a = kx * Math.PI * 2.0 / 12.0;
            Vec3 c = p(7.649999809265137, a, -7.5);
            Vec3 side = new Vec3(Math.cos(a + (Math.PI / 2)), 0.0, Math.sin(a + (Math.PI / 2))).scale(0.32);
            Vec3 out = new Vec3(Math.cos(a), 0.0, Math.sin(a)).scale(0.32);
            glowQuad(glow, pose, red(alarm), c.subtract(side).subtract(out), c.add(side).subtract(out), c.add(side).add(out), c.subtract(side).add(out));
        }

        int rim = red((0.12 + 0.5 * open + (e.alarmed() ? 0.15 : 0.0)) * TripodRenderer.small(r));

        for (double deg : SOCKET_ANGLES) {
            double a = Math.toRadians(deg);
            Vec3 c = new Vec3(Math.sin(a) * 5.1F, -11.139999809265136, Math.cos(a) * 5.1F);

            for (int kx = 0; kx < 10; kx++) {
                double b0 = kx * Math.PI * 2.0 / 10.0;
                double b1 = (kx + 1) * Math.PI * 2.0 / 10.0;
                glowQuad(
                    glow,
                    pose,
                    rim,
                    c.add(Math.cos(b0) * 0.72, 0.0, Math.sin(b0) * 0.72),
                    c.add(Math.cos(b1) * 0.72, 0.0, Math.sin(b1) * 0.72),
                    c.add(Math.cos(b1) * 0.9, 0.0, Math.sin(b1) * 0.9),
                    c.add(Math.cos(b0) * 0.9, 0.0, Math.sin(b0) * 0.9)
                );
            }
        }

        ps.popPose();
        if (open > 0.05) {
            searchlight(ps, glow, o, r, e, open);
        }
    }

    private static boolean open(int k) {
        return TripodRenderer.ALIEN && k % 8 >= 1 && k % 8 <= 6;
    }

    private static void buildRibs() {
        Belly.Collect vc = new Belly.Collect();
        List<Float> hinge = new ArrayList<>();
        double[][] st = new double[][]{{8.2F, -7.25, 6.6}, {7.75, -9.1, 5.2}, {6.5, -10.649999809265136, 4.0}, {4.75, -10.869999809265137, 0.8}};

        for (int k = 0; k < 24; k++) {
            if (open(k)) {
                double a = (k + 0.5) * Math.PI * 2.0 / 24.0;
                Vec3 out = new Vec3(Math.sin(a), 0.0, Math.cos(a));
                Vec3 side = new Vec3(Math.cos(a), 0.0, -Math.sin(a));
                Vec3[][] at = new Vec3[4][];

                for (int i = 0; i < 4; i++) {
                    double[] u = st[Math.max(0, i - 1)];
                    double[] w = st[Math.min(3, i + 1)];
                    double dr = w[0] - u[0];
                    double dy = w[1] - u[1];
                    double l = Math.hypot(dr, dy);
                    Vec3 n = out.scale(-dy / l).add(0.0, dr / l, 0.0);
                    double h = Math.toRadians(st[i][2]);
                    Vec3 left = p(st[i][0], a - h, st[i][1]);
                    Vec3 right = p(st[i][0], a + h, st[i][1]);
                    Vec3 mid = p(st[i][0], a, st[i][1]);
                    double deep = i == 3 ? 0.12 : 0.3;
                    at[i] = new Vec3[]{left, mid.add(n.scale(i == 3 ? 0.1 : 0.3)), right, right.subtract(n.scale(deep)), left.subtract(n.scale(deep)), n};
                }

                for (int i = 0; i < 3; i++) {
                    Vec3[] u = at[i];
                    Vec3[] w = at[i + 1];
                    Vec3 n = u[5].add(w[5]).normalize();
                    Vec3 nl = n.add(side.scale(-0.5)).normalize();
                    Vec3 nr = n.add(side.scale(0.5)).normalize();
                    int c = i == 1 ? METAL_LIGHT : METAL;
                    flat(vc, c, nl, u[0], u[1], w[1], w[0]);
                    flat(vc, c, nr, u[1], u[2], w[2], w[1]);
                    flat(vc, METAL_LIGHT, side, u[2], u[3], w[3], w[2]);
                    flat(vc, METAL_LIGHT, side.scale(-1.0), u[4], u[0], w[0], w[4]);
                    flat(vc, PIT, n.scale(-1.0), u[3], u[4], w[4], w[3]);
                }

                Vec3 h = p(8.2F, a, -7.25);
                Vec3 tip = p(st[3][0], a, st[3][1]).subtract(h);
                boolean down = side.cross(tip).dot(out.add(0.0, -1.0, 0.0)) > 0.0;

                for (Vec3 v : new Vec3[]{h, h.add(down ? side : side.scale(-1.0))}) {
                    hinge.add((float)v.x);
                    hinge.add((float)v.y);
                    hinge.add((float)v.z);
                }
            }
        }

        ribs = vc.part().onSheet(3, 34.0, true);
        float[] pos = new float[hinge.size()];

        for (int i = 0; i < pos.length; i++) {
            pos[i] = hinge.get(i);
        }

        ribHinges = new MeshModel.Part(pos, new float[pos.length], new float[pos.length / 3 * 2], new int[0]);
    }

    private static void flat(Belly.Collect vc, int color, Vec3 n, Vec3... v) {
        for (Vec3 p : v) {
            vc.add(p, faded(color, p), (float)n.x, (float)n.y, (float)n.z);
        }
    }

    private static MeshModel.Part buildStill() {
        Belly.Collect vc = new Belly.Collect();
        Pose pose = null;
        int light = 0;

        for (int k = 0; k < 24; k++) {
            double a0 = k * Math.PI * 2.0 / 24.0;
            double a1 = (k + 1) * Math.PI * 2.0 / 24.0;
            quad(vc, pose, light, METAL_DARK, 0.0F, 1.0F, 0.0F, p(3.6F, a0, -10.45F), p(3.6F, a1, -10.45F), p(3.6F, a1, -7.35F), p(3.6F, a0, -7.35F));
            quad(vc, pose, light, PIT, 0.0F, -1.0F, 0.0F, p(0.0, 0.0, -7.35F), p(0.0, 0.0, -7.35F), p(3.6F, a1, -7.35F), p(3.6F, a0, -7.35F));
            int panel = k % 2 == 0 ? METAL : METAL_DARK;
            quad(vc, pose, light, panel, 0.0F, -1.0F, 0.0F, p(3.6F, a0, -10.45F), p(3.6F, a1, -10.45F), p(4.9, a1, -10.45F), p(4.9, a0, -10.45F));
            if (open(k)) {
                quad(vc, pose, light, PIT, 0.0F, -1.0F, 0.0F, p(4.6F, a0, -10.45F), p(4.6F, a1, -10.45F), p(4.6F, a1, -7.2), p(4.6F, a0, -7.2));

                for (int i = 0; i < 2; i++) {
                    if (k % 8 == (i == 0 ? 1 : 6)) {
                        double a = i == 0 ? a0 : a1;
                        quad(
                            vc,
                            pose,
                            light,
                            PIT,
                            0.0F,
                            -1.0F,
                            0.0F,
                            p(4.6F, a, -7.25),
                            p(8.2F, a, -7.25),
                            p(6.5, a, -10.569999809265136),
                            p(4.6F, a, -10.569999809265136)
                        );
                    }
                }
            } else {
                quad(
                    vc,
                    pose,
                    light,
                    k % 2 == 0 ? METAL_DARK : METAL,
                    0.0F,
                    -1.0F,
                    0.0F,
                    p(4.9, a0, -10.569999809265136),
                    p(4.9, a1, -10.569999809265136),
                    p(6.5, a1, -10.569999809265136),
                    p(6.5, a0, -10.569999809265136)
                );
                quad(
                    vc,
                    pose,
                    light,
                    METAL_LIGHT,
                    0.0F,
                    -1.0F,
                    0.0F,
                    p(4.9, a0, -10.45F),
                    p(4.9, a1, -10.45F),
                    p(4.9, a1, -10.569999809265136),
                    p(4.9, a0, -10.569999809265136)
                );
                quad(
                    vc,
                    pose,
                    light,
                    panel,
                    0.0F,
                    -1.0F,
                    0.0F,
                    p(6.5, a0, -10.569999809265136),
                    p(6.5, a1, -10.569999809265136),
                    p(8.2F, a1, -7.25),
                    p(8.2F, a0, -7.25)
                );
            }

            quad(
                vc,
                pose,
                light,
                METAL_DARK,
                0.0F,
                1.0F,
                0.0F,
                p(3.6F, a0, -7.2),
                p(3.6F, a1, -7.2),
                p(8.249999809265137, a1, -7.2),
                p(8.249999809265137, a0, -7.2)
            );
            quad(
                vc,
                pose,
                light,
                METAL_LIGHT,
                0.0F,
                -1.0F,
                0.0F,
                p(3.6F, a0, -10.749999809265137),
                p(3.6F, a1, -10.749999809265137),
                p(4.2, a1, -10.749999809265137),
                p(4.2, a0, -10.749999809265137)
            );
            quad(
                vc,
                pose,
                light,
                METAL,
                0.0F,
                -1.0F,
                0.0F,
                p(4.2, a0, -10.749999809265137),
                p(4.2, a1, -10.749999809265137),
                p(4.2, a1, -10.45F),
                p(4.2, a0, -10.45F)
            );
            quad(
                vc,
                pose,
                light,
                METAL_DARK,
                0.0F,
                -1.0F,
                0.0F,
                p(3.6F, a0, -10.749999809265137),
                p(3.6F, a1, -10.749999809265137),
                p(3.6F, a1, -10.45F),
                p(3.6F, a0, -10.45F)
            );
        }

        for (int k = 0; k < 12; k++) {
            if (!TripodRenderer.ALIEN || k % 4 != 1 && k % 4 != 2) {
                double a = (k + 0.5) * Math.PI * 2.0 / 12.0;
                box(vc, pose, light, METAL_LIGHT, p(4.3, a, -10.569999809265136), p(6.5, a, -10.569999809265136), 0.32F, 0.28F);
                box(vc, pose, light, METAL_LIGHT, p(6.5, a, -10.569999809265136), p(8.049999809265136, a, -7.3), 0.32F, 0.28F);
            }
        }

        for (double deg : SOCKET_ANGLES) {
            double a = Math.toRadians(deg);
            Vec3 c = new Vec3(Math.sin(a) * 5.1F, -10.569999809265136, Math.cos(a) * 5.1F);

            for (int kx = 0; kx < 10; kx++) {
                double b0 = kx * Math.PI * 2.0 / 10.0;
                double b1 = (kx + 1) * Math.PI * 2.0 / 10.0;
                Vec3 o0 = c.add(Math.cos(b0) * 1.05, 0.0, Math.sin(b0) * 1.05);
                Vec3 o1 = c.add(Math.cos(b1) * 1.05, 0.0, Math.sin(b1) * 1.05);
                Vec3 i0 = c.add(Math.cos(b0) * 0.7, 0.0, Math.sin(b0) * 0.7);
                Vec3 i1 = c.add(Math.cos(b1) * 0.7, 0.0, Math.sin(b1) * 0.7);
                Vec3 down = new Vec3(0.0, -0.55, 0.0);
                quad(vc, pose, light, METAL, 0.0F, -1.0F, 0.0F, o0, o1, o1.add(down), o0.add(down));
                quad(vc, pose, light, METAL_LIGHT, 0.0F, -1.0F, 0.0F, o0.add(down), o1.add(down), i1.add(down), i0.add(down));
                quad(vc, pose, light, METAL_DARK, 0.0F, -1.0F, 0.0F, i0.add(down), i1.add(down), i1, i0);
                quad(vc, pose, light, PIT, 0.0F, -1.0F, 0.0F, c, c, i1.add(0.0, 0.05, 0.0), i0.add(0.0, 0.05, 0.0));
            }
        }

        return vc.part();
    }

    private static void quad(Belly.Collect vc, Pose pose, int light, int color, float nx, float ny, float nz, Vec3... v) {
        for (Vec3 p : v) {
            vc.add(p, faded(color, p), nx, ny, nz);
        }
    }

    private static void box(Belly.Collect vc, Pose pose, int light, int color, Vec3 a, Vec3 b, float width, float depth) {
        Vec3 along = b.subtract(a).normalize();
        Vec3 across = along.cross(new Vec3(0.0, 1.0, 0.0)).normalize().scale(width / 2.0F);
        Vec3 down = new Vec3(0.0, -depth, 0.0);
        Vec3 a0 = a.subtract(across);
        Vec3 a1 = a.add(across);
        Vec3 b0 = b.subtract(across);
        Vec3 b1 = b.add(across);
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, a0.add(down), a1.add(down), b1.add(down), b0.add(down));
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, a0, a0.add(down), b0.add(down), b0);
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, a1, b1, b1.add(down), a1.add(down));
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, b0, b0.add(down), b1.add(down), b1);
    }

    private static void searchlight(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r, TripodEntity e, double open) {
        Vec3 from = r.hull.add(r.up.scale(-17.319999313354494));
        Vec3 to = from.add(0.0, -160.0, 0.0);
        BlockHitResult hit = e.level().clip(new ClipContext(from, to, Block.VISUAL, Fluid.ANY, e));
        double len = hit.getType() == Type.MISS ? 160.0 : from.distanceTo(hit.getLocation());
        ps.pushPose();
        ps.translate(from.x - o.x, from.y - o.y, from.z - o.z);
        Pose pose = ps.last();
        int sides = 16;
        int steps = 5;
        double r0 = 4.608F;
        double flicker = 0.9 + 0.1 * Math.sin(r.time() * 17.0);

        for (int s = 0; s < steps; s++) {
            double t0 = (double)s / steps;
            double t1 = (double)(s + 1) / steps;
            double w0 = r0 + len * t0 * 0.09;
            double w1 = r0 + len * t1 * 0.09;
            int c0 = red(open * flicker * 0.26 * (1.0 - t0 * 0.85));
            int c1 = red(open * flicker * 0.26 * (1.0 - t1 * 0.85));

            for (int k = 0; k < sides; k++) {
                double a0 = k * Math.PI * 2.0 / sides;
                double a1 = (k + 1) * Math.PI * 2.0 / sides;
                Vec3 p00 = new Vec3(Math.cos(a0) * w0, -len * t0, Math.sin(a0) * w0);
                Vec3 p01 = new Vec3(Math.cos(a1) * w0, -len * t0, Math.sin(a1) * w0);
                Vec3 p10 = new Vec3(Math.cos(a0) * w1, -len * t1, Math.sin(a0) * w1);
                Vec3 p11 = new Vec3(Math.cos(a1) * w1, -len * t1, Math.sin(a1) * w1);
                quadColors(vc, pose, new int[]{c0, c1, c1, c0}, p00, p10, p11, p01);
            }
        }

        if (hit.getType() != Type.MISS) {
            double w = r0 + len * 0.09 + 2.0;
            int mid = red(open * flicker * 0.75);

            for (int k = 0; k < sides; k++) {
                double a0 = k * Math.PI * 2.0 / sides;
                double a1 = (k + 1) * Math.PI * 2.0 / sides;
                Vec3 c = new Vec3(0.0, -len + 0.08, 0.0);
                quadColors(
                    vc,
                    pose,
                    new int[]{mid, mid, -16777216, -16777216},
                    c,
                    c,
                    c.add(Math.cos(a1) * w, 0.0, Math.sin(a1) * w),
                    c.add(Math.cos(a0) * w, 0.0, Math.sin(a0) * w)
                );
                quadColors(
                    vc,
                    pose,
                    new int[]{-16777216, -16777216, mid, mid},
                    c.add(Math.cos(a0) * w, 0.0, Math.sin(a0) * w),
                    c.add(Math.cos(a1) * w, 0.0, Math.sin(a1) * w),
                    c,
                    c
                );
            }
        }

        ps.popPose();
    }

    private static int red(double s) {
        s = Math.max(0.0, Math.min(1.0, s));
        return 0xFF000000 | (int)(255.0 * s) << 16 | (int)(40.0 * s) << 8 | (int)(22.0 * s);
    }

    private static Vec3 p(double radius, double a, double y) {
        return new Vec3(Math.sin(a) * radius, y, Math.cos(a) * radius);
    }

    private static Vec3 turn(Vec3 v, Vec3 pivot, double a) {
        double x = v.x - pivot.x;
        double z = v.z - pivot.z;
        double c = Math.cos(a);
        double s = Math.sin(a);
        return new Vec3(pivot.x + x * c - z * s, v.y, pivot.z + x * s + z * c);
    }

    private static void box(VertexConsumer vc, Pose pose, int light, int color, Vec3 a, Vec3 b, float width, float depth) {
        Vec3 along = b.subtract(a).normalize();
        Vec3 across = along.cross(new Vec3(0.0, 1.0, 0.0)).normalize().scale(width / 2.0F);
        Vec3 down = new Vec3(0.0, -depth, 0.0);
        Vec3 a0 = a.subtract(across);
        Vec3 a1 = a.add(across);
        Vec3 b0 = b.subtract(across);
        Vec3 b1 = b.add(across);
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, a0.add(down), a1.add(down), b1.add(down), b0.add(down));
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, a0, a0.add(down), b0.add(down), b0);
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, a1, b1, b1.add(down), a1.add(down));
        quad(vc, pose, light, color, 0.0F, -1.0F, 0.0F, b0, b0.add(down), b1.add(down), b1);
    }

    private static int faded(int color, Vec3 p) {
        double r = Math.sqrt(p.x * p.x + p.z * p.z);
        double rim = TripodRenderer.ALIEN ? 0.65 : 0.22;
        double f = r <= 4.4 ? 1.0 : (r >= 8.2F ? rim : 1.0 - (1.0 - rim) * Math.pow((r - 4.4) / 3.7999998092651364, 0.8));
        int a = color >>> 24;
        int red = (int)((color >> 16 & 0xFF) * f);
        int g = (int)((color >> 8 & 0xFF) * f);
        int b = (int)((color & 0xFF) * f);
        return a << 24 | red << 16 | g << 8 | b;
    }

    private static void quad(VertexConsumer vc, Pose pose, int light, int color, float nx, float ny, float nz, Vec3... v) {
        for (Vec3 p : v) {
            Vtx.add(vc, pose, (float)p.x, (float)p.y, (float)p.z)
                .setColor(faded(color, p))
                .setUv(0.75F, 0.75F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
        }
    }

    private static void quadColors(VertexConsumer vc, Pose pose, int[] colors, Vec3... v) {
        oneWay(vc, pose, colors, v);
        oneWay(vc, pose, new int[]{colors[3], colors[2], colors[1], colors[0]}, v[3], v[2], v[1], v[0]);
    }

    private static void glowQuad(VertexConsumer vc, Pose pose, int color, Vec3... v) {
        quadColors(vc, pose, new int[]{color, color, color, color}, v);
    }

    private static void oneWay(VertexConsumer vc, Pose pose, int[] colors, Vec3... v) {
        for (int i = 0; i < 4; i++) {
            Vtx.add(vc, pose, (float)v[i].x, (float)v[i].y, (float)v[i].z)
                .setColor(colors[i])
                .setUv(0.75F, 0.75F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(15728880)
                .setNormal(pose, 0.0F, -1.0F, 0.0F);
        }
    }

    private static final class Collect {
        final List<float[]> v = new ArrayList<>();
        final List<Integer> c = new ArrayList<>();

        void add(Vec3 p, int color, float nx, float ny, float nz) {
            this.v.add(new float[]{(float)p.x, (float)p.y, (float)p.z, nx, ny, nz});
            this.c.add(color);
        }

        MeshModel.Part part() {
            int n = this.v.size();
            float[] pos = new float[n * 3];
            float[] nrm = new float[n * 3];
            float[] uv = new float[n * 2];
            int[] q = new int[n];
            int[] col = new int[n];

            for (int i = 0; i < n; i++) {
                float[] x = this.v.get(i);
                System.arraycopy(x, 0, pos, i * 3, 3);
                System.arraycopy(x, 3, nrm, i * 3, 3);
                uv[i * 2] = 0.75F;
                uv[i * 2 + 1] = 0.75F;
                q[i] = i;
                col[i] = this.c.get(i);
            }

            MeshModel.Part p = new MeshModel.Part(pos, nrm, uv, q);
            p.colors(col);
            return p;
        }
    }
}
