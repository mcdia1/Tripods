package com.dadjo.tripode.client;

import com.mojang.blaze3d.platform.Window;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

final class HudCanvas extends HudRaster {
    private static final int HEIGHT = 720;
    private final GuiGraphics graphics;
    private boolean drawingText;

    private HudCanvas(GuiGraphics graphics, int width) {
        super(width, HEIGHT);
        this.graphics = graphics;
    }

    // GuiGraphics.fill and drawString otherwise flush their buffer after every call in 1.21.1.
    @SuppressWarnings("deprecation")
    static void draw(GuiGraphics graphics, Window window, Consumer<HudCanvas> drawHud) {
        if (window.getWidth() <= 0 || window.getHeight() <= 0 || window.getGuiScale() <= 0) {
            return;
        }
        float scale = window.getHeight() / (float)HEIGHT / (float)window.getGuiScale();
        int width = Math.round(window.getGuiScaledWidth() / scale);
        if (width <= 0) {
            return;
        }
        HudCanvas canvas = new HudCanvas(graphics, width);
        graphics.pose().pushPose();
        try {
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawManaged(() -> drawHud.accept(canvas));
        } finally {
            graphics.pose().popPose();
        }
    }

    // Keep overlapping text, translucent shapes and the final damage overlay in painter's order.
    private void layer(boolean text) {
        if (drawingText != text) {
            graphics.flush();
            drawingText = text;
        }
    }

    @Override
    void emit(int left, int top, int right, int bottom, int colour) {
        layer(false);
        graphics.fill(left, top, right, bottom, colour);
    }

    void text(Font font, String value, int x, int y, float size, int colour) {
        layer(true);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(x, y, 0.0F);
            graphics.pose().scale(size * 1.5F, size * 1.5F, 1.0F);
            graphics.drawString(font, value, 0, 0, colour, false);
        } finally {
            graphics.pose().popPose();
        }
    }

    void rightText(Font font, String value, int x, int y, float size, int colour) {
        text(font, value, x - (int)(font.width(value) * size * 1.5F), y, size, colour);
    }

    void centerText(Font font, String value, int x, int y, float size, int colour) {
        text(font, value, x - (int)(font.width(value) * size * 0.75F), y, size, colour);
    }
}
