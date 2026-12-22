package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public class CarnetScreen extends Screen {
    private static final ResourceLocation PAGE = Ids.of("tripode", "textures/gui/carnet_page.png");
    private static final ResourceLocation CRAFT = Ids.of("tripode", "textures/gui/carnet_craft.png");
    private static final ResourceLocation CAPSULE = Ids.of("tripode", "textures/gui/carnet_capsule.png");
    private static final int INK = -12899814;
    private static final int HEAD = -9561070;
    private static final int ASIDE = -7724264;
    private static final int FAINT = -8755632;
    private static final float TEXT = 0.72F;
    private static int spreads = -1;
    static int remembered;
    private int spread;

    private CarnetScreen() {
        super(Component.translatable("item.tripode.carnet"));
        this.spread = Mth.clamp(remembered, 0, spreads() - 1);
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new CarnetScreen());
    }

    private static int spreads() {
        if (spreads < 0) {
            int n = 0;

            while (Language.getInstance().has("tripode.carnet." + n + ".l")) {
                n++;
            }

            spreads = Math.max(1, n);
        }

        return spreads;
    }

    public boolean isPauseScreen() {
        return false;
    }

    private int bookW() {
        return Math.min(this.width - 20, 440);
    }

    private int bookH() {
        return this.bookW() * 320 / 512;
    }

    public void render(GuiGraphics g, int mx, int my, float pt) {
        this.renderBackground(g, mx, my, pt);
        int w = this.bookW();
        int h = this.bookH();
        int x0 = (this.width - w) / 2;
        int y0 = (this.height - h) / 2 - 6;
        g.blit(PAGE, x0, y0, w, h, 0.0F, 0.0F, 512, 320, 512, 320);
        int margin = w / 18;
        int pageW = w / 2 - margin * 2;
        this.page(g, "tripode.carnet." + this.spread + ".l", x0 + margin, y0 + margin, pageW, h - margin * 2);
        this.page(g, "tripode.carnet." + this.spread + ".r", x0 + w / 2 + margin, y0 + margin, pageW, h - margin * 2);
        g.pose().pushPose();
        g.pose().scale(0.72F, 0.72F, 1.0F);
        g.drawString(this.font, String.valueOf(this.spread * 2 + 1), (int)((x0 + margin) / 0.72F), (int)((y0 + h - margin + 2) / 0.72F), -8755632, false);
        String right = String.valueOf(this.spread * 2 + 2);
        g.drawString(this.font, right, (int)((x0 + w - margin) / 0.72F) - this.font.width(right), (int)((y0 + h - margin + 2) / 0.72F), -8755632, false);
        g.pose().popPose();
        int ay = y0 + h + 6;
        if (this.spread > 0) {
            g.drawString(
                this.font,
                this.arrowHover(mx, my, x0, ay)
                    ? "§n< " + Component.translatable("tripode.carnet.prev").getString()
                    : "< " + Component.translatable("tripode.carnet.prev").getString(),
                x0,
                ay,
                -2043216,
                true
            );
        }

        if (this.spread < spreads() - 1) {
            String next = Component.translatable("tripode.carnet.next").getString() + " >";
            int nx = x0 + w - this.font.width(next);
            g.drawString(this.font, this.arrowHover(mx, my, nx, ay) ? "§n" + next : next, nx, ay, -2043216, true);
        }
    }

    private boolean arrowHover(int mx, int my, int x, int y) {
        return my >= y - 2 && my <= y + 10 && mx >= x - 2 && mx <= x + 90;
    }

    private void page(GuiGraphics g, String key, int x, int y, int w, int h) {
        String raw = Language.getInstance().getOrDefault(key, "");
        int cy = y;

        for (String line : raw.split("\n")) {
            if (line.startsWith("@")) {
                boolean craft = line.startsWith("@craft");
                ResourceLocation sheet = !craft
                    ? CAPSULE
                    : (line.startsWith("@craft:") ? Ids.of("tripode", "textures/gui/carnet_craft_" + line.substring(7).trim() + ".png") : CRAFT);
                int sw = !craft ? 512 : (sheet == CRAFT ? 224 : 222);
                int sh = !craft ? 273 : (sheet == CRAFT ? 225 : 222);
                int iw = craft ? Math.min(w * 3 / 5, h / 2) : w;
                int ih = craft ? iw : iw * 273 / 512;
                int ix = x + (w - iw) / 2 + (craft ? 0 : 0);
                g.fill(ix - 2, cy - 1, ix + iw + 3, cy + ih + 4, 1076893704);
                g.fill(ix - 3, cy - 3, ix + iw + 2, cy + ih + 2, -1186868);
                g.blit(sheet, ix, cy - 1, iw, ih, 0.0F, 0.0F, sw, sh, sw, sh);
                cy += ih + 6;
            } else {
                boolean head = line.startsWith("#");
                boolean aside = line.startsWith(">");
                String text = !head && !aside ? line : line.substring(1).trim();
                float s = head ? 0.95F : 0.72F;
                int color = head ? -9561070 : (aside ? -7724264 : -12899814);
                List<FormattedCharSequence> wrapped = this.font.split(Component.literal(text), (int)(w / s));
                if (text.isEmpty()) {
                    cy += 4;
                } else {
                    for (FormattedCharSequence part : wrapped) {
                        if (cy > y + h - 8) {
                            return;
                        }

                        g.pose().pushPose();
                        g.pose().translate(x, cy, 0.0F);
                        g.pose().scale(s, s, 1.0F);
                        g.pose().translate(0.0F, Mth.sin(cy * 0.7F) * 0.3F, 0.0F);
                        g.drawString(this.font, part, 0, 0, color, false);
                        g.pose().popPose();
                        cy += (int)Math.ceil(9.0F * s) + 1;
                    }

                    if (head) {
                        g.fill(x, cy - 1, x + Math.min(w, (int)(this.font.width(text) * s) + 4), cy, -2140267502);
                        cy += 3;
                    }
                }
            }
        }
    }

    private void turn(int by) {
        int to = Mth.clamp(this.spread + by, 0, spreads() - 1);
        if (to != this.spread) {
            remembered = to;
            this.spread = to;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
        }
    }

    public boolean mouseClicked(double mx, double my, int button) {
        int w = this.bookW();
        int h = this.bookH();
        int x0 = (this.width - w) / 2;
        int y0 = (this.height - h) / 2 - 6;
        int ay = y0 + h + 6;
        if (this.arrowHover((int)mx, (int)my, x0, ay)) {
            this.turn(-1);
        } else if (this.arrowHover((int)mx, (int)my, x0 + w - 90, ay)) {
            this.turn(1);
        } else if (mx >= x0 && mx < x0 + w && my >= y0 && my < y0 + h) {
            this.turn(mx < x0 + w / 2.0 ? -1 : 1);
        }

        return true;
    }

    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 262 || key == 267) {
            this.turn(1);
            return true;
        } else if (key != 263 && key != 266) {
            return super.keyPressed(key, scan, mods);
        } else {
            this.turn(-1);
            return true;
        }
    }

    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        this.turn(sy < 0.0 ? 1 : -1);
        return true;
    }
}
