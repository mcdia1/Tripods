package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.net.PilotCommand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Unit IDs are a snapshot. A departed unit must never silently become "all". */
final class PilotOrdersScreen extends Screen {
    private final List<Integer> units = new ArrayList<>();
    private int index;

    PilotOrdersScreen(TripodEntity machine) {
        super(Component.translatable("key.tripode.orders"));
        units.add(0);
        for (int id : machine.units()) if (id > 0) units.add(id);
    }

    private Component selection() {
        return index == 0 ? Component.translatable("tripode.unit.all", units.size() - 1)
            : Component.translatable("tripode.unit.one", units.get(index));
    }

    @Override
    protected void init() {
        int x = width / 2 - 90, y = height / 2 - 62;
        addRenderableWidget(Button.builder(selection(), b -> {
            index = (index + 1) % units.size();
            b.setMessage(selection());
        }).bounds(x, y, 180, 20).build());
        String[] names = {"follow", "guard", "focus", "cease", "recall"};
        for (int i = 0; i < names.length; i++) {
            byte command = (byte)(PilotCommand.FOLLOW + i);
            Button button = Button.builder(Component.translatable("tripode.unit." + names[i]), b -> {
                PilotClient.order(command, units.get(index));
                onClose();
            }).bounds(x, y + (i + 1) * 22, 180, 20).build();
            button.active = units.size() > 1;
            addRenderableWidget(button);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (PilotClient.KEYS[4].matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.drawCenteredString(font, title, width / 2, height / 2 - 78, 0xffffff);
    }

    @Override public boolean isPauseScreen() { return false; }
}
