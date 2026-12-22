package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.HeatRay;
import com.dadjo.tripode.net.PilotCommand;
import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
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
    private static PilotLids lids;
    private static String systems = "", controls = "", actions = "", scan = "";
    private static int[] units = new int[0];
    private static Vec3 marked = Vec3.ZERO;
    private static final boolean[] inArc = new boolean[2];

    private PilotHud() {
    }

    static void tick(TripodEntity t) {
        Minecraft mc = Minecraft.getInstance();
        life.clear();
        lifeCount = 0;
        if (mc.level != null && mc.player != null) {
            units = t.units();
            marked = t.markPosition();
            scan = t.markLabel().getString();
            String on = tr("tripode.pilot.on"), off = tr("tripode.pilot.off");
            String shield = t.shieldEnabled() ? on : off;
            if (t.shieldDown()) shield = (t.shieldEnabled() ? "" : off + " ") + tr("tripode.pilot.recover")
                + " " + (t.shieldDownFor() + 19) / 20 + "s";
            systems = tr("key.tripode.lamps") + " " + (t.lampsOn() ? on : off) + "     "
                + tr("key.tripode.shield") + " " + shield
                + (t.heldId() >= 0 ? "     " + tr("tripode.pilot.held") : "");
            var o = mc.options;
            controls = Component.translatable("tripode.pilot.controls", o.keyUp.getTranslatedKeyMessage(),
                o.keyLeft.getTranslatedKeyMessage(), o.keyRight.getTranslatedKeyMessage()).getString();
            StringBuilder help = new StringBuilder();
            for (var key : PilotClient.KEYS) {
                if (!help.isEmpty()) help.append("    ");
                help.append(key.getTranslatedKeyMessage().getString()).append(' ').append(tr(key.getName()));
            }
            actions = help.toString();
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
            for (int arm = 0; arm < 2; arm++) {
                Vec3 sh = HeatRay.shoulder(hull, fwd, left, new Vec3(0, 1, 0), arm);
                inArc[arm] = HeatRay.inFront(sh, fwd, at);
            }
            canFire = inArc[0] || inArc[1];
        }
    }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        TripodEntity t = PilotClient.piloted();
        if (t == null) {
            return;
        }
        HudCanvas.draw(graphics, mc.getWindow(), g -> draw(g, mc, t, delta.getGameTimeDeltaPartialTick(false)));
    }

    private static void draw(HudCanvas g, Minecraft mc, TripodEntity t, float pt) {
        int vw = g.width;
        int vh = g.height;
        float time = PilotClient.linkedFor + pt;
        Font f = mc.font;
        float open = Mth.clamp((time - 30.0F) / 24.0F, 0.0F, 1.0F);
        drawLids(g, mc.getWindow(), open, time);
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
            float look = mc.gameRenderer.getMainCamera().getYRot();
            for (int id : units) {
                if (id == 0) continue;
                Entity unit = t.level().getEntity(id);
                if (unit == null) continue;
                int x = bearingX(unit.position().subtract(t.position()), look, vw);
                g.centerText(f, "#" + id, x, 31, 0.65F, argb(0x72e7cc, a));
            }
            if (!scan.isEmpty()) {
                int x = bearingX(marked.subtract(mc.gameRenderer.getMainCamera().getPosition()), look, vw);
                g.centerText(f, "▼", x, 43, 0.75F, argb(EMBER, a));
                g.centerText(f, scan, vw / 2, 104, 0.8F, argb(BONE, a));
            }
            g.centerText(f, systems, vw / 2, vh - 56, 0.78F, argb(EMBER, a));
            g.centerText(f, actions, vw / 2, vh - 37, 0.68F, argb(BONE, a * 3 / 4));
            g.centerText(f, controls, vw / 2, vh - 22, 0.6F, argb(15916232, a / 2));
        }

        if (t.hurtTime > 0) {
            g.fill(0, 0, vw, vh, argb(14690332, t.hurtTime * 9));
        }
    }

    private static int bearingX(Vec3 delta, float yaw, int width) {
        double angle = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-delta.x, delta.z)) - yaw);
        return width / 2 + (int)(Mth.clamp(angle, -50, 50) * 3.6);
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    static void invalidateLids() {
        lids = null;
    }

    private static void drawLids(HudCanvas g, Window window, float open, float time) {
        if (lids == null || !lids.matches(g.width, g.height, window.getWidth(), window.getHeight(), window.getGuiScale())) {
            lids = new PilotLids(g.width, g.height, window.getWidth(), window.getHeight(), window.getGuiScale());
        }
        lids.draw(g, open);
        int sweep = (int)(time * 6.0F % g.height);
        g.fill(0, sweep, g.width, sweep + 2, argb(16742970, 26));
    }

    private static void wake(HudCanvas g, Font f, int vw, int vh, float time) {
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

            g.centerText(f, tr("tripode.pilot.link"), vw / 2, y + 82, 1.0F, argb(15916232, a));
        }
    }

    private static void script(HudCanvas g, int vw, int vh, int a, float time) {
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

    private static void glyph(HudCanvas g, int x, int y, int seed, int colour) {
        int h = seed * -1640531535;
        int strokes = 2 + (h >>> 3 & 1) + (h >>> 9 & 1);

        for (int s = 0; s < strokes; s++) {
            int k = h >>> s * 7;
            int x0 = 6 * ((k & 3) % 3);
            int y0 = 6 * ((k >>> 2) % 3);
            int x1 = 6 * ((k >>> 4) % 3);
            int y1 = 6 * ((k >>> 6) % 3);
            if (x0 == x1 && y0 == y1) {
                y1 = 12 - y1;
            }

            g.line(x + x0, y + y0, x + x1, y + y1, colour);
        }

        if ((h >>> 20 & 3) == 0) {
            g.fill(x + 5, y + 5, x + 8, y + 8, colour);
        }
    }

    private static void sigil(HudCanvas g, TripodEntity ship, int vw, int vh, int a, float time) {
        int cx = vw / 2;
        int cy = vh / 2;
        boolean canFire = PilotClient.capsule() ? ship.syncedSent() < 3 && ship.syncedRaised() < 0 : PilotHud.canFire;
        int colour = canFire ? argb(16742970, a) : argb(15916232, a / 2);
        int r = canFire ? 16 : 22;
        HudCurve.RING_40.draw(g, cx, cy, r, colour);
        float turn = time * (canFire ? 0.06F : 0.02F);

        for (int k = 0; k < 3; k++) {
            float t = turn + k * (float) (Math.PI * 2) / 3.0F;
            int x0 = cx + (int)(Mth.sin(t) * (r + 4));
            int y0 = cy - (int)(Mth.cos(t) * (r + 4));
            int x1 = cx + (int)(Mth.sin(t) * (r + 18));
            int y1 = cy - (int)(Mth.cos(t) * (r + 18));
            g.line(x0, y0, x1, y1, colour);
            float b = t + 0.25F;
            g.line(x1, y1, cx + (int)(Mth.sin(b) * (r + 13)), cy - (int)(Mth.cos(b) * (r + 13)), colour);
        }

        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, colour);
        if (!canFire && !PilotClient.capsule()) {
            g.centerText(Minecraft.getInstance().font, tr("tripode.pilot.angle"), cx, cy + r + 26, 0.65F, argb(15916232, a / 2));
        }
    }

    private static void weapon(HudCanvas g, Font f, TripodEntity t, int vw, int vh, int a) {
        int cx = vw / 2;
        int y = vh / 2 - 92;
        boolean pod = PilotClient.capsule();
        g.centerText(f, tr(pod ? "tripode.pilot.weapon.pod" : "tripode.pilot.weapon.ray"), cx, y, 0.85F, argb(16742970, a));
        if (!pod) {
            long now = t.level().getGameTime();
            long shared = t.sharedReady() - now;
            if (shared > 0) {
                g.centerText(f, tr("tripode.pilot.shared") + " " + (shared + 19) / 20 + "s",
                    cx, y + 14, 0.65F, argb(15916232, a * 3 / 4));
            }
        }
        if (pod) {
            int out = t.syncedSent();
            String line = t.syncedRaised() >= 0
                ? tr("tripode.pilot.aiming")
                : (out >= 3 ? tr("tripode.pilot.full") : tr("tripode.pilot.crawlers") + "  " + out + " / 3");
            g.centerText(f, line, cx, y + 14, 0.65F, argb(out >= 3 ? 14690332 : 15916232, a * 3 / 4));
        }
    }

    private static void arms(HudCanvas g, Font f, TripodEntity t, int vw, int vh, int a, float time) {
        long now = t.level().getGameTime();

        for (int arm = 0; arm < 2; arm++) {
            double phase = HeatRay.armPhase(now, t.rayStart(arm));
            int side = arm == PilotCommand.LEFT_ARM ? -1 : 1;
            int cx = vw / 2 + side * 150;
            int cy = vh / 2;
            int base = argb(15916232, a / 4);
            HudCurve.ARM.draw(g, cx, cy, 70, base, side, 1.0F);
            String state;
            int colour;
            float fill;
            long remaining = t.rayReady(arm) - now;
            if (phase == 0 && remaining > 0) {
                state = "tripode.pilot.cooling";
                colour = argb(14690332, a * 2 / 3);
                fill = 0;
            } else if (phase == 0 && !inArc[arm]) {
                state = "tripode.pilot.angle";
                colour = argb(14690332, a);
                fill = 0;
            } else if (phase == 0.0) {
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

            HudCurve.ARM.draw(g, cx, cy, 70, colour, side, fill);
            HudCurve.ARM.draw(g, cx, cy, 66, colour, side, fill);
            int tx = cx + side * 18;
            String label = tr(state);
            if (remaining > 0) label += " " + (remaining + 19) / 20 + "s";
            if (side < 0) {
                g.rightText(f, label, tx, cy - 6, 0.7F, colour);
            } else {
                g.text(f, label, tx, cy - 6, 0.7F, colour);
            }
        }
    }

    private static void hull(HudCanvas g, Font f, TripodEntity t, int vw, int vh, int a) {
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

        g.centerText(f, tr("tripode.pilot.hull") + "  " + Math.round(share * 100.0F) + " %", cx, y + 20, 0.7F, argb(colour, a));
    }

    private static void sense(HudCanvas g, Font f, int vw, int vh, int a, float time) {
        int r = 70;
        int cx = 80 + r;
        int cy = vh - 70 - r / 2;
        HudCurve.RING_48.draw(g, cx, cy, r, argb(15916232, a / 4));
        HudCurve.RING_32.draw(g, cx, cy, r / 2, argb(15916232, a / 6));
        float pulse = time % 30.0F / 30.0F;
        HudCurve.RING_40.draw(g, cx, cy, (int)(pulse * r), argb(16742970, (int)(a * (1.0F - pulse) * 0.5F)));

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
                g.line(x, y - 5, x + 5, y, c);
                g.line(x + 5, y, x, y + 5, c);
                g.line(x, y + 5, x - 5, y, c);
                g.line(x - 5, y, x, y - 5, c);
            } else {
                g.fill(x - 2, y - 2, x + 3, y + 3, argb(14690332, a));
            }
        }

        g.text(f, tr("tripode.pilot.life") + "  " + lifeCount, cx - r, cy - r - 16, 0.65F, argb(15916232, a * 3 / 4));
    }

    private static void heading(HudCanvas g, TripodEntity t, int vw, int a) {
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
        int x = cx + (int)(Mth.clamp(off, -50, 50) / 50.0F * half);
        g.line(x - 5, y + 8, x, y + 2, argb(16742970, a));
        g.line(x, y + 2, x + 5, y + 8, argb(16742970, a));
        g.centerText(mc.font, tr("tripode.pilot.bearing") + " " + Math.floorMod(Math.round(body), 360)
            + "°    " + tr("tripode.pilot.sight") + " " + Math.floorMod(Math.round(look), 360) + "°",
            cx, y + 11, 0.6F, argb(16742970, a));
        g.fill(cx, y, cx + 1, y + 6, argb(15916232, a));
    }

    private static int argb(int rgb, int alpha) {
        return Mth.clamp(alpha, 0, 255) << 24 | rgb & 16777215;
    }

    private record Life(float right, float ahead, boolean you) {
    }
}
