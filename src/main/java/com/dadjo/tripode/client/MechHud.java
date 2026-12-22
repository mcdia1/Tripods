package com.dadjo.tripode.client;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.crawler.CrawlerRig;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.mech.MechEntity;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class MechHud {
    private static final int PHOSPHOR = 12448472;
    private static final int RED = 16730680;
    private static final int AMBER = 16761418;
    private static final int STRUT = -939193848;
    private static final int PANEL = -1610348538;
    private static final double TRACKER_RANGE = 48.0;
    private static final double FAR_RANGE = 220.0;
    private static final int PULSE_TICKS = 34;
    private static final String[] BOOT = new String[]{
        "PILOT LINK . . . . . . . . . . OK", "ACTUATORS 6/6 . . . . . . . . OK", "SURFACE GRIP . . . . . . . . . OK", "MOTION TRACKER . . . . . . . . OK"
    };
    private static final List<MechHud.Blip> blips = new ArrayList<>();
    private static int pulse;
    private static double nearest = -1.0;
    private static double tripodAt = -1.0;
    private static float tripodBearing;

    private MechHud() {
    }

    static void tick(MechEntity mech) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Camera camera = mc.gameRenderer.getMainCamera();
            Vec3 ahead = new Vec3(camera.getLookVector());
            Vec3 left = new Vec3(camera.getLeftVector());
            Vec3 c = mech.position();
            blips.clear();
            nearest = -1.0;
            tripodAt = -1.0;

            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof LivingEntity && e != mech && e != mc.player && e.isAlive() && !(e instanceof TripodEntity wreck && wreck.dying())) {
                    Vec3 to = e.position().subtract(c);
                    double dist = to.length();
                    if (e instanceof TripodEntity && dist < 220.0) {
                        tripodAt = dist;
                        tripodBearing = (float)Math.atan2(-to.dot(left), to.dot(ahead));
                    }

                    boolean moving = e instanceof TripodEntity || e.position().distanceToSqr(e.xo, e.yo, e.zo) > 4.0E-4;
                    if (moving && !(dist > 48.0)) {
                        blips.add(
                            new MechHud.Blip(
                                (float)(-to.dot(left) / 48.0), (float)(to.dot(ahead) / 48.0), e instanceof CrawlerEntity || e instanceof TripodEntity
                            )
                        );
                        if (nearest < 0.0 || dist < nearest) {
                            nearest = dist;
                        }
                    }
                }
            }

            int every = nearest < 0.0 ? 34 : Mth.clamp((int)(8.0 + 34.0 * nearest / 48.0), 8, 34);
            if (++pulse >= every) {
                pulse = 0;
                if (nearest >= 0.0) {
                    float pitch = (float)(1.5 - nearest / 48.0 * 0.6);
                    mc.getSoundManager().play(SimpleSoundInstance.forUI((SoundEvent)Tripode.TRACKER.get(), pitch, 0.45F));
                }
            }
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        MechEntity mech = MechClient.piloted();
        Minecraft mc = Minecraft.getInstance();
        if (mech != null && !mc.options.hideGui) {
            Window w = mc.getWindow();
            float gui = (float)w.getGuiScale();
            float scale = w.getHeight() / 720.0F / gui;
            int vw = Math.round(w.getGuiScaledWidth() / scale);
            int vh = 720;
            g.pose().pushPose();
            g.pose().scale(scale, scale, 1.0F);
            float pt = delta.getGameTimeDeltaPartialTick(false);
            float time = mech.pilotedFor + pt;
            float boot = Mth.clamp((time - 44.0F) / 16.0F, 0.0F, 1.0F);
            if (boot < 1.0F) {
                g.fill(0, 0, vw, vh, argb(132099, (int)(245.0F * (1.0F - boot))));
            }

            struts(g, vw, vh, boot);
            scanlines(g, vw, vh);
            if (time < 60.0F) {
                bootScreen(g, mc.font, vw, vh, time);
            }

            if (boot > 0.0F) {
                int a = (int)(255.0F * boot);
                reticle(g, vw, vh, a, time);
                titles(g, mc.font, mech, vw, a, time);
                headingTape(g, mc.font, mech, vw, a, pt);
                horizon(g, mc.font, mech, vw, a, pt);
                integrity(g, mc.font, mech, vh, a, time);
                legs(g, mc.font, mech, vw, vh, a);
                tracker(g, mc.font, vw, vh, a, time);
                alerts(g, mc.font, mech, vw, vh, time);
                text(g, mc.font, "SHIFT: EXIT      SPACE: LEAP", vw / 2 - 62, vh - 15, 0.62F, argb(12448472, a / 2));
            }

            if (mech.hurtTime > 0) {
                int alpha = (int)(mech.hurtTime / 10.0F * 110.0F);
                frame(g, 0, 0, vw, vh, 10, argb(16730680, alpha));
            }

            g.pose().popPose();
        }
    }

    private static void struts(GuiGraphics g, int vw, int vh, float open) {
        int top = (int)Mth.lerp(open, vh / 2.0F, 62.0F);
        int bottom = (int)Mth.lerp(open, vh / 2.0F, 118.0F);
        int bevel = 44;

        for (int i = 0; i < bevel; i++) {
            int inset = bevel - i;
            g.fill(0, top + i, inset * 5, top + i + 1, -939193848);
            g.fill(vw - inset * 5, top + i, vw, top + i + 1, -939193848);
            g.fill(0, vh - bottom - i - 1, inset * 5, vh - bottom - i, -939193848);
            g.fill(vw - inset * 5, vh - bottom - i - 1, vw, vh - bottom - i, -939193848);
        }

        g.fill(0, 0, vw, top, -939193848);
        g.fill(0, vh - bottom, vw, vh, -939193848);
        int line = argb(12448472, 90);
        g.fill(vw / 5, top, vw * 4 / 5, top + 1, line);
        g.fill(vw / 5, vh - bottom - 1, vw * 4 / 5, vh - bottom, line);
        line(g, vw / 5, top, 0, top + bevel * 2, line);
        line(g, vw * 4 / 5, top, vw, top + bevel * 2, line);
        line(g, vw / 5, vh - bottom - 1, 0, vh - bottom - 1 - bevel * 2, line);
        line(g, vw * 4 / 5, vh - bottom - 1, vw, vh - bottom - 1 - bevel * 2, line);
    }

    private static void scanlines(GuiGraphics g, int vw, int vh) {
        for (int y = 0; y < vh; y += 3) {
            g.fill(0, y, vw, y + 1, 234881024);
        }
    }

    private static void bootScreen(GuiGraphics g, Font f, int vw, int vh, float time) {
        int a = (int)(255.0F * Mth.clamp((60.0F - time) / 10.0F, 0.0F, 1.0F));
        if (a > 0) {
            int x = vw / 2 - 118;
            int y = vh / 2 - 44;
            text(g, f, "UNIT M-4", x, y, 1.5F, argb(12448472, a));

            for (int i = 0; i < BOOT.length; i++) {
                float start = 6 + i * 8;
                if (time < start) {
                    break;
                }

                String s = BOOT[i];
                int shown = Math.min(s.length(), (int)((time - start) * 3.5F));
                text(g, f, s.substring(0, shown), x, y + 26 + i * 14, 0.85F, argb(12448472, a));
            }
        }
    }

    private static void reticle(GuiGraphics g, int vw, int vh, int a, float time) {
        int cx = vw / 2;
        int cy = vh / 2 - 12;
        int s = 26;
        int arm = 9;
        int c = argb(12448472, a * 3 / 4);

        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                int x = cx + sx * s;
                int y = cy + sy * s;
                g.fill(Math.min(x, x - sx * arm), y, Math.max(x, x - sx * arm) + 1, y + 1, c);
                g.fill(x, Math.min(y, y - sy * arm), x + 1, Math.max(y, y - sy * arm) + 1, c);
            }
        }

        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, argb(12448472, a));
        int drift = (int)(Math.sin(time * 0.05) * 3.0);
        g.fill(cx - 62 + drift, cy, cx - 44 + drift, cy + 1, argb(12448472, a / 3));
        g.fill(cx + 44 - drift, cy, cx + 62 - drift, cy + 1, argb(12448472, a / 3));
    }

    private static void titles(GuiGraphics g, Font f, MechEntity mech, int vw, int a, float time) {
        text(g, f, "UNIT M-4", 22, 12, 1.25F, argb(12448472, a));
        boolean blink = (int)(time / 12.0F) % 2 == 0;
        text(g, f, (blink ? "● " : "  ") + "PILOT LINK ACTIVE", 22, 31, 0.7F, argb(12448472, a * 3 / 4));
        Direction s = mech.getSurface();
        String surface = s == Direction.UP ? "FLOOR" : (s == Direction.DOWN ? "CEILING" : "WALL");
        double speed = mech.position().distanceTo(new Vec3(mech.xo, mech.yo, mech.zo)) * 20.0;
        rightText(g, f, "SURFACE  " + surface, vw - 22, 12, 1.0F, argb(12448472, a));
        rightText(g, f, String.format(Locale.ROOT, "SPEED  %04.1f m/s", speed), vw - 22, 30, 0.75F, argb(12448472, a * 3 / 4));
    }

    private static void headingTape(GuiGraphics g, Font f, MechEntity mech, int vw, int a, float pt) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float heading = Mth.wrapDegrees(camera.getYRot() + 180.0F);
        int cx = vw / 2;
        int y = 26;
        int half = 150;
        g.fill(cx - half, y + 12, cx + half, y + 13, argb(12448472, a / 2));

        for (int d = -180; d < 540; d += 15) {
            float off = Mth.wrapDegrees(d - heading);
            if (!(Math.abs(off) > 45.0F)) {
                int x = cx + (int)(off / 45.0F * half);
                boolean major = d % 45 == 0;
                g.fill(x, y + (major ? 3 : 8), x + 1, y + 12, argb(12448472, major ? a : a / 2));
                if (major) {
                    centerText(g, f, compass(d), x, y - 7, 0.7F, argb(12448472, a));
                }
            }
        }

        g.fill(cx, y + 13, cx + 1, y + 21, argb(12448472, a));
    }

    private static String compass(int degrees) {
        return switch (Mth.positiveModulo(degrees, 360)) {
            case 0 -> "N";
            case 45 -> "NE";
            case 90 -> "E";
            case 135 -> "SE";
            case 180 -> "S";
            case 225 -> "SW";
            case 270 -> "W";
            case 315 -> "NW";
            default -> "";
        };
    }

    private static void horizon(GuiGraphics g, Font f, MechEntity mech, int vw, int a, float pt) {
        int cx = vw - 66;
        int cy = 118;
        int r = 30;
        g.fill(cx - r - 8, cy - r - 8, cx + r + 9, cy + r + 18, -1610348538);
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Quaternionf inverse = LampFlare.toCamera(Minecraft.getInstance().getEntityRenderDispatcher()).conjugate();
        Vector3f up = inverse.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        float angle = (float)Math.atan2(up.x, up.y);
        circle(g, cx, cy, r, argb(12448472, a / 2));

        for (int i = 0; i < 12; i++) {
            float t = i * (float) (Math.PI * 2) / 12.0F;
            int x0 = cx + (int)(Mth.sin(t) * r);
            int y0 = cy - (int)(Mth.cos(t) * r);
            int x1 = cx + (int)(Mth.sin(t) * (r - 4));
            int y1 = cy - (int)(Mth.cos(t) * (r - 4));
            line(g, x0, y0, x1, y1, argb(12448472, a / 2));
        }

        int dx = (int)(Mth.cos(angle) * (r - 6));
        int dy = (int)(Mth.sin(angle) * (r - 6));
        int shift = (int)(up.z * 18.0F);
        int mx = cx + (int)(Mth.sin(angle) * shift);
        int my = cy - (int)(Mth.cos(angle) * shift);
        line(g, mx - dx, my - dy, mx + dx, my + dy, argb(12448472, a));
        int ux = (int)(Mth.sin(angle) * 7.0F);
        int uy = (int)(-Mth.cos(angle) * 7.0F);
        line(g, mx, my, mx + ux, my + uy, argb(12448472, a));
        centerText(g, f, "ATTITUDE", cx, cy + r + 5, 0.6F, argb(12448472, a * 3 / 4));
    }

    private static void integrity(GuiGraphics g, Font f, MechEntity mech, int vh, int a, float time) {
        int x = 22;
        int y = vh - 92;
        int segments = 20;
        float share = mech.getHealth() / mech.getMaxHealth();
        boolean bad = share < 0.3F;
        int colour = bad ? 16730680 : 12448472;
        text(g, f, "HULL INTEGRITY", x, y, 0.85F, argb(colour, a));
        rightText(g, f, Math.round(share * 100.0F) + " %", x + 200, y - 2, 1.1F, argb(colour, a));
        int filled = Mth.ceil(share * segments);

        for (int i = 0; i < segments; i++) {
            int sx = x + i * 10;
            g.fill(sx, y + 14, sx + 8, y + 30, i < filled ? argb(colour, a) : argb(12448472, a / 6));
        }

        for (int i = 0; i <= 4; i++) {
            g.fill(x + i * 50, y + 32, x + i * 50 + 1, y + 36, argb(12448472, a / 2));
        }
    }

    private static void legs(GuiGraphics g, Font f, MechEntity mech, int vw, int vh, int a) {
        int cx = vw / 2;
        int cy = vh - 62;
        int bw = 13;
        int bh = 32;
        int c = argb(12448472, a);
        frame(g, cx - bw, cy - bh, cx + bw, cy + bh, 1, c);
        g.fill(cx - 8, cy - bh + 6, cx + 8, cy - bh + 8, c);
        CrawlerRig rig = mech.rig;
        int down = 0;

        for (int row = 0; row < 3; row++) {
            for (int side = 0; side < 2; side++) {
                int sx = side == 0 ? -1 : 1;
                int sy = row - 1;
                int hipX = cx + sx * bw;
                int hipY = cy + sy * 18;
                int kneeX = cx + sx * (bw + 22);
                int kneeY = hipY + sy * 4 - 3;
                int footX = cx + sx * (bw + (row == 1 ? 46 : 38));
                int footY = hipY + sy * 14 + 4;
                line(g, hipX, hipY, kneeX, kneeY, c);
                line(g, kneeX, kneeY, footX, footY, c);
                boolean grounded = false;
                if (rig != null) {
                    for (CrawlerRig.Leg l : rig.legs) {
                        if (l.row == row && l.side == sx) {
                            grounded = l.grounded();
                        }
                    }
                }

                if (grounded) {
                    down++;
                    g.fill(footX - 3, footY - 3, footX + 4, footY + 4, c);
                } else {
                    frame(g, footX - 3, footY - 3, footX + 4, footY + 4, 1, c);
                }
            }
        }

        centerText(g, f, "GRIP " + down + "/6", cx, cy + bh + 4, 0.7F, argb(down == 0 ? 16730680 : 12448472, a));
    }

    private static void tracker(GuiGraphics g, Font f, int vw, int vh, int a, float time) {
        int r = 88;
        int cx = vw - 22 - r;
        int cy = vh - 22;
        g.fill(cx - r - 6, cy - r - 8, cx + r + 7, cy + 4, -1610348538);
        int line = argb(12448472, a / 3);

        for (int k = 1; k <= 4; k++) {
            arc(g, cx, cy, r * k / 4, line);
        }

        for (int i = -2; i <= 2; i++) {
            float t = i * (float) Math.PI / 6.0F;
            line(g, cx, cy, cx + (int)(Mth.sin(t) * r), cy - (int)(Mth.cos(t) * r), line);
        }

        float ring = pulse / 34.0F;
        arc(g, cx, cy, (int)(ring * r), argb(12448472, (int)(a * (1.0F - ring) * 0.8F)));

        for (MechHud.Blip b : blips) {
            float d = Mth.sqrt(b.right * b.right + b.ahead * b.ahead);
            if (b.ahead < -0.05F) {
                int x = cx + (int)(Math.signum(b.right) * r * 0.9F);
                g.fill(x - 2, cy - 5, x + 3, cy, argb(12448472, a));
            } else {
                int x = cx + (int)(b.right * r);
                int y = cy - (int)(Math.max(0.0F, b.ahead) * r);
                int size = b.big ? 4 : 3;
                float glow = 1.0F - Math.min(1.0F, Math.abs(d - ring) * 3.0F);
                g.fill(x - size, y - size, x + size + 1, y + size + 1, argb(12448472, (int)(a * (0.45F + 0.55F * glow))));
            }
        }

        g.fill(cx - 1, cy - 2, cx + 2, cy + 1, argb(12448472, a));
        text(g, f, "MOTION TRACKER", cx - r - 2, cy - r - 4, 0.65F, argb(12448472, a * 3 / 4));
        String read = nearest < 0.0 ? "NO CONTACT" : String.format(Locale.ROOT, "CONTACT  %02d m", (int)nearest);
        rightText(g, f, read, cx + r + 2, cy - r - 4, 0.65F, argb(nearest >= 0.0 && nearest < 12.0 ? 16730680 : 12448472, a));
    }

    private static void alerts(GuiGraphics g, Font f, MechEntity mech, int vw, int vh, float time) {
        boolean flash = (int)(time / 8.0F) % 2 == 0;
        if (mech.getHealth() / mech.getMaxHealth() < 0.3F && flash) {
            centerText(g, f, "▲ HULL CRITICAL ▲", vw / 2, 86, 1.2F, argb(16730680, 255));
        }

        if (mech.blockedByNarrow()) {
            centerText(g, f, "OPENING TOO NARROW", vw / 2, vh / 2 + 34, 1.0F, argb(16761418, flash ? 255 : 170));
        }

        if (tripodAt >= 0.0) {
            float deg = tripodBearing * (180.0F / (float)Math.PI);
            String where = Math.abs(deg) < 30.0F ? "AHEAD" : (Math.abs(deg) > 150.0F ? "BEHIND" : (deg > 0.0F ? "RIGHT" : "LEFT"));
            int colour = tripodAt < 90.0 ? 16730680 : 12448472;
            if (tripodAt >= 90.0 || flash) {
                centerText(g, f, String.format(Locale.ROOT, "TRIPOD  %d m  %s", (int)tripodAt, where), vw / 2, 66, 0.9F, argb(colour, 255));
            }
        }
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

    private static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int t, int colour) {
        g.fill(x0, y0, x1, y0 + t, colour);
        g.fill(x0, y1 - t, x1, y1, colour);
        g.fill(x0, y0 + t, x0 + t, y1 - t, colour);
        g.fill(x1 - t, y0 + t, x1, y1 - t, colour);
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

    private static void circle(GuiGraphics g, int cx, int cy, int r, int colour) {
        for (int i = 0; i < 48; i++) {
            float t0 = i * (float) (Math.PI * 2) / 48.0F;
            float t1 = (i + 1) * (float) (Math.PI * 2) / 48.0F;
            line(g, cx + (int)(Mth.cos(t0) * r), cy + (int)(Mth.sin(t0) * r), cx + (int)(Mth.cos(t1) * r), cy + (int)(Mth.sin(t1) * r), colour);
        }
    }

    private static void arc(GuiGraphics g, int cx, int cy, int r, int colour) {
        if (r > 0) {
            for (int i = 0; i < 24; i++) {
                float t0 = (float) (-Math.PI / 2) + i * (float) Math.PI / 24.0F;
                float t1 = (float) (-Math.PI / 2) + (i + 1) * (float) Math.PI / 24.0F;
                line(g, cx + (int)(Mth.sin(t0) * r), cy - (int)(Mth.cos(t0) * r), cx + (int)(Mth.sin(t1) * r), cy - (int)(Mth.cos(t1) * r), colour);
            }
        }
    }

    private record Blip(float right, float ahead, boolean big) {
    }
}
