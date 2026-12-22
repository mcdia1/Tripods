package com.dadjo.tripode.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import org.joml.Vector3f;

final class Vtx {
    private static final Vtx ONE = new Vtx();
    private VertexConsumer vc;
    private static final Vector3f P = new Vector3f();
    private static final Vector3f N = new Vector3f();
    static long written;

    private Vtx() {
    }

    static void put(VertexConsumer vc, Pose pose, float x, float y, float z, int argb, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        written++;
        pose.pose().transformPosition(x, y, z, P);
        pose.normal().transform(nx, ny, nz, N);
        float l = N.lengthSquared();
        if (l > 1.0E-12F && Math.abs(l - 1.0F) > 1.0E-4F) {
            N.mul(1.0F / (float)Math.sqrt(l));
        }

        vc.addVertex(P.x, P.y, P.z, argb, u, v, overlay, light, N.x, N.y, N.z);
    }

    static Vector3f turned(Pose pose, float nx, float ny, float nz, Vector3f out) {
        pose.normal().transform(nx, ny, nz, out);
        float l = out.lengthSquared();
        if (l > 1.0E-12F && Math.abs(l - 1.0F) > 1.0E-4F) {
            out.mul(1.0F / (float)Math.sqrt(l));
        }

        return out;
    }

    static void putTurned(VertexConsumer vc, Pose pose, float x, float y, float z, int argb, float u, float v, int overlay, int light, Vector3f n) {
        written++;
        pose.pose().transformPosition(x, y, z, P);
        vc.addVertex(P.x, P.y, P.z, argb, u, v, overlay, light, n.x, n.y, n.z);
    }

    static Vtx add(VertexConsumer vc, Pose pose, float x, float y, float z) {
        written++;
        ONE.vc = vc.addVertex(pose, x, y, z);
        return ONE;
    }

    Vtx setColor(int argb) {
        this.vc.setColor(argb);
        return this;
    }

    Vtx setColor(int r, int g, int b, int a) {
        this.vc.setColor(r, g, b, a);
        return this;
    }

    Vtx setUv(float u, float v) {
        this.vc.setUv(u, v);
        return this;
    }

    Vtx setOverlay(int overlay) {
        this.vc.setOverlay(overlay);
        return this;
    }

    Vtx setLight(int light) {
        this.vc.setLight(light);
        return this;
    }

    void setNormal(Pose pose, float nx, float ny, float nz) {
        this.vc.setNormal(pose, nx, ny, nz);
    }
}
