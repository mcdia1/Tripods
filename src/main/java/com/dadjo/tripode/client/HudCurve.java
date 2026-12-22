package com.dadjo.tripode.client;

import net.minecraft.util.Mth;

/** Lazily cache relative pixel vertices. Only the centre, visible segment count and tint vary per draw. */
enum HudCurve {
    RING_32(32, 35),
    RING_40(40, 70),
    RING_48(48, 70),
    TRACKER(24, 88),
    ARM(20, 70);

    private final int segments;
    private final int[][] vertices;

    private HudCurve(int segments, int maxRadius) {
        this.segments = segments;
        this.vertices = new int[maxRadius + 1][];
    }

    private void buildPoints(int radius, int[] xy) {
        for (int i = 0; i <= segments; i++) {
            if (this == TRACKER) {
                float angle = (float)(-Math.PI / 2) + i * (float)Math.PI / segments;
                xy[2 * i] = (int)(Mth.sin(angle) * radius);
                xy[2 * i + 1] = -(int)(Mth.cos(angle) * radius);
            } else if (this == ARM) {
                float angle = -0.9F + i * 1.8F / segments;
                xy[2 * i] = (int)(Mth.cos(angle) * radius) - radius;
                xy[2 * i + 1] = -(int)(Mth.sin(angle) * radius);
            } else {
                float angle = i * (float)(Math.PI * 2) / segments;
                xy[2 * i] = (int)(Mth.cos(angle) * radius);
                xy[2 * i + 1] = (int)(Mth.sin(angle) * radius);
            }
        }
    }

    void draw(HudRaster g, int cx, int cy, int radius, int colour) {
        draw(g, cx, cy, radius, colour, 1, 1.0F);
    }

    void draw(HudRaster g, int cx, int cy, int radius, int colour, int side, float share) {
        int count = (int)(segments * Mth.clamp(share, 0.0F, 1.0F));
        if (radius <= 0 || count == 0 || (colour >>> 24) == 0) {
            return;
        }
        int[] xy = vertices[radius];
        if (xy == null) {
            vertices[radius] = xy = new int[2 * (segments + 1)];
            buildPoints(radius, xy);
        } else if (HudRaster.BATCH_ONLY) {
            buildPoints(radius, xy);
        }
        for (int i = 0; i < 2 * count; i += 2) {
            g.line(cx + side * xy[i], cy + xy[i + 1], cx + side * xy[i + 2], cy + xy[i + 3], colour);
        }
    }
}
