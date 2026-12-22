package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.entity.ProbeEntity;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public class ProbeRenderer extends EntityRenderer<ProbeEntity> {
    private static final ResourceLocation TEXTURE = TripodRenderer.TEXTURE;
    private static final double WRITHE = 1.6;
    private static final double CALM = 12.0;
    private static final double CALM_TO = 24.0;
    private static final double STEP = 1.4;
    private static final LampBeam BEAM = new LampBeam(20.0F, (float)Math.atan(0.14), 0.0F, 5.0F);

    public ProbeRenderer(Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    public boolean shouldRender(ProbeEntity e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    public void render(ProbeEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!VisionClient.alone()) {
            Vec3 o = e.getPosition(pt);
            Vec3 headAt = o;
            Vec3 root = root(e, pt);
            List<Vec3> trail = e.trail;
            if (e.back()) {
                int at = -1;
                double near = 1.2;

                for (int i = trail.size() - 1; i >= Math.max(0, trail.size() - 30); i--) {
                    double d = trail.get(i).distanceTo(headAt);
                    if (d < near) {
                        near = d;
                        at = i;
                    }
                }

                if (at >= 0) {
                    trail.subList(at, trail.size()).clear();
                }
            } else if (trail.isEmpty() || trail.get(trail.size() - 1).distanceTo(o) > 0.5) {
                trail.add(o);
            }

            double left = 0.0;

            for (int ix = 1; ix < trail.size(); ix++) {
                left += trail.get(ix).distanceTo(trail.get(ix - 1));
            }

            ProbeGun.Live v = ProbeGun.update(e, pt, headAt, left);
            Vec3 z = e.getViewVector(pt);
            List<Vec3> chain = new ArrayList<>();
            chain.add(root);
            Vec3 last = root;

            for (Vec3 p : trail) {
                if (p.distanceTo(last) >= 1.4 && p.distanceTo(headAt) > 1.7) {
                    last = p;
                    chain.add(p);
                }
            }

            chain.add(headAt.subtract(z.scale(1.14)));
            writhe(chain, (e.tickCount + pt) / 20.0, e.getId());
            neck(chain, headAt, z);
            int n = chain.size();
            Vec3[] tail = new Vec3[Math.min(7, n)];

            for (int ix = 0; ix < tail.length; ix++) {
                tail[ix] = chain.get(n - tail.length + ix);
            }

            ProbeGun.place(v, headAt, z, tail);
            chain.set(n - 1, v.frame.at);
            body(ps, buffers, o, chain, v, light);
            ProbeGun.draw(ps, buffers, o, v, light);
            double out = smooth(0.04, 0.4, v.open) * v.arm;
            float hot = (float)v.hot;
            float red = 0.3F + 0.7F * hot;
            float green = 0.62F - 0.46F * hot;
            float blue = 1.0F - 0.9F * hot;
            if (!TripodeConfig.classicLight()) {
                float k = (float)out * (1.5F + 0.8F * hot);
                LambentLamps.spot(e, e.getId() * 8, BEAM, v.lens, z, 1.0, red * k, green * k, blue * k, false);
            }

            if (out > 0.01 && (TripodeConfig.classicLight() || OwnBeams.on())) {
                double[] reach = OwnBeams.reach(e, v.lens, z, 20.0);
                OwnBeams.draw(ps, buffers, o, e, pt, v.lens, z, reach[0], reach[1] > 0.0, 0.14, 0.16, 0.7 + 0.3 * hot, 0.6, false, out, red, green, blue);
            }

            LampFlare.draw(ps, buffers, o, e, v.lens, z, 0.14, 0.8, out, red, green, blue);
            super.render(e, yaw, pt, ps, buffers, light);
        }
    }

    private static void body(PoseStack ps, MultiBufferSource buffers, Vec3 o, List<Vec3> chain, ProbeGun.Live v, int light) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int n = chain.size();
        double[] toHead = new double[n];

        for (int i = n - 2; i >= 0; i--) {
            toHead[i] = toHead[i + 1] + chain.get(i).distanceTo(chain.get(i + 1));
        }

        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = pass == 1
                ? Late.glow(buffers, RenderType.eyes(Nano.GLOW))
                : buffers.getBuffer(RenderType.entityCutoutNoCull(TripodRenderer.ALIEN ? TEXTURE : Nano.TEXTURE));
            Vec3 hint = new Vec3(0.0, 1.0, 0.0);

            for (int i = 0; i + 1 < n; i++) {
                Vec3 a = chain.get(i);
                Vec3 b = chain.get(i + 1);
                Vec3 d = b.subtract(a);
                double len = d.length();
                if (!(len < 0.01)) {
                    Vec3 y = d.scale(1.0 / len);
                    Vec3 z = hint = TripodRenderer.perp(hint, y);
                    if (ViewCone.sees(a, b, 1.2)) {
                        double far = Math.min(a.distanceTo(cam), b.distanceTo(cam));
                        double s = toHead[i];
                        if (pass != 1 || !(far > 140.0)) {
                            double hot = v.hot * smooth(0.0, 6.0, v.found * 34.0 - s);
                            double run = Math.pow(0.5 + 0.5 * Math.sin(s * 0.42 + (hot > 0.5 ? -11.0 : 4.2) * v.time), 7.0);
                            float wide = (float)(0.588 * (1.0 + 0.13 * run) * (0.9 + 0.1 * smooth(0.0, 4.0, s)));
                            ps.pushPose();
                            TripodRenderer.place(ps, o, a, y.cross(z), y, z);
                            ps.scale(wide, (float)(len / 2.2), wide);
                            if (pass == 0) {
                                (far < 26.0 ? ProbeGun.JOINT : (far < 60.0 ? ProbeGun.JOINT.at(1) : ProbeGun.JOINT_FAR))
                                    .drawShaded(ps.last(), vc, light, OverlayTexture.NO_OVERLAY);
                            } else {
                                ProbeGun.JOINT_LIGHT
                                    .draw(
                                        ps.last(),
                                        vc,
                                        15728880,
                                        OverlayTexture.NO_OVERLAY,
                                        Nano.heat(Math.min(1.0, 0.14 + (0.6 + 0.25 * hot) * run), 1.0, 1.0 - hot)
                                    );
                            }

                            ps.popPose();
                        }
                    }
                }
            }
        }
    }

    private static void neck(List<Vec3> chain, Vec3 head, Vec3 look) {
        for (int i = 1; i < chain.size() - 1; i++) {
            Vec3 p = chain.get(i);
            Vec3 to = head.subtract(p);
            double d = to.length();
            if (!(d > 4.0) && !(d < 0.001)) {
                double k = (1.0 - d / 4.0) * Math.max(0.0, 0.5 + 0.5 * to.dot(look) / d);
                chain.set(i, p.lerp(head.subtract(look.scale(d)), k));
            }
        }
    }

    private static double smooth(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }

    private static void writhe(List<Vec3> chain, double time, int seed) {
        int n = chain.size();
        if (n >= 3) {
            double[] fromRoot = new double[n];

            for (int i = 1; i < n; i++) {
                fromRoot[i] = fromRoot[i - 1] + chain.get(i).distanceTo(chain.get(i - 1));
            }

            double total = fromRoot[n - 1];
            double ph = seed * 1.7;
            List<Vec3> moved = new ArrayList<>(chain);

            for (int i = 1; i < n - 1; i++) {
                double s = fromRoot[i];
                double toHead = total - s;
                double amp = 1.6 * smooth(12.0, 24.0, toHead) * smooth(0.0, 10.0, s);
                if (!(amp < 0.001)) {
                    Vec3 t = chain.get(i + 1).subtract(chain.get(i - 1)).normalize();
                    Vec3 u = TripodRenderer.perp(new Vec3(0.0, 1.0, 0.0), t);
                    Vec3 v = t.cross(u);
                    double a = Math.sin(time * 1.6 + s * 0.22 + ph) + 0.4 * Math.sin(time * 2.9 - s * 0.41 + ph * 2.0);
                    double b = Math.cos(time * 1.15 + s * 0.17 + ph * 0.5);
                    moved.set(i, chain.get(i).add(u.scale(a * amp)).add(v.scale(b * amp * 0.6)));
                }
            }

            for (int ix = 1; ix < n - 1; ix++) {
                chain.set(ix, moved.get(ix));
            }
        }
    }

    private static Vec3 root(ProbeEntity e, float pt) {
        if (e.level().getEntity(e.ownerId()) instanceof TripodEntity t) {
            return t.rig != null && t.rig.ready()
                ? t.rig.hull.add(t.rig.up.scale(-16.720000249147414))
                : t.getPosition(pt).add(0.0, 6.4 + t.bodyLift() - 16.720000249147414, 0.0);
        } else {
            return e.getPosition(pt).add(0.0, 30.0, 0.0);
        }
    }

    public ResourceLocation getTextureLocation(ProbeEntity e) {
        return TEXTURE;
    }
}
