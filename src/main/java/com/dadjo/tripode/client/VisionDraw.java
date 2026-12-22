package com.dadjo.tripode.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

final class VisionDraw {
    static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);

    private VisionDraw() {
    }

    static void put(VertexConsumer vc, Pose pose, Vec3 p, Vec3 n, float u, float v, int argb, int light) {
        Vtx.put(vc, pose, (float)p.x, (float)p.y, (float)p.z, argb, u, v, OverlayTexture.NO_OVERLAY, light, (float)n.x, (float)n.y, (float)n.z);
    }

    static void quad(VertexConsumer vc, Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 n, int argb, int light) {
        put(vc, pose, a, n, 0.0F, 0.0F, argb, light);
        put(vc, pose, b, n, 1.0F, 0.0F, argb, light);
        put(vc, pose, c, n, 1.0F, 1.0F, argb, light);
        put(vc, pose, d, n, 0.0F, 1.0F, argb, light);
    }

    static Vec3 across(Vec3 d) {
        Vec3 a = Math.abs(d.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0).cross(d) : UP.cross(d);
        return a.normalize();
    }

    static void tube(VertexConsumer vc, Pose pose, Vec3[] pts, double[] r, int sides, int argb, int light, float vScale) {
        int n = pts.length;
        Vec3[][] ring = new Vec3[n][sides + 1];
        Vec3[][] nor = new Vec3[n][sides + 1];
        Vec3 a = null;

        for (int i = 0; i < n; i++) {
            Vec3 dir = pts[Math.min(i + 1, n - 1)].subtract(pts[Math.max(i - 1, 0)]);
            dir = dir.lengthSqr() < 1.0E-9 ? UP : dir.normalize();
            if (a == null) {
                a = across(dir);
            } else {
                a = a.subtract(dir.scale(a.dot(dir)));
                a = a.lengthSqr() < 1.0E-6 ? across(dir) : a.normalize();
            }

            Vec3 b = dir.cross(a);

            for (int k = 0; k <= sides; k++) {
                double ang = (Math.PI * 2) * k / sides;
                Vec3 nn = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
                nor[i][k] = nn;
                ring[i][k] = pts[i].add(nn.scale(r[i]));
            }
        }

        for (int i = 0; i + 1 < n; i++) {
            for (int k = 0; k < sides; k++) {
                float u0 = (float)k / sides;
                float u1 = (float)(k + 1) / sides;
                float v0 = i * vScale;
                float v1 = (i + 1) * vScale;
                put(vc, pose, ring[i][k], nor[i][k], u0, v0, argb, light);
                put(vc, pose, ring[i + 1][k], nor[i + 1][k], u0, v1, argb, light);
                put(vc, pose, ring[i + 1][k + 1], nor[i + 1][k + 1], u1, v1, argb, light);
                put(vc, pose, ring[i][k + 1], nor[i][k + 1], u1, v0, argb, light);
            }
        }
    }

    static void ellipsoid(VertexConsumer vc, Pose pose, Vec3 c, Vec3 ax, Vec3 ay, Vec3 az, int lat, int lon, int argb, int light) {
        Vec3 nx = ax.normalize();
        Vec3 ny = ay.normalize();
        Vec3 nz = az.normalize();

        for (int i = 0; i < lat; i++) {
            double t0 = (-Math.PI / 2) + Math.PI * i / lat;
            double t1 = (-Math.PI / 2) + Math.PI * (i + 1) / lat;

            for (int j = 0; j < lon; j++) {
                double p0 = (Math.PI * 2) * j / lon;
                double p1 = (Math.PI * 2) * (j + 1) / lon;
                double[][] corners = new double[][]{{t0, p0}, {t1, p0}, {t1, p1}, {t0, p1}};

                for (double[] q : corners) {
                    double x = Math.cos(q[0]) * Math.sin(q[1]);
                    double y = Math.sin(q[0]);
                    double z = Math.cos(q[0]) * Math.cos(q[1]);
                    Vec3 p = c.add(ax.scale(x)).add(ay.scale(y)).add(az.scale(z));
                    Vec3 n = nx.scale(x).add(ny.scale(y)).add(nz.scale(z));
                    put(vc, pose, p, n, (float)(q[1] / (Math.PI * 2)), (float)(q[0] / Math.PI + 0.5), argb, light);
                }
            }
        }
    }

    static void box(VertexConsumer vc, Pose pose, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        Vec3 a = new Vec3(x0, y0, z0);
        Vec3 b = new Vec3(x1, y0, z0);
        Vec3 c = new Vec3(x1, y1, z0);
        Vec3 d = new Vec3(x0, y1, z0);
        Vec3 e = new Vec3(x0, y0, z1);
        Vec3 f = new Vec3(x1, y0, z1);
        Vec3 g = new Vec3(x1, y1, z1);
        Vec3 h = new Vec3(x0, y1, z1);
        quad(vc, pose, a, b, c, d, new Vec3(0.0, 0.0, -1.0), argb, light);
        quad(vc, pose, f, e, h, g, new Vec3(0.0, 0.0, 1.0), argb, light);
        quad(vc, pose, e, a, d, h, new Vec3(-1.0, 0.0, 0.0), argb, light);
        quad(vc, pose, b, f, g, c, new Vec3(1.0, 0.0, 0.0), argb, light);
        quad(vc, pose, d, c, g, h, new Vec3(0.0, 1.0, 0.0), argb, light);
        quad(vc, pose, e, f, b, a, new Vec3(0.0, -1.0, 0.0), argb, light);
    }

    static int argb(double a, int r, int g, int b) {
        int al = (int)Math.max(0.0, Math.min(255.0, a * 255.0));
        return al << 24 | r << 16 | g << 8 | b;
    }
}
