package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.net.PilotInput;
import com.dadjo.tripode.net.PilotCommand;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import org.lwjgl.glfw.GLFW;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.Input;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent.Block;
import net.neoforged.neoforge.client.event.ScreenEvent.Opening;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class PilotClient {
    private static final Set<ResourceLocation> HIDDEN = Set.of(
        VanillaGuiLayers.HOTBAR,
        VanillaGuiLayers.CROSSHAIR,
        VanillaGuiLayers.PLAYER_HEALTH,
        VanillaGuiLayers.ARMOR_LEVEL,
        VanillaGuiLayers.FOOD_LEVEL,
        VanillaGuiLayers.AIR_LEVEL,
        VanillaGuiLayers.EXPERIENCE_BAR,
        VanillaGuiLayers.EXPERIENCE_LEVEL,
        VanillaGuiLayers.SELECTED_ITEM_NAME,
        VanillaGuiLayers.EFFECTS
    );
    private static TripodEntity piloted;
    private static Marker eye;
    static int linkedFor;
    private static final IKeyConflictContext DRIVING = new IKeyConflictContext() {
        public boolean isActive() { return piloted != null && Minecraft.getInstance().screen == null; }
        public boolean conflicts(IKeyConflictContext other) { return other == this; }
    };
    static final KeyMapping TURN_LEFT = new KeyMapping("key.tripode.turn_left", DRIVING,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, "key.categories.tripode");
    static final KeyMapping TURN_RIGHT = new KeyMapping("key.tripode.turn_right", DRIVING,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_E, "key.categories.tripode");
    private static byte direction;
    private static int sequence;
    private static boolean leftWas, rightWas;
    private static boolean jumpWas;
    private static boolean shiftWas;
    private static boolean jumpNow;
    private static boolean shiftNow;
    private static byte shot;
    private static boolean capsule;

    private PilotClient() {
    }

    public static TripodEntity piloted() {
        return piloted;
    }

    private static Vec3 eyeOf(TripodEntity t) {
        Vec3[] ea = t.searchlightEyeAim();
        double r = Math.toRadians(t.getYRot());
        Vec3 fwd = new Vec3(-Math.sin(r), 0.0, Math.cos(r));
        return ea[0].add(fwd.scale(1.5));
    }

    @SubscribeEvent
    public static void onTick(Pre event) {
        Minecraft mc = Minecraft.getInstance();
        TripodEntity was = piloted;
        piloted = null;
        if (mc.level != null && mc.player != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof TripodEntity t && t.isAlive() && t.pilotId() == mc.player.getId()) {
                    piloted = t;
                }
            }
        }

        if (piloted != was) {
            direction = shot = 0;
            capsule = false;
            jumpNow = shiftNow = false;
            jumpWas = shiftWas = true;
            sequence = 0;
            TURN_LEFT.setDown(false);
            TURN_RIGHT.setDown(false);
            leftWas = mc.options.keyAttack.isDown();
            rightWas = mc.options.keyUse.isDown();
        }
        if (piloted == null) {
            if (eye != null) {
                if (mc.getCameraEntity() == eye && mc.player != null) {
                    mc.setCameraEntity(mc.player);
                }

                eye = null;
            }

            linkedFor = 0;
        } else {
            if (was != piloted) {
                linkedFor = 0;
            }

            linkedFor++;
            Vec3 at = eyeOf(piloted);
            if (eye == null || eye.level() != mc.level) {
                eye = new Marker(EntityType.MARKER, mc.level);
                eye.setPos(at.x, at.y, at.z);
            }

            eye.xo = eye.getX();
            eye.yo = eye.getY();
            eye.zo = eye.getZ();
            eye.setPos(at.x, at.y, at.z);
            if (mc.getCameraEntity() != eye) {
                mc.setCameraEntity(eye);
            }

            if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }

            Options o = mc.options;
            drain(o.keyInventory);
            drain(o.keyDrop);
            drain(o.keySwapOffhand);
            drain(o.keyAdvancements);
            drain(o.keyPickItem);
            drain(TURN_LEFT);
            drain(TURN_RIGHT);

            // Consume the press queue before vanilla action handling. Ignore key-repeat while held.
            boolean left = o.keyAttack.consumeClick();
            boolean right = o.keyUse.consumeClick();
            drain(o.keyAttack);
            drain(o.keyUse);
            shot = 0;
            if (mc.screen == null && was == piloted) {
                if (left && !leftWas) shot = PilotCommand.FIRE;
                else if (right && !rightWas && !capsule) shot = PilotCommand.RIGHT_FIRE;
            }
            leftWas = o.keyAttack.isDown();
            rightWas = o.keyUse.isDown();
            direction = PilotCommand.STOP;

            for (KeyMapping k : o.keyHotbarSlots) {
                drain(k);
            }

            PilotHud.tick(piloted);
        }
    }

    private static void drain(KeyMapping key) {
        while (key.consumeClick()) {
        }
    }

    public static boolean capsule() {
        return capsule;
    }

    @SubscribeEvent
    public static void onTickEnd(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (piloted != null && mc.player != null) {
            boolean driving = mc.screen == null && mc.isWindowActive();
            byte flags = driving ? shot : 0;
            if (capsule) flags |= PilotCommand.CAPSULE;
            if (driving && jumpNow && !jumpWas) flags |= PilotCommand.HORN;
            if (driving && shiftNow && !shiftWas) flags = PilotCommand.LET_GO;
            jumpWas = jumpNow;
            shiftWas = shiftNow;
            byte turn = (byte)((TURN_RIGHT.isDown() ? 1 : 0) - (TURN_LEFT.isDown() ? 1 : 0));
            PilotInput in = new PilotInput(piloted.getId(), piloted.session(), ++sequence,
                driving ? direction : PilotCommand.STOP, driving ? turn : (byte)0,
                mc.player.getYRot(), mc.player.getXRot(), flags);
            PacketDistributor.sendToServer(in, new CustomPacketPayload[0]);
        }
    }

    @SubscribeEvent
    public static void onMoveKeys(MovementInputUpdateEvent event) {
        if (piloted != null) {
            Input in = event.getInput();
            direction = PilotCommand.direction(in.forwardImpulse, in.leftImpulse);
            jumpNow = in.jumping;
            shiftNow = in.shiftKeyDown;
            in.forwardImpulse = 0.0F;
            in.leftImpulse = 0.0F;
            in.jumping = false;
            in.shiftKeyDown = false;
            in.up = in.down = in.left = in.right = false;
        }
    }

    @SubscribeEvent
    public static void onCamera(ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (eye != null && event.getCamera().getEntity() == eye && mc.player != null) {
            float pt = (float)event.getPartialTick();
            event.setYaw(mc.player.getViewYRot(pt));
            event.setPitch(mc.player.getViewXRot(pt));
            event.setRoll(0.0F);
        }
    }

    @SubscribeEvent
    public static void onUseKeys(InteractionKeyMappingTriggered event) {
        if (piloted != null) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onScroll(MouseScrollingEvent event) {
        if (piloted != null && Minecraft.getInstance().screen == null) {
            event.setCanceled(true);
            shot = 0;
            capsule = !capsule;
        }
    }

    @SubscribeEvent
    public static void onScreen(Opening event) {
        if (piloted != null && event.getNewScreen() instanceof AbstractContainerScreen) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayer(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Player p = event.getEntity();
        if (p == mc.player ? piloted != null : isPilot(p)) {
            event.setCanceled(true);
        }
    }

    private static boolean isPilot(Player p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && p.isInvisible()) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof TripodEntity t && t.pilotId() == p.getId()) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (piloted != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onHighlight(Block event) {
        if (piloted != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (piloted != null && HIDDEN.contains(event.getName())) {
            event.setCanceled(true);
        }
    }
}
