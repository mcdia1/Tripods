package com.dadjo.tripode.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent.Pre;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class Glare {
    private static double wanted;
    private static double shown;
    private static float r = 1.0F;
    private static float g = 1.0F;
    private static float b = 1.0F;
    private static long lastNanos;

    private Glare() {
    }

    public static double measure(Level level, Vec3 eye, Vec3 axis, Vec3 camera, Vec3 look, Entity source) {
        Vec3 to = camera.subtract(eye);
        double along = to.dot(axis);
        if (along <= 0.0) {
            return 0.0;
        } else {
            double off = to.subtract(axis.scale(along)).length() / (along * 0.115 * 1.25);
            if (off >= 1.0) {
                return 0.0;
            } else if (level.clip(new ClipContext(eye, camera, Block.COLLIDER, Fluid.NONE, source)).getType() == Type.BLOCK) {
                return 0.0;
            } else {
                double inBeam = 1.0 - off * off;
                double facing = Math.max(0.0, look.dot(eye.subtract(camera).normalize()));
                return inBeam * (0.28 + 0.72 * Math.pow(facing, 5.0)) / (1.0 + along / 320.0);
            }
        }
    }

    public static void report(double value, float red, float green, float blue) {
        if (value > wanted) {
            float top = Math.max(red, Math.max(green, blue));
            float white = 0.25F + 0.4F * (float)(Math.min(1.0, value) * Math.min(1.0, value));
            r = white + (1.0F - white) * red / top;
            g = white + (1.0F - white) * green / top;
            b = white + (1.0F - white) * blue / top;
            if (Math.min(red, Math.min(green, blue)) > 0.5F * top) {
                b = 1.0F;
                g = 1.0F;
                r = 1.0F;
            }
        }

        wanted = Math.max(wanted, value);
    }

    public static void report(double value) {
        if (value > wanted) {
            b = 1.0F;
            g = 1.0F;
            r = 1.0F;
        }

        wanted = Math.max(wanted, value);
    }

    private static int wash() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastNanos) / 1.0E9);
        lastNanos = now;
        shown = shown + (wanted - shown) * (1.0 - Math.exp(-(wanted > shown ? 9.0 : 2.2) * dt));
        wanted = 0.0;
        if (shown < 0.01) {
            return 0;
        } else {
            int alpha = (int)(Math.min(0.96, shown * 1.15) * 255.0);
            return alpha << 24 | (int)(244.0F * r) << 16 | (int)(248.0F * g) << 8 | (int)(255.0F * b);
        }
    }

    @SubscribeEvent
    public static void onGui(Pre event) {
        int argb = wash();
        if (argb != 0) {
            GuiGraphics gui = event.getGuiGraphics();
            Minecraft mc = Minecraft.getInstance();
            gui.fill(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), argb);
        }
    }
}
