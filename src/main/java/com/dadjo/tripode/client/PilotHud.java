package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.HeatRay;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class PilotHud {
    private static final int BLOOD = 14690332;
    private static final int EMBER = 16742970;
    private static final int BONE = 15916232;
    private static final int DARK = 655875;
    private static final List<PilotHud.Life> life = new ArrayList<>();
    private static final double SENSE = 64.0;
    private static int lifeCount;
    private static boolean canFire;
    public static String debug = "";

    private PilotHud() {
    }

    static void tick(TripodEntity t) {
        Minecraft mc = Minecraft.getInstance();
        life.clear();
        lifeCount = 0;
        if (mc.level != null && mc.player != null) {
            double r = Math.toRadians(t.getYRot());
            Vec3 fwd = new Vec3(-Math.sin(r), 0.0, Math.cos(r));
            Vec3 left = new Vec3(fwd.z, 0.0, -fwd.x);
            Vec3 c = t.position();

            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof LivingEntity && !(e instanceof TripodEntity) && e.isAlive() && e != mc.player) {
                    Vec3 to = e.position().subtract(c);
                    double d = Math.hypot(to.x, to.z);
                    boolean you = e == mc.player;
                    if (!(d > 64.0) || you) {
                        if (!you) {
                            lifeCount++;
                        }

                        life.add(new PilotHud.Life((float)(-to.dot(left) / 64.0), (float)(to.dot(fwd) / 64.0), you));
                    }
                }
            }

            Camera camera = mc.gameRenderer.getMainCamera();
            Vec3 from = camera.getPosition();
            Vec3 look = new Vec3(camera.getLookVector());
            BlockHitResult hit = mc.level.clip(new ClipContext(from, from.add(look.scale(260.0)), Block.COLLIDER, Fluid.NONE, mc.player));
            Vec3 at = hit.getType() == Type.MISS ? from.add(look.scale(260.0)) : hit.getLocation();
            Vec3 hull = t.hullCenter().add(0.0, t.bodyLift(), 0.0);
            Vec3 sh = HeatRay.shoulder(hull, fwd, left, new Vec3(0.0, 1.0, 0.0), 0);
            canFire = true;
            debug = String.format(
                Locale.ROOT,
                "hit %s cam %.1f %.1f %.1f at %.1f %.1f %.1f sh %.1f %.1f %.1f fwd %.2f %.2f yaw %.1f",
                hit.getType(),
                from.x,
                from.y,
                from.z,
                at.x,
                at.y,
                at.z,
                sh.x,
                sh.y,
                sh.z,
                fwd.x,
                fwd.z,
                t.getYRot()
            );
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        float pt = delta.getGameTimeDeltaPartialTick(false);
        TripodEntity t = PilotClient.piloted();
        Minecraft mc = Minecraft.getInstance();
        if (t != null && mc.player != null && !mc.options.hideGui) {
            Window w = mc.getWindow();
            float gui = (float)w.getGuiScale();
            float scale = w.getHeight() / 720.0F / gui;
            int vw = Math.round(w.getGuiScaledWidth() / scale);
            int vh = 720;
            g.pose().pushPose();
            g.pose().scale(scale, scale, 1.0F);
            float time = PilotClient.linkedFor + pt;
            Font f = mc.font;
            float open = Mth.clamp((time - 30.0F) / 24.0F, 0.0F, 1.0F);
            lids(g, vw, vh, open, time);
            if (time < 56.0F) {
                wake(g, f, vw, vh, time);
            }

            if (open > 0.0F) {
                int a = (int)(255.0F * open);
                script(g, vw, vh, a, time);
                sigil(g, t, vw, vh, a, time);
                weapon(g, f, t, vw, vh, a);
                arms(g, f, t, vw, vh, a, time);
                hull(g, f, t, vw, vh, a);
                sense(g, f, vw, vh, a, time);
                heading(g, t, vw, a);
                centerText(g, f, tr("tripode.pilot.controls"), vw / 2, vh - 22, 0.6F, argb(15916232, a / 2));
            }

            if (t.hurtTime > 0) {
                g.fill(0, 0, vw, vh, argb(14690332, t.hurtTime * 9));
            }

            g.pose().popPose();
        }
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    private static void lids(GuiGraphics g, int vw, int vh, float open, float time) {
        int cy = vh / 2;
        double gap = Mth.lerp(open, 2.0, vh * 0.47);
        int rim = argb(14690332, 200);
        int lastTop = -1;
        int lastBottom = -1;

        for (int x = 0; x < vw; x += 4) {
            double u = (x - vw / 2.0) / (vw / 2.0);
            double h = gap * Math.sqrt(Math.max(0.0, 1.0 - Math.pow(Math.abs(u), 2.6))) + gap * 0.18;
            int top = (int)(cy - h);
            int bottom = (int)(cy + h);
            g.fill(x, 0, x + 4, Math.max(0, top), argb(655875, 235));
            g.fill(x, Math.min(vh, bottom), x + 4, vh, argb(655875, 235));

            for (int k = 0; k < 6; k++) {
                g.fill(x, top + k, x + 4, top + k + 1, argb(14690332, 120 - k * 20));
                g.fill(x, bottom - k - 1, x + 4, bottom - k, argb(14690332, 120 - k * 20));
            }

            if (lastTop >= 0) {
                line(g, x - 4, lastTop, x, top, rim);
                line(g, x - 4, lastBottom, x, bottom, rim);
            }

            lastTop = top;
            lastBottom = bottom;
        }

        for (int y = 0; y < vh; y += 3) {
            g.fill(0, y, vw, y + 1, 270532608);
        }

        int sweep = (int)(time * 6.0F % vh);
        g.fill(0, sweep, vw, sweep + 2, argb(16742970, 26));
    }

    private static void wake(GuiGraphics g, Font f, int vw, int vh, float time) {
        int a = (int)(255.0F * Mth.clamp((56.0F - time) / 10.0F, 0.0F, 1.0F));
        if (a > 0) {
            int x = vw / 2 - 150;
            int y = vh / 2 - 40;

            for (int row = 0; row < 4; row++) {
                int shown = Math.min(18, (int)Math.max(0.0F, (time - row * 5) * 1.4F));

                for (int i = 0; i < shown; i++) {
                    glyph(g, x + i * 17, y + row * 18, row * 31 + i, argb(16742970, a));
                }
            }

            centerText(g, f, tr("tripode.pilot.link"), vw / 2, y + 82, 1.0F, argb(15916232, a));
        }
    }

    private static void script(GuiGraphics g, int vw, int vh, int a, float time) {
        int scroll = (int)(time * 0.9F);

        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 26 : vw - 40;

            for (int row = 0; row < 22; row++) {
                int y = 120 + row * 22;
                if (y > vh - 140) {
                    break;
                }

                glyph(g, x, y, (row + scroll) * 7 + side * 101, argb(16742970, a * (row % 5 == 0 ? 3 : 1) / 4));
            }
        }
    }

    private static void glyph(GuiGraphics g, int x, int y, int seed, int colour) {
        int h = seed * -1640531535;
        int[] px = new int[]{0, 6, 12};
        int[] py = new int[]{0, 6, 12};
        int strokes = 2 + (h >>> 3 & 1) + (h >>> 9 & 1);

        for (int s = 0; s < strokes; s++) {
            int k = h >>> s * 7;
            int x0 = px[(k & 3) % 3];
            int y0 = py[(k >>> 2) % 3];
            int x1 = px[(k >>> 4) % 3];
            int y1 = py[(k >>> 6) % 3];
            if (x0 == x1 && y0 == y1) {
                y1 = 12 - y1;
            }

            line(g, x + x0, y + y0, x + x1, y + y1, colour);
        }

        if ((h >>> 20 & 3) == 0) {
            g.fill(x + 5, y + 5, x + 8, y + 8, colour);
        }
    }

    private static void sigil(GuiGraphics g, TripodEntity ship, int vw, int vh, int a, float time) {
        int cx = vw / 2;
        int cy = vh / 2;
        boolean canFire = PilotClient.capsule() ? ship.syncedSent() < 3 && ship.syncedRaised() < 0 : PilotHud.canFire;
        int colour = canFire ? argb(16742970, a) : argb(15916232, a / 2);
        int r = canFire ? 16 : 22;
        ring(g, cx, cy, r, colour, 40);
        float turn = time * (canFire ? 0.06F : 0.02F);

        for (int k = 0; k < 3; k++) {
            float t = turn + k * (float) (Math.PI * 2) / 3.0F;
            int x0 = cx + (int)(Mth.sin(t) * (r + 4));
            int y0 = cy - (int)(Mth.cos(t) * (r + 4));
            int x1 = cx + (int)(Mth.sin(t) * (r + 18));
            int y1 = cy - (int)(Mth.cos(t) * (r + 18));
            line(g, x0, y0, x1, y1, colour);
            float b = t + 0.25F;
            line(g, x1, y1, cx + (int)(Mth.sin(b) * (r + 13)), cy - (int)(Mth.cos(b) * (r + 13)), colour);
        }

        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, colour);
        if (!canFire && !PilotClient.capsule()) {
            centerText(g, Minecraft.getInstance().font, tr("tripode.pilot.angle"), cx, cy + r + 26, 0.65F, argb(15916232, a / 2));
        }
    }

    private static void weapon(GuiGraphics g, Font f, TripodEntity t, int vw, int vh, int a) {
        int cx = vw / 2;
        int y = vh / 2 - 92;
        boolean pod = PilotClient.capsule();
        centerText(g, f, tr(pod ? "tripode.pilot.weapon.pod" : "tripode.pilot.weapon.ray"), cx, y, 0.85F, argb(16742970, a));
        if (pod) {
            int out = t.syncedSent();
            String line = t.syncedRaised() >= 0
                ? tr("tripode.pilot.aiming")
                : (out >= 3 ? tr("tripode.pilot.full") : tr("tripode.pilot.crawlers") + "  " + out + " / 3");
            centerText(g, f, line, cx, y + 14, 0.65F, argb(out >= 3 ? 14690332 : 15916232, a * 3 / 4));
        }
    }

    private static void arms(GuiGraphics g, Font f, TripodEntity t, int vw, int vh, int a, float time) {
        long now = t.level().getGameTime();

        for (int arm = 0; arm < 2; arm++) {
            double phase = HeatRay.armPhase(now, t.rayStart(arm));
            int side = arm == 0 ? -1 : 1;
            int cx = vw / 2 + side * 150;
            int cy = vh / 2;
            int base = argb(15916232, a / 4);
            arcSide(g, cx, cy, 70, side, 1.0F, base);
            String state;
            int colour;
            float fill;
            if (phase == 0.0) {
                state = "tripode.pilot.ready";
                colour = argb(16742970, a);
                fill = 1.0F;
            } else if (phase < 1.0) {
                state = "tripode.pilot.charging";
                colour = argb(16742970, a);
                fill = (float)phase;
            } else if (phase < 2.0) {
                state = "tripode.pilot.firing";
                boolean flick = (int)(time * 2.0F) % 2 == 0;
                colour = argb(flick ? 16774368 : 16742970, a);
                fill = 1.0F;
            } else {
                state = "tripode.pilot.cooling";
                colour = argb(14690332, a * 2 / 3);
                fill = (float)(3.0 - phase);
            }

            arcSide(g, cx, cy, 70, side, fill, colour);
            arcSide(g, cx, cy, 66, side, fill, colour);
            int tx = cx + side * 18;
            if (side < 0) {
                rightText(g, f, tr(state), tx, cy - 6, 0.7F, colour);
            } else {
                text(g, f, tr(state), tx, cy - 6, 0.7F, colour);
            }
        }
    }

    private static void hull(GuiGraphics g, Font f, TripodEntity t, int vw, int vh, int a) {
        float share = t.getHealth() / t.getMaxHealth();
        int plates = 24;
        int filled = Mth.ceil(share * plates);
        int cx = vw / 2;
        int y = vh - 92;
        int colour = share < 0.3F ? 14690332 : 16742970;

        for (int i = 0; i < plates; i++) {
            int x = cx - plates * 7 + i * 14;
            int lift = (int)(Math.abs(i - plates / 2.0 + 0.5) * 0.9);
            g.fill(x, y + lift, x + 11, y + lift + 7, i < filled ? argb(colour, a) : argb(15916232, a / 8));
        }

        centerText(g, f, tr("tripode.pilot.hull") + "  " + Math.round(share * 100.0F) + " %", cx, y + 20, 0.7F, argb(colour, a));
    }

    private static void sense(GuiGraphics g, Font f, int vw, int vh, int a, float time) {
        int r = 70;
        int cx = 80 + r;
        int cy = vh - 70 - r / 2;
        ring(g, cx, cy, r, argb(15916232, a / 4), 48);
        ring(g, cx, cy, r / 2, argb(15916232, a / 6), 32);
        float pulse = time % 30.0F / 30.0F;
        ring(g, cx, cy, (int)(pulse * r), argb(16742970, (int)(a * (1.0F - pulse) * 0.5F)), 40);

        for (int k = 0; k < 3; k++) {
            float t = k * (float) (Math.PI * 2) / 3.0F;
            g.fill(
                cx + (int)(Mth.sin(t) * 4.0F) - 1,
                cy - (int)(Mth.cos(t) * 4.0F) - 1,
                cx + (int)(Mth.sin(t) * 4.0F) + 1,
                cy - (int)(Mth.cos(t) * 4.0F) + 1,
                argb(16742970, a)
            );
        }

        for (PilotHud.Life l : life) {
            float d = Mth.sqrt(l.right * l.right + l.ahead * l.ahead);
            float k = d > 1.0F ? 1.0F / d : 1.0F;
            int x = cx + (int)(l.right * k * r);
            int y = cy - (int)(l.ahead * k * r);
            if (l.you) {
                int c = argb(15916232, a);
                line(g, x, y - 5, x + 5, y, c);
                line(g, x + 5, y, x, y + 5, c);
                line(g, x, y + 5, x - 5, y, c);
                line(g, x - 5, y, x, y - 5, c);
            } else {
                g.fill(x - 2, y - 2, x + 3, y + 3, argb(14690332, a));
            }
        }

        text(g, f, tr("tripode.pilot.life") + "  " + lifeCount, cx - r, cy - r - 16, 0.65F, argb(15916232, a * 3 / 4));
    }

    private static void heading(GuiGraphics g, TripodEntity t, int vw, int a) {
        Minecraft mc = Minecraft.getInstance();
        float look = Mth.wrapDegrees(mc.gameRenderer.getMainCamera().getYRot());
        float body = Mth.wrapDegrees(t.getYRot());
        int cx = vw / 2;
        int y = 70;
        int half = 180;

        for (int d = -180; d < 540; d += 10) {
            float off = Mth.wrapDegrees(d - look);
            if (!(Math.abs(off) > 50.0F)) {
                int x = cx + (int)(off / 50.0F * half);
                boolean major = d % 30 == 0;
                g.fill(x, y - (major ? 8 : 4), x + 1, y, argb(15916232, major ? a / 2 : a / 4));
                if (major) {
                    glyph(g, x - 6, y - 24, Math.floorMod(d, 360) / 30 + 500, argb(16742970, a / 2));
                }
            }
        }

        float off = Mth.wrapDegrees(body - look);
        if (Math.abs(off) <= 50.0F) {
            int x = cx + (int)(off / 50.0F * half);
            line(g, x - 5, y + 8, x, y + 2, argb(16742970, a));
            line(g, x, y + 2, x + 5, y + 8, argb(16742970, a));
        }

        g.fill(cx, y, cx + 1, y + 6, argb(15916232, a));
    }

    private static int argb(int rgb, int alpha) {
        return Mth.clamp(alpha, 0, 255) << 24 | rgb & 16777215;
    }

    private static void text(GuiGraphics g, Font f, String s, int x, int y, float size, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(size * 1.5F, size * 1.5F, 1.0F);
        g.drawString(f, s, 0, 0, colour, false);
        g.pose().popPose();
    }

    private static void rightText(GuiGraphics g, Font f, String s, int x, int y, float size, int colour) {
        text(g, f, s, x - (int)(f.width(s) * size * 1.5F), y, size, colour);
    }

    private static void centerText(GuiGraphics g, Font f, String s, int x, int y, float size, int colour) {
        text(g, f, s, x - (int)(f.width(s) * size * 0.75F), y, size, colour);
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int colour) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int steps = Math.max(dx, dy);
        if (steps == 0) {
            g.fill(x0, y0, x0 + 1, y0 + 1, colour);
        } else {
            int lastX = x0;
            int lastY = y0;

            for (int i = 1; i <= steps; i++) {
                int x = x0 + (x1 - x0) * i / steps;
                int y = y0 + (y1 - y0) * i / steps;
                if (i == steps || x != lastX && y != lastY) {
                    g.fill(Math.min(lastX, x), Math.min(lastY, y), Math.max(lastX, x) + 1, Math.max(lastY, y) + 1, colour);
                    lastX = x;
                    lastY = y;
                }
            }
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int colour, int n) {
        if (r > 0) {
            for (int i = 0; i < n; i++) {
                float t0 = i * (float) (Math.PI * 2) / n;
                float t1 = (i + 1) * (float) (Math.PI * 2) / n;
                line(g, cx + (int)(Mth.cos(t0) * r), cy + (int)(Mth.sin(t0) * r), cx + (int)(Mth.cos(t1) * r), cy + (int)(Mth.sin(t1) * r), colour);
            }
        }
    }

    private static void arcSide(GuiGraphics g, int cx, int cy, int r, int side, float share, int colour) {
        int n = 20;
        int upTo = (int)(n * Mth.clamp(share, 0.0F, 1.0F));

        for (int i = 0; i < upTo; i++) {
            float t0 = -0.9F + i * 1.8F / n;
            float t1 = -0.9F + (i + 1) * 1.8F / n;
            line(
                g,
                cx + side * (int)(Mth.cos(t0) * r) - side * r,
                cy - (int)(Mth.sin(t0) * r),
                cx + side * (int)(Mth.cos(t1) * r) - side * r,
                cy - (int)(Mth.sin(t1) * r),
                colour
            );
        }
    }

    private record Life(float right, float ahead, boolean you) {
    }
}
