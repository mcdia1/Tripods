package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.HeatRay;
import com.dadjo.tripode.entity.TripodDeath;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public class TripodRenderer extends EntityRenderer<TripodEntity> {
    static final boolean SKIN = Boolean.getBoolean("tripode.skin") || "skin".equals(System.getProperty("tripode.variant"));
    static final boolean ALIEN = !SKIN
        && !Boolean.getBoolean("tripode.v2")
        && !TripodEntity.FILM_HULL
        && !Boolean.getBoolean("tripode.ancien")
        && !"ancien".equals(System.getProperty("tripode.variant"));
    static final ResourceLocation TEXTURE = Ids.of(
        "tripode", ALIEN ? "textures/entity/tripode_alien.png" : (SKIN ? "textures/entity/tripode_skin.png" : "textures/entity/tripode_body.png")
    );
    private static final ResourceLocation ALIEN_GLOW = Ids.of("tripode", "textures/entity/tripode_alien_glow.png");
    private MeshModel.Part lampLeft;
    private final MeshModel.Part[] lenses = new MeshModel.Part[3];
    private final MeshModel.Part[] claws = new MeshModel.Part[2];
    private final MeshModel.Part[] clawLights = new MeshModel.Part[2];
    private final MeshModel.Part[][] robots = new MeshModel.Part[6][2];
    private static final String[] ROBOT = new String[]{"drum", "drum_light", "collar", "collar_light", "barrel", "barrel_light"};
    private final int[] barrelColors = new int[141];
    private final int[] seamColors = new int[6];
    private static final double[] LAMP_SIZE = new double[]{2.9, 1.9, 1.9};
    private static final double[] LAMP_ROLL = new double[]{0.0, -30.0, 30.0};
    private static final double[] CLAW_HINGE = new double[]{0.86, 0.42};
    private MeshModel.Part slits;
    private MeshModel.Part scales;
    private MeshModel.Part scaleGlow;
    private MeshModel.Part hinges;
    private static final int CELLS = 15;
    private static final int SPINES = 9;
    private static final int[] SLIT_COLORS = new int[120];
    private static final double[] SCALE_TURN = new double[39];
    private static final int[] SCALE_LIGHT = new int[39];
    private MeshModel.Part bandFrame;
    private MeshModel.Part band;
    private MeshModel.Part nerves;
    private MeshModel.Part brow;
    private static final int TRIANGLES = 17;
    private static final int THREADS = 5;
    private static final int PIECES = 24;
    private static final int RINGS = 4;
    private static final int[] BAND_COLORS = new int[102];
    private static final int[] NERVE_COLORS = new int[240];
    private static final int[] BROW_COLORS = new int[102];
    private static final double[] SCALE_OUT = new double[39];
    private static final float[][] HUES = new float[][]{
        {1.0F, 0.42F, 0.08F},
        {1.0F, 0.16F, 0.1F},
        {0.94F, 0.1F, 0.36F},
        {0.72F, 0.12F, 0.76F},
        {0.42F, 0.18F, 0.95F},
        {0.22F, 0.3F, 1.0F},
        {0.5F, 0.16F, 0.92F},
        {0.9F, 0.1F, 0.5F}
    };
    private static final float[] PALE = new float[]{0.8F, 1.0F, 0.93F};
    private static final float[] BLOOD = new float[]{1.0F, 0.13F, 0.07F};
    static boolean showHunting = System.getProperty("tripode.variant", "").startsWith("chasse");
    private static final double EBB = 1.05;
    private static final double BLACK = 0.45;
    static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_glow.png");
    static final ResourceLocation FLARE = Ids.of("tripode", "textures/entity/tripode_flare.png");
    private MeshModel.Part leg;
    private MeshModel.Part legBand;
    private MeshModel.Part foot;
    private MeshModel.Part tent;
    private MeshModel.Part tentTip;
    static final boolean V2 = Boolean.getBoolean("tripode.v2");
    private final MeshModel.Part headGlow;
    private static final ResourceLocation V2_GLOW = Ids.of("tripode", "textures/entity/tripode_v2_glow.png");
    static final boolean FILM = TripodEntity.FILM_HULL && !V2;
    private static final ResourceLocation FILM_TEX = SKIN ? TEXTURE : Ids.of("tripode", "textures/entity/tripode_film.png");
    private static final ResourceLocation FILM_GLOW = Ids.of("tripode", "textures/entity/tripode_film_glow.png");
    private MeshModel.Part lensBig;
    private MeshModel.Part lensSmall;
    private MeshModel.Part hood;
    private MeshModel.Part filmHead;
    private MeshModel.Part filmBody;
    private final MeshModel.Part rayHead;
    private final MeshModel.Part rayGlow;
    private final MeshModel.Part front;
    private MeshModel.Part lampBig;
    private MeshModel.Part lampSmall;
    private MeshModel.Part legSpike;
    private static final ResourceLocation FRONT_GLOW = Ids.of("tripode", "textures/entity/tripode_front_glow.png");
    private static final ResourceLocation FRONT = Ids.of("tripode", SKIN ? "textures/entity/tripode_front_skin.png" : "textures/entity/tripode_front.png");
    private static final ResourceLocation LAMP_TEX = Ids.of("tripode", "textures/entity/tripode_lamps.png");
    private static final ResourceLocation LAMP_GLOW = Ids.of("tripode", "textures/entity/martian_glow.png");
    private static final float LAMP_SCALE = 0.85F;
    private static final Vec3[] LAMP_AT = FILM
        ? new Vec3[]{new Vec3(0.0, TripodEntity.LAMP_Y, TripodEntity.LAMP_Z), new Vec3(-7.8, 5.2, 10.0), new Vec3(7.8, 5.2, 10.0)}
        : new Vec3[]{new Vec3(0.0, 4.8, 13.4), new Vec3(-7.0, 5.0, 10.5), new Vec3(7.0, 5.0, 10.5)};
    private static final Vec3 LAMP_REST = TripodEntity.LAMP_REST;
    private static final double LAMP_TURN = 40.0;
    private static final double LENS_OUT = FILM ? 1.4 : (ALIEN ? 2.9 : 1.9125000536441803);
    private static final double[] LAMP_MOUTH = ALIEN ? new double[]{1.5, 1.0, 1.0} : new double[]{1.6, 0.9, 0.9};
    private static final double[] LAMP_BRIGHT = new double[]{0.85, 0.4, 0.4};
    static int renderCalls;
    static long frame;
    static boolean useHoodBuffer = !"novbo".equals(System.getProperty("tripode.variant"));
    private int lampPass;
    private static final Map<MeshModel.Part, MeshModel.Part> GLOW_ONLY = new IdentityHashMap<>();
    private static final Map<ResourceLocation, NativeImage> GLOW_IMAGES = new HashMap<>();
    static final double SEARCHLIGHT_SCALE = 14.0;
    private static final double STAND_OFF = 40.0;
    private static final LampBeam MAIN_BEAM = new LampBeam(240.0F, (float)Math.atan(0.1058), 0.0F, 26.0F);
    private static final LampBeam SIDE_BEAM = new LampBeam(240.0F, (float)Math.atan(0.1058), 0.0F, 18.0F);
    private static final double UPPER = 9.5;
    private static final Map<TripodEntity, double[]> DEATH_WAS = new WeakHashMap<>();
    private static final double[][] BURNS = new double[][]{
        {9.0, 4.0, 6.0, 9.0}, {-11.0, 3.0, -8.0, 9.0}, {2.0, 9.0, -20.0, 9.4}, {-4.0, 6.0, 16.0, 10.5}, {13.0, 2.0, -18.0, 11.6}, {0.0, 12.0, 2.0, 13.0}
    };
    private double deadGlow = 1.0;
    private static final Map<Integer, Long> SHOOK = new HashMap<>();
    private float framePt;
    private int lampNow = -1;
    private static final int[] BAND_LINKS = new int[]{1, 4, 7};
    private static final int BAND_COLOR = -7726572;
    private static final float WHITE_U = 0.75F;
    static final double LAMP_SPREAD = 0.1058;
    private static final int BEAM_SIDES = 12;
    private static final int BEAM_STEPS = 6;
    private static final double BEAM_SPREAD = 0.1058;
    private static final double[][] BEAM_LAYERS = new double[][]{{1.0, 34.0}, {0.5, 52.0}};
    private static final Matrix4f PLACE4 = new Matrix4f();
    private static final Matrix3f PLACE3 = new Matrix3f();
    private static final Matrix4f SAVE4 = new Matrix4f();
    private static final Matrix3f SAVE3 = new Matrix3f();

    private static int[] slitColors(TripodRig r, boolean lit, double strength) {
        for (int i = 0; i < 30; i++) {
            double k = i % 15 / 14.0;
            double woken = red(r, k);
            double own = 0.75 + 0.25 * chance(i * 13 + 4);
            double b = strength * own * (!lit ? 0.04 : Mth.lerp(woken, 0.05 + 0.3 * breath(r, k), 0.5 + 0.5 * beat(r, k)));
            b *= ebb(r);
            int g = (int)(255.0 * Math.min(1.0, b));
            int color = 0xFF000000 | g << 16 | g << 8 | g;

            for (int f = 0; f < 4; f++) {
                SLIT_COLORS[i * 4 + f] = color;
            }

            double on = b * woken * 0.5;
            SCALE_LIGHT[i] = 0xFF000000 | (int)(255.0 * on) << 16 | (int)(18.0 * on) << 8 | (int)(10.0 * on);
        }

        return SLIT_COLORS;
    }

    private double[] scaleTurn(TripodRig r) {
        for (int i = 0; i < SCALE_TURN.length; i++) {
            double k = this.hinges.uv[i * 4];
            double t = r.time();
            double woken = red(r, k);
            double own = chance(i * 29 + 8);
            boolean spine = i >= 30;
            double up = woken + 0.3 * Math.sin(Math.PI * woken) * woken;
            double open = (spine ? 44 : 62) * (0.78 + 0.35 * own);
            double stir = 2.2 * Math.sin(t * (1.1 + own) + i * 2.1) + 1.6 * beat(r, k);
            SCALE_TURN[i] = Math.toRadians(up * (open + stir) + (1.0 - woken) * (spine ? 0.0 : 1.0 + 5.0 * breath(r, k)) * ebb(r));
        }

        return SCALE_TURN;
    }

    static double breath(TripodRig r, double k) {
        double t = (r.time() + r.heart * 0.7) / 10.0 - 0.12 * k;
        t -= Math.floor(t);
        return t < 0.3 ? Nano.smooth(t / 0.3) : (t < 0.75 ? 1.0 - Nano.smooth((t - 0.3) / 0.45) : 0.0);
    }

    static double red(TripodRig r, double k) {
        return Nano.smooth(r.red * 1.7 - 0.7 * Math.max(0.0, k));
    }

    static double small(TripodRig r) {
        return !ALIEN ? 1.0 : ebb(r) * (0.22 + 0.78 * Math.max(red(r, 0.4), Nano.smooth(r.fair)));
    }

    private static int argb(double r, double g, double b) {
        return 0xFF000000 | (int)(255.0 * Math.min(1.0, r)) << 16 | (int)(255.0 * Math.min(1.0, g)) << 8 | (int)(255.0 * Math.min(1.0, b));
    }

    private static float hue(TripodRig r, double k, int c) {
        double at = k * 4.2 - r.time() * 0.32;
        at -= Math.floor(at / HUES.length) * HUES.length;
        int i = (int)at % HUES.length;
        double f = at - Math.floor(at);
        return (float)(HUES[i][c] * (1.0 - f) + HUES[(i + 1) % HUES.length][c] * f);
    }

    private static double fairLight(TripodRig r) {
        return r.hunted ? (r.dark > 0.0 ? ebb(r) * Nano.smooth(r.fair * 2.0) : 0.0) : Nano.smooth(r.fair * 2.0 - 1.0);
    }

    private static int[] bandColors(TripodRig r, boolean lit, double strength) {
        for (int c = 0; c < 17; c++) {
            double k = c / 16.0;
            double b = strength * (lit ? Math.min(1.0, beat(r, k)) : 0.07);
            int color = argb(b * hue(r, k, 0), b * hue(r, k, 1), b * hue(r, k, 2));

            for (int f = 0; f < 3; f++) {
                BAND_COLORS[c * 3 + f] = BAND_COLORS[(17 + c) * 3 + f] = color;
            }
        }

        return BAND_COLORS;
    }

    private static int[] browColors(TripodRig r, boolean lit, double strength) {
        for (int i = -1; i < 4; i++) {
            double out = (i + 1.0) / 4.0;
            double wave = lit ? (beat(r, out - 1.0) - 0.2) / 0.8 : 0.0;
            double tint = 0.15 + 0.75 * out;
            double cr = 0.86 + (hue(r, 0.0, 0) - 0.86) * tint;
            double cg = 0.94 + (hue(r, 0.0, 1) - 0.94) * tint;
            double cb = 1.0 + (hue(r, 0.0, 2) - 1.0F) * tint;
            int from = i < 0 ? 96 : i * 24;
            int n = i < 0 ? 6 : 24;

            for (int p = 0; p < n; p++) {
                double at = i < 0 ? 0.0 : 2.0 * p / 24.0 * (i % 2 == 0 ? 1 : -1) - r.nerve * (0.16 - 0.025 * i) + i * 0.37;
                double arc = i < 0 ? 0.3 : 0.42 * Math.max(0.0, 1.0 - 2.2 * (Math.ceil(at) - at));
                double b = strength * (lit ? Math.min(1.0, 0.06 + arc + wave) : 0.02);
                BROW_COLORS[from + p] = argb(b * cr, b * cg, b * cb);
            }
        }

        return BROW_COLORS;
    }

    private static int[] nerveColors(TripodRig r, boolean lit, double strength) {
        for (int t = 0; t < 10; t++) {
            double every = 2.6 + 2.2 * chance(t * 91 + 5);
            double at = r.nerve / every + chance(t * 57 + 3);
            long n = (long)Math.floor(at) * 64L + t;
            double power = chance(n * 3L + 1L) < 0.3 ? 0.0 : 0.55 + 0.45 * chance(n * 3L + 2L);
            double head = (at - Math.floor(at)) * (1.7 + 1.2 * chance(n * 3L)) - 0.1;

            for (int p = 0; p < 24; p++) {
                double d = head - (p + 0.5) / 24.0;
                double b = power * (d < 0.0 ? Math.exp(-d * d / 0.0012) : Math.exp(-d / 0.13));
                b = strength * (lit ? 0.07 + 0.93 * b : 0.02);
                NERVE_COLORS[t * 24 + p] = argb(b * 0.86, b * 0.94, b);
            }
        }

        return NERVE_COLORS;
    }

    private static double[] scaleOut(TripodRig r) {
        double out = 1.0 - Nano.smooth(r.fair);

        for (int i = 0; i < SCALE_OUT.length; i++) {
            SCALE_OUT[i] = i < 30 ? out : 1.0;
        }

        return SCALE_OUT;
    }

    static float lampColor(TripodEntity e, TripodRig r, int c) {
        return !ALIEN ? (c == 0 ? 0.92F : (c == 1 ? 0.96F : 1.0F)) : (float)Mth.lerp(e == PilotClient.piloted() ? 0.0 : red(r, 0.0), PALE[c], BLOOD[c]);
    }

    public static void dazzle(TripodEntity e, TripodRig r, double how) {
        Glare.report(how * ebb(r), lampColor(e, r, 0), lampColor(e, r, 1), lampColor(e, r, 2));
    }

    static double lampPower(TripodEntity e, TripodRig r) {
        return !ALIEN ? 1.0 : ebb(r) * (e == PilotClient.piloted() ? 1.0 : Mth.lerp(red(r, 0.0), 1.0, 1.3));
    }

    private static int lampArgb(TripodEntity e, TripodRig r, double k) {
        return 0xFF000000 | (int)(255.0 * k * lampColor(e, r, 0)) << 16 | (int)(255.0 * k * lampColor(e, r, 1)) << 8 | (int)(255.0 * k * lampColor(e, r, 2));
    }

    private static double chance(long n) {
        n = (n ^ n >>> 30) * -4658895280553007687L;
        n = (n ^ n >>> 27) * -7723592293110705685L;
        return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
    }

    static double beat(TripodRig r, double k) {
        double t = r.heart - 0.2 * k;
        long n = (long)Math.floor(t) * 31L + 7L;
        t -= Math.floor(t);
        double second = 0.27 + 0.12 * chance(n);
        double strong = 0.55 + 0.45 * chance(n + 1L);
        double weak = strong * (0.4 + 0.5 * chance(n + 2L));
        double a = (t - 0.1) / 0.05;
        double b = (t - second) / 0.06;
        double one = t < 0.1 ? Math.exp(-a * a) : Math.exp(-(t - 0.1) / 0.075);
        double two = t < second ? Math.exp(-b * b) : Math.exp(-(t - second) / 0.14);
        return 0.2 + 0.8 * Math.min(1.0, Math.max(strong * one, weak * two));
    }

    static double ebb(TripodRig r) {
        return r.dark <= 0.0 ? 1.0 : Nano.smooth((r.dark - 0.45) / 1.05);
    }

    private static void heart(TripodEntity e, TripodRig r) {
        boolean hunting = e.alarmed() || showHunting;
        boolean first = r.heartAt < 0.0;
        double now = r.time();
        double dt = first ? 0.0 : Math.max(0.0, Math.min(0.2, now - r.heartAt));
        if (first) {
            r.heart = e.getId() * 17.37 % 1000.0;
            r.red = hunting ? 1.0 : 0.0;
        } else if (hunting && !r.hunted && r.red < 0.3 && !e.dying()) {
            r.dark = 1.5;
        }

        boolean fair = TripodeConfig.hullLights() && !hunting && r.red <= 0.0;
        r.fair = first ? (fair ? 1.0 : 0.0) : Mth.clamp(r.fair + dt * (fair ? 0.5 : -0.9), 0.0, 1.0);
        r.hunted = hunting;
        r.heartAt = now;
        double uneven = 0.65 + 0.8 * chance((long)Math.floor(r.heart) * 31L + 11L);
        r.heartRate = r.heartRate + ((hunting ? 0.62 : 0.28) * uneven - r.heartRate) * Math.min(1.0, dt * 2.0);
        r.heart = r.heart + dt * r.heartRate;
        r.nerve = r.nerve + dt * (0.6 + 1.4 * r.heartRate);
        if (r.dark > 0.0) {
            r.dark = hunting ? Math.max(0.0, r.dark - dt) : 0.0;
            r.claws = r.claws + (0.0 - r.claws) * Math.min(1.0, dt * 4.0);
            r.red = Math.max(0.0, r.red - dt * 0.35);
        } else {
            r.claws = r.claws + ((hunting ? 31 : 5) - r.claws) * Math.min(1.0, dt * (hunting ? 5.0 : 1.2));
            r.red = Mth.clamp(r.red + dt * (hunting ? 0.95 : -0.22), 0.0, 1.0);
        }

        double over = 0.0;
        if (hunting && r.dark <= 0.0 && !e.dying()) {
            for (Player p : e.level().players()) {
                if ((!p.isSpectator() || showHunting) && p != e.getControllingPassenger()) {
                    double x = p.getX() - r.hull.x;
                    double z = p.getZ() - r.hull.z;
                    if (p.getY() < r.hull.y && x * x + z * z < (r.ribs > 0.1 ? 676 : 400)) {
                        over = 1.0;
                    }
                }
            }
        }

        r.ribs = Mth.clamp(r.ribs + dt * (over > 0.0 ? 0.7 : -0.5), 0.0, 1.0);
    }

    private static void hullLight(TripodEntity e, TripodRig r, double strength) {
        float fair = (float)fairLight(r);
        LambentLamps.tube(
            e,
            e.getId(),
            onHull(r, 0.0, 4.5, 12.0),
            onHull(r, 0.0, 12.5, -24.0),
            30.0F,
            Mth.lerp(fair, 1.0F, hue(r, 0.4, 0)),
            Mth.lerp(fair, 0.07F, hue(r, 0.4, 1) * 0.8F),
            Mth.lerp(fair, 0.04F, hue(r, 0.4, 2)),
            strength * Math.max(fair * beat(r, 0.35), Mth.lerp(red(r, 0.4), 0.12 * breath(r, 0.4), beat(r, 0.35)))
        );
    }

    private static Vec3 onHull(TripodRig r, double x, double y, double z) {
        double s = 1.6F;
        return r.hull.add(r.left.scale(x * s)).add(r.up.scale(y * s)).add(r.fwd.scale(z * s));
    }

    public TripodRenderer(Context ctx) {
        super(ctx);
        MeshModel model = MeshModel.load();
        MeshModel hm = MeshModel.load("/assets/tripode/mesh/tripode_hood_mesh.json");
        this.hood = hm.parts.get("hood");
        this.rayHead = hm.parts.get("rayhead");
        this.rayGlow = hm.parts.get("rayglow");
        this.leg = model.parts.get("leg");
        this.legBand = model.parts.get("leg_band");
        this.foot = model.parts.get("foot");
        this.tent = model.parts.get("tent");
        this.tentTip = model.parts.get("tent_tip");
        MeshModel fm = MeshModel.load("/assets/tripode/mesh/tripode_front_mesh.json");
        this.front = fm.parts.get("front");
        this.legSpike = fm.parts.get("leg_spike");
        MeshModel mm = MeshModel.load("/assets/tripode/mesh/tripode_lamps_mesh.json");
        this.lampBig = mm.parts.get("lampbig");
        this.lampSmall = mm.parts.get("lampsmall");
        MeshModel v2 = V2 ? MeshModel.load("/assets/tripode/mesh/tripode_v2_mesh.json") : null;
        MeshModel film = FILM ? MeshModel.load("/assets/tripode/mesh/tripode_film_mesh.json") : null;
        MeshModel alien = ALIEN ? MeshModel.load("/assets/tripode/mesh/tripode_alien_mesh.json") : null;
        this.headGlow = ALIEN ? alien.parts.get("head_glow") : (V2 ? v2.parts.get("headglow") : (FILM ? film.parts.get("hullglow") : null));
        if (ALIEN) {
            this.hood = alien.parts.get("head");
            this.leg = alien.parts.get("leg").onSheet(1, 34.0, false);
            this.legBand = alien.parts.get("leg_band");
            this.legSpike = alien.parts.get("leg_spike").onSheet(1, 34.0, false);
            this.foot = alien.parts.get("foot").onSheet(3, 34.0, false);
            this.tent = alien.parts.get("tent").onSheet(1, 34.0, false);
            this.tentTip = alien.parts.get("tent_tip").onSheet(1, 34.0, false);
            this.lampBig = alien.parts.get("eye_big");
            this.lampSmall = alien.parts.get("eye_right");
            this.lampLeft = alien.parts.get("eye_left");
            this.slits = alien.parts.get("slits");
            this.scales = alien.parts.get("scales");
            this.scaleGlow = alien.parts.get("scale_glow");
            this.hinges = alien.parts.get("hinges");
            this.bandFrame = alien.parts.get("band_frame");
            this.band = alien.parts.get("glow_band");
            this.nerves = alien.parts.get("glow_nerves");
            this.brow = alien.parts.get("glow_brow");

            for (int i = 0; i < 2; i++) {
                this.claws[i] = alien.parts.get(i == 0 ? "claw_big" : "claw_side");
                this.clawLights[i] = alien.parts.get(i == 0 ? "claw_big_light" : "claw_side_light");

                for (int p = 0; p < 6; p++) {
                    this.robots[p][i] = alien.parts.get("robot_" + ROBOT[p] + (i == 0 ? "_big" : "_side"));
                }
            }

            this.lenses[0] = alien.parts.get("lens_big");
            this.lenses[1] = alien.parts.get("lens_right");
            this.lenses[2] = alien.parts.get("lens_left");
        }

        if (FILM) {
            this.hood = film.parts.get("hull");
            this.filmHead = film.parts.get("head");
            this.filmBody = film.parts.get("body");
            this.lampBig = film.parts.get("lamp_big");
            this.lampSmall = film.parts.get("lamp_small");
            this.lensBig = film.parts.get("lens_big");
            this.lensSmall = film.parts.get("lens_small");
        }

        if (V2) {
            this.hood = v2.parts.get("head");
            this.leg = v2.parts.get("leg");
            this.legBand = v2.parts.get("leg_band");
            this.foot = v2.parts.get("foot");
            this.tent = v2.parts.get("tent");
            this.tentTip = v2.parts.get("tent_tip");
            this.legSpike = v2.parts.get("leg_spike");
        }

        this.shadowRadius = 0.0F;
    }

    static boolean litNow(TripodEntity e, float pt) {
        if (!e.lampsOn()) return false;
        boolean lit = e.awake();
        if (!ALIEN
            || !lit
            || e.rig == null
            || !(ebb(e.rig) < 0.01)
                && (!(e.rig.dark <= 0.0) || !(e.rig.red > 0.0) || !(e.rig.red < 0.3) || !e.rig.hunted || !(Math.sin(e.rig.red * 60.0) < -0.2))) {
            if (lit) {
                double on = e.awakeFor(pt);
                if (on < 40.0) {
                    lit = Math.sin(on * 2.3) * Math.sin(on * 0.9 + 1.0) > (40.0 - on) / 60.0;
                }
            }

            double dead = e.dying() ? e.dyingTime(pt) : -1.0;
            if (dead >= 0.0) {
                lit = dead < 2.4 && Math.sin(dead * 31.0) * Math.sin(dead * 13.0 + 1.0) > dead / 2.4 - 0.3;
            }

            return lit;
        } else {
            return false;
        }
    }

    private static double fade(double x) {
        double x4 = Math.pow(Math.min(x, 1.0), 4.0);
        return Math.max(0.001, (1.0 - x4) * (1.0 - x4));
    }

    static void lightUndrawn(TripodEntity e, float pt, PoseStack ps, MultiBufferSource buffers, Vec3 cam) {
        TripodRig r = e.rig;
        if (!TripodeConfig.classicLight() && r != null && r.drawnAt != frame && e.footsReady()) {
            r.update(e, pt);
            if (ALIEN) {
                heart(e, r);
            }

            if (litNow(e, pt)) {
                if (FILM) {
                    r.headTurns(TripodEntity.HEAD_PIVOT, 40.0, 22.0, 14.0);
                }

                if (ALIEN) {
                    r.sideLens = 0.66;
                }

                r.lamps(e, LAMP_AT, LAMP_REST, 40.0, lensOut(r), true);
                searchlights(e, r);
                if (OwnBeams.on() && r.lampDir != null) {
                    for (int i = 0; i < 3; i++) {
                        OwnBeams.draw(
                            ps,
                            buffers,
                            cam,
                            e,
                            pt,
                            r.lampEye[i],
                            r.lampDir,
                            r.lampLength[i],
                            r.lampLength[i] < 239.0,
                            0.1058,
                            LAMP_MOUTH[i] * 1.1,
                            LAMP_BRIGHT[i] * 1.5,
                            14.0,
                            true,
                            lampPower(e, r),
                            lampColor(e, r, 0),
                            lampColor(e, r, 1),
                            lampColor(e, r, 2)
                        );
                    }
                }
            }
        }
    }

    public void render(TripodEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        double away = e.getPosition(pt).distanceTo(this.entityRenderDispatcher.camera.getPosition());
        double edge = Minecraft.getInstance().gameRenderer.getRenderDistance();
        boolean haze = away + 40.0 > start && end < away * 3.0 && end >= edge * 0.95 && !Shaders.active() && buffers instanceof BufferSource;
        if (!haze) {
            this.renderBody(e, entityYaw, pt, ps, buffers, light);
        } else {
            BufferSource all = (BufferSource)buffers;
            all.endBatch();
            RenderSystem.setShaderFogStart((float)(away * 0.9));
            RenderSystem.setShaderFogEnd((float)(away * 3.2));

            try {
                this.renderBody(e, entityYaw, pt, ps, buffers, light);
                all.endBatch();
            } finally {
                RenderSystem.setShaderFogStart(start);
                RenderSystem.setShaderFogEnd(end);
            }
        }
    }

    private void renderBody(TripodEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        renderCalls++;
        if (!VisionClient.alone() || VisionSights.ghost(e)) {
            if (e.rig == null) {
                e.rig = new TripodRig();
            }

            TripodRig r = e.rig;
            if (e.footsReady()) {
                r.noBeam = true;
                r.drawnAt = frame;
                long t0 = Perf.start();
                r.update(e, pt);
                Perf.add("tripod.update", t0);
                if (ALIEN) {
                    heart(e, r);
                }

                boolean lit = litNow(e, pt);
                double dead = e.dying() ? e.dyingTime(pt) : -1.0;
                this.deadGlow = dead < 0.0 ? 1.0 : Math.max(0.0, 1.0 - dead / 2.2) * (0.6 + 0.4 * Math.sin(dead * 23.0));
                r.offscreen = !InView.of(e) && !e.scanner.busy();
                long t1 = Perf.start();
                if (FILM) {
                    r.headTurns(TripodEntity.HEAD_PIVOT, 40.0, 22.0, 14.0);
                }

                if (ALIEN) {
                    r.sideLens = 0.66;
                }

                r.lamps(e, LAMP_AT, LAMP_REST, 40.0, lensOut(r), lit);
                Perf.add("tripod.lamps", t1);
                if (!r.offscreen) {
                    ViewCone.update(this.entityRenderDispatcher.camera);
                    long t2 = Perf.start();
                    this.framePt = pt;

                    for (int i = 0; i < 2; i++) {
                        this.poseRayArm(e, r, i, pt);
                    }

                    Vec3 o = e.getPosition(pt);
                    int overlay = OverlayTexture.NO_OVERLAY;
                    boolean inside = e == PilotClient.piloted() && !PilotClient.observing();
                    int lod = detail(this.entityRenderDispatcher.camera.getPosition().distanceTo(r.hull));
                    VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
                    LinkBuffers.begin(RenderType.entityCutoutNoCull(TEXTURE));

                    for (TripodRig.Leg l : r.legs) {
                        for (int i = 0; i < 10; i++) {
                            if (l.joints[i] != null) {
                                segment(ps, vc, this.leg.at(lod), o, l.joints[i], l.joints[i + 1], l.normal, 1.55F * (1.0F - i * 0.06F), light, overlay);
                            }
                        }

                        if (ViewCone.sees(l.foot.x, l.foot.y, l.foot.z, 10.0)) {
                            ps.pushPose();
                            Vec3 footZ = perp(l.footFwd, l.footUp);
                            place(ps, o, l.foot, l.footUp.cross(footZ), l.footUp, footZ);
                            float spread = 1.6F * (float)l.footOpen * 1.3F;
                            if (!LinkBuffers.draw(this.foot.at(lod), spread, 2.08F, spread, ps.last(), light, overlay)) {
                                ps.scale(spread, 2.08F, spread);
                                this.foot.at(lod).draw(ps.last(), vc, light, overlay);
                            }

                            ps.popPose();
                        }
                    }

                    LinkBuffers.end();
                    Perf.add("tripod.legs", t2);
                    long tt = Perf.start();
                    Minecraft mc = Minecraft.getInstance();
                    int camId = mc.getCameraEntity() != null ? mc.getCameraEntity().getId() : -2;
                    boolean hunted = false;

                    for (int k = 0; k < 4; k++) {
                        hunted |= e.huntId(k) == camId && e.huntTime(k, pt) > 4.15 && e.huntTime(k, pt) < 7.3;
                    }

                    boolean victimView = (camId == e.grabVictimId() || camId == e.liftRider() || hunted) && mc.options.getCameraType().isFirstPerson();
                    Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
                    long tDraw = 0L;
                    long tCull0 = MeshModel.cullNanos;
                    int nSeg = 0;

                    boolean manual = e.scanner.crouch() == 1;
                    boolean localProbe = e == PilotClient.piloted() && PilotClient.observing();
                    Vec3[] cable = manual ? ScannerRenderer.chain(e.scanner, pt) : null;
                    for (int ci = 0; ci < r.tent.length; ci++) {
                        boolean scanner = manual && ci == TripodRig.SCANNER;
                        Vec3[] chain = scanner ? cable : r.tent[ci];
                        // Wind in the idle hanging chain before feeding out the path-controlled one.
                        if (!scanner && ci == TripodRig.SCANNER && e.scanner.crouch() > 0 && chain[0] != null) {
                            int count = Math.max(1, 1 + (int)Math.ceil(16 * (1 - e.scanner.crouch())));
                            chain = java.util.Arrays.copyOf(chain, count);
                            if (count > 1 && chain[count - 1] != null)
                                chain[count - 1] = chain[count - 2].lerp(chain[count - 1], 16 * (1 - e.scanner.crouch()) - (count - 2));
                        }
                        boolean head = r.huntingNow(ci);
                        int step = 1;

                        for (int ix = 0; ix + 1 < chain.length; ix += step) {
                            int j = Math.min(ix + step, chain.length - 1);
                            if (chain[j] == null && j > ix + 1 && chain[ix + 1] != null) {
                                j = ix + 1;
                            }

                            if (chain[ix] != null
                                && chain[j] != null
                                && (!scanner || !localProbe || chain[j].distanceToSqr(cam) > .25)
                                && ViewCone.sees(chain[ix], chain[j], 2.0)
                                && (!victimView || !(chain[ix].distanceTo(cam) < 2.2) && !(chain[j].distanceTo(cam) < 2.2))) {
                                float shrink = scanner ? .14F : head ? 0.85F - 0.55F * ix / chain.length : 1.0F - ix * 0.05F;
                                Vec3 a = chain[ix];
                                Vec3 b = chain[j];
                                double dx = b.x - a.x;
                                double dy = b.y - a.y;
                                double dz = b.z - a.z;
                                double len2 = dx * dx + dy * dy + dz * dz;
                                if (!(len2 < 1.0E-5)) {
                                    double len = Math.sqrt(len2);
                                    SAVE4.set(ps.last().pose());
                                    SAVE3.set(ps.last().normal());
                                    placeAlong(ps, o, a, dx / len, dy / len, dz / len, r.fwd, shrink * 1.6F, (float)(len / 2.2), shrink * 1.6F);
                                    long td = Perf.on ? System.nanoTime() : 0L;
                                    (j + 1 != chain.length && chain[j + 1] != null ? this.tent : this.tentTip).at(lod).draw(ps.last(), vc, light, overlay);
                                    if (Perf.on) {
                                        tDraw += System.nanoTime() - td;
                                        nSeg++;
                                    }

                                    ps.last().pose().set(SAVE4);
                                    ps.last().normal().set(SAVE3);
                                }
                            }
                        }
                    }

                    if (Perf.on) {
                        Perf.count("n.tentSegs", nSeg);
                        Perf.addNanos("tent.draw", tDraw);
                        Perf.addNanos("tent.cull", MeshModel.cullNanos - tCull0);
                    }

                    Perf.add("tripod.tentacles", tt);
                    if (!inside && FILM && this.filmHead != null) {
                        ResourceLocation ft = FILM_TEX != null ? FILM_TEX : TEXTURE;
                        VertexConsumer fb = buffers.getBuffer(RenderType.entityCutoutNoCull(ft));
                        this.hullPart(ps, fb, ft, this.filmBody.at(lod), o, r.hull, r.left, r.up, r.fwd, light, overlay);
                        this.hullPart(ps, fb, ft, this.filmHead.at(lod), o, r.headOrigin, r.headL, r.headU, r.headF, light, overlay);
                    }

                    long tx = Perf.start();
                    VertexConsumer hb = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
                    if (!inside && (!FILM || this.filmHead == null)) {
                        this.hullPart(ps, hb, TEXTURE, this.hood.at(lod), o, r.hull, r.left, r.up, r.fwd, light, overlay);
                    }

                    Perf.add("draw.hood", tx);
                    tx = Perf.start();
                    if (!inside) {
                        CageRenderer.draw(ps, hb, o, r, light, e.cageBroken());
                    }

                    Perf.add("draw.cage", tx);
                    tx = Perf.start();
                    Perf.add("draw.rayarm", tx);
                    tx = Perf.start();
                    boolean near = cam.distanceToSqr(o) < lodSq();
                    this.lampPass = lod;
                    if (FILM && !inside) {
                        this.lamps(ps, hb, o, r, lit, light, overlay);
                    }

                    if (ALIEN) {
                        LinkBuffers.begin(RenderType.entityCutoutNoCull(TEXTURE));
                        if (near) {
                            this.legArmour(ps, hb, o, r, light, overlay);
                        }

                        Perf.add("draw.armour", tx);
                        tx = Perf.start();
                        if (!inside && ViewCone.sees(r.hull.x, r.hull.y, r.hull.z, 70.0)) {
                            ps.pushPose();
                            place(ps, o, r.hull, r.left, r.up, r.fwd);
                            ps.scale(1.6F, 1.6F, 1.6F);
                            this.scales.drawHinged(ps.last(), hb, light, overlay, this.hinges, this.scaleTurn(r), null, r.fair > 0.0 ? scaleOut(r) : null);
                            if (r.fair > 0.0) {
                                this.bandFrame.drawShaded(ps.last(), hb, light, overlay);
                            }

                            ps.popPose();
                        }

                        if (!inside) {
                            this.lamps(ps, hb, o, r, lit, light, overlay);
                        }

                        LinkBuffers.end();
                    } else if (V2) {
                        if (near) {
                            this.legArmour(ps, hb, o, r, light, overlay);
                        }
                    } else {
                        VertexConsumer fc = buffers.getBuffer(RenderType.entityCutoutNoCull(FRONT));
                        if (!inside && !FILM) {
                            frame(ps, fc, this.front, o, r.hull, r.left, r.up, r.fwd, light, overlay);
                        }

                        Perf.add("draw.front", tx);
                        tx = Perf.start();
                        if (near) {
                            LinkBuffers.begin(RenderType.entityCutoutNoCull(FRONT));
                            this.legArmour(ps, fc, o, r, light, overlay);
                            LinkBuffers.end();
                        }

                        Perf.add("draw.armour", tx);
                        tx = Perf.start();
                    }

                    if (!inside && !FILM && !ALIEN) {
                        this.lamps(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(LAMP_TEX)), o, r, lit, light, overlay);
                    }

                    Perf.add("draw.lampbodies", tx);
                    long tb = Perf.start();
                    if (!inside) {
                        Earth.draw(ps, buffers, o, r, e, light, pt);
                    }

                    Perf.add("tripod.earth", tb);
                    tb = Perf.start();
                    if (!inside) {
                        Belly.draw(ps, buffers, o, r, e, light, pt);
                    }

                    Perf.add("tripod.belly", tb);
                    if (V2 || FILM || ALIEN) {
                        VertexConsumer vg = Late.glow(buffers, RenderType.eyes(ALIEN ? ALIEN_GLOW : (V2 ? V2_GLOW : FILM_GLOW)));
                        if (!inside) {
                            ps.pushPose();
                            if (FILM) {
                                place(ps, o, r.headOrigin, r.headL, r.headU, r.headF);
                            } else {
                                place(ps, o, r.hull, r.left, r.up, r.fwd);
                            }

                            ps.scale(1.6F, 1.6F, 1.6F);
                            int g = (int)(
                                255.0 * this.deadGlow * (!ALIEN ? 1.0 : (!lit && !(r.dark > 0.0) ? 0.12 : small(r) * (0.84 + 0.16 * Math.sin(r.time() * 0.9))))
                            );
                            this.headGlow
                                .draw(
                                    ps.last(),
                                    vg,
                                    15728880,
                                    OverlayTexture.NO_OVERLAY,
                                    0xFF000000 | g << 16 | (ALIEN ? (int)(g * (0.4 + 0.6 * fairLight(r))) : g) << 8 | g
                                );
                            if (ALIEN) {
                                if (r.fair < 1.0) {
                                    this.slits.drawEach(ps.last(), vg, 15728880, OverlayTexture.NO_OVERLAY, slitColors(r, lit, this.deadGlow));
                                }

                                double fair = fairLight(r) * this.deadGlow;
                                if (fair > 0.0) {
                                    this.band.drawEach(ps.last(), vg, 15728880, OverlayTexture.NO_OVERLAY, bandColors(r, lit, fair));
                                    if (near) {
                                        this.nerves.drawEach(ps.last(), vg, 15728880, OverlayTexture.NO_OVERLAY, nerveColors(r, lit, fair));
                                        this.brow.drawEach(ps.last(), vg, 15728880, OverlayTexture.NO_OVERLAY, browColors(r, lit, fair));
                                    }
                                }

                                if (r.red > 0.0) {
                                    this.scaleGlow.drawHinged(ps.last(), vg, 15728880, OverlayTexture.NO_OVERLAY, this.hinges, SCALE_TURN, SCALE_LIGHT);
                                }

                                if (lit) {
                                    hullLight(e, r, this.deadGlow);
                                }
                            }

                            ps.popPose();
                        }

                        if (V2) {
                            this.bands(ps, vg, o, r);
                        }
                    }

                    tx = Perf.start();
                    VertexConsumer glow = Late.glow(buffers, RenderType.eyes(GLOW));
                    if (!V2) {
                        this.bands(ps, glow, o, r);
                    }

                    this.lampPass = -1;
                    this.lampNow = lampArgb(e, r, ebb(r));
                    if (lit && !inside) {
                        this.lamps(
                            ps,
                            Late.glow(buffers, RenderType.eyes(ALIEN ? ALIEN_GLOW : (FILM ? FILM_GLOW : LAMP_GLOW))),
                            o,
                            r,
                            true,
                            15728880,
                            OverlayTexture.NO_OVERLAY
                        );
                    }

                    int pulse = (int)((150.0 + 105.0 * Math.sin(r.time() * 2.6)) * this.deadGlow * small(r));
                    if (near) {
                        this.legArmour(
                            ps,
                            Late.glow(buffers, RenderType.eyes(ALIEN ? ALIEN_GLOW : (V2 ? V2_GLOW : FRONT_GLOW))),
                            o,
                            r,
                            15728880,
                            OverlayTexture.NO_OVERLAY,
                            0xFF000000 | pulse << 16 | pulse << 8 | pulse
                        );
                    }

                    Perf.add("draw.glows", tx);
                    tx = Perf.start();
                    if (manual) {
                        if (!localProbe && cable.length > 0)
                            ScanGun.drawManual(ps, buffers, o, r, cable, e.scanner, light);
                    } else ScanGun.draw(ps, buffers, o, r, e.scanTime(pt), light);
                    ScanGun.drawSmall(ps, buffers, o, r, light);

                    for (int ix = 0; ix < 3; ix++) {
                        LegGun.draw(ps, buffers, o, r, r.legs[ix], light, this.deadGlow * small(r));
                    }

                    for (int ix = 0; ix < 2; ix++) {
                        RayGun.draw(ps, buffers, o, r, ix, rayPhase(e, ix, pt), light, lod, this.deadGlow * small(r));
                        this.rayStrike(e, r, ix);
                    }

                    Perf.add("draw.guns", tx);
                    Perf.add("tripod.draw", t2);
                    boolean ghost = VisionSights.drawingGhost;
                    if (TripodeConfig.classicLight()) {
                        long t3 = Perf.start();
                        if (inside) {
                            ClassicLight.shaftScale = 0.0;
                        }

                        ClassicLight.noSpot = ghost;
                        ClassicLight.color(lampColor(e, r, 0), lampColor(e, r, 1), lampColor(e, r, 2));
                        if (lit) {
                            ClassicLight.render(e, pt, ps, buffers, o, classicLamps(r, LAMP_MOUTH, LAMP_BRIGHT), lampPower(e, r), this.entityRenderDispatcher);
                        }

                        ClassicLight.color(0.92F, 0.96F, 1.0F);
                        ClassicLight.noSpot = false;
                        ClassicLight.shaftScale = 1.0;
                        Perf.add("tripod.light", t3);
                    } else if (lit) {
                        if (!ghost) {
                            searchlights(e, r);
                        }

                        if (r.lampDir != null) {
                            for (int ix = 0; ix < 3; ix++) {
                                if ((OwnBeams.on() || ghost) && !inside) {
                                    OwnBeams.draw(
                                        ps,
                                        buffers,
                                        o,
                                        e,
                                        pt,
                                        r.lampEye[ix],
                                        r.lampDir,
                                        r.lampLength[ix],
                                        r.lampLength[ix] < 239.0,
                                        0.1058,
                                        LAMP_MOUTH[ix] * 1.1,
                                        LAMP_BRIGHT[ix] * 1.5,
                                        14.0,
                                        true,
                                        lampPower(e, r),
                                        lampColor(e, r, 0),
                                        lampColor(e, r, 1),
                                        lampColor(e, r, 2)
                                    );
                                }

                                LampFlare.draw(
                                    ps,
                                    buffers,
                                    o,
                                    e,
                                    r.lampEye[ix],
                                    r.lampDir,
                                    0.1058,
                                    14.0 * (ix == 0 ? 1.0 : 0.6),
                                    lampPower(e, r),
                                    lampColor(e, r, 0),
                                    lampColor(e, r, 1),
                                    lampColor(e, r, 2)
                                );
                            }
                        }
                    }

                    ShieldRenderer.draw(e, r, ps, buffers, o, pt);
                    if (!inside) {
                        BloodJet.draw(e, r, ps, buffers, o, pt);
                    }

                    if (e.dying()) {
                        this.deathFx(e, r, pt);
                    }

                    Blasts.draw(e, ps, buffers, o, pt, light);
                    super.render(e, entityYaw, pt, ps, buffers, light);
                }
            }
        }
    }

    private void hullPart(
        PoseStack ps, VertexConsumer hb, ResourceLocation tex, MeshModel.Part h, Vec3 o, Vec3 at, Vec3 l, Vec3 u, Vec3 f, int light, int overlay
    ) {
        ps.pushPose();
        place(ps, o, at, l, u, f);
        ps.scale(1.6F, 1.6F, 1.6F);
        if (!useHoodBuffer || !HoodBuffer.draw(h, ps.last(), RenderType.entityCutoutNoCull(tex), light, overlay)) {
            if (!ViewCone.active()) {
                h.drawShaded(ps.last(), hb, light, overlay);
            } else {
                double S = 1.6F;

                for (MeshModel.Part c : h.chunks()) {
                    Vec3 w = at.add(l.scale(c.midX * S)).add(u.scale(c.midY * S)).add(f.scale(c.midZ * S));
                    if (ViewCone.sees(w.x, w.y, w.z, c.radius * S + 1.0)) {
                        c.drawShaded(ps.last(), hb, light, overlay);
                    }
                }
            }
        }

        ps.popPose();
    }

    static MeshModel.Part glowOnly(MeshModel.Part part, ResourceLocation glow) {
        return GLOW_ONLY.computeIfAbsent(part, x -> x.litBy(GLOW_IMAGES.computeIfAbsent(glow, MeshModel.Part::image)));
    }

    static int detail(double far) {
        double near = new double[]{30.0, 45.0, 70.0}[TripodeConfig.quality()];
        return far < near ? 0 : (far < near * 2.6 ? 1 : 2);
    }

    static double lodSq() {
        double d = new double[]{110.0, 240.0, 400.0}[TripodeConfig.quality()];
        return d * d;
    }

    static ClassicLight.Lamp[] classicLamps(TripodRig r, double[] mouth, double[] bright) {
        ClassicLight.Lamp[] lamps = new ClassicLight.Lamp[3];

        for (int i = 0; i < 3; i++) {
            lamps[i] = new ClassicLight.Lamp(
                r.lampEye[i], r.lampDir, r.lampLength[i], r.lampLength[i] < 239.0, r.lampLight[0], 0.1058, mouth[i] * 1.1, bright[i] * 1.5, 14.0, true
            );
        }

        return lamps;
    }

    static void searchlights(TripodEntity e, TripodRig r) {
        if (r.lampDir != null) {
            int key = e.getId() * 8;
            float strong = (float)lampPower(e, r);
            float LAMP_R = strong * lampColor(e, r, 0);
            float LAMP_G = strong * lampColor(e, r, 1);
            float LAMP_B = strong * lampColor(e, r, 2);
            float main = (float)(LAMP_BRIGHT[0] * 9.0);
            float side = (float)(LAMP_BRIGHT[1] * 9.0);
            double len = r.lampLength[0];
            if (OwnBeams.on()) {
                double from = Math.max(0.0, len - 40.0);
                double spot = (from + 40.0) * 0.1058;
                LampBeam beam = new LampBeam(60.0F, (float)Math.atan(spot / 40.0), 0.0F, MAIN_BEAM.intensity());
                Vec3 back = r.lampDir.scale(from);
                LambentLamps.stand(e, key, beam, r.lampEye[0].add(back), null, r.lampDir, null, 1.0, LAMP_R * main, LAMP_G * main, LAMP_B * main);
                LambentLamps.stand(
                    e,
                    key + 1,
                    new LampBeam(beam.range(), beam.edge(), 0.0F, SIDE_BEAM.intensity()),
                    r.lampEye[1].add(back),
                    r.lampEye[2].add(back),
                    r.lampDir,
                    r.headUp,
                    1.0,
                    LAMP_R * side,
                    LAMP_G * side,
                    LAMP_B * side
                );
            } else {
                LampBeam mainBeam = MAIN_BEAM;
                LampBeam sideBeam = SIDE_BEAM;
                if (!"fullrange".equals(System.getProperty("tripode.lights"))) {
                    double far = Math.max(r.lampLength[0], Math.max(r.lampLength[1], r.lampLength[2]));
                    float reach = (float)Math.min(240.0, Math.max(far * 1.6, far + 12.0));
                    float more = (float)Math.min(1.6, fade(far / 240.0) / fade(far / reach));
                    mainBeam = new LampBeam(reach, MAIN_BEAM.edge(), 0.0F, MAIN_BEAM.intensity() * more);
                    sideBeam = new LampBeam(reach, SIDE_BEAM.edge(), 0.0F, SIDE_BEAM.intensity() * more);
                }

                LambentLamps.spot(e, key, mainBeam, r.lampEye[0], r.lampDir, 1.0, LAMP_R * main, LAMP_G * main, LAMP_B * main, false);
                if (!"nopair".equals(System.getProperty("tripode.lights"))) {
                    LambentLamps.pair(e, key + 1, sideBeam, r.lampEye[1], r.lampEye[2], r.lampDir, r.headUp, 1.0, LAMP_R * side, LAMP_G * side, LAMP_B * side);
                }
            }
        }
    }

    private void flare(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r) {
        flare(ps, vc, o, r.eye, r.dazzle, 1.0, this.entityRenderDispatcher);
    }

    static void flare(PoseStack ps, VertexConsumer vc, Vec3 o, Vec3 eye, double dazzle, double scale, EntityRenderDispatcher dispatcher) {
        Vec3 camera = dispatcher.camera.getPosition();
        Vec3 toCam = camera.subtract(eye);
        double dist = toCam.length();
        if (!(dist < 1.0)) {
            Vec3 at = eye.add(toCam.scale(Math.min(4.0, dist * 0.5) / dist));
            float size = (float)((2.5 + dazzle * 2.5) * scale);
            int c = (int)Math.min(255.0, 90.0 + dazzle * 165.0);
            ps.pushPose();
            ps.translate(at.x - o.x, at.y - o.y, at.z - o.z);
            ps.mulPose(LampFlare.toCamera(dispatcher));
            Pose pose = ps.last();
            float[][] corners = new float[][]{{-1.0F, -1.0F, 0.0F, 1.0F}, {1.0F, -1.0F, 1.0F, 1.0F}, {1.0F, 1.0F, 1.0F, 0.0F}, {-1.0F, 1.0F, 0.0F, 0.0F}};

            for (float[] k : corners) {
                Vtx.add(vc, pose, k[0] * size, k[1] * size, 0.0F)
                    .setColor(c, c, c, 255)
                    .setUv(k[2], k[3])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(15728880)
                    .setNormal(pose, 0.0F, 0.0F, 1.0F);
            }

            ps.popPose();
        }
    }

    private static double smooth(double x) {
        x = Mth.clamp(x, 0.0, 1.0);
        return x * x * (3.0 - 2.0 * x);
    }

    static double[] rayPhase(TripodEntity e, int i, float pt) {
        double t = (float)(e.level().getGameTime() - e.rayStart(i)) + pt;
        int c = 40;
        int f = 90;
        int k = 40;
        boolean active = t >= 0.0 && t < c + f + k;
        boolean firing = active && t >= c && t < c + f;
        double deploy = !active ? 0.0 : (t < c ? smooth(t / 18.0) : (t < c + f ? 1.0 : 1.0 - smooth((t - c - f) / k)));
        double glow = !active ? 0.0 : (t < c ? smooth(t / c) : (firing ? 0.85 + 0.15 * Math.sin(t * 3.1) : 1.0 - smooth((t - c - f) / k)));
        return new double[]{deploy, glow, firing ? 1.0 : 0.0, t};
    }

    private void poseRayArm(TripodEntity e, TripodRig r, int i, float pt) {
        double[] ph = rayPhase(e, i, pt);
        double deploy = ph[0];
        double dt = r.dt();
        double s = 1.6F;
        double time = r.time() + i * 2.3;
        Vec3 sh = HeatRay.shoulder(r.headOrigin, r.headF, r.headL, r.headU, i);
        double sd = Math.signum(HeatRay.FIRST_ARM_AT[i].x);
        if (e.dying()) {
            this.deadArm(e, r, i, sh, dt);
        } else {
            Vec3 aimNow = e.rayAim(i);
            if (aimNow.lengthSqr() < 1.0) {
                aimNow = sh.add(r.fwd.scale(40.0)).add(0.0, -30.0, 0.0);
            }

            r.armAim[i] = r.armAim[i] == null ? aimNow : r.armAim[i].lerp(aimNow, 1.0 - Math.exp(-10.0 * dt));
            Vec3 rest = r.up
                .scale(-1.0)
                .add(r.fwd.scale(0.42 + 0.07 * Math.cos(time * 0.45)))
                .add(r.left.scale(sd * (0.26 + 0.06 * Math.sin(time * 0.6))))
                .normalize();
            Vec3 aimDir = r.armAim[i].subtract(sh).normalize();
            Vec3 want = rest.lerp(aimDir, deploy).normalize();
            double l1 = 9.5 * s;
            double l2 = 9.5 * s;
            Vec3 elbowWant = sh.add(want.scale(l1 * (1.0 - 0.12 * (1.0 - deploy)))).add(r.fwd.scale(-0.25 * (1.0 - deploy) * l1));
            Vec3 tipWant = sh.add(want.scale((l1 + l2) * (0.86 + 0.14 * deploy)));
            double k = deploy > 0.5 ? 34.0 : 7.0;
            double ratio = deploy > 0.5 ? 0.85 : 0.32;
            Vec3[] el = TripodRig.spring(r.armElbow[i], r.armElbowV[i], elbowWant, k * 1.3, ratio, dt);
            Vec3[] tp = TripodRig.spring(r.armTip[i], r.armTipV[i], tipWant, k, ratio, dt);
            Vec3 elbow = sh.add(dirOr(el[0].subtract(sh), want).scale(l1));
            Vec3 tip = elbow.add(dirOr(tp[0].subtract(elbow), want).scale(l2));
            r.armElbow[i] = elbow;
            r.armElbowV[i] = el[1];
            r.armTip[i] = tip;
            r.armTipV[i] = tp[1];
            Vec3[] p = r.armChain[i] = new Vec3[]{sh, elbow, tip};
            Vec3 headRest = p[2].subtract(p[1]).normalize().add(r.fwd.scale(0.5)).add(r.up.scale(-0.3)).normalize();
            Vec3 headAim = r.armAim[i].subtract(p[2]).normalize();
            Vec3 headWant = headRest.lerp(headAim, deploy).normalize();
            r.armHeadDir[i] = r.armHeadDir[i] == null ? headWant : r.armHeadDir[i].lerp(headWant, 1.0 - Math.exp(-(deploy > 0.5 ? 12 : 4) * dt)).normalize();
            Level level = e.level();
            Vec3 m = rayMuzzle(r, i);
            int c = 40;
            int f = 90;
            if (ph[3] > c * 0.3 && ph[3] < c && level.random.nextFloat() < 0.6) {
                Vec3 from = m.add((level.random.nextDouble() - 0.5) * 6.0, (level.random.nextDouble() - 0.5) * 6.0, (level.random.nextDouble() - 0.5) * 6.0);
                Vec3 v = m.subtract(from).scale(0.16);
                level.addAlwaysVisibleParticle(ParticleTypes.ELECTRIC_SPARK, true, from.x, from.y, from.z, v.x, v.y, v.z);
            }

            if (ph[3] > c + f && ph[0] > 0.0 && level.random.nextFloat() < 0.4) {
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, m.x, m.y, m.z, 0.0, 0.05, 0.0);
            }
        }
    }

    private void deadArm(TripodEntity e, TripodRig r, int i, Vec3 sh, double dt) {
        double s = 1.6F;
        double l1 = 9.5 * s;
        double l2 = 9.5 * s;
        Level level = e.level();
        Vec3 off = new Vec3(sh.x - r.hull.x, 0.0, sh.z - r.hull.z);
        off = off.lengthSqr() < 1.0E-6 ? Vec3.ZERO : off.normalize().scale(0.3);
        Vec3 down = new Vec3(0.0, -1.0, 0.0).add(off).normalize();
        Vec3 elbowWant = sh.add(down.scale(l1));
        Vec3 tipWant = elbowWant.add(0.0, -l2, 0.0);
        Vec3[] el = TripodRig.spring(r.armElbow[i], r.armElbowV[i], elbowWant, 5.0, 0.3, dt);
        Vec3[] tp = TripodRig.spring(r.armTip[i], r.armTipV[i], tipWant, 4.0, 0.3, dt);
        double hullR = sh.distanceTo(r.hull) * 0.95;
        Vec3 elbow = sh.add(dirOr(outside(el[0], r.hull, hullR).subtract(sh), down).scale(l1));
        double g1 = TripodRig.surfaceNear(level, elbow.x, elbow.y, elbow.z) + 0.4;
        if (elbow.y < g1 && elbow.y > g1 - 3.0) {
            elbow = sh.add(dirOr(new Vec3(elbow.x, g1, elbow.z).subtract(sh), down).scale(l1));
            el[1] = new Vec3(el[1].x * 0.5, Math.max(0.0, el[1].y), el[1].z * 0.5);
        }

        Vec3 tip = elbow.add(dirOr(outside(tp[0], r.hull, hullR).subtract(elbow), down).scale(l2));
        double g2 = TripodRig.surfaceNear(level, tip.x, tip.y, tip.z) + 0.4;
        if (tip.y < g2 && tip.y > g2 - 3.0) {
            tip = elbow.add(dirOr(new Vec3(tip.x, g2, tip.z).subtract(elbow), down).scale(l2));
            tp[1] = new Vec3(tp[1].x * 0.5, Math.max(0.0, tp[1].y), tp[1].z * 0.5);
        }

        r.armElbow[i] = elbow;
        r.armElbowV[i] = el[1];
        r.armTip[i] = tip;
        r.armTipV[i] = tp[1];
        r.armChain[i] = new Vec3[]{sh, elbow, tip};
        Vec3 fore = dirOr(tip.subtract(elbow), down);
        Vec3 headWant = fore.add(0.0, -0.8, 0.0).normalize();
        Vec3 point = tip.add(headWant.scale(2.6 * s));
        if (point.y < TripodRig.surfaceNear(level, point.x, point.y, point.z) + 0.3) {
            headWant = dirOr(new Vec3(fore.x, 0.0, fore.z), fore);
        }

        r.armHeadDir[i] = r.armHeadDir[i] == null ? headWant : r.armHeadDir[i].lerp(headWant, 1.0 - Math.exp(-3.0 * dt)).normalize();
    }

    private static Vec3 outside(Vec3 p, Vec3 c, double radius) {
        Vec3 d = p.subtract(c);
        double l = d.length();
        return !(l >= radius) && !(l < 1.0E-6) ? c.add(d.scale(radius / l)) : p;
    }

    private static Vec3 dirOr(Vec3 d, Vec3 fallback) {
        return d.lengthSqr() < 1.0E-6 ? fallback : d.normalize();
    }

    private static Vec3 rayMuzzle(TripodRig r, int i) {
        Vec3[] p = r.armChain[i];
        return p != null && p.length == 3 && r.armHeadDir[i] != null ? p[2].add(r.armHeadDir[i].scale(4.160000061988831)) : r.hull;
    }

    private void deathFx(TripodEntity e, TripodRig r, float pt) {
        double t = e.dyingTime(pt);
        double[] was = DEATH_WAS.computeIfAbsent(e, kx -> new double[]{t, t});
        double before = was[0];
        double dt = Math.max(0.0, Math.min(0.1, t - was[1]));
        was[0] = t;
        was[1] = t;
        if (!(t < before)) {
            int f = TripodDeath.fallingLeg(e);
            RandomSource rnd = e.level().random;

            for (int k = 0; k < TripodDeath.TIMES.length; k++) {
                if (!(before >= TripodDeath.TIMES[k]) && !(t < TripodDeath.TIMES[k])) {
                    double p = TripodDeath.POWER[k];
                    int w = TripodDeath.WHERE[k];

                    Vec3 at = switch (w) {
                        case 0 -> r.lampEye[k % 3];
                        case 1 -> r.legs[f].joints[1];
                        case 2 -> r.legs[f].joints[4];
                        case 3 -> r.hull.add(r.left.scale(k % 2 == 0 ? 15.0 : -15.0)).add(r.up.scale(3.0));
                        case 4 -> r.hull.add(r.fwd.scale(-25.0)).add(r.up.scale(6.0));
                        case 5 -> r.hull.add(r.up.scale(14.0)).add(r.fwd.scale(4.0));
                        case 6 -> r.legs[(f + 1) % 3].joints[1];
                        case 7 -> r.legs[(f + 2) % 3].joints[4];
                        case 8 -> r.hull.add(r.up.scale(-8.0));
                        default -> r.hull
                            .add(r.left.scale(rnd.nextGaussian() * 12.0))
                            .add(r.fwd.scale(rnd.nextGaussian() * 16.0))
                            .add(r.up.scale(4.0 + rnd.nextDouble() * 6.0));
                    };
                    if (at != null && !(at.lengthSqr() < 1.0E-6)) {
                        Blasts.blast(e, at, p, w == 8, p >= 1.1);
                        if (w == 8) {
                            for (int j = 0; j < 4; j++) {
                                Vec3 rim = r.hull
                                    .add(r.fwd.scale(j < 2 ? (j == 0 ? 26 : -30) : 0.0))
                                    .add(r.left.scale(j >= 2 ? (j == 2 ? 18 : -18) : 0.0))
                                    .add(r.up.scale(-8.0));
                                Blasts.blast(e, rim, 1.5, true, true);
                            }
                        }
                    }
                }
            }

            for (double[] b : BURNS) {
                if (!(t < b[3])) {
                    double strength = Math.max(0.15, 1.0 - (t - b[3]) / 240.0);
                    Vec3 at = r.hull.add(r.left.scale(b[0])).add(r.up.scale(b[1])).add(r.fwd.scale(b[2]));
                    Blasts.burn(e, at, strength, dt);
                }
            }
        }
    }

    private int dimmed(int argb, double by) {
        if (this.deadGlow * by >= 1.0) {
            return argb;
        } else {
            double k = Math.max(0.0, this.deadGlow * by);
            return 0xFF000000 | (int)((argb >> 16 & 0xFF) * k) << 16 | (int)((argb >> 8 & 0xFF) * k) << 8 | (int)((argb & 0xFF) * k);
        }
    }

    private void rayStrike(TripodEntity e, TripodRig r, int i) {
        if (!(rayPhase(e, i, this.framePt)[2] < 0.5) && r.armChain[i] != null && r.armHeadDir[i] != null) {
            Level level = e.level();
            RandomSource rnd = level.random;
            BlockHitResult hit = GunLight.strike(e, rayMuzzle(r, i), r.armHeadDir[i]);
            if (hit.getType() == Type.BLOCK) {
                Vec3 to = hit.getLocation();

                for (int k = 0; k < 2; k++) {
                    level.addAlwaysVisibleParticle(ParticleTypes.LAVA, true, to.x, to.y, to.z, 0.0, 0.0, 0.0);
                    level.addAlwaysVisibleParticle(
                        ParticleTypes.FLAME, true, to.x, to.y, to.z, (rnd.nextDouble() - 0.5) * 0.5, rnd.nextDouble() * 0.4, (rnd.nextDouble() - 0.5) * 0.5
                    );
                }

                if (rnd.nextFloat() < 0.3) {
                    level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, to.x, to.y, to.z, 0.0, 0.07, 0.0);
                }

                int key = e.getId() * 2 + i;
                long now = level.getGameTime();
                if (!Long.valueOf(now).equals(SHOOK.get(key))) {
                    SHOOK.put(key, now);
                    GroundShake.impact(to, 1.6, 45.0, 6.0);
                }
            }
        }
    }

    private void bands(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r) {
        for (TripodRig.Leg l : r.legs) {
            for (int i : BAND_LINKS) {
                if (l.joints[i] != null) {
                    segment(
                        ps,
                        vc,
                        this.legBand,
                        o,
                        l.joints[i],
                        l.joints[i + 1],
                        l.normal,
                        1.55F * (1.0F - i * 0.06F),
                        15728880,
                        OverlayTexture.NO_OVERLAY,
                        this.dimmed(-7726572, small(r))
                    );
                }
            }
        }
    }

    private void legArmour(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r, int light, int overlay) {
        this.legArmour(ps, vc, o, r, light, overlay, -1);
    }

    private void legArmour(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r, int light, int overlay, int color) {
        for (TripodRig.Leg l : r.legs) {
            for (int i = V2 ? 1 : 0; i < 10; i += V2 ? 2 : 1) {
                if (l.joints[i] != null) {
                    segment(
                        ps,
                        vc,
                        color == -1 ? this.legSpike : glowOnly(this.legSpike, ALIEN ? ALIEN_GLOW : (V2 ? V2_GLOW : FRONT_GLOW)),
                        o,
                        l.joints[i],
                        l.joints[i + 1],
                        l.normal,
                        1.55F * (1.0F - i * 0.06F),
                        light,
                        overlay,
                        color
                    );
                }
            }
        }
    }

    private static double clawOpen(TripodRig r, int lamp, int claw, boolean lit) {
        if (!lit) {
            return 0.0;
        } else {
            int c = lamp * 3 + claw;
            double t = r.time();
            double every = 3.2 + 2.5 * chance(c * 71 + 9);
            double at = t / every + chance(c * 37 + 2);
            long n = (long)Math.floor(at) * 16L + c;
            double since = (at - Math.floor(at)) * every;
            double twitch = chance(n) < 0.45 && since < 0.7 ? Math.pow(Math.sin(Math.PI * since / 0.7), 2.0) * (4.0 + 7.0 * chance(n + 1L)) : 0.0;
            return Math.max(0.0, r.claws + 1.8 * Math.sin(t * 1.1 + lamp * 0.9 + claw * 0.5) + twitch);
        }
    }

    private int lampTint(double k) {
        return 0xFF000000 | (int)((this.lampNow >> 16 & 0xFF) * k) << 16 | (int)((this.lampNow >> 8 & 0xFF) * k) << 8 | (int)((this.lampNow & 0xFF) * k);
    }

    private void claws(PoseStack ps, VertexConsumer vc, TripodRig r, int i, float k, boolean lit, int light, int overlay) {
        double size = LAMP_SIZE[i];
        MeshModel.Part claw = this.claws[i == 0 ? 0 : 1];
        MeshModel.Part shine = this.clawLights[i == 0 ? 0 : 1];

        for (int c = 0; c < 3; c++) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees((float)(-(LAMP_ROLL[i] + 120 * c))));
            ps.translate(0.0, CLAW_HINGE[0] * size * k, CLAW_HINGE[1] * size * k);
            ps.mulPose(Axis.XP.rotationDegrees((float)(-clawOpen(r, i, c, lit))));
            if (this.lampPass < 0) {
                ps.scale(k, k, k);
                shine.draw(ps.last(), vc, light, overlay, this.lampTint(0.45 + 0.55 * beat(r, -0.5)));
            } else if (!LinkBuffers.draw(claw.at(this.lampPass), k, k, k, ps.last(), light, overlay, true)) {
                ps.scale(k, k, k);
                claw.at(this.lampPass).drawShaded(ps.last(), vc, light, overlay);
            }

            ps.popPose();
        }
    }

    private static double robotMove(TripodRig r, int lamp) {
        double every = 4.5 + 2.0 * chance(lamp * 53 + 5);
        double at = r.time() / every + chance(lamp * 29 + 3);
        double x = Mth.clamp((at - Math.floor(at)) * every / 0.6, 0.0, 1.0);
        return x * x * (3.0 - 2.0 * x);
    }

    private static double lensOut(TripodRig r) {
        return ALIEN && TripodeConfig.lampStyle() == 1 ? LAMP_SIZE[0] * (1.29 + 0.34 * Mth.clamp((r.claws - 5.0) / 26.0, 0.0, 1.0)) : LENS_OUT;
    }

    private void robot(PoseStack ps, VertexConsumer vc, TripodRig r, int i, float k, boolean lit, int light, int overlay) {
        int w = i == 0 ? 0 : 1;
        int way = i == 2 ? -1 : 1;
        double hunt = lit ? Mth.clamp((r.claws - 5.0) / 26.0, 0.0, 1.0) : 0.0;
        double move = lit ? robotMove(r, i) : 0.0;
        double size = LAMP_SIZE[i] * k;
        double hover = lit ? 0.01 * Math.sin(r.time() * 1.3 + i) : 0.0;
        double shift = Math.sin(Math.PI * move);
        double collarOut = lit ? 0.02 + hover + 0.14 * hunt + 0.03 * shift : 0.0;
        double barrelOut = lit ? 0.05 - hover + 0.34 * hunt + 0.07 * shift : -0.04;
        float collarTurn = (float)(way * (-120.0 * move - 80.0 * hunt));
        float barrelTurn = (float)(way * (120.0 * move + 100.0 * hunt));
        boolean glow = this.lampPass < 0;
        if (glow) {
            this.robotColors(r, hunt, shift);
        }

        for (int p = 0; p < 6; p += 2) {
            ps.pushPose();
            if (p > 0) {
                ps.translate(0.0, 0.0, (p == 2 ? collarOut : barrelOut) * size);
                ps.mulPose(Axis.ZP.rotationDegrees(p == 2 ? collarTurn : barrelTurn));
            }

            if (glow) {
                ps.scale(k, k, k);
                this.robots[p + 1][w].drawEach(ps.last(), vc, light, overlay, p == 4 ? this.barrelColors : this.seamColors);
            } else if (!LinkBuffers.draw(this.robots[p][w].at(this.lampPass), k, k, k, ps.last(), light, overlay, true)) {
                ps.scale(k, k, k);
                this.robots[p][w].at(this.lampPass).drawShaded(ps.last(), vc, light, overlay);
            }

            ps.popPose();
        }
    }

    private void robotColors(TripodRig r, double hunt, double shift) {
        double t = r.time();
        double hum = 0.96 + 0.04 * Math.sin(t * 31.0);

        for (int f = 0; f < 141; f++) {
            double v;
            if (f < 6) {
                v = 1.0;
            } else if (f < 18) {
                v = 0.8 + 0.2 * Math.cos((Math.PI * 2) * ((f - 6) / 4.0 - t * 0.5));
            } else if (f < 42) {
                v = Mth.lerp(hunt, 0.5, 0.66) + Mth.lerp(hunt, 0.24, 0.2) * Math.cos((Math.PI * 2) * ((f - 18) / 8.0 - t * Mth.lerp(hunt, 0.5, 0.5)));
            } else if (f < 138) {
                v = Mth.lerp(hunt, 0.4 + 0.5 * shift, 0.75 + 0.25 * Math.cos((Math.PI * 2) * ((f - 42) % 24 / 12.0 + t * 0.8)));
            } else {
                v = Mth.lerp(hunt, 0.4 + 0.5 * shift, 0.9);
            }

            this.barrelColors[f] = this.lampTint(hum * v);
        }

        Arrays.fill(this.seamColors, this.lampTint(hum * Mth.lerp(hunt, 0.3 + 0.5 * shift, 0.85)));
    }

    private void lamps(PoseStack ps, VertexConsumer vc, Vec3 o, TripodRig r, boolean lit, int light, int overlay) {
        if (r.lampDir != null) {
            float s = 1.6F;
            Vec3 z = r.lampDir;
            Vec3 y = perp(FILM ? r.headU : r.up, z);
            Vec3 x = y.cross(z);

            for (int i = 0; i < 3; i++) {
                Vec3 pivot = r.onHead(LAMP_AT[i]);
                ps.pushPose();
                place(ps, o, pivot, x, y, z);
                float k = !FILM && !ALIEN ? s * 0.85F : s;
                if (ALIEN && TripodeConfig.lampStyle() == 1) {
                    this.robot(ps, vc, r, i, k, lit, light, overlay);
                    ps.popPose();
                } else {
                    if (ALIEN) {
                        this.claws(ps, vc, r, i, k, lit, light, overlay);
                    }

                    if (ALIEN
                        && this.lampPass >= 0
                        && LinkBuffers.draw(
                            (i == 0 ? this.lampBig : (i == 1 ? this.lampSmall : this.lampLeft)).at(this.lampPass), k, k, k, ps.last(), light, overlay, true
                        )) {
                        ps.popPose();
                    } else {
                        ps.scale(k, k, k);
                        MeshModel.Part lamp = i == 0 ? this.lampBig : (i == 2 && ALIEN ? this.lampLeft : this.lampSmall);
                        MeshModel.Part part = this.lampPass >= 0
                            ? lamp.at(this.lampPass)
                            : (ALIEN ? this.lenses[i] : (FILM ? (i == 0 ? this.lensBig : this.lensSmall) : glowOnly(lamp, LAMP_GLOW)));
                        if ((FILM || ALIEN) && this.lampPass >= 0) {
                            part.drawShaded(ps.last(), vc, light, overlay);
                        } else {
                            part.draw(ps.last(), vc, light, overlay, ALIEN ? this.lampTint(1.0) : -1);
                        }

                        ps.popPose();
                    }
                }
            }
        }
    }

    static void beam(PoseStack ps, VertexConsumer vc, Vec3 o, Vec3 eye, Vec3 axis, Vec3 upHint, double len, double mouth, double bright, BeamLight lightOn) {
        ps.pushPose();
        ps.translate(eye.x - o.x, eye.y - o.y, eye.z - o.z);
        Pose pose = ps.last();
        Vec3 u = perp(upHint, axis);
        Vec3 v = axis.cross(u);

        for (double[] layer : BEAM_LAYERS) {
            for (int s = 0; s < 6; s++) {
                double t0 = s / 6.0;
                double t1 = (s + 1) / 6.0;
                double r0 = (mouth + len * t0 * 0.1058) * layer[0];
                double r1 = (mouth + len * t1 * 0.1058) * layer[0];
                int c0 = beamLight(layer[1] * bright, t0, len);
                int c1 = beamLight(layer[1] * bright, t1, len);

                for (int k = 0; k < 12; k++) {
                    double a0 = (Math.PI * 2) * k / 12.0;
                    double a1 = (Math.PI * 2) * (k + 1) / 12.0;
                    Vec3 p00 = ring(axis, u, v, len * t0, r0, a0);
                    Vec3 p01 = ring(axis, u, v, len * t0, r0, a1);
                    Vec3 p10 = ring(axis, u, v, len * t1, r1, a0);
                    Vec3 p11 = ring(axis, u, v, len * t1, r1, a1);
                    light(vc, pose, p00, c0);
                    light(vc, pose, p10, c1);
                    light(vc, pose, p11, c1);
                    light(vc, pose, p01, c0);
                    light(vc, pose, p01, c0);
                    light(vc, pose, p11, c1);
                    light(vc, pose, p10, c1);
                    light(vc, pose, p00, c0);
                }
            }
        }

        ps.popPose();
        ps.pushPose();
        ps.translate(-o.x, -o.y, -o.z);
        Pose world = ps.last();
        lightOn.forEachFace(face -> {
            double facing = Math.max(0.0, -face.normal().dot(axis));

            for (Vec3 corner : face.corners()) {
                light(vc, world, corner, (int)(lit(corner, eye, axis, facing) * bright));
            }
        });
        ps.popPose();
    }

    private static int lit(Vec3 corner, Vec3 eye, Vec3 axis, double facing) {
        Vec3 to = corner.subtract(eye);
        double along = to.dot(axis);
        if (along <= 0.0) {
            return 0;
        } else {
            double off = to.subtract(axis.scale(along)).length() / (along * 0.115 * 1.05);
            if (off >= 1.0) {
                return 0;
            } else {
                double edge = 1.0 - off * off;
                return (int)(205.0 * edge * (0.55 + 0.45 * facing) / (1.0 + along / 300.0));
            }
        }
    }

    private static Vec3 ring(Vec3 axis, Vec3 u, Vec3 v, double along, double radius, double a) {
        return axis.scale(along).add(u.scale(Math.cos(a) * radius)).add(v.scale(Math.sin(a) * radius));
    }

    private static int beamLight(double base, double t, double len) {
        double dist = len * t;
        double fade = 1.0 / (1.0 + dist / 130.0);
        if (len >= 240.0) {
            fade *= Math.max(0.0, 1.0 - t * t * t);
        }

        return Math.min(255, (int)(base * fade));
    }

    static void light(VertexConsumer vc, Pose pose, Vec3 p, int c) {
        Vtx.add(vc, pose, (float)p.x, (float)p.y, (float)p.z)
            .setColor((int)(c * 0.92F), (int)(c * 0.96F), c, 255)
            .setUv(0.75F, 0.75F)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(15728880)
            .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static void frame(PoseStack ps, VertexConsumer vc, MeshModel.Part part, Vec3 o, Vec3 at, Vec3 left, Vec3 up, Vec3 fwd, int light, int overlay) {
        ps.pushPose();
        place(ps, o, at, left, up, fwd);
        ps.scale(1.6F, 1.6F, 1.6F);
        part.draw(ps.last(), vc, light, overlay);
        ps.popPose();
    }

    private static void segment(
        PoseStack ps, VertexConsumer vc, MeshModel.Part part, Vec3 o, Vec3 a, Vec3 b, Vec3 hint, float thickness, int light, int overlay
    ) {
        segment(ps, vc, part, o, a, b, hint, thickness, light, overlay, -1);
    }

    private static void segment(
        PoseStack ps, VertexConsumer vc, MeshModel.Part part, Vec3 o, Vec3 a, Vec3 b, Vec3 hint, float thickness, int light, int overlay, int color
    ) {
        if (ViewCone.sees(a, b, 6.0)) {
            Vec3 d = b.subtract(a);
            double len = d.length();
            if (!(len < 1.0E-4)) {
                Vec3 y = d.scale(1.0 / len);
                Vec3 z = perp(hint, y);
                ps.pushPose();
                place(ps, o, a, y.cross(z), y, z);
                float w = thickness * 1.6F;
                if (color != -1 || !LinkBuffers.draw(part, w, (float)(len / 8.25), w, ps.last(), light, overlay)) {
                    ps.scale(w, (float)(len / 8.25), w);
                    part.draw(ps.last(), vc, light, overlay, color);
                }

                ps.popPose();
            }
        }
    }

    static Vec3 perp(Vec3 hint, Vec3 y) {
        Vec3 z = hint.subtract(y.scale(hint.dot(y)));
        if (z.lengthSqr() < 1.0E-6) {
            z = Math.abs(y.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0).subtract(y.scale(y.y)) : new Vec3(1.0, 0.0, 0.0);
        }

        return z.normalize();
    }

    static void placeScaled(PoseStack ps, Vec3 origin, Vec3 at, Vec3 x, Vec3 y, Vec3 z, float sx, float sy, float sz) {
        Pose p = ps.last();
        PLACE4.set(
            (float)x.x * sx,
            (float)x.y * sx,
            (float)x.z * sx,
            0.0F,
            (float)y.x * sy,
            (float)y.y * sy,
            (float)y.z * sy,
            0.0F,
            (float)z.x * sz,
            (float)z.y * sz,
            (float)z.z * sz,
            0.0F,
            (float)(at.x - origin.x),
            (float)(at.y - origin.y),
            (float)(at.z - origin.z),
            1.0F
        );
        p.pose().mul(PLACE4);
        PLACE3.set(
            (float)x.x / sx,
            (float)x.y / sx,
            (float)x.z / sx,
            (float)y.x / sy,
            (float)y.y / sy,
            (float)y.z / sy,
            (float)z.x / sz,
            (float)z.y / sz,
            (float)z.z / sz
        );
        p.normal().mul(PLACE3);
    }

    static void placeAlong(PoseStack ps, Vec3 origin, Vec3 at, double yx, double yy, double yz, Vec3 hint, float sx, float sy, float sz) {
        double k = hint.x * yx + hint.y * yy + hint.z * yz;
        double zx = hint.x - yx * k;
        double zy = hint.y - yy * k;
        double zz = hint.z - yz * k;
        double l2 = zx * zx + zy * zy + zz * zz;
        if (l2 < 1.0E-6) {
            if (Math.abs(yy) < 0.9) {
                zx = -yx * yy;
                zy = 1.0 - yy * yy;
                zz = -yz * yy;
            } else {
                zx = 1.0;
                zy = 0.0;
                zz = 0.0;
            }

            l2 = zx * zx + zy * zy + zz * zz;
        }

        double l = Math.sqrt(l2);
        zx /= l;
        zy /= l;
        zz /= l;
        double xx = yy * zz - yz * zy;
        double xy = yz * zx - yx * zz;
        double xz = yx * zy - yy * zx;
        Pose p = ps.last();
        PLACE4.set(
            (float)xx * sx,
            (float)xy * sx,
            (float)xz * sx,
            0.0F,
            (float)yx * sy,
            (float)yy * sy,
            (float)yz * sy,
            0.0F,
            (float)zx * sz,
            (float)zy * sz,
            (float)zz * sz,
            0.0F,
            (float)(at.x - origin.x),
            (float)(at.y - origin.y),
            (float)(at.z - origin.z),
            1.0F
        );
        p.pose().mul(PLACE4);
        PLACE3.set(
            (float)xx / sx, (float)xy / sx, (float)xz / sx, (float)yx / sy, (float)yy / sy, (float)yz / sy, (float)zx / sz, (float)zy / sz, (float)zz / sz
        );
        p.normal().mul(PLACE3);
    }

    static void place(PoseStack ps, Vec3 origin, Vec3 at, Vec3 x, Vec3 y, Vec3 z) {
        ps.translate(at.x - origin.x, at.y - origin.y, at.z - origin.z);
        Matrix3f m = new Matrix3f((float)x.x, (float)x.y, (float)x.z, (float)y.x, (float)y.y, (float)y.z, (float)z.x, (float)z.y, (float)z.z);
        ps.mulPose(new Quaternionf().setFromNormalized(m));
    }

    public boolean shouldRender(TripodEntity e, Frustum camera, double x, double y, double z) {
        if (!e.shouldRenderAtSqrDistance(e.distanceToSqr(x, y, z))) {
            return false;
        } else {
            TripodRig r = e.rig;
            InView.check(
                e,
                camera,
                e.getBoundingBoxForCulling(),
                e.syncedSpot(),
                30.0,
                r == null ? null : r.lampEye[0],
                r == null ? null : r.lampDir,
                r == null ? 0.0 : r.lampLength[0]
            );
            return true;
        }
    }

    public ResourceLocation getTextureLocation(TripodEntity e) {
        return TEXTURE;
    }
}
