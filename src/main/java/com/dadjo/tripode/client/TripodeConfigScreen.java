package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public class TripodeConfigScreen extends Screen {
    private final Screen parent;

    public TripodeConfigScreen(Screen parent) {
        super(Component.translatable("tripode.config.title"));
        this.parent = parent;
    }

    private static Component key(String k) {
        return Component.translatable("tripode.config." + k);
    }

    private static Tooltip tip(String k) {
        return Tooltip.create(Component.translatable("tripode.config." + k + ".tip"));
    }

    protected void init() {
        boolean lambent = TripodeConfig.hasLambent();
        int w = 260;
        int x = this.width / 2 - w / 2;
        int y = this.height / 6;
        int row = 24;
        this.addRenderableWidget(
            CycleButton.<Integer>builder(v -> key("quality." + v))
                .withValues(new Integer[]{0, 1, 2})
                .withInitialValue(TripodeConfig.quality())
                .withTooltip(v -> tip("quality"))
                .create(x, y, w, 20, key("quality"), (b, v) -> set(() -> TripodeConfig.QUALITY.set(v)))
        );
        y += row;
        ((CycleButton)this.addRenderableWidget(
                CycleButton.<Integer>builder(v -> key("lighting." + v))
                    .withValues(lambent ? List.of(0, 1, 2) : List.of(0))
                    .withInitialValue(TripodeConfig.lighting())
                    .withTooltip(v -> tip(lambent ? "lighting." + v : "noLambent"))
                    .create(x, y, w, 20, key("lighting"), (b, v) -> set(() -> TripodeConfig.LIGHTING.set(v)))
            ))
            .active = lambent;
        y += row;
        ((CycleButton)this.addRenderableWidget(
                CycleButton.<Integer>builder(v -> Component.literal(String.valueOf(v)))
                    .withValues(new Integer[]{1, 2, 3, 4})
                    .withInitialValue(TripodeConfig.maxLamps())
                    .withTooltip(v -> tip(lambent ? "lamps" : "noLambent"))
                    .create(x, y, w, 20, key("lamps"), (b, v) -> set(() -> TripodeConfig.MAX_LAMPS.set(v)))
            ))
            .active = lambent;
        y += row;
        ((CycleButton)this.addRenderableWidget(
                CycleButton.onOffBuilder(TripodeConfig.farShadows())
                    .withTooltip(v -> tip(lambent ? "farShadows" : "noLambent"))
                    .create(x, y, w, 20, key("farShadows"), (b, v) -> set(() -> TripodeConfig.FAR_SHADOWS.set(v)))
            ))
            .active = lambent;
        y += row;
        this.addRenderableWidget(
            CycleButton.onOffBuilder(TripodeConfig.hullLights())
                .withTooltip(v -> tip("hullLights"))
                .create(x, y, w, 20, key("hullLights"), (b, v) -> set(() -> TripodeConfig.HULL_LIGHTS.set(v)))
        );
        y += row;
        this.addRenderableWidget(
            CycleButton.<Integer>builder(v -> key("lampStyle." + v))
                .withValues(new Integer[]{0, 1})
                .withInitialValue(TripodeConfig.lampStyle())
                .withTooltip(v -> tip("lampStyle." + v))
                .create(x, y, w, 20, key("lampStyle"), (b, v) -> set(() -> TripodeConfig.LAMP_STYLE.set(v)))
        );
        y += row;
        y += row;
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).bounds(this.width / 2 - 100, y, 200, 20).build());
    }

    private static void set(Runnable change) {
        try {
            change.run();
            TripodeConfig.SPEC.save();
        } catch (IllegalStateException var2) {
        }
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        super.render(g, mouseX, mouseY, pt);
        g.drawCenteredString(this.font, this.title, this.width / 2, this.height / 6 - 22, 16777215);
        g.drawCenteredString(this.font, key(TripodeConfig.hasLambent() ? "lambentNote" : "noLambent"), this.width / 2, this.height / 6 + 144 + 6, 10526880);
    }

    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
