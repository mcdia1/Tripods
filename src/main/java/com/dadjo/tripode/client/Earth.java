package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class Earth {
    private static final ResourceLocation GLOW = Ids.of("tripode", "textures/entity/tripode_glow.png");
    private static final float U = 0.75F;
    static final double SHED = 3600.0;
    private static final int ROOTS = 46;
    private static final int CLODS = 30;
    private static final int ROOT = -13425126;
    private static final int ROOT_DARK = -14477040;
    private static final int SOIL = -12767970;
    private static final int SOIL_DARK = -13950955;
    private static final Map<Integer, Earth.Load> loads = new HashMap<>();
    private static final Map<Integer, Double> lastShed = new HashMap<>();

    private Earth() {
    }

    static double shed(TripodEntity e, float pt) {
        if (e.deploying()) {
            return 0.0;
        } else {
            double since = e.awakeFor(pt);
            return !(since > 3600.0) && !(since < 0.0) ? since / 3600.0 : -1.0;
        }
    }

    private static Earth.Load load(TripodEntity e) {
        return loads.computeIfAbsent(
            e.getId(),
            id -> {
                RandomSource r = RandomSource.create(id.intValue() * 31L + 7L);
                Earth.Root[] roots = new Earth.Root[46];

                for (int i = 0; i < 46; i++) {
                    double a = r.nextDouble() * Math.PI * 2.0;
                    int where = r.nextInt(3);
                    double rad = where == 0 ? 11.6 + r.nextDouble() : (where == 1 ? 7.2 + r.nextDouble() * 1.2 : 4.2 + r.nextDouble() * 2.2);
                    double y = where == 0 ? -2.4 - r.nextDouble() * 1.5 : (where == 1 ? -7.6 : -10.6);
                    Vec3 at = new Vec3(Math.sin(a) * rad, y, Math.cos(a) * rad - (where == 0 ? 2 : 0));
                    roots[i] = new Earth.Root(
                        at, 2.5 + r.nextDouble() * (where == 2 ? 9 : 6), r.nextDouble() * 10.0, 0.15 + r.nextDouble() * 0.85, 0.12F + r.nextFloat() * 0.22F
                    );
                }

                Earth.Clod[] clods = new Earth.Clod[30];

                for (int i = 0; i < 30; i++) {
                    double a = r.nextDouble() * Math.PI * 2.0;
                    double rad = r.nextDouble() * 8.5;
                    double top = 7.0 - rad * rad * 0.045;
                    Vec3 at = new Vec3(Math.sin(a) * rad, top, Math.cos(a) * rad - 2.0);
                    double s = 0.7 + r.nextDouble() * 1.4;
                    clods[i] = new Earth.Clod(
                        at,
                        new Vec3(s * (0.8 + r.nextDouble() * 0.6), s * 0.55, s * (0.8 + r.nextDouble() * 0.6)),
                        0.05 + r.nextDouble() * 0.9,
                        r.nextDouble() * Math.PI
                    );
                }

                return new Earth.Load(roots, clods);
            }
        );
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 o, TripodRig r, TripodEntity e, int light, float pt) {
        double shed = shed(e, pt);
        if (shed < 0.0) {
            loads.remove(e.getId());
        } else {
            Earth.Load load = load(e);
            double last = lastShed.getOrDefault(e.getId(), shed);
            lastShed.put(e.getId(), shed);
            float s = 1.6F;
            ps.pushPose();
            TripodRenderer.place(ps, o, r.hull, r.left, r.up, r.fwd);
            ps.scale(s, s, s);
            Pose pose = ps.last();
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(GLOW));
            double time = r.time();

            for (Earth.Root root : load.roots) {
                if (shed > root.goes) {
                    if (last <= root.goes) {
                        fall(e, r, root.at, root.length);
                    }
                } else {
                    double len = root.length * (1.0 - 0.5 * Math.max(0.0, (shed - root.goes * 0.6) / (root.goes * 0.4 + 0.001)));
                    Vec3 p = root.at;
                    int segs = 4;

                    for (int k = 0; k < segs; k++) {
                        double f = (k + 1.0) / segs;
                        Vec3 q = root.at
                            .add(Math.sin(time * 0.9 + root.phase + k) * 0.35 * f * f, -len * f, Math.cos(time * 0.7 + root.phase * 1.3 + k) * 0.3 * f * f);
                        strand(vc, pose, light, k % 2 == 0 ? -13425126 : -14477040, p, q, (float)(root.width * (1.0 - 0.18 * k)));
                        p = q;
                    }
                }
            }

            for (Earth.Clod c : load.clods) {
                if (shed > c.goes) {
                    if (last <= c.goes) {
                        fall(e, r, c.at, 0.0);
                    }
                } else {
                    clod(vc, pose, light, c);
                }
            }

            ps.popPose();
        }
    }

    private static void fall(TripodEntity e, TripodRig r, Vec3 local, double length) {
        float s = 1.6F;
        Vec3 w = r.hull.add(r.left.scale(local.x * s)).add(r.up.scale(local.y * s)).add(r.fwd.scale(local.z * s));
        Level level = e.level();

        for (int i = 0; i < 10; i++) {
            level.addAlwaysVisibleParticle(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
                true,
                w.x + (level.random.nextDouble() - 0.5) * 2.0,
                w.y - level.random.nextDouble() * length * s * 0.5,
                w.z + (level.random.nextDouble() - 0.5) * 2.0,
                0.0,
                -0.2,
                0.0
            );
        }
    }

    private static void strand(VertexConsumer vc, Pose pose, int light, int color, Vec3 a, Vec3 b, float w) {
        Vec3 d = b.subtract(a).normalize();
        Vec3 x = d.cross(new Vec3(0.0, 0.0, 1.0));
        if (x.lengthSqr() < 1.0E-4) {
            x = new Vec3(1.0, 0.0, 0.0);
        }

        x = x.normalize().scale(w);
        Vec3 z = d.cross(x).normalize().scale(w);
        quad(vc, pose, light, color, a.subtract(x), b.subtract(x), b.add(x), a.add(x));
        quad(vc, pose, light, color, a.subtract(z), b.subtract(z), b.add(z), a.add(z));
    }

    private static void clod(VertexConsumer vc, Pose pose, int light, Earth.Clod c) {
        double cs = Math.cos(c.turn);
        double sn = Math.sin(c.turn);
        Vec3[] k = new Vec3[8];

        for (int i = 0; i < 8; i++) {
            double x = ((i & 1) == 0 ? -1 : 1) * c.size.x / 2.0;
            double y = ((i & 2) == 0 ? -0.2 : 1.0) * c.size.y;
            double z = ((i & 4) == 0 ? -1 : 1) * c.size.z / 2.0;
            k[i] = c.at.add(x * cs - z * sn, y, x * sn + z * cs);
        }

        quad(vc, pose, light, -12767970, k[2], k[3], k[7], k[6]);
        quad(vc, pose, light, -13950955, k[0], k[1], k[3], k[2]);
        quad(vc, pose, light, -13950955, k[4], k[6], k[7], k[5]);
        quad(vc, pose, light, -13950955, k[0], k[2], k[6], k[4]);
        quad(vc, pose, light, -13950955, k[1], k[5], k[7], k[3]);
    }

    private static void quad(VertexConsumer vc, Pose pose, int light, int color, Vec3... v) {
        for (Vec3 p : v) {
            Vtx.add(vc, pose, (float)p.x, (float)p.y, (float)p.z)
                .setColor(color)
                .setUv(0.75F, 0.75F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
        }
    }

    private record Clod(Vec3 at, Vec3 size, double goes, double turn) {
    }

    private record Load(Earth.Root[] roots, Earth.Clod[] clods) {
    }

    private record Root(Vec3 at, double length, double phase, double goes, float width) {
    }
}
