package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class LambentLamps {
    static final Map<Integer, LambentLamps.Offer> OFFERS = new HashMap<>();
    private static boolean registered;
    static final Map<Integer, LambentLamps.Tube> TUBES = new HashMap<>();
    static final int MAX_TUBES = 2;
    static final double TUBES_FAR = 110.0;
    static final long STALE = 150000000L;
    static int lastOffered;
    static int lastHanded;

    private LambentLamps() {
    }

    public static void register() {
        if (!registered) {
            registered = true;
            if (TripodeConfig.hasLambent()) {
                LambentLink.register();
            }
        }
    }

    static boolean drawingShadows() {
        return TripodeConfig.hasLambent() && LambentLink.drawingShadows();
    }

    static void spot(Entity holder, int key, LampBeam beam, Vec3 glass, Vec3 dir, double shine, float r, float g, float b, boolean handheld) {
        if (!TripodeConfig.classicLight()) {
            offer(
                new LambentLamps.Offer(
                    holder,
                    key,
                    beam,
                    glass,
                    null,
                    dir,
                    null,
                    shine,
                    r,
                    g,
                    b,
                    handheld,
                    handheld && holder == Minecraft.getInstance().player,
                    false,
                    System.nanoTime()
                )
            );
        }
    }

    static void pair(Entity holder, int key, LampBeam beam, Vec3 first, Vec3 last, Vec3 dir, Vec3 up, double shine, float r, float g, float b) {
        if (!TripodeConfig.classicLight()) {
            offer(new LambentLamps.Offer(holder, key, beam, first, last, dir, up, shine, r, g, b, false, false, false, System.nanoTime()));
        }
    }

    static void stand(Entity holder, int key, LampBeam beam, Vec3 first, Vec3 last, Vec3 dir, Vec3 up, double shine, float r, float g, float b) {
        if (!TripodeConfig.classicLight()) {
            offer(new LambentLamps.Offer(holder, key, beam, first, last, dir, up, shine, r, g, b, false, false, true, System.nanoTime()));
        }
    }

    static void tube(Entity holder, int key, Vec3 from, Vec3 to, float reach, float r, float g, float b, double shine) {
        if (!TripodeConfig.classicLight() && !drawingShadows() && !(shine < 0.02)) {
            float k = (float)(shine * 8.0);
            TUBES.put(key, new LambentLamps.Tube(holder, from, to, reach, r * k, g * k, b * k, System.nanoTime()));
        }
    }

    private static void offer(LambentLamps.Offer o) {
        if (!drawingShadows() && !(o.shine <= 0.01)) {
            OFFERS.put(o.key, o);
        }
    }

    record Offer(
        Entity holder,
        int key,
        LampBeam beam,
        Vec3 first,
        Vec3 last,
        Vec3 dir,
        Vec3 up,
        double shine,
        float r,
        float g,
        float b,
        boolean handheld,
        boolean mine,
        boolean noGlare,
        long at
    ) {
    }

    record Tube(Entity holder, Vec3 from, Vec3 to, float reach, float r, float g, float b, long at) {
    }
}
