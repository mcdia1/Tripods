package com.dadjo.tripode.item;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.entity.TripodEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class TripodController extends LinkItem {
    private static final String TARGET = "SelectedTripod";

    public TripodController(Properties properties) {
        super(properties);
    }

    public static UUID selected(ItemStack stack) {
        if (!(stack.getItem() instanceof LinkItem)) return null;
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.hasUUID(TARGET) ? data.getUUID(TARGET) : null;
    }

    private static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("tripode.control." + key), true);
    }

    static void interact(ServerPlayer player, ItemStack stack) {
        var level = player.serverLevel();
        boolean controller = stack.getItem() instanceof TripodController;
        UUID id = selected(stack);
        if (controller && player.isShiftKeyDown()) {
            // UUID lookup never loads chunks or searches another dimension.
            if (id == null || !(level.getEntity(id) instanceof TripodEntity t)) {
                tell(player, "missing");
            } else if (t.ownerUUID() == null) {
                String result = t.select(player, stack, true);
                if ("bound".equals(result) && t.lift.reserve(player, stack)) result = "boarding";
                tell(player, result);
            } else if (t.toggleAI(player, stack)) {
                tell(player, t.standby() ? "standby" : "autonomous");
            } else {
                tell(player, "denied");
            }
            return;
        }

        // No hit on the elevated entity or its parts is necessary.
        List<? extends TripodEntity> candidates = level.getEntities(Tripode.TRIPOD.get(), t -> t.underHull(player));
        if (candidates.isEmpty()) {
            tell(player, "missing");
            return;
        }
        TripodEntity t = candidates.size() == 1 ? candidates.getFirst()
            : candidates.stream().filter(machine -> machine.getUUID().equals(id)).findFirst().orElse(null);
        if (t == null) {
            tell(player, "ambiguous");
        } else if (controller && (!t.isOwner(player) || !t.standby())) {
            tell(player, t.select(player, stack, false));
        } else if (t.isOwner(player) && t.standby()) {
            // The owner can board with a fresh controller in one use under an unambiguous hull.
            if (!t.getUUID().equals(id)) select(stack, t.getUUID());
            tell(player, t.lift.reserve(player, stack) ? "boarding" : "obstructed");
        } else {
            tell(player, "denied");
        }
    }

    public static void select(ItemStack stack, UUID machine) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putUUID(TARGET, machine);
            tag.remove("LinkOwner");
            tag.remove("LinkDistance");
        });
    }
}
