package com.dadjo.tripode.client;

import java.util.Arrays;

/**
 * Offscreen layer-order comparison against the original mask. No animated sweep or game classes.
 */
public class LidsCheck {
    static class Pixels extends HudRaster {
        long[] buffer;
        int draws;

        Pixels(int width, int height) {
            super(width, height);
            buffer = new long[width * height];
        }

        void emit(int left, int top, int right, int bottom, int color) {
            draws++;
            for (int y = Math.max(0, top); y < Math.min(height, bottom); y++)
                for (int x = Math.max(0, left); x < Math.min(width, right); x++) {
                    int i = y * width + x;
                    buffer[i] = buffer[i] * 1000000007L + color;
                }
        }

        void clear() {
            Arrays.fill(buffer, 0);
            draws = 0;
        }
    }

    static int argb(int rgb, int alpha) {
        return (alpha << 24) | rgb;
    }

    private static void lids(Pixels g, int vw, int vh, float open, float time) {
        int cy = vh / 2;
        double gap = 2.0 + open * (vh * 0.47 - 2.0);
        int rim = argb(14690332, 200);
        int lastTop = -1;
        int lastBottom = -1;

        for (int x = 0; x < vw; x += 4) {
            double u = (x - vw / 2.0) / (vw / 2.0);
            double h =
                    gap * Math.sqrt(Math.max(0.0, 1.0 - Math.pow(Math.abs(u), 2.6))) + gap * 0.18;
            int top = (int) (cy - h);
            int bottom = (int) (cy + h);
            g.emit(x, 0, x + 4, Math.max(0, top), argb(655875, 235));
            g.emit(x, Math.min(vh, bottom), x + 4, vh, argb(655875, 235));

            for (int k = 0; k < 6; k++) {
                g.emit(x, top + k, x + 4, top + k + 1, argb(14690332, 120 - k * 20));
                g.emit(x, bottom - k - 1, x + 4, bottom - k, argb(14690332, 120 - k * 20));
            }

            if (lastTop >= 0) {
                line(g, x - 4, lastTop, x, top, rim);
                line(g, x - 4, lastBottom, x, bottom, rim);
            }

            lastTop = top;
            lastBottom = bottom;
        }

        for (int y = 0; y < vh; y += 3) {
            g.emit(0, y, vw, y + 1, 270532608);
        }
    }

    private static void line(Pixels g, int x0, int y0, int x1, int y1, int colour) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int steps = Math.max(dx, dy);
        if (steps == 0) {
            g.emit(x0, y0, x0 + 1, y0 + 1, colour);
        } else {
            int lastX = x0;
            int lastY = y0;

            for (int i = 1; i <= steps; i++) {
                int x = x0 + (x1 - x0) * i / steps;
                int y = y0 + (y1 - y0) * i / steps;
                if (i == steps || x != lastX && y != lastY) {
                    g.emit(
                            Math.min(lastX, x),
                            Math.min(lastY, y),
                            Math.max(lastX, x) + 1,
                            Math.max(lastY, y) + 1,
                            colour);
                    lastX = x;
                    lastY = y;
                }
            }
        }
    }

    public static void main(String[] args) {
        int n = 0;
        for (int w : new int[] {1, 319, 720, 959, 1280, 1281, 1720, 2560}) {
            Pixels old = new Pixels(w, 720), now = new Pixels(w, 720);
            PilotLids lids = new PilotLids(w, 720, w, 720, 1);
            if (!lids.matches(w, 720, w, 720, 1)
                    || lids.matches(w, 720, w + 1, 720, 1)
                    || lids.matches(w, 720, w, 720, 2)
                    || lids.matches(w + 1, 720, w, 720, 1)
                    || lids.matches(w, 720, w, 721, 1)) throw new AssertionError("key");
            for (float open :
                    new float[] {0f, 1 / 24f, .125f, .42f, .5f, .8f, .9f, .99f, 1f, 1f, .22f, 1f}) {
                old.clear();
                now.clear();
                lids(old, w, 720, open, 0);
                lids.draw(now, open);
                if (!Arrays.equals(old.buffer, now.buffer))
                    throw new AssertionError(
                            w
                                    + " at "
                                    + open
                                    + " mismatch index "
                                    + Arrays.mismatch(old.buffer, now.buffer));
                if (w == 1280 && open == 1f && n % 12 == 8)
                    System.out.println(
                            "1280, open, no sweep: "
                                    + old.draws
                                    + " -> "
                                    + now.draws
                                    + " fill calls");
                n++;
            }
        }
        System.out.println(n + " matches, batchOnly=" + HudRaster.BATCH_ONLY);
    }
}
