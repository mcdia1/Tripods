package com.dadjo.tripode.client;

import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.ProbeEntity;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard.ShaderStateShard;
import net.minecraft.client.renderer.RenderStateShard.TransparencyStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.joml.Vector4f;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class ScanLight {
    static ShaderInstance beams;
    static ShaderInstance lines;
    private static final BufferSource OWN = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private static int blocks = -1;
    private static Vec3 lens;
    private static Vec3 chest;
    private static Vec3 dir;
    private static Vec3 side;
    private static Vec3 up;
    private static Vec3 cam;
    private static double dist;
    private static final int RED = 16718858;
    static int tint = 16718858;
    private static float fine = 1.0F;
    private static final int SLICES = 10;
    private static final int ROWS = 9;
    private static final double ROUND = 14.0;
    private static final double ROUND_SMALL = 5.0;
    private static double round = 14.0;
    private static float within;
    private static final double[] NONE = new double[]{0.0, 0.0, 0.0};
    private static final double[] ONE = new double[]{1.0, 1.0, 1.0};
    private static float onBlocks;

    private ScanLight() {
    }

    private static double smooth(double u) {
        u = Mth.clamp(u, 0.0, 1.0);
        return u * u * (3.0 - 2.0 * u);
    }

    private static double bell(double x) {
        return Math.exp(-x * x);
    }

    private static boolean marking() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && lines != null && !VisionClient.alone()) {
            for (Entity x : mc.level.entitiesForRendering()) {
                if (x instanceof TripodEntity e && e.rig != null && !e.dying()) {
                    for (TripodRig.Leg l : e.rig.legs) {
                        if (l.gunRaised() && l.gunArmed > 0.003) {
                            return true;
                        }
                    }

                    for (int i = 0; i < 2; i++) {
                        if (RayGun.built(TripodRenderer.rayPhase(e, i, 0.0F)[3]) > 0.0) {
                            return true;
                        }
                    }
                }
            }

            return false;
        } else {
            return false;
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_CUTOUT_BLOCKS) {
            blocks = marking() ? SpotLights.blocksNow(Minecraft.getInstance().getMainRenderTarget()) : -1;
        } else if (event.getStage() == Stage.AFTER_WEATHER && !Shaders.active()) {
            draw(event, event.getModelViewMatrix(), event.getProjectionMatrix());
        }
    }

    static void draw(RenderLevelStageEvent event, Matrix4f view, Matrix4f projection) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && beams != null && lines != null && !VisionClient.alone()) {
            float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            ScanLight.Frame w = null;
            VertexConsumer vc = null;

            for (Entity x : mc.level.entitiesForRendering()) {
                if (x instanceof ProbeEntity p) {
                    ProbeGun.Live v = ProbeGun.of(p);
                    if (v != null && v.lens != null && !(v.seek + v.grip < 0.02)) {
                        if (w == null) {
                            w = begin(event, mc, view, projection);
                        }

                        vc = OWN.getBuffer(ScanLight.Type.LASER);
                        probe(w, vc, p, v, pt);
                    }
                } else if (x instanceof TripodEntity e && e.rig != null && !e.dying()) {
                    double t = e.scanId() < 0 ? -1.0 : e.scanTime(pt);
                    Entity who = !(t < 8.0) && !(t > 152.0) ? mc.level.getEntity(e.scanId()) : null;
                    ScanGun.Aim gun = who == null ? null : ScanGun.aim(e.rig, t);
                    boolean leg = false;
                    boolean ray = false;

                    for (TripodRig.Leg l : e.rig.legs) {
                        leg |= l.gunRaised() && l.gunArmed > 0.003;
                    }

                    double[][] phase = new double[][]{TripodRenderer.rayPhase(e, 0, pt), TripodRenderer.rayPhase(e, 1, pt)};

                    for (double[] px : phase) {
                        ray |= RayGun.built(px[3]) > 0.0;
                    }

                    ScanGun.Aim[] small = null;

                    for (int k = 0; k < 4; k++) {
                        double s = e.huntTime(k, pt);
                        if (!(s < 1.55) && !(s > 4.35) && mc.level.getEntity(e.huntId(k)) != null) {
                            ScanGun.Aim a = ScanGun.small(e.rig, k);
                            if (a != null && !(mc.gameRenderer.getMainCamera().getPosition().distanceTo(a.lens) > 90.0)) {
                                if (small == null) {
                                    small = new ScanGun.Aim[4];
                                }

                                small[k] = a;
                            }
                        }
                    }

                    if (gun != null || leg || ray || small != null) {
                        if (w == null) {
                            w = begin(event, mc, view, projection);
                        }

                        vc = OWN.getBuffer(ScanLight.Type.LASER);
                        if (gun != null) {
                            draw(w, vc, who, gun, e.rig.scanArm, t, 1.0, 1.0, pt);
                        }

                        if (small != null) {
                            for (int kx = 0; kx < small.length; kx++) {
                                if (small[kx] != null) {
                                    Entity prey = mc.level.getEntity(e.huntId(kx));
                                    fine = 0.35F;
                                    round = 5.0;
                                    within = (float)(small[kx].lens.distanceTo(prey.getPosition(pt)) + prey.getBbHeight() + 1.0);
                                    draw(
                                        w,
                                        vc,
                                        prey,
                                        small[kx],
                                        e.rig.huntGuns[kx].arm,
                                        small(e.huntTime(kx, pt)),
                                        0.35384615384615387,
                                        Mth.clamp(0.25 + 0.5 * prey.getBbWidth(), 0.4, 1.5),
                                        pt
                                    );
                                    fine = 1.0F;
                                    round = 14.0;
                                    within = 0.0F;
                                }
                            }
                        }

                        if (leg) {
                            for (TripodRig.Leg l : e.rig.legs) {
                                GunLight.leg(w, vc, w.pose, e, l);
                            }
                        }

                        if (ray) {
                            for (int i = 0; i < 2; i++) {
                                GunLight.ray(w, vc, w.pose, e, e.rig, i, phase[i]);
                            }
                        }
                    }
                }
            }

            if (w != null) {
                OWN.endBatch();
            }
        }
    }

    private static ScanLight.Frame begin(RenderLevelStageEvent event, Minecraft mc, Matrix4f view, Matrix4f projection) {
        ScanLight.Frame w = new ScanLight.Frame(event, mc, view, projection);
        cam = w.cam;
        mc.renderBuffers().bufferSource().endBatch();
        beams.safeGetUniform("Clock").set((float)w.clock);
        return w;
    }

    private static Vec3 plane(double x, double y) {
        return chest.add(side.scale(x)).add(up.scale(y));
    }

    private static double small(double s) {
        if (s < 1.85) {
            return 46.0 - (1.85 - s) * 20.0;
        } else if (s < 3.15) {
            return Mth.lerp((s - 1.85) / 1.2999999999999998, 46.0, 104.0);
        } else {
            return s < 3.5 ? Mth.lerp((s - 3.15) / 0.3500000000000001, 104.0, 120.0) : 120.0 + (s - 3.5) * 34.0;
        }
    }

    private static void draw(ScanLight.Frame w, VertexConsumer vc, Entity who, ScanGun.Aim gun, double arm, double t, double size, double body, float pt) {
        tint = 16718858;
        Camera camera = w.camera;
        Pose pose = w.pose;
        double h = who.getBbHeight();
        double clock = w.clock;
        Vec3 base = who.getPosition(pt);
        chest = base.add(0.0, h * 0.55, 0.0);
        lens = gun.lens;
        dir = chest.subtract(lens);
        dist = dir.length();
        if (!(dist < 3.0 * size)) {
            dir = dir.scale(1.0 / dist);
            side = gun.right.subtract(dir.scale(gun.right.dot(dir))).normalize();
            up = side.cross(dir);
            boolean eyes = who == camera.getEntity() && !camera.isDetached();
            double raise = 46.0;
            double end = 104.0;
            double merge = 120.0;
            double fold = 144.0;
            double s = Mth.clamp((t - 46.0) / 58.0, 0.0, 1.0);
            double m = smooth((t - 104.0) / 16.0);
            double out = 1.0 - smooth((t - 144.0 + 6.0) / 9.0);
            double lock = t - 120.0;
            double flash = lock >= 0.0 ? Math.exp(-lock / 5.0) : 0.0;
            double flick = 0.9 + 0.1 * Math.sin(clock * 71.0) * Math.sin(clock * 43.0);
            double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            double feet = -0.55 * h * flat;
            double head = 0.45 * h * flat;
            double low = feet - 0.45 * body;
            double high = head + 0.35 * body;
            double mid = (low + high) / 2.0;
            double amp = (high - low) / 2.0;
            double turns = (Math.PI * 3) * s;
            double gone = lock >= 0.0 ? 0.0 : 1.0 - smooth((t - 120.0 + 4.0) / 4.0);
            double y0 = Mth.lerp(m, mid - amp * Math.cos(turns), 0.0);
            double y1 = Mth.lerp(m, mid + amp * Math.cos(turns), 0.0);
            double x0 = Mth.lerp(m, 1.15 * body * Math.sin(turns), 0.0);
            double p0 = smooth((t - 46.0) / 7.0) * gone * flick;
            double p1 = smooth((t - 46.0 - 12.0) / 7.0) * gone * flick;
            double p2 = smooth((t - 46.0 - 22.0) / 7.0) * gone * flick;
            double wide = 2.7 * body * (1.0 - 0.93 * m);
            double tall = (amp + 0.75 * body) * (1.0 - 0.9 * m);
            double markOn = smooth((t - 104.0 + 22.0) / 10.0) * out;
            double mark = Mth.lerp(smooth((t - 104.0 + 22.0) / 38.0), 3.4, 0.95) * body + 0.5 * body * flash;
            double turn = 0.042 * Math.min(0.0, lock);
            double ringR = Math.max(0.0, lock) * 0.62 * body;
            double ringOn = lock >= 0.0 ? Math.exp(-lock / 7.0) * Math.min(1.0, lock * 2.0) : 0.0;
            double rise = Math.sin(turns) >= 0.0 ? 1.0 : -1.0;
            lines(
                w,
                0.06,
                base,
                feet,
                head,
                h,
                new double[]{y0, y1, x0},
                new double[]{p0, p1, p2},
                new double[]{rise, -rise, Math.cos(turns) >= 0.0 ? 1.0 : -1.0},
                wide,
                tall,
                mark,
                turn,
                markOn * (0.6 + 0.4 * m + flash),
                flash * 0.9 + 0.12 * (lock >= 0.0 ? out : 0.0),
                ringR,
                ringOn * 1.3,
                0.1 * Math.max(p0, lock >= 0.0 ? out : 0.0) + 0.45 * flash
            );
            double air = eyes ? 0.42 : 1.0;
            sheet(vc, pose, gun.prongs[1], true, y0, wide, p0, air);
            sheet(vc, pose, gun.prongs[2], true, y1, wide, p1, air);
            sheet(vc, pose, gun.prongs[0], false, x0, tall, p2, air);
            tunnel(vc, pose, mark, turn, markOn * (1.0 - smooth(lock / 5.0)) * 0.8);
            Vec3 q = cam.subtract(lens);
            double z = q.dot(dir);
            double over = 0.0;
            if (z > 2.0 * size) {
                double ay = q.dot(up) * dist / z;
                double ax = q.dot(side) * dist / z;
                double thin = 0.16;
                if (Math.abs(ax) < wide + 0.3) {
                    over += p0 * bell((ay - y0) / thin) + p1 * bell((ay - y1) / thin);
                }

                if (Math.abs(ay) < tall + 0.3) {
                    over += p2 * bell((ax - x0) / thin);
                }
            }

            double ready = smooth((arm - 0.85) / 0.15) * out;
            double far = size * (1.0 + cam.distanceTo(lens) / 60.0);

            for (int k = 0; k < 3; k++) {
                double p = k == 0 ? p2 : (k == 1 ? p0 : p1);
                glow(vc, pose, camera, gun.prongs[k], (0.5 + 0.5 * p + 0.6 * m) * far * 0.8, ready * (0.35 + 0.5 * p + 0.5 * m * out), false);
            }

            glow(
                vc,
                pose,
                camera,
                lens,
                (1.5 + 0.9 * m + 2.6 * Math.min(1.5, over) + 4.0 * flash) * far,
                ready * Math.min(1.0, 0.5 + 0.35 * m + over + flash),
                true
            );
            double one = smooth((t - 120.0 + 7.0) / 7.0) * out;
            if (one > 0.01) {
                for (int k = 0; k < 3; k++) {
                    beam(vc, pose, gun.prongs[k], gun.focus, 0.28 * size, one, false);
                }

                beam(vc, pose, lens, gun.focus, 0.3 * size, one * 0.8, false);
                glow(vc, pose, camera, gun.focus, (1.3 + 0.25 * Math.sin(clock * 50.0) + 3.5 * flash) * far, one, true);
            }

            if (lock >= 0.0 && out > 0.01) {
                double reach = Math.min(1.0, (lock + 0.4) / 1.6);
                Vec3 to = gun.focus.lerp(chest, reach);
                beam(vc, pose, gun.focus, to, (0.62 + 1.1 * flash + 0.06 * Math.sin(clock * 60.0)) * size, out, false);
                if (!eyes) {
                    glow(vc, pose, camera, to, size * (0.9 + 2.6 * flash) * Math.max(1.0, cam.distanceTo(to) / 45.0), out * 0.9, flash > 0.15);
                }
            }
        }
    }

    private static void probe(ScanLight.Frame w, VertexConsumer vc, ProbeEntity e, ProbeGun.Live v, float pt) {
        Pose pose = w.pose;
        double hot = v.grip;
        double clock = v.time;
        double seek = v.seek;
        tint = ProbeGun.tint(v);
        lens = v.lens;
        dir = v.frame.fwd;
        Entity who = null;
        if (hot > 0.05 && !e.back()) {
            double best = 20.0;

            for (AbstractClientPlayer p : w.mc.level.players()) {
                Vec3 to = middle(p, pt).subtract(lens);
                double d = to.length();
                if (!p.isSpectator() && !(d > best) && !(d < 0.5) && !(to.dot(dir) < 0.8 * d)) {
                    best = d;
                    who = p;
                }
            }
        }

        if (who != null) {
            dir = dir.lerp(middle(who, pt).subtract(lens).normalize(), smooth(hot)).normalize();
        }

        side = Math.abs(dir.y) < 0.95 ? dir.cross(new Vec3(0.0, 1.0, 0.0)).normalize() : v.frame.right.subtract(dir.scale(v.frame.right.dot(dir))).normalize();
        up = side.cross(dir);
        double deep = 0.0;
        double mid = 0.0;

        for (int k = 0; k < 5; k++) {
            double a = k == 1 ? -0.4 : (k == 2 ? 0.4 : 0.0);
            double b = k == 3 ? -0.35 : (k == 4 ? 0.35 : 0.0);
            double d = OwnBeams.reach(e, lens, dir.add(side.scale(a)).add(up.scale(b)).normalize(), 18.0)[0];
            if (k == 0) {
                mid = d;
            }

            deep = Math.max(deep, d);
        }

        dist = who != null ? Math.max(1.5, lens.distanceTo(middle(who, pt))) : Mth.clamp(mid, 2.0, 14.0);
        chest = lens.add(dir.scale(dist));
        boolean eyes = who != null && who == w.camera.getEntity() && !w.camera.isDetached();
        double ta = clock * 1.5;
        double tb = clock * 0.95 + 1.0;
        double y0 = 0.36 * dist * Math.sin(ta);
        double x0 = 0.5 * dist * Math.sin(tb);
        double wide = 0.62 * dist;
        double tall = 0.42 * dist;
        double flick = 0.9 + 0.1 * Math.sin(clock * 71.0) * Math.sin(clock * 43.0);
        double p0 = 0.75 * seek * flick;
        double p1 = 0.5 * seek * flick;
        double since = v.found;
        double mark = Mth.lerp(smooth(since / 0.7), 3.0, 0.8) + 0.06 * Math.sin(clock * 9.0);
        double on = smooth(hot) * (who == null ? 0.4 : 1.0);
        double ring = hot > 0.02 ? Math.exp(-since * 2.2) : 0.0;
        within = (float)(deep + 0.6);
        lines(
            w,
            0.07,
            chest,
            1000.0,
            -1000.0,
            0.0,
            new double[]{y0, 0.0, x0},
            new double[]{p0, 0.0, p1},
            new double[]{Math.cos(ta) >= 0.0 ? 1.0 : -1.0, 1.0, Math.cos(tb) >= 0.0 ? 1.0 : -1.0},
            wide,
            tall,
            mark,
            clock * 0.35,
            on,
            0.5 * v.kick,
            since * 9.0,
            1.1 * ring,
            0.16 * seek + 0.14 * hot + 0.4 * v.kick
        );
        within = 0.0F;
        double air = eyes ? 0.4 : 0.8;
        sheet(vc, pose, lens, true, y0, wide, p0, air);
        sheet(vc, pose, lens, false, x0, tall, p1, air);
        Camera camera = w.camera;
        double far = 1.0 + cam.distanceTo(lens) / 40.0;
        double lit = Math.min(1.0, seek + hot);

        for (Vec3 tip : v.tips) {
            glow(vc, pose, camera, tip, (0.22 + 0.2 * hot) * far, lit * (0.35 + 0.35 * hot), false);
            if (on > 0.01) {
                beam(vc, pose, tip, v.focus, 0.09, on * (0.7 + 0.3 * Math.sin(clock * 61.0 + tip.x)), false);
            }
        }

        glow(vc, pose, camera, lens, (0.55 + 0.35 * hot + 1.6 * v.kick) * far, lit * (0.45 + 0.25 * hot + v.kick), hot > 0.5 || v.kick > 0.1);
        if (on > 0.01) {
            glow(vc, pose, camera, v.focus, (0.4 + 0.06 * Math.sin(clock * 50.0) + 1.1 * v.kick) * far, on * 0.8, false);
            if (who != null) {
                beam(vc, pose, v.focus, v.focus.lerp(chest, Math.min(1.0, since / 0.15)), 0.12 + 0.3 * v.kick, on * (eyes ? 0.5 : 0.9), false);
            }

            for (int k = 0; k < 3; k++) {
                ring(vc, pose, lens.add(dir.scale(0.4 + since * (5 + 2 * k))), dir, 0.5 + since * (3.0 - 0.6 * k), ring * 0.8);
            }
        }
    }

    private static Vec3 middle(Entity who, float pt) {
        return who.getPosition(pt).add(0.0, who.getBbHeight() * 0.6, 0.0);
    }

    private static int lit(double a) {
        return (int)(255.0 * Mth.clamp(a, 0.0, 1.0)) << 24 | tint;
    }

    private static void v(VertexConsumer vc, Pose pose, Vec3 p, double u, double v, double a) {
        Ash.vertex(vc, pose, p.subtract(cam), (float)u, (float)v, lit(a));
    }

    private static void sheet(VertexConsumer vc, Pose pose, Vec3 from, boolean level, double at, double half, double power, double air) {
        if (!(power < 0.01)) {
            Vec3 a = level ? plane(-half, at) : plane(at, -half);
            Vec3 b = level ? plane(half, at) : plane(at, half);
            Vec3 n = a.subtract(from).cross(b.subtract(from));
            Vec3 see = from.lerp(a.lerp(b, 0.5), 0.6).subtract(cam);
            double edge = n.lengthSqr() < 1.0E-9 ? 1.0 : Math.abs(n.normalize().dot(see.normalize()));
            double boost = Mth.clamp(0.4 / Math.max(0.05, edge), 0.75, 2.2);

            for (int j = 0; j < 9; j++) {
                double l0 = 1.3 * j / 9.0;
                double l1 = 1.3 * (j + 1) / 9.0;
                double c0 = strength(l0) * power * air * boost;
                double c1 = strength(l1) * power * air * boost;

                for (int i = 0; i < 10; i++) {
                    double u0 = i / 10.0;
                    double u1 = (i + 1) / 10.0;
                    Vec3 e0 = a.lerp(b, u0).subtract(from);
                    Vec3 e1 = a.lerp(b, u1).subtract(from);
                    v(vc, pose, from.add(e0.scale(l0)), 8.0 + u0 * 2.0 - 1.0, l0 * dist, c0);
                    v(vc, pose, from.add(e1.scale(l0)), 8.0 + u1 * 2.0 - 1.0, l0 * dist, c0);
                    v(vc, pose, from.add(e1.scale(l1)), 8.0 + u1 * 2.0 - 1.0, l1 * dist, c1);
                    v(vc, pose, from.add(e0.scale(l1)), 8.0 + u0 * 2.0 - 1.0, l1 * dist, c1);
                }
            }

            beam(vc, pose, from, from.lerp(a, 1.3), 0.16 * fine, power * 0.55, true);
            beam(vc, pose, from, from.lerp(b, 1.3), 0.16 * fine, power * 0.55, true);
        }
    }

    private static double strength(double l) {
        return 0.95 / (1.0 + 2.2 * l) * (l <= 1.0 ? 1.0 : Math.max(0.0, 1.0 - (l - 1.0) / 0.3));
    }

    private static void tunnel(VertexConsumer vc, Pose pose, double r, double turn, double power) {
        if (!(power < 0.01)) {
            int n = 48;
            int rows = 5;

            for (int i = 0; i < n; i++) {
                double a0 = (double)i / n;
                double a1 = (double)(i + 1) / n;
                double am = (a0 + a1) / 2.0;
                double f = am * 3.0 + turn;
                if (!(Math.abs(f - Math.floor(f) - 0.5) > 0.35)) {
                    Vec3 e0 = plane(Math.cos(a0 * Math.PI * 2.0) * r, Math.sin(a0 * Math.PI * 2.0) * r).subtract(lens);
                    Vec3 e1 = plane(Math.cos(a1 * Math.PI * 2.0) * r, Math.sin(a1 * Math.PI * 2.0) * r).subtract(lens);
                    double u0 = 8.0 + a0 * 1.8 - 0.9;
                    double u1 = 8.0 + a1 * 1.8 - 0.9;

                    for (int j = 0; j < rows; j++) {
                        double l0 = 1.2 * j / rows;
                        double l1 = 1.2 * (j + 1) / rows;
                        double c0 = strength(l0) * power * 0.6;
                        double c1 = strength(l1) * power * 0.6;
                        v(vc, pose, lens.add(e0.scale(l0)), u0, l0 * dist, c0);
                        v(vc, pose, lens.add(e1.scale(l0)), u1, l0 * dist, c0);
                        v(vc, pose, lens.add(e1.scale(l1)), u1, l1 * dist, c1);
                        v(vc, pose, lens.add(e0.scale(l1)), u0, l1 * dist, c1);
                    }
                }
            }
        }
    }

    static void ray(VertexConsumer vc, Pose pose, Vec3 from, Vec3 to, double half, double power) {
        beam(vc, pose, from, to, half, power, false, 32.0);
    }

    static void ring(VertexConsumer vc, Pose pose, Vec3 at, Vec3 way, double size, double power) {
        if (!(power < 0.01)) {
            Vec3 x = TripodRenderer.perp(VisionDraw.UP, way).scale(size);
            Vec3 y = way.cross(x);
            square(vc, pose, at, x, y, 40.0, power);
        }
    }

    static void beam(VertexConsumer vc, Pose pose, Vec3 from, Vec3 to, double half, double power, boolean fades) {
        beam(vc, pose, from, to, half, power, fades, 0.0);
    }

    private static void beam(VertexConsumer vc, Pose pose, Vec3 from, Vec3 to, double half, double power, boolean fades, double kind) {
        if (!(power < 0.01)) {
            Vec3 d = to.subtract(from);
            double len = d.length();
            if (!(len < 0.01)) {
                Vec3 way = d.scale(1.0 / len);
                int n = len < 8.0 ? 3 : (kind > 0.0 ? 32 : 16);
                Vec3 pa = null;
                Vec3 pb = null;
                double pv = 0.0;
                double pp = 0.0;

                for (int i = 0; i <= n; i++) {
                    Vec3 at = from.add(d.scale((double)i / n));
                    Vec3 see = cam.subtract(at);
                    double near = see.length();
                    Vec3 across = way.cross(see);
                    across = across.lengthSqr() < 1.0E-8 ? side : across.normalize();
                    double w = half * Math.max(1.0, near / 45.0);
                    double p = power * smooth((near - 0.9) / 3.5);
                    if (fades) {
                        p *= Math.min(1.0, (1.0 - (double)i / n) * 4.0);
                    }

                    if (kind > 0.0) {
                        w *= 0.3 + 0.7 * smooth(len * i / n / 9.0);
                    }

                    Vec3 a = at.subtract(across.scale(w));
                    Vec3 b = at.add(across.scale(w));
                    double vv = len * i / n;
                    if (pa != null) {
                        v(vc, pose, pa, kind - 1.0, pv, pp);
                        v(vc, pose, pb, kind + 1.0, pv, pp);
                        v(vc, pose, b, kind + 1.0, vv, p);
                        v(vc, pose, a, kind - 1.0, vv, p);
                    }

                    pa = a;
                    pb = b;
                    pv = vv;
                    pp = p;
                }
            }
        }
    }

    static void glow(VertexConsumer vc, Pose pose, Camera camera, Vec3 at, double size, double power, boolean streak) {
        if (!(power < 0.01) && !(size < 0.01)) {
            Vec3 to = cam.subtract(at);
            double d = to.length();
            if (!(d < 1.0)) {
                Vec3 c = at.add(to.scale(Math.min(0.9, d * 0.3) / d));
                Vec3 l = new Vec3(camera.getLeftVector());
                Vec3 u = new Vec3(camera.getUpVector());
                square(vc, pose, c, l.scale(size), u.scale(size), 16.0, power);
                if (streak) {
                    square(vc, pose, c, l.scale(size * 3.2), u.scale(size * 0.9), 24.0, power * 0.8);
                }
            }
        }
    }

    private static void square(VertexConsumer vc, Pose pose, Vec3 c, Vec3 x, Vec3 y, double kind, double a) {
        v(vc, pose, c.subtract(x).subtract(y), kind - 1.0, -1.0, a);
        v(vc, pose, c.add(x).subtract(y), kind + 1.0, -1.0, a);
        v(vc, pose, c.add(x).add(y), kind + 1.0, 1.0, a);
        v(vc, pose, c.subtract(x).add(y), kind - 1.0, 1.0, a);
    }

    private static void above(Vec3 at) {
        lens = at.add(0.0, 30.0, 0.0);
        chest = at.add(0.0, 0.5, 0.0);
        dir = new Vec3(0.0, -1.0, 0.0);
        side = new Vec3(1.0, 0.0, 0.0);
        up = new Vec3(0.0, 0.0, -1.0);
        dist = 29.5;
    }

    static void mark(ScanLight.Frame w, Vec3 at, double size, double turn, double on, double flash, double haze) {
        above(at);
        onBlocks = flash > 0.01 ? 0.5F : 1.0F;
        lines(w, 0.05, at, 1000.0, -1000.0, 0.0, NONE, NONE, ONE, 1.0, 1.0, size, turn, on, flash, 0.0, 0.0, haze);
        onBlocks = 0.0F;
    }

    static void strike(ScanLight.Frame w, Vec3 at, double u, double on) {
        above(at);
        lines(w, 0.022, at, 1000.0, -1000.0, 0.0, NONE, NONE, ONE, 1.0, 1.0, 2.6, 0.0, 0.0, 0.9 * on, 1.0 + 8.0 * u, 0.8 * on * (1.0 - u), 0.55 * on);
    }

    private static void lines(
        ScanLight.Frame w,
        double spread,
        Vec3 base,
        double feet,
        double head,
        double h,
        double[] at,
        double[] power,
        double[] going,
        double wide,
        double tall,
        double mark,
        double turn,
        double markOn,
        double markFlash,
        double ringR,
        double ringOn,
        double haze
    ) {
        if (!(Math.max(Math.max(power[0], Math.max(power[1], power[2])), Math.max(Math.max(markOn, markFlash), Math.max(ringOn, haze))) < 0.01)) {
            RenderTarget main = w.mc.getMainRenderTarget();
            Matrix4f viewProj = new Matrix4f(w.projection).mul(w.view);
            Vec3 f = base.subtract(cam);
            int[] part = part(viewProj, f, main.width, main.height);
            if (part != null) {
                if (w.depth < 0) {
                    w.depth = SpotLights.depthNow(main);
                }

                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                RenderSystem.setShader(() -> lines);
                lines.setSampler("DepthSampler", w.depth);
                lines.setSampler("BlocksSampler", blocks < 0 ? w.depth : blocks);
                lines.safeGetUniform("OnBlocks").set(onBlocks);
                lines.safeGetUniform("Within").set(within);
                lines.safeGetUniform("InvViewProj").set(new Matrix4f(viewProj).invert());
                lines.safeGetUniform("ScreenSize").set((float)main.width, (float)main.height);
                set("Tip", lens.subtract(cam));
                set("Dir", dir);
                set("Side", side);
                set("Up", up);
                set("Foot", f);
                set("Grain", new Vec3(Mth.positiveModulo(cam.x, 64.0), Mth.positiveModulo(cam.y, 64.0), Mth.positiveModulo(cam.z, 64.0)));
                lines.safeGetUniform("Body").set((float)dist, 0.3F, (float)feet, (float)head);
                lines.safeGetUniform("Lines").set((float)at[0], (float)at[1], (float)at[2]);
                lines.safeGetUniform("Power").set((float)power[0], (float)power[1], (float)power[2]);
                lines.safeGetUniform("Going").set((float)going[0], (float)going[1], (float)going[2]);
                lines.safeGetUniform("Fan").set((float)wide, (float)tall);
                lines.safeGetUniform("Mark").set((float)mark, (float)turn, (float)markOn, (float)markFlash);
                lines.safeGetUniform("Wave").set((float)ringR, (float)ringOn, (float)haze, (float)h);
                lines.safeGetUniform("Tint").set((tint >> 16 & 0xFF) / 255.0F, (tint >> 8 & 0xFF) / 255.0F * 0.8F, (tint & 0xFF) / 255.0F);
                lines.safeGetUniform("Spread").set((float)spread);
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE);
                RenderSystem.enableScissor(part[0], part[1], part[2], part[3]);
                SpotLights.screen();
                RenderSystem.disableScissor();
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.enableCull();
                RenderSystem.depthMask(true);
                RenderSystem.enableDepthTest();
            }
        }
    }

    private static void set(String name, Vec3 v) {
        lines.safeGetUniform(name).set((float)v.x, (float)v.y, (float)v.z);
    }

    private static int[] part(Matrix4f viewProj, Vec3 f, int w, int h) {
        double x0 = 1.0;
        double x1 = -1.0;
        double y0 = 1.0;
        double y1 = -1.0;
        boolean behind = false;
        boolean any = false;

        for (int i = 0; i < 8; i++) {
            Vector4f c = new Vector4f(
                    (float)(f.x + ((i & 1) == 0 ? -round : round)),
                    (float)(f.y + ((i & 2) == 0 ? -round : round)),
                    (float)(f.z + ((i & 4) == 0 ? -round : round)),
                    1.0F
                )
                .mul(viewProj);
            if (c.w < 0.05F) {
                behind = true;
            } else {
                any = true;
                x0 = Math.min(x0, (double)(c.x / c.w));
                x1 = Math.max(x1, (double)(c.x / c.w));
                y0 = Math.min(y0, (double)(c.y / c.w));
                y1 = Math.max(y1, (double)(c.y / c.w));
            }
        }

        if (!any) {
            return null;
        } else if (behind) {
            return new int[]{0, 0, w, h};
        } else {
            x0 = Math.max(-1.0, x0);
            x1 = Math.min(1.0, x1);
            y0 = Math.max(-1.0, y0);
            y1 = Math.min(1.0, y1);
            if (!(x1 <= x0) && !(y1 <= y0)) {
                int l = (int)((x0 * 0.5 + 0.5) * w);
                int b = (int)((y0 * 0.5 + 0.5) * h);
                return new int[]{l, b, Math.max(1, (int)Math.ceil((x1 * 0.5 + 0.5) * w) - l), Math.max(1, (int)Math.ceil((y1 * 0.5 + 0.5) * h) - b)};
            } else {
                return null;
            }
        }
    }

    static final class Frame {
        final Matrix4f view;
        final Matrix4f projection;
        final Minecraft mc;
        final Camera camera;
        final Vec3 cam;
        final double clock = System.nanoTime() / 1.0E9 % 1000.0;
        final Pose pose;
        int depth = -1;

        Frame(RenderLevelStageEvent event, Minecraft mc, Matrix4f view, Matrix4f projection) {
            this.view = view;
            this.projection = projection;
            this.mc = mc;
            this.camera = event.getCamera();
            this.cam = this.camera.getPosition();
            PoseStack left = new PoseStack();
            Matrix4f there = new Matrix4f(RenderSystem.getModelViewMatrix()).invert();
            left.mulPose(there.mul(view));
            this.pose = left.last();
        }
    }

    private static final class Type extends RenderType {
        static final RenderType LASER = create(
            "tripode_laser",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            Mode.QUADS,
            65536,
            false,
            false,
            CompositeState.builder()
                .setShaderState(new ShaderStateShard(() -> ScanLight.beams))
                .setTransparencyState(new TransparencyStateShard("tripode_laser", () -> {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE);
                }, () -> {
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                }))
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false)
        );

        private Type(String name, VertexFormat format, Mode mode, int size, boolean crumbling, boolean sort, Runnable on, Runnable off) {
            super(name, format, mode, size, crumbling, sort, on, off);
        }
    }
}
