package com.dadjo.tripode.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class ViewCone {
    private static Vec3 cam = Vec3.ZERO;
    private static double lx;
    private static double ly = 0.0;
    private static double lz = 1.0;
    private static double half = Math.PI;
    private static boolean on;

    private ViewCone() {
    }

    static void update(Camera camera) {
        on = !Shaders.active();
        if (on) {
            Minecraft mc = Minecraft.getInstance();
            cam = camera.getPosition();
            Vector3f look = camera.getLookVector();
            lx = look.x();
            ly = look.y();
            lz = look.z();
            double fov = Math.toRadians(((Integer)mc.options.fov().get()).intValue()) * 0.5;
            double aspect = (double)mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
            half = Math.min(Math.toRadians(89.0), Math.atan(Math.tan(fov) * Math.sqrt(1.0 + aspect * aspect)) + Math.toRadians(14.0));
        }
    }

    static boolean active() {
        return on;
    }

    static boolean sees(double x, double y, double z, double radius) {
        if (!on) {
            return true;
        } else {
            double dx = x - cam.x;
            double dy = y - cam.y;
            double dz = z - cam.z;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d <= radius + 1.0) {
                return true;
            } else {
                double along = (dx * lx + dy * ly + dz * lz) / d;
                double angle = Math.acos(Math.max(-1.0, Math.min(1.0, along)));
                return angle <= half + Math.asin(Math.min(1.0, radius / d));
            }
        }
    }

    static boolean sees(Vec3 a, Vec3 b, double thick) {
        return !on ? true : sees((a.x + b.x) * 0.5, (a.y + b.y) * 0.5, (a.z + b.z) * 0.5, a.distanceTo(b) * 0.5 + thick);
    }
}
