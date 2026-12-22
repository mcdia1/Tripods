package com.dadjo.tripode.client;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class FarView {
    private FarView() {
    }

    static boolean visible(Frustum frustum, Vec3 cam, double s, AABB body, Vec3 spot, double spotR) {
        if (frustum == null) {
            return true;
        } else {
            return frustum.isVisible(shrink(body, cam, s))
                ? true
                : spot != null && spot.lengthSqr() > 1.0 && frustum.isVisible(shrink(new AABB(spot, spot).inflate(spotR), cam, s));
        }
    }

    private static AABB shrink(AABB b, Vec3 cam, double s) {
        return new AABB(
            cam.x + (b.minX - cam.x) * s,
            cam.y + (b.minY - cam.y) * s,
            cam.z + (b.minZ - cam.z) * s,
            cam.x + (b.maxX - cam.x) * s,
            cam.y + (b.maxY - cam.y) * s,
            cam.z + (b.maxZ - cam.z) * s
        );
    }
}
