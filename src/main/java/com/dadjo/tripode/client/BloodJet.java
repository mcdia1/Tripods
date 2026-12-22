package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class BloodJet {
    private static final ResourceLocation TEXTURE = Ids.of("tripode", "textures/entity/tripode_blood_puff.png");
    private static final double LIFE = 15.0;
    private static final double SIZE0 = 2.5;
    private static final double SIZE1 = 24.0;
    private static final double SPEED = 28.0;
    private static final double RATE = 34.0;
    private static final Map<TripodEntity, BloodJet.State> STATES = new WeakHashMap<>();

    private BloodJet() {
    }

    private static double pressure(double age) {
        if (!(age < 0.0) && !(age > 5.5)) {
            double fade = 1.0 - age / 5.5;
            double burst = age < 0.6 ? 1.0 : 0.0;
            double gusts = Math.pow(0.5 + 0.5 * Math.sin(age * 6.5), 1.5);
            return Math.max(burst, (0.2 + 0.8 * fade) * (0.35 + 0.65 * gusts));
        } else {
            return 0.0;
        }
    }

    public static void draw(TripodEntity e, TripodRig r, PoseStack ps, MultiBufferSource buffers, Vec3 o, float pt) {
        BloodJet.State st = STATES.computeIfAbsent(e, k -> new BloodJet.State());
        double now = ((float)e.level().getGameTime() + pt) / 20.0;
        double dt = st.last < 0.0 ? 0.0 : Math.max(0.0, Math.min(0.1, now - st.last));
        st.last = now;
        int at = e.mistAt();
        double age = at < 0 ? -1.0 : now - at / 20.0;
        RandomSource rnd = e.level().random;
        boolean paused = Minecraft.getInstance().isPaused();
        double p = pressure(age);
        if (p > 0.0 && !paused) {
            st.owed += 34.0 * p * dt;

            while (st.owed >= 1.0) {
                st.owed--;

                for (int side = -1; side <= 1; side += 2) {
                    Vec3 vent = r.hull.add(r.up.scale(23.5)).add(r.fwd.scale(-38.0)).add(r.left.scale(side * 5.0));
                    Vec3 dir = r.fwd
                        .scale(-1.0)
                        .add(r.left.scale(side * 0.35))
                        .add(0.0, -0.35, 0.0)
                        .normalize()
                        .add(rnd.nextGaussian() * 0.3, rnd.nextGaussian() * 0.25, rnd.nextGaussian() * 0.3)
                        .normalize();
                    BloodJet.Puff f = new BloodJet.Puff();
                    f.at = vent.add(dir.scale(rnd.nextDouble() * 1.5));
                    f.vel = dir.scale(28.0 * (0.5 + 0.5 * p) * (0.7 + 0.6 * rnd.nextDouble()));
                    f.born = now - rnd.nextDouble() * dt;
                    f.spin = rnd.nextDouble() * Math.PI * 2.0;
                    f.turn = (rnd.nextDouble() - 0.5) * 1.4;
                    f.size = 0.8 + 0.4 * rnd.nextDouble();
                    st.puffs.add(f);
                }
            }
        }

        if (!st.puffs.isEmpty()) {
            if (!paused) {
                double drag = Math.exp(-1.1 * dt);

                for (BloodJet.Puff f : st.puffs) {
                    double old = Math.min(1.0, (now - f.born) / 15.0 * 2.2);
                    f.vel = f.vel.scale(drag).add(0.0, -3.2 * dt * (1.0 - 0.85 * old), 0.0);
                    f.at = f.at.add(f.vel.scale(dt));
                }

                st.puffs.removeIf(fx -> now - fx.born > 15.0);
                if (p > 0.1 && rnd.nextDouble() < p * 0.6 && !st.puffs.isEmpty()) {
                    BloodJet.Puff f = st.puffs.get(rnd.nextInt(st.puffs.size()));
                    BlockParticleOption blood = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState());
                    e.level().addParticle(blood, true, f.at.x, f.at.y, f.at.z, f.vel.x * 0.05, -0.1, f.vel.z * 0.05);
                }
            }

            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            st.puffs.sort((axx, b) -> Double.compare(b.at.distanceToSqr(cam), axx.at.distanceToSqr(cam)));
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
            Pose pose = ps.last();

            for (BloodJet.Puff f : st.puffs) {
                double life = (now - f.born) / 15.0;
                if (!(life < 0.0)) {
                    double size = f.size * (2.5 + 21.5 * Math.pow(life, 0.55));
                    double alpha = Math.min(1.0, life * 25.0) * Math.pow(1.0 - life, 0.6) * (1.0 - 0.45 * Math.min(1.0, life * 1.6)) * 0.8;
                    Vec3 to = cam.subtract(f.at).normalize();
                    Vec3 x = to.cross(new Vec3(0.0, 1.0, 0.0));
                    if (x.lengthSqr() < 1.0E-4) {
                        x = new Vec3(1.0, 0.0, 0.0);
                    }

                    x = x.normalize();
                    Vec3 y = x.cross(to).normalize();
                    double a = f.spin + f.turn * (now - f.born);
                    Vec3 ax = x.scale(Math.cos(a)).add(y.scale(Math.sin(a))).scale(size / 2.0);
                    Vec3 ay = y.scale(Math.cos(a)).subtract(x.scale(Math.sin(a))).scale(size / 2.0);
                    Vec3 c = f.at.subtract(o);
                    int shade = (int)(255.0 * (1.0 - 0.35 * life));
                    vert(vc, pose, c.subtract(ax).subtract(ay), 0.0F, 1.0F, shade, alpha, to);
                    vert(vc, pose, c.add(ax).subtract(ay), 1.0F, 1.0F, shade, alpha, to);
                    vert(vc, pose, c.add(ax).add(ay), 1.0F, 0.0F, shade, alpha, to);
                    vert(vc, pose, c.subtract(ax).add(ay), 0.0F, 0.0F, shade, alpha, to);
                }
            }
        }
    }

    private static void vert(VertexConsumer vc, Pose pose, Vec3 p, float u, float v, int shade, double alpha, Vec3 n) {
        Vtx.add(vc, pose, (float)p.x, (float)p.y, (float)p.z)
            .setColor(shade, shade, shade, (int)(255.0 * Math.max(0.0, Math.min(1.0, alpha))))
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(15728880)
            .setNormal(pose, (float)n.x, (float)n.y, (float)n.z);
    }

    private static final class Puff {
        Vec3 at;
        Vec3 vel;
        double born;
        double spin;
        double turn;
        double size;
    }

    private static final class State {
        final List<BloodJet.Puff> puffs = new ArrayList<>();
        double last = -1.0;
        double owed;
    }
}
