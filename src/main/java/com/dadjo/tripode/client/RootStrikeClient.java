package com.dadjo.tripode.client;

import com.dadjo.tripode.vision.Vision;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class RootStrikeClient {
    private static final double JOLT = 0.2;
    private static final double HELD = 0.7;
    private static final double SAG = 1.4;
    private static final double DOWN = 2.0;
    private static final double WAKE = 4.2;
    private static final double OPEN = 5.9;
    private static final double RISE = 6.1;
    private static final double UP = 7.5;
    private static final double FREE = 7.1;
    private static final double END = 7.8;
    private static final float AT_IT = 60.0F;
    private static final float FACE_DOWN = 80.0F;
    private static boolean was;
    private static boolean on;
    private static boolean posed;
    private static int age;
    private static long lastNanos;
    private static float pitch;
    private static float roll;

    private RootStrikeClient() {
    }

    public static boolean active() {
        return on;
    }

    @SubscribeEvent
    public static void onClientTick(Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me != null && mc.level != null) {
            boolean now = Vision.pierced(me);
            if (now && !was && me.isAlive()) {
                on = true;
                age = 0;
                pitch = me.getXRot();
                roll = 0.0F;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }

            was = now;
            if (on) {
                age++;
                double t = age / 20.0;
                if (!me.isAlive()) {
                    finish(me);
                } else {
                    if (t >= 1.5999999999999999 && t < 6.1 && !posed) {
                        me.setForcedPose(Pose.SWIMMING);
                        posed = true;
                    }

                    if (posed && t >= 6.1) {
                        me.setForcedPose(null);
                        posed = false;
                    }

                    if (age == 2) {
                        sound(SoundEvents.PLAYER_HURT, 0.7F, 1.0F);
                    }

                    if (age == 39) {
                        sound(SoundEvents.PLAYER_BIG_FALL, 0.7F, 1.0F);
                    }

                    if (t > 1.4 && t < 5.9 && age % (t < 4.2 ? 22 : 14) == 0) {
                        sound(SoundEvents.WARDEN_HEARTBEAT, t < 4.2 ? 0.75F : 0.9F, t < 4.2 ? 0.6F : 0.9F);
                    }

                    if (t > 7.8) {
                        finish(me);
                    }
                }
            }
        } else {
            posed = false;
            on = false;
            was = false;
        }
    }

    private static void finish(LocalPlayer me) {
        on = false;
        if (posed) {
            me.setForcedPose(null);
        }

        posed = false;
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (on && age / 20.0 < 6.1) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (on && !(age / 20.0 >= 7.1)) {
            Input in = event.getInput();
            in.leftImpulse = in.forwardImpulse = 0.0F;
            in.up = in.down = in.left = in.right = false;
            in.jumping = in.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void onCamera(ComputeCameraAngles event) {
        if (on && event.getCamera().getEntity() == Minecraft.getInstance().player) {
            long nowN = System.nanoTime();
            double dt = Math.min(0.05, (nowN - lastNanos) / 1.0E9);
            lastNanos = nowN;
            double t = (age + event.getPartialTick()) / 20.0;
            float wantPitch;
            float wantRoll;
            double k;
            if (t < 0.2) {
                wantPitch = 60.0F;
                wantRoll = -4.0F;
                k = 22.0;
            } else if (t < 0.7) {
                wantPitch = 60.0F + (float)(2.0 * Math.sin(t * 9.0));
                wantRoll = -4.0F + (float)(1.5 * Math.sin(t * 13.0));
                k = 10.0;
            } else if (t < 1.4) {
                wantPitch = 55.0F + (float)(6.0 * Math.sin(t * 3.0));
                wantRoll = (float)(12.0 * Math.sin((t - 0.7) * 2.2));
                k = 2.5;
            } else if (t < 4.2) {
                wantPitch = 80.0F;
                wantRoll = 14.0F;
                k = t < 2.0 ? 6.0 : 3.0;
            } else if (t < 6.1) {
                wantPitch = 68.0F + (float)(4.0 * Math.sin(t * 1.7));
                wantRoll = 10.0F + (float)(2.0 * Math.sin(t * 1.1));
                k = 1.5;
            } else {
                wantPitch = event.getPitch();
                wantRoll = 0.0F;
                k = 3.0;
            }

            float f = (float)(1.0 - Math.exp(-k * dt));
            pitch = Mth.lerp(f, pitch, wantPitch);
            roll = Mth.lerp(f, roll, wantRoll);
            float weight = (float)(t < 6.1 ? 1.0 : Mth.clamp(1.0 - (t - 6.1) / 1.4000000000000004, 0.0, 1.0));
            double shake = t < 0.7 ? 2.2 * Math.exp(-t * 3.0) + 0.4 : 0.0;
            event.setPitch(Mth.lerp(weight, event.getPitch(), pitch) + (float)(Math.sin(t * 61.0) * shake));
            event.setRoll(event.getRoll() + roll * weight + (float)(Math.sin(t * 47.0 + 1.0) * shake));
        }
    }

    private static double lids(double t) {
        if (t < 0.7) {
            return 0.0;
        } else if (t < 1.4) {
            return 0.35 * (t - 0.7) / 0.7 + 0.15 * Math.max(0.0, Math.sin((t - 0.7) * 14.0));
        } else if (t < 2.0) {
            return 0.35 + 0.65 * smooth((t - 1.4) / 0.6000000000000001);
        } else if (t < 4.2) {
            return 1.0;
        } else {
            double[][] keys = new double[][]{{4.2, 1.0}, {4.6, 0.45}, {4.85, 1.0}, {5.3, 0.25}, {5.45, 0.9}, {5.9, 0.0}};

            for (int i = 0; i + 1 < keys.length; i++) {
                if (t < keys[i + 1][0]) {
                    return Mth.lerp(smooth((t - keys[i][0]) / (keys[i + 1][0] - keys[i][0])), keys[i][1], keys[i + 1][1]);
                }
            }

            return 0.0;
        }
    }

    private static double smooth(double u) {
        u = Mth.clamp(u, 0.0, 1.0);
        return u * u * (3.0 - 2.0 * u);
    }

    public static void renderLids(GuiGraphics g, DeltaTracker delta) {
        float pt = delta.getGameTimeDeltaPartialTick(false);
        if (on) {
            double c = lids((age + pt) / 20.0);
            if (!(c <= 0.001)) {
                int w = g.guiWidth();
                int h = g.guiHeight();
                int soft = Math.max(4, h / 10);
                int lid = (int)Math.ceil((h / 2.0 + soft) * c);
                g.fill(0, 0, w, lid - soft, -16777216);
                g.fillGradient(0, Math.max(0, lid - soft), w, lid, -16777216, 0);
                g.fill(0, h - lid + soft, w, h, -16777216);
                g.fillGradient(0, h - lid, w, Math.min(h, h - lid + soft), 0, -16777216);
                if (c > 0.97) {
                    g.fill(0, 0, w, h, -16777216);
                }
            }
        }
    }
}
