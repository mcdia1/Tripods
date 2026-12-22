package com.dadjo.tripode.client;

import java.util.Arrays;

/** One set of coefficients per viewport and one immutable drawing once the lids are open. */
final class PilotLids {
    private static final int STEP = 4;
    private static final int MASK = (235 << 24) | 655875;
    private static final int RIM = (200 << 24) | 14690332;

    private final int width;
    private final int height;
    private final int windowWidth;
    private final int windowHeight;
    private final double guiScale;
    private final int columns;
    private final double[] contour;
    private Mask opened;

    PilotLids(int width, int height, int windowWidth, int windowHeight, double guiScale) {
        this.width = width;
        this.height = height;
        this.windowWidth = windowWidth;
        this.windowHeight = windowHeight;
        this.guiScale = guiScale;
        columns = (width + STEP - 1) / STEP;
        contour = new double[HudRaster.BATCH_ONLY ? 0 : columns];
        for (int i = 0; i < contour.length; i++) {
            contour[i] = coefficient(i);
        }
    }

    private double coefficient(int column) {
        double u = (column * STEP - width / 2.0) / (width / 2.0);
        return Math.sqrt(Math.max(0.0, 1.0 - Math.pow(Math.abs(u), 2.6)));
    }

    boolean matches(int width, int height, int windowWidth, int windowHeight, double guiScale) {
        return this.width == width && this.height == height && this.windowWidth == windowWidth
            && this.windowHeight == windowHeight && this.guiScale == guiScale;
    }

    void draw(HudRaster g, float open) {
        if (HudRaster.BATCH_ONLY || open < 1.0F) {
            paint(g, open);
            return;
        }
        if (opened == null) {
            opened = new Mask(width, height);
            paint(opened, 1.0F);
        }
        opened.replay(g);
    }

    private void paint(HudRaster g, float open) {
        double gap = 2.0 + open * (height * 0.47 - 2.0);
        int cy = height / 2;
        int start = 0;
        int top = 0;
        int bottom = 0;
        int previousTop = -1;
        int previousBottom = -1;
        for (int i = 0; i <= columns; i++) {
            // The sentinel column closes the last run without emitting its own pixels.
            double factor = i == columns ? 0.0 : (HudRaster.BATCH_ONLY ? coefficient(i) : contour[i]);
            double h = gap * factor + gap * 0.18;
            int nextTop = (int)(cy - h);
            int nextBottom = (int)(cy + h);
            int x = i * STEP;
            if (i == 0 || i == columns || HudRaster.BATCH_ONLY || nextTop != top || nextBottom != bottom) {
                if (i != 0) {
                    band(g, start, x, top, bottom);
                    // Each rim reaches only as far as the first pixel of its own column.
                    // Draw after its band, retaining the original translucent endpoint overlaps.
                    for (int col = start; col < x; col += STEP) {
                        if (previousTop >= 0) {
                            g.line(col - STEP, previousTop, col, top, RIM);
                            g.line(col - STEP, previousBottom, col, bottom, RIM);
                        }
                        previousTop = top;
                        previousBottom = bottom;
                    }
                }
                start = x;
                top = nextTop;
                bottom = nextBottom;
            }
        }

        for (int y = 0; y < height; y += 3) {
            g.fill(0, y, width, y + 1, 270532608);
        }
    }

    private static void band(HudRaster g, int left, int right, int top, int bottom) {
        g.fill(left, 0, right, Math.max(0, top), MASK);
        g.fill(left, Math.min(g.height, bottom), right, g.height, MASK);
        for (int k = 0; k < 6; k++) {
            int colour = ((120 - k * 20) << 24) | 14690332;
            g.fill(left, top + k, right, top + k + 1, colour);
            g.fill(left, bottom - k - 1, right, bottom - k, colour);
        }
    }

    /** Packed rectangles in draw order. All clipping is done at recording time. */
    private static final class Mask extends HudRaster {
        private int[] rectangles = new int[8192];
        private int size;

        Mask(int width, int height) {
            super(width, height);
        }

        @Override
        void emit(int left, int top, int right, int bottom, int colour) {
            if (size + 5 > rectangles.length) {
                rectangles = Arrays.copyOf(rectangles, rectangles.length * 2);
            }
            rectangles[size++] = left;
            rectangles[size++] = top;
            rectangles[size++] = right;
            rectangles[size++] = bottom;
            rectangles[size++] = colour;
        }

        void replay(HudRaster g) {
            for (int i = 0; i < size; i += 5) {
                g.emit(rectangles[i], rectangles[i + 1], rectangles[i + 2], rectangles[i + 3], rectangles[i + 4]);
            }
        }
    }
}
