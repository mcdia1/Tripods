package com.dadjo.tripode.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class InView {
    private static final Map<Integer, Boolean> seen = new HashMap<>();

    private InView() {
    }

    public static void check(Entity e, Frustum frustum, AABB body, Vec3 spot, double spotR) {
        boolean in = frustum.isVisible(body) || spot != null && spot.lengthSqr() > 1.0 && frustum.isVisible(new AABB(spot, spot).inflate(spotR));
        if (seen.size() > 512) {
            seen.clear();
        }

        seen.put(e.getId(), in);
    }

    public static void check(Entity e, Frustum frustum, AABB body, Vec3 spot, double spotR, Vec3 eye, Vec3 dir, double len) {
        check(e, frustum, body, spot, spotR);
        if (!seen.get(e.getId()) && eye != null && dir != null && !(len <= 0.0)) {
            int n = 8;

            for (int k = 0; k < n; k++) {
                double t0 = len * k / n;
                double t1 = len * (k + 1) / n;
                AABB seg = new AABB(eye.add(dir.scale(t0)), eye.add(dir.scale(t1))).inflate(t1 * 0.115 * 1.3 + 3.0);
                if (frustum.isVisible(seg)) {
                    seen.put(e.getId(), true);
                    return;
                }
            }
        }
    }

    public static boolean of(Entity e) {
        return seen.getOrDefault(e.getId(), true);
    }
}
