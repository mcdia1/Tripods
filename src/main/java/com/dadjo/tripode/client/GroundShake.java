package com.dadjo.tripode.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class GroundShake {
    private static final double RANGE = 190.0;
    private static float strength;
    private static long lastNanos;
    private static double fade = 3.5;

    private GroundShake() {
    }

    public static void stomp(Vec3 at) {
        impact(at, 2.6);
    }

    public static void impact(Vec3 at, double power) {
        impact(at, power, 190.0, 3.5);
    }

    public static void impact(Vec3 at, double power, double range, double decay) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            double d = mc.player.position().distanceTo(at);
            if (!(d >= range)) {
                double f = 1.0 - d / range;
                float s = (float)(power * f * f);
                if (s > strength) {
                    strength = s;
                    fade = decay;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onCamera(ComputeCameraAngles event) {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastNanos) / 1.0E9);
        lastNanos = now;
        if (!(strength < 0.005F)) {
            strength = strength * (float)Math.exp(-fade * dt);
            double t = now / 1.0E9;
            event.setPitch(event.getPitch() + (float)(Math.sin(t * 47.0) * strength));
            event.setRoll(event.getRoll() + (float)(Math.sin(t * 31.0 + 1.0) * strength * 0.7));
            event.setYaw(event.getYaw() + (float)(Math.sin(t * 39.0 + 2.0) * strength * 0.4));
        }
    }
}
