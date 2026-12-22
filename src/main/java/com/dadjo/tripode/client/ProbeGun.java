package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.ProbeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class ProbeGun {
    static final double SIZE = 0.6;
    static final double MIDDLE = 1.9;
    private static final double HINGE_R = 0.74;
    private static final double HINGE_Z = 0.55;
    private static final double LENS_Z = 1.9;
    private static final double FOCUS_Z = 4.4;
    private static final double TIP_R = -0.42;
    private static final double TIP_Z = 2.85;
    static final int PETALS = 3;
    private static final int STILL = 0;
    private static final int PETAL = 1;
    private static final int RING = 2;
    private static final int IRIS = 3;
    private static final int FEELER = 4;
    private static final int HALO = 5;
    private static final int FIN = 6;
    private static final Nano.Kit KIT = new Nano.Kit();
    private static final Map<ProbeEntity, ProbeGun.Live> ALL;
    static final MeshModel.Part JOINT;
    static final MeshModel.Part JOINT_FAR;
    static final MeshModel.Part JOINT_LIGHT;
    static final double JOINT_LONG = 2.2;

    private ProbeGun() {
    }

    private static double angle(int p) {
        return (Math.PI / 2) + p * Math.PI * 2.0 / 3.0;
    }

    static ProbeGun.Live of(ProbeEntity e) {
        return ALL.get(e);
    }

    static ProbeGun.Live update(ProbeEntity e, float pt, Vec3 at, double left) {
        ProbeGun.Live v = ALL.computeIfAbsent(e, x -> new ProbeGun.Live());
        double now = (e.tickCount + pt) / 20.0;
        double dt = v.last < 0.0 ? 0.0 : Mth.clamp(now - v.last, 0.0, 0.2);
        v.last = now;
        v.time = now + e.getId() * 1.37;
        if (e.tickCount != v.tick) {
            if (v.was != null && v.tick >= 0) {
                v.speed = Mth.lerp(0.4, v.speed, e.position().distanceTo(v.was) / Math.max(1, e.tickCount - v.tick));
            } else {
                v.speed = 1.0;
            }

            v.was = e.position();
            v.tick = e.tickCount;
        }

        double armWas = v.arm;
        v.arm = e.back() ? Math.min(v.arm, Mth.clamp((left - 1.0) / 9.0, 0.0, 1.0)) : Mth.clamp((e.tickCount + pt - 3.0F) / 30.0F, 0.0F, 1.0F);
        Nano.sounds(at, armWas, v.arm, 32.0, 1.35);
        boolean alert = e.alert();
        if (alert && !v.alert && !e.back()) {
            v.kick = 1.0;
            v.found = 0.0;
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                level.playLocalSound(at.x, at.y, at.z, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.HOSTILE, 2.0F, 1.7F, false);
                level.playLocalSound(at.x, at.y, at.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 2.0F, 1.7F, false);
            }
        }

        v.alert = alert;
        v.found += dt;
        v.kick = v.kick * Math.exp(-dt * 3.2);
        boolean flying = v.speed > 0.3;
        double want = !(v.arm < 0.9) && !e.back() ? (alert ? 0.86 : (flying ? 0.02 : (v.speed > 0.04 ? 0.3 : 0.52))) : -0.04;
        v.open = v.open + (want - v.open) * (1.0 - Math.exp(-dt * (alert && !e.back() ? 11.0 : 3.5)));
        v.seek = v.seek + ((!alert && !flying && !e.back() && !(v.arm < 0.9) ? 1 : 0) - v.seek) * (1.0 - Math.exp(-dt * 4.0));
        v.hot = v.hot + ((alert ? 1 : 0) - v.hot) * (1.0 - Math.exp(-dt * (alert ? 18.0 : 1.5)));
        v.grip = v.grip + ((alert && !e.back() ? 1 : 0) - v.grip) * (1.0 - Math.exp(-dt * (e.back() ? 4 : 8)));
        v.spin = v.spin + dt * (0.5 + 1.6 * v.seek + 7.0 * v.grip + 14.0 * v.kick);
        double hunt = 0.55 + 0.3 * Math.sin(v.time * 1.9) * Math.sin(v.time * 0.73 + 1.0);
        v.pupil = v.pupil + (Mth.lerp(v.hot, v.arm < 0.9 ? 0.2 : hunt, 0.12 + 0.05 * Math.sin(v.time * 19.0)) - v.pupil) * (1.0 - Math.exp(-dt * 9.0));
        return v;
    }

    static void place(ProbeGun.Live v, Vec3 at, Vec3 look, Vec3[] chain) {
        Nano.Frame f = v.frame;
        f.size = 0.6;
        f.fwd = look;
        v.up = TripodRenderer.perp(v.up.add(0.0, 0.05 * (1.0 - look.y * look.y), 0.0), look);
        f.up = v.up;
        f.right = f.fwd.cross(f.up);
        f.at = at.subtract(look.scale((1.9 + 0.5 * v.kick) * 0.6));
        chain[chain.length - 1] = f.at;
        f.chain = chain;
        f.last = chain.length - 1;
        v.lens = f.on(2.0);
        v.focus = f.on(4.4);

        for (int p = 0; p < 3; p++) {
            double a = open(v, p);
            double c = Math.cos(a);
            double s = Math.sin(a);
            v.tips[p] = f.on(angle(p), 0.74 + -0.42 * c + 2.85 * s, 0.55 + 2.85 * c - -0.42 * s);
        }
    }

    private static double open(ProbeGun.Live v, int p) {
        double live = Math.min(1.0, v.seek + v.grip);
        double twitch = Math.pow(Math.max(0.0, Math.sin(v.time * 1.1 + p * 2.3) * Math.sin(v.time * 2.7 + p)), 12.0);
        return v.open + live * (0.045 * Math.sin(v.time * 1.7 + p * 2.1) + 0.22 * twitch) + 0.4 * v.kick + 0.02 * v.grip * Math.sin(v.time * 31.0 + p * 2);
    }

    static int tint(ProbeGun.Live v) {
        double k = Nano.smooth((v.hot - 0.4) / 0.2);
        double w = 2.0 * v.hot * (1.0 - v.hot);
        return (int)Mth.lerp(w, Mth.lerp(k, 46.0, 255.0), 255.0) << 16
            | (int)Mth.lerp(w, Mth.lerp(k, 134.0, 28.0), 235.0) << 8
            | (int)Mth.lerp(w, Mth.lerp(k, 255.0, 10.0), 225.0);
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, ProbeGun.Live v, int light) {
        Nano.State s = new Nano.State();
        s.arm = v.arm;
        s.time = v.time;
        s.light = light;
        s.cold = 1.0 - v.hot;
        s.charge = 0.25 * v.seek + 0.7 * v.grip;
        s.flash = v.kick;
        s.coreOn = Math.max(0.35, Nano.smooth(v.arm)) * (0.6 + 0.4 * Math.min(1.0, v.seek + v.grip));
        double[] c = new double[3];
        double[] n = new double[3];
        double[] a = new double[3];

        for (int p = 0; p < 3; p++) {
            a[p] = open(v, p);
            c[p] = Math.cos(a[p]);
            n[p] = Math.sin(a[p]);
        }

        double lift = Nano.smooth(v.grip);
        Nano.draw(
            ps,
            buffers,
            o,
            v.frame,
            KIT,
            (p, m) -> {
                switch (p.kind()) {
                    case 1:
                        int k = p.which();
                        m[2] = 0.74 + p.r() * c[k] + p.z() * n[k];
                        m[1] = 0.55 + p.z() * c[k] - p.r() * n[k];
                        m[3] += a[k];
                        m[0] = angle(k) + (p.ang() - angle(k)) * Math.min(1.0, (0.74 + p.r()) / Math.max(0.2, m[2]));
                        break;
                    case 2:
                        m[0] += (p.which() % 2 == 0 ? 1.0 : -1.4) * v.spin;
                        m[1] += 0.1 * (p.which() + 1) * v.seek + 0.2 * p.which() * v.grip - 0.2 * v.kick;
                        break;
                    case 3:
                        m[0] += 0.9 * v.pupil;
                        m[2] = 0.2 + 0.22 * v.pupil;
                        break;
                    case 4:
                        double out = -0.1 + 0.42 * v.seek + 0.75 * v.grip;
                        double along = p.z() / 2.5;
                        double t = v.time;
                        double sway = (0.22 * Math.sin(t * 2.3 + p.which() * 2.4) + 0.1 * Math.sin(t * 7.1 + p.which())) * v.seek
                            + 0.03 * Math.sin(t * 43.0 + p.which()) * v.grip;
                        double bend = out + sway * along - 0.3 * along * v.seek;
                        m[2] = 0.86 + p.z() * Math.sin(bend);
                        m[1] = 0.1 + p.z() * Math.cos(bend) - 1.1 * (1.0 - Math.min(1.0, v.seek + v.grip));
                        m[0] += 0.28 * along * Math.sin(t * 1.7 + p.which() * 1.9) * v.seek;
                        m[3] += bend;
                        break;
                    case 5:
                        m[0] -= v.spin * 0.6;
                        m[1] += lift * (1.5 + 0.1 * Math.sin(v.time * 3.0)) + 0.6 * v.kick;
                        m[2] += lift * 1.15 + 0.4 * v.kick;
                        break;
                    case 6:
                        m[3] += 0.12 * v.seek + 0.5 * v.grip + 0.3 * v.kick;
                }
            },
            s
        );
    }

    static {
        KIT.swept = 8.0;
        KIT.crawl = 0.5;
        KIT.grains = 70;
        KIT.from = -9.0;
        KIT.to = 3.0;
        KIT.ring(8, 0.0, 0.1, 0.5, 0.42, 0.26, 0.7, 0.0, -1.0, 0.0, 0, 0);
        double[][] bow = new double[][]{{0.02, 0.2, 0.2}, {0.13, 0.75, 0.14}, {0.15, 1.3, -0.05}, {0.05, 1.82, -0.25}, {-0.14, 2.28, -0.45}};

        for (int p = 0; p < 3; p++) {
            for (int j = 0; j < bow.length; j++) {
                KIT.add(angle(p), bow[j][1], bow[j][0] - 0.1, 0.3 - 0.04 * j, 0.16, 0.6, bow[j][2], -1.0, 1, p);
            }
        }

        for (int j = 0; j < 7; j++) {
            double r = 0.56 + 0.025 * j;
            KIT.ring(7, j % 2 * 0.5, -3.1 + 0.46 * j, r, r * 0.98, 0.1, 0.62, 0.14, 0.02 + 0.05 * j, 0.0, 0, j);
        }

        KIT.ring(12, 0.0, 0.12, 0.86, 0.42, 0.22, 0.34, 0.0, 0.4, 0.006, 0, 0);
        KIT.ring(6, 0.5, 0.85, 0.52, 0.3, 0.18, 0.95, -0.06, 0.46, 0.012, 0, 0);

        for (int b = 0; b < 2; b++) {
            KIT.ring(9, 0.0, 1.45 + 0.28 * b, 0.52 - 0.05 * b, 0.3, 0.1, 0.2, 0.0, 0.55 + 0.05 * b, 0.004, 2, b);
        }

        KIT.ring(9, 0.0, 2.0, 0.36, 0.2, 0.05, 0.3, Math.PI / 2, 0.64, 0.005, 3, 0);
        double[] wide = new double[]{0.62, 0.66, 0.58, 0.42, 0.24};
        double[] round = new double[]{0.6, 0.56, 0.5, 0.42, 0.0};

        for (int p = 0; p < 3; p++) {
            for (int j = 0; j < bow.length; j++) {
                double when = 0.58 + 0.06 * j;
                KIT.add(angle(p), bow[j][1], bow[j][0] + 0.05, wide[j], 0.14, 0.64, bow[j][2], when, 1, p);
                if (round[j] > 0.0) {
                    for (int s = -1; s <= 1; s += 2) {
                        KIT.add(angle(p) + s * round[j], bow[j][1] - 0.08, bow[j][0] - 0.02, wide[j] * 0.72, 0.1, 0.56, bow[j][2], when + 0.03, 1, p);
                    }
                }

                if (j < 4) {
                    KIT.add(angle(p), bow[j][1] - 0.05, bow[j][0] + 0.17, 0.08, 0.2 - 0.02 * j, 0.5, bow[j][2], when + 0.05, 1, p);
                }
            }

            KIT.add(angle(p), 2.66, -0.34, 0.11, 0.1, 0.5, -0.5, 0.9, 1, p);
        }

        for (int p = 0; p < 3; p++) {
            for (int j = 0; j < 6; j++) {
                KIT.add(angle(p) + (Math.PI / 3), 0.5 * j, 0.02 * j, 0.11 - 0.013 * j, 0.11 - 0.013 * j, 0.54, 0.04, 0.72 + 0.03 * j, 4, p);
            }
        }

        KIT.ring(12, 0.5, 0.42, 0.95, 0.46, 0.06, 0.15, 0.0, 0.8, 0.006, 5, 0);
        KIT.ring(6, 0.0, 0.42, 1.0, 0.07, 0.1, 0.5, 0.0, 0.9, 0.01, 5, 0);

        for (int p = 0; p < 3; p++) {
            for (int j = 0; j < 2; j++) {
                KIT.add(angle(p), -0.5 - 0.62 * j, 0.88 - 0.08 * j, 0.08, 0.42 - 0.1 * j, 0.74, 0.2, 0.84 + 0.05 * j, 6, j);
            }
        }

        KIT.core = new double[][]{{0.2, 0.36}, {1.2, 0.36}, {1.45, 0.3}, {1.8499999999999999, 0.3}};
        KIT.lens = 0.32;
        ALL = new WeakHashMap<>();
        Nano.Piece j = new Nano.Piece();
        j.ring(3, 0.25, 1.1, 0.34, 0.3, 0.24, 2.3, 0.0);
        j.ring(6, 0.0, 0.62, 0.5, 0.5, 0.12, 1.1, 0.14);
        j.ring(6, 0.0, 2.06, 0.46, 0.46, 0.16, 0.24, 0.0);

        for (int p = 0; p < 3; p++) {
            j.plate(angle(p) + (Math.PI / 6), 0.75, 0.68, 0.09, 0.34, 0.8, -0.45);
        }

        JOINT = TripodRenderer.ALIEN ? j.steel() : j.part();
        Nano.Piece f = new Nano.Piece();
        f.ring(3, 0.25, 1.1, 0.34, 0.5, 0.24, 2.3, 0.0).ring(5, 0.0, 0.62, 0.48, 0.6, 0.14, 1.2, 0.1);
        JOINT_FAR = TripodRenderer.ALIEN ? f.steel() : f.part();
        JOINT_LIGHT = new Nano.Piece().block(0.0, 1.1, 0.0, 0.56, 2.2, 0.56).ring(3, 0.75, 1.55, 0.44, 0.24, 0.08, 0.8, 0.0).part();
        Arrays.fill(JOINT_LIGHT.uv, 0.020833334F);
    }

    static final class Live {
        final Nano.Frame frame = new Nano.Frame();
        Vec3 lens;
        Vec3 focus;
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        final Vec3[] tips = new Vec3[3];
        double arm;
        double open;
        double seek;
        double hot;
        double grip;
        double spin;
        double kick;
        double time;
        double pupil = 0.5;
        double found = 99.0;
        boolean alert;
        private double last = -1.0;
        private Vec3 was;
        private double speed;
        private int tick = -1;
    }
}
