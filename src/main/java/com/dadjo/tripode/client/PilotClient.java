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
    static final KeyMapping[] KEYS = {
        key("stomp", GLFW.GLFW_KEY_F), key("lamps", GLFW.GLFW_KEY_L), key("scan", GLFW.GLFW_KEY_Z),
        key("grab", GLFW.GLFW_KEY_G), key("orders", GLFW.GLFW_KEY_N), key("shield", GLFW.GLFW_KEY_J),
        key("scanner", GLFW.GLFW_KEY_V), key("thermal", GLFW.GLFW_KEY_H)
    };
    private static final boolean[] down = new boolean[KEYS.length];
    private static byte direction, turn, action;
    private static int unit;
    private static int scannerKeys;
    private static boolean locked, probe, exiting, neutral;
    private static float cabinYaw, cabinPitch;
    private static CameraType previousView;
    static int zoom = 1;

    static boolean observing() {
        return probe && piloted != null && piloted.scanner.active() && !piloted.isRemoved();
    }

    private static void closeProbe(Minecraft mc) {
        ThermalRenderer.off();
        zoom = 1;
        if (probe && mc.player != null && eye != null && eye.level() == mc.level) {
            mc.player.setYRot(cabinYaw);
            mc.player.setXRot(cabinPitch);
            mc.player.yRotO = cabinYaw;
            mc.player.xRotO = cabinPitch;
        }
        probe = false;
    }

    private static void scannerView(Minecraft mc) {
        if (locked && !piloted.scanner.busy()) {
            neutral = true;
            exiting = false;
        }
        locked = piloted.scanner.busy();
        if (piloted.scanner.active() && !exiting) {
            if (!probe) {
                cabinYaw = mc.player.getYRot();
                cabinPitch = mc.player.getXRot();
                probe = true;
            }
        } else if (probe) closeProbe(mc);
    }

    @SubscribeEvent
    public static void fov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
        if (observing() && event.getCamera().getEntity() == eye && event.usedConfiguredFov())
            event.setFOV(2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(37.5)) / zoom)));
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.tripode." + name, DRIVING, InputConstants.Type.KEYSYM, code, "key.categories.tripode");
    }

    static void order(byte command, int id) {
        action = command;
        unit = id;
        shot = 0;
    }

    private static void actions(Minecraft mc, boolean active) {
        for (int i = 0; i < KEYS.length; i++) {
            KeyMapping key = KEYS[i];
            boolean pressed = key.consumeClick() && !down[i];
            drain(key);
            down[i] = mc.screen != null || key.isDown();
            if (!pressed || !active || action != 0 || mc.screen != null) continue;
            if (i == 6) {
                scannerKeys |= PilotCommand.TOGGLE;
                if (locked) exiting = true;
                continue;
            }
            if (locked || neutral) {
                if (i == 7 && observing() && !exiting) ThermalRenderer.toggle();
                continue;
            }
            switch (i) {
                case 0 -> action = PilotCommand.STOMP;
                case 1 -> action = piloted.lampsOn() ? PilotCommand.LIGHT_OFF : PilotCommand.LIGHT_ON;
                case 2 -> action = PilotCommand.SCAN;
                case 3 -> action = piloted.heldId() < 0 ? PilotCommand.GRAB : PilotCommand.RELEASE;
                case 4 -> mc.setScreen(new PilotOrdersScreen(piloted));
                case 5 -> action = piloted.shieldEnabled() ? PilotCommand.SHIELD_OFF : PilotCommand.SHIELD_ON;
            }
        }
    }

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
        scannerKeys = 0;
        TripodEntity was = piloted;
        piloted = null;
        if (mc.level != null && mc.player != null && mc.player.isAlive()) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof TripodEntity t && t.isAlive() && !t.dying() && t.pilotId() == mc.player.getId()) {
                    piloted = t;
                }
            }
        }

        if (piloted != was) {
            closeProbe(mc);
            locked = exiting = neutral = false;
            if (was == null && piloted != null) previousView = mc.options.getCameraType();
            if (piloted == null && previousView != null) {
                mc.options.setCameraType(previousView);
                previousView = null;
            }
            direction = shot = 0;
            capsule = false;
            jumpNow = shiftNow = false;
            jumpWas = shiftWas = true;
            sequence = 0;
            action = turn = 0;
            unit = 0;
            if (mc.screen instanceof PilotOrdersScreen) mc.setScreen(null);
            for (KeyMapping key : KEYS) drain(key);
            leftWas = mc.options.keyAttack.isDown();
            rightWas = mc.options.keyUse.isDown();
        }
        if (piloted == null) {
            // Never replay a press from boarding or the previous scanner session.
            if (mc.player != null && mc.level != null && KEYS[6].consumeClick()) {
                for (Entity e : mc.level.entitiesForRendering()) {
                    if (e instanceof TripodEntity t && t.liftRider() == mc.player.getId()) {
                        mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tripode.scanner.busy"), true);
                        break;
                    }
                }
            }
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
            boolean wasProbe = probe;
            if (piloted.scanner.busy() && mc.screen instanceof PilotOrdersScreen) mc.setScreen(null);
            actions(mc, was == piloted && mc.isWindowActive());
            scannerView(mc);
            Vec3 at = probe ? piloted.scanner.tip() : eyeOf(piloted);
            if (eye == null || eye.level() != mc.level) {
                eye = new Marker(EntityType.MARKER, mc.level);
                eye.setPos(at.x, at.y, at.z);
            }

            eye.xo = eye.getX();
            eye.yo = eye.getY();
            eye.zo = eye.getZ();
            eye.setPos(at.x, at.y, at.z);
            if (wasProbe != probe || was != piloted) {
                eye.xo = at.x;
                eye.yo = at.y;
                eye.zo = at.z;
            }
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

            // Consume the press queue before vanilla action handling. Ignore key-repeat while held.
            boolean left = o.keyAttack.consumeClick();
            boolean right = o.keyUse.consumeClick();
            drain(o.keyAttack);
            drain(o.keyUse);
            shot = 0;
            if (!locked && !neutral && scannerKeys == 0 && mc.screen == null && was == piloted && action == 0) {
                if (left && !leftWas) shot = PilotCommand.FIRE;
                else if (right && !rightWas && !capsule) shot = PilotCommand.RIGHT_FIRE;
            }
            leftWas = mc.screen != null || o.keyAttack.isDown();
            rightWas = mc.screen != null || o.keyUse.isDown();
            direction = turn = PilotCommand.STOP;

            for (KeyMapping k : o.keyHotbarSlots) {
                drain(k);
            }

            if (!o.hideGui && !probe) PilotHud.tick(piloted);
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
            boolean body = driving && !locked && !neutral && scannerKeys == 0;
            byte flags = body ? shot : 0;
            if (body && capsule) flags |= PilotCommand.CAPSULE;
            if (body && jumpNow && !jumpWas) flags |= PilotCommand.HORN;
            if (driving && shiftNow && !shiftWas) {
                flags = PilotCommand.LET_GO;
                if (locked) exiting = true;
                if (probe) {
                    closeProbe(mc);
                    Vec3 at = eyeOf(piloted);
                    eye.setPos(at);
                    eye.xo = at.x;
                    eye.yo = at.y;
                    eye.zo = at.z;
                }
            }
            jumpWas = jumpNow;
            shiftWas = shiftNow;
            if (!body) {
                action = 0;
                unit = 0;
            }
            PilotInput in = new PilotInput(piloted.getId(), piloted.session(), ++sequence,
                body ? direction : PilotCommand.STOP, body ? turn : (byte)0,
                mc.player.getYRot(), probe ? Math.clamp(mc.player.getXRot(), -89, 89) : mc.player.getXRot(),
                flags, action, unit, piloted.scanner.session(), driving ? (byte)scannerKeys : 0);
            action = 0;
            unit = 0;
            PacketDistributor.sendToServer(in, new CustomPacketPayload[0]);
        }
    }

    @SubscribeEvent
    public static void onMoveKeys(MovementInputUpdateEvent event) {
        if (piloted != null) {
            Input in = event.getInput();
            direction = PilotCommand.direction(in.forwardImpulse, in.leftImpulse);
            turn = PilotCommand.turn(in.forwardImpulse, in.leftImpulse);
            jumpNow = in.jumping;
            shiftNow = in.shiftKeyDown;
            Options o = Minecraft.getInstance().options;
            if (probe && !exiting) {
                if (in.up) scannerKeys |= PilotCommand.ADVANCE;
                if (in.down) scannerKeys |= PilotCommand.REVERSE;
                if (in.left) scannerKeys |= PilotCommand.PORT;
                if (in.right) scannerKeys |= PilotCommand.STARBOARD;
                if (in.jumping) scannerKeys |= PilotCommand.UP;
                if (o.keySprint.isDown()) scannerKeys |= PilotCommand.DOWN;
                if (o.keyUse.isDown()) scannerKeys |= PilotCommand.FINE;
            }
            if (neutral && !in.up && !in.down && !in.left && !in.right && !jumpNow
                && !o.keyAttack.isDown() && !o.keyUse.isDown() && !o.keySprint.isDown()) neutral = false;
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
            float pitch = mc.player.getViewXRot(pt);
            event.setPitch(probe ? Math.clamp(pitch, -89, 89) : pitch);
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
            if (observing()) {
                if (event.getScrollDeltaY() > 0) zoom = Math.min(4, zoom * 2);
                if (event.getScrollDeltaY() < 0) zoom = Math.max(1, zoom / 2);
            } else if (!locked) capsule = !capsule;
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
