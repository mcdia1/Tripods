package com.dadjo.tripode.client;

/** Integer coordinates on the virtual HUD, shared by live and cached drawing. */
abstract class HudRaster {
    // Manual comparison mode. Read once so the default hot path can be constant-folded.
    static final boolean BATCH_ONLY = Boolean.getBoolean("tripode.hud.batchOnly");

    final int width;
    final int height;

    HudRaster(int width, int height) {
        this.width = width;
        this.height = height;
    }

    abstract void emit(int left, int top, int right, int bottom, int colour);

    final void fill(int left, int top, int right, int bottom, int colour) {
        if (BATCH_ONLY) {
            emit(left, top, right, bottom, colour);
            return;
        }
        if ((colour >>> 24) == 0) {
            return;
        }
        left = Math.max(0, left);
        top = Math.max(0, top);
        right = Math.min(width, right);
        bottom = Math.min(height, bottom);
        if (left < right && top < bottom) {
            emit(left, top, right, bottom, colour);
        }
    }

    // Preserve the original inclusive endpoints, including overlap at each turn.
    final void line(int x0, int y0, int x1, int y1, int colour) {
        if (!BATCH_ONLY && ((colour >>> 24) == 0 || Math.max(x0, x1) < 0 || Math.min(x0, x1) >= width
            || Math.max(y0, y1) < 0 || Math.min(y0, y1) >= height)) {
            return;
        }
        int dx = x1 - x0;
        int dy = y1 - y0;
        if (dx == 0 || dy == 0) {
            fill(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1) + 1, Math.max(y0, y1) + 1, colour);
            return;
        }
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        int lastX = x0;
        int lastY = y0;
        for (int i = 1; i <= steps; i++) {
            int x = x0 + dx * i / steps;
            int y = y0 + dy * i / steps;
            if (i == steps || x != lastX && y != lastY) {
                fill(Math.min(lastX, x), Math.min(lastY, y), Math.max(lastX, x) + 1, Math.max(lastY, y) + 1, colour);
                lastX = x;
                lastY = y;
            }
        }
    }
}
