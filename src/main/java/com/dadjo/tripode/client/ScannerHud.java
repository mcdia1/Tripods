package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.ScannerState;
import com.dadjo.tripode.entity.TripodEntity;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class ScannerHud {
    private static final int INK = 0xffacfff1, WARM = 0xffffc26d, PANEL = 0xb308171f;

    private static String tr(String name) {
        return Component.translatable("tripode.scanner." + name).getString();
    }

    static void status(HudCanvas g, Minecraft mc, TripodEntity t) {
        ScannerState phase = t.scanner.state();
        String text = tr(phase.name().toLowerCase(Locale.ROOT));
        if (phase == ScannerState.RETRACTING) text += String.format(Locale.ROOT, "   %.1f m", t.scanner.length());
        int x = g.width / 2, y = g.height - 105;
        int half = mc.font.width(text) + 18;
        g.fill(x - half, y - 7, x + half, y + 20, PANEL);
        g.centerText(mc.font, text, x, y, 1, WARM);
    }

    static void draw(HudCanvas g, Minecraft mc, TripodEntity t) {
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 at = camera.getPosition();
        Vec3 ray = new Vec3(camera.getLookVector());
        var hit = mc.level.clip(new ClipContext(at, at.add(ray.scale(192)), ClipContext.Block.OUTLINE,
            ClipContext.Fluid.SOURCE_ONLY, mc.player));
        double range = hit.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : hit.getLocation().distanceTo(at);
        // Limit the entity ray to the first opaque surface, without touching the player's crosshair target.
        for (var entity : mc.level.entitiesForRendering()) {
            if (entity == t || entity == mc.player || !entity.isPickable() || entity.isInvisibleTo(mc.player)) continue;
            var point = entity.getBoundingBox().clip(at, hit.getLocation());
            if (point.isPresent()) range = Math.min(range, at.distanceTo(point.get()));
        }
        int w = g.width, h = g.height, x = w / 2, y = h / 2;
        int c = ThermalRenderer.enabled() ? WARM : INK;
        g.fill(20, 20, 158, 53, PANEL);
        g.fill(w - 158, 20, w - 20, 53, PANEL);
        g.fill(20, y - 24, 166, y + 24, PANEL);
        g.fill(w - 124, y - 24, w - 20, y + 24, PANEL);
        g.fill(30, y + 6, 156, y + 9, 0x9970a9bb);
        g.fill(30, y + 6, 30 + (int)(126 * t.scanner.length() / 96), y + 9, c);
        g.fill(x - 63, y + 36, x + 63, y + 58, PANEL);
        g.fill(20, h - 60, w - 20, h - 20, PANEL);
        HudCurve.RING_40.draw(g, x, y, 22, c);
        g.fill(x - 1, y - 1, x + 1, y + 1, c);
        for (int i : new int[]{-1, 1}) {
            g.line(x + i * 16, y, x + i * 30, y, c);
            g.line(x, y + i * 16, x, y + i * 30, c);
        }
        g.text(mc.font, ThermalRenderer.enabled() ? "THERMAL" : "OPTICAL", 31, 31, 1.05f, c);
        g.rightText(mc.font, tr("link"), w - 31, 31, 1, INK);
        g.centerText(mc.font, Double.isFinite(range) ? String.format(Locale.ROOT, "%.1f m", range) : "—", x, y + 41, .9f, c);
        g.text(mc.font, String.format(Locale.ROOT, "%.1f / 96 m", t.scanner.length()), 30, y - 13, .92f, c);
        g.rightText(mc.font, String.format(Locale.ROOT, "%+.1f°", -camera.getXRot()), w - 30, y - 6, 1, c);
        if (t.scanner.boundary()) g.centerText(mc.font, tr("boundary"), x, 76, 1, WARM);
        int bearing = Math.floorMod(Math.round(camera.getYRot()) + 180, 360);
        String keys = PilotClient.KEYS[7].getTranslatedKeyMessage().getString() + " " + tr("switch")
            + "     " + PilotClient.KEYS[6].getTranslatedKeyMessage().getString() + " " + tr("exit");
        g.text(mc.font, String.format(Locale.ROOT, "%03d°   %d×", bearing, PilotClient.zoom), 32, h - 46, 1, c);
        g.rightText(mc.font, keys, w - 32, h - 46, 1, c);
    }
}
