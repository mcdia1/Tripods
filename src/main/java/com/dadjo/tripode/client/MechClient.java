package com.dadjo.tripode.client;

import com.dadjo.tripode.mech.MechEntity;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent.Block;
import net.neoforged.neoforge.client.event.ScreenEvent.Opening;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class MechClient {
    private static final Set<ResourceLocation> HIDDEN = Set.of(
        VanillaGuiLayers.HOTBAR,
        VanillaGuiLayers.CROSSHAIR,
        VanillaGuiLayers.PLAYER_HEALTH,
        VanillaGuiLayers.ARMOR_LEVEL,
        VanillaGuiLayers.FOOD_LEVEL,
        VanillaGuiLayers.VEHICLE_HEALTH,
        VanillaGuiLayers.AIR_LEVEL,
        VanillaGuiLayers.JUMP_METER,
        VanillaGuiLayers.EXPERIENCE_BAR,
        VanillaGuiLayers.EXPERIENCE_LEVEL,
        VanillaGuiLayers.SELECTED_ITEM_NAME,
        VanillaGuiLayers.EFFECTS,
        VanillaGuiLayers.OVERLAY_MESSAGE
    );
    static boolean drawingPilot;

    private MechClient() {
    }

    static MechEntity piloted() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.getVehicle() instanceof MechEntity m ? m : null;
    }

    @SubscribeEvent
    public static void onCamera(ComputeCameraAngles event) {
        Camera camera = event.getCamera();
        if (camera.getEntity() instanceof LocalPlayer p && p.getVehicle() instanceof MechEntity mech) {
            Quaternionf var18 = mech.shownFrame();
            float y = event.getYaw() * (float) (Math.PI / 180.0);
            float x = event.getPitch() * (float) (Math.PI / 180.0);
            Quaternionf head = new Quaternionf().rotationYXZ((float) Math.PI - y, -x, 0.0F);
            Quaternionf world = new Quaternionf(var18).mul(head);
            Vector3f forward = world.transform(new Vector3f(0.0F, 0.0F, -1.0F));
            Vector3f up = world.transform(new Vector3f(0.0F, 1.0F, 0.0F));
            float yaw = (float)Math.atan2(-forward.x, forward.z);
            float pitch = (float)(-Math.asin(Mth.clamp(forward.y, -1.0F, 1.0F)));
            Quaternionf noRoll = new Quaternionf().rotationYXZ((float) Math.PI - yaw, -pitch, 0.0F);
            Vector3f up0 = noRoll.transform(new Vector3f(0.0F, 1.0F, 0.0F));
            Vector3f right0 = noRoll.transform(new Vector3f(1.0F, 0.0F, 0.0F));
            float roll = (float)Math.atan2(up.dot(right0), up.dot(up0));
            event.setYaw(yaw * (180.0F / (float)Math.PI));
            event.setPitch(pitch * (180.0F / (float)Math.PI));
            event.setRoll(roll * (180.0F / (float)Math.PI));
        }
    }

    @SubscribeEvent
    public static void onTick(Pre event) {
        MechEntity mech = piloted();
        if (mech != null) {
            mech.pilotedFor++;
            Options o = Minecraft.getInstance().options;
            drain(o.keyInventory);
            drain(o.keyDrop);
            drain(o.keySwapOffhand);

            for (KeyMapping k : o.keyHotbarSlots) {
                drain(k);
            }

            MechHud.tick(mech);
        }
    }

    private static void drain(KeyMapping key) {
        while (key.consumeClick()) {
        }
    }

    @SubscribeEvent
    public static void onUseKeys(InteractionKeyMappingTriggered event) {
        if (piloted() != null) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onScroll(MouseScrollingEvent event) {
        if (piloted() != null && Minecraft.getInstance().screen == null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScreen(Opening event) {
        if (piloted() != null && event.getNewScreen() instanceof AbstractContainerScreen) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (piloted() != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayer(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (event.getEntity().getVehicle() instanceof MechEntity && !drawingPilot) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInBlock(RenderBlockScreenEffectEvent event) {
        if (piloted() != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onHighlight(Block event) {
        if (piloted() != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (HIDDEN.contains(event.getName()) && piloted() != null) {
            event.setCanceled(true);
        }
    }
}
