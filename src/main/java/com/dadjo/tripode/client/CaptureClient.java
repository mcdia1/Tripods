package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.crawler.CrawlerRig;
import com.dadjo.tripode.crawler.Strike;
import com.dadjo.tripode.crawler.Struggle;
import com.dadjo.tripode.entity.TripodEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class CaptureClient {
    static final ResourceLocation POST = Ids.of("tripode", "shaders/post/capture.json");
    static final ResourceLocation PROMPT = Ids.of("tripode", "capture");
    private static final double HOLD_DISTANCE = 3.2;
    private static final double HOLD_UP = 0.7;
    private static final float LYING_ROLL = 78.0F;
    private static CrawlerEntity mob;
    private static int age;
    private static int landedAt;
    private static int lastHeartbeat;
    private static boolean pinned;
    private static boolean released;
    private static boolean landed;
    private static boolean risen;
    private static boolean cameraLocked;
    private static boolean screamed;
    private static boolean rang;
    private static boolean jumpWasDown;
    private static Vec3 from;
    private static Vec3 held;
    private static float camYaw;
    private static float camPitch;
    private static float roll;
    private static float lyingYaw;
    private static float lastHealth;
    private static long lastNanos;
    private static double landedTime;
    private static double releasedTime;
    private static double heave;
    private static CameraType savedCamera;
    private static TripodEntity grabbedBy;
    private static Vec3 liftFrom;
    private static boolean coiledSound;

    private CaptureClient() {
    }

    private static boolean takenOver(double t) {
        return mob != null && t >= 0.2 && !risen;
    }

    private static boolean onSpike(double t) {
        return mob != null && t >= 0.2 && !released && grabbedBy == null;
    }

    private static double grabT(float pt) {
        return grabbedBy == null ? -1.0 : grabbedBy.grabTime(pt);
    }

    private static Vec3 roots() {
        TripodRig r = grabbedBy.rig;
        return r != null && r.hull != null ? r.hull.add(r.up.scale(-11.7)) : grabbedBy.hullCenter().subtract(0.0, 11.7, 0.0);
    }

    @SubscribeEvent
    public static void onClientTick(Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me != null && mc.level != null && me.isAlive()) {
            if (mob == null) {
                for (CrawlerEntity c : mc.level.getEntitiesOfClass(CrawlerEntity.class, me.getBoundingBox().inflate(24.0))) {
                    if (c.strikeVictimId() == me.getId()) {
                        begin(mc, c);
                        break;
                    }
                }
            } else if (!mc.isPaused()) {
                age++;
                double t = age / 20.0;
                heave *= 0.8;
                if (!released) {
                    boolean spiked = !mob.isRemoved() && !mob.isDeadOrDying() && mob.strikeVictimId() == me.getId();
                    if (grabbedBy == null) {
                        for (TripodEntity tr : mc.level.getEntitiesOfClass(TripodEntity.class, me.getBoundingBox().inflate(200.0))) {
                            if (tr.grabVictimId() == me.getId()) {
                                grabbedBy = tr;
                            }
                        }
                    } else if (grabbedBy.isRemoved() || grabbedBy.grabVictimId() != me.getId()) {
                        grabbedBy = null;
                    }

                    if (!spiked && grabbedBy == null) {
                        letGo(me, t, new Vec3(0.0, -0.2, 0.0));
                    }

                    if (grabbedBy != null && !coiledSound && grabT(0.0F) >= 4.0) {
                        coiledSound = true;
                        inEars(SoundEvents.WARDEN_ATTACK_IMPACT, 0.5F, 1.0F, 2);
                        inEars(SoundEvents.PLAYER_HURT, 0.6F, 1.0F, 1);
                    }
                }

                sounds(me, t);
                if (landed && t - landedTime > 5.4) {
                    finish();
                }

                if (released && !landed && t - releasedTime > 6.0) {
                    finish();
                }
            }
        } else {
            if (mob != null) {
                finish();
            }
        }
    }

    private static void sounds(LocalPlayer me, double t) {
        if (!(t < 0.2)) {
            if (!released) {
                int every = Mth.clamp((int)(14.0 - (t - 0.2) * 0.25 - heave * 4.0), 7, 14);
                if (age - lastHeartbeat >= every) {
                    lastHeartbeat = age;
                    inEars(SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.0F, 1);
                }

                if (me.getHealth() < lastHealth - 0.01F) {
                    inEars(SoundEvents.PLAYER_HURT, 0.7F, 1.0F, 2);
                }

                lastHealth = me.getHealth();
            }

            if (!screamed && t >= 2.3) {
                screamed = true;
                inEars((SoundEvent)Tripode.SCREAM.get(), 1.0F, 1.0F, 3);
            }

            if (!rang && t >= 3.5) {
                rang = true;
                inEars(SoundEvents.BELL_RESONATE, 2.0F, 0.3F, 1);
            }

            if (landed && t - landedTime < 3.0 && (age - landedAt) % 14 == 0) {
                inEars(SoundEvents.WARDEN_HEARTBEAT, 0.9F, 1.0F, 1);
            }
        }
    }

    static void inEars(SoundEvent sound, float pitch, float volume, int copies) {
        for (int i = 0; i < copies; i++) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }
    }

    private static void begin(Minecraft mc, CrawlerEntity c) {
        mob = c;
        grabbedBy = null;
        liftFrom = null;
        coiledSound = false;
        age = Math.max(0, (int)(c.captureTime(0.0F) * 20.0));
        rang = false;
        screamed = false;
        cameraLocked = false;
        risen = false;
        landed = false;
        released = false;
        pinned = false;
        held = null;
        from = null;
        roll = 0.0F;
        heave = 0.0;
        lastHealth = mc.player.getHealth();
        mc.gameRenderer.loadEffect(POST);
    }

    private static void finish() {
        Minecraft mc = Minecraft.getInstance();
        PostChain chain = mc.gameRenderer.currentEffect();
        if (chain != null && chain.getName().equals(POST.toString())) {
            mc.gameRenderer.shutdownEffect();
        }

        if (savedCamera != null) {
            mc.options.setCameraType(savedCamera);
        }

        savedCamera = null;
        if (mc.player != null) {
            mc.player.setForcedPose(null);
        }

        mob = null;
        grabbedBy = null;
    }

    @SubscribeEvent
    public static void onPlayerTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mob != null && event.getEntity() == mc.player) {
            LocalPlayer me = mc.player;
            double t = age / 20.0;
            if (!(t < 0.2)) {
                if (!pinned && !released) {
                    pin(mc, me);
                }

                me.resetFallDistance();
                if (released) {
                    if (!landed && me.onGround()) {
                        land(me, t);
                    }

                    if (landed && !risen) {
                        me.setDeltaMovement(0.0, Math.min(0.0, me.getDeltaMovement().y), 0.0);
                        if (t - landedTime > 3.2) {
                            me.setForcedPose(null);
                        }
                    }
                } else {
                    double g = grabT(0.0F);
                    if (g >= 4.0) {
                        if (liftFrom == null) {
                            liftFrom = me.position();
                        }

                        Vec3 roots = roots();
                        Vec3 under = roots.subtract(0.0, 3.2, 0.0);
                        double u = ease((g - 4.0) / 6.0);
                        Vec3 target = liftFrom.lerp(under, u).add(Math.sin(age * 0.11) * 0.4 * u, 0.0, Math.cos(age * 0.09) * 0.4 * u);
                        if (g > 10.0) {
                            target = under.lerp(roots.add(0.0, 1.0, 0.0), ease(g - 10.0));
                        }

                        me.setPos(target);
                        me.setDeltaMovement(Vec3.ZERO);
                        me.setOnGround(false);
                    } else {
                        Vec3 sagged = from.add(0.0, 0.3, 0.0);
                        Vec3 target;
                        if (t < 1.6) {
                            target = from.lerp(sagged, ease((t - 0.2) / 1.4000000000000001));
                        } else {
                            Vec3 spot = holdSpot(mc, me);
                            held = held == null ? spot : held.lerp(spot, 0.35);
                            if (t < 2.3) {
                                double u = ease((t - 1.6) / 0.6999999999999997);
                                target = sagged.lerp(held, u).add(0.0, Math.sin(u * Math.PI) * 0.4, 0.0);
                            } else {
                                target = held.add(0.0, Math.sin(age * 0.45) * 0.06 + heave * 0.15 * Math.sin(age * 2.1), 0.0);
                            }
                        }

                        if (mc.level.noCollision(me, me.getBoundingBox().move(target.subtract(me.position())))) {
                            me.setPos(target);
                        }

                        me.setDeltaMovement(Vec3.ZERO);
                        me.setOnGround(false);
                    }
                }
            }
        }
    }

    private static void letGo(LocalPlayer me, double t, Vec3 velocity) {
        pinned = false;
        released = true;
        releasedTime = t;
        me.setDeltaMovement(velocity);
    }

    private static void pin(Minecraft mc, LocalPlayer me) {
        pinned = true;
        from = me.position();
        if (me.getAbilities().flying) {
            me.getAbilities().flying = false;
            me.onUpdateAbilities();
        }

        me.setSprinting(false);
        savedCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        inEars(SoundEvents.PLAYER_HURT, 0.75F, 1.0F, 2);
    }

    private static void land(LocalPlayer me, double t) {
        landed = true;
        landedAt = age;
        landedTime = t;
        me.setForcedPose(Pose.SWIMMING);
        Vec3 away = me.position().subtract(mob.position());
        lyingYaw = (float)(Mth.atan2(-away.x, away.z) * (180.0F / (float)Math.PI));
        inEars(SoundEvents.PLAYER_BIG_FALL, 0.6F, 1.0F, 3);
    }

    private static Vec3 holdSpot(Minecraft mc, LocalPlayer me) {
        CrawlerRig r = mob.rig;
        if (r != null && r.center != null) {
            Vec3 n = r.up;
            Vec3 to = r.fwd.subtract(n.scale(r.fwd.dot(n)));
            to = to.lengthSqr() < 0.001 ? r.fwd : to.normalize();
            double d = 3.2;
            BlockHitResult hit = mc.level.clip(new ClipContext(r.center, r.center.add(to.scale(d + 0.5)), Block.COLLIDER, Fluid.NONE, me));
            if (hit.getType() != Type.MISS) {
                d = Math.max(1.4, hit.getLocation().distanceTo(r.center) - 0.5);
            }

            Vec3 feet = r.center.add(to.scale(d)).add(n.scale(0.7)).subtract(0.0, me.getEyeHeight(), 0.0);

            for (double up = 0.0; up <= 2.0; up += 0.5) {
                Vec3 p = feet.add(0.0, up, 0.0);
                if (mc.level.noCollision(me, me.getBoundingBox().move(p.subtract(me.position())))) {
                    return p;
                }
            }

            return me.position();
        } else {
            return me.position();
        }
    }

    private static void heave() {
        heave = Math.min(2.0, heave + 1.0);
        inEars(SoundEvents.PLAYER_ATTACK_WEAK, 0.6F + (float)Math.random() * 0.2F, 0.8F, 1);
        PacketDistributor.sendToServer(new Struggle(), new CustomPacketPayload[0]);
    }

    @SubscribeEvent
    public static void onKeys(InteractionKeyMappingTriggered event) {
        double t = age / 20.0;
        if (takenOver(t)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (event.isAttack() && onSpike(t)) {
                heave();
            }
        }
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        double t = age / 20.0;
        if (takenOver(t)) {
            Input in = event.getInput();
            boolean jump = in.jumping;
            if (jump && !jumpWasDown && onSpike(t)) {
                heave();
            }

            jumpWasDown = jump;
            in.leftImpulse = in.forwardImpulse = 0.0F;
            in.up = in.down = in.left = in.right = false;
            in.jumping = in.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void onCamera(ComputeCameraAngles event) {
        if (mob != null && event.getCamera().getEntity() == Minecraft.getInstance().player) {
            double t = (age + event.getPartialTick()) / 20.0;
            long now = System.nanoTime();
            double dt = Math.min(0.05, (now - lastNanos) / 1.0E9);
            lastNanos = now;
            updateScreen(t);
            if (!(t < 0.2) && !risen) {
                if (!cameraLocked) {
                    cameraLocked = true;
                    camYaw = event.getYaw();
                    camPitch = event.getPitch();
                }

                double shake = 4.0 * Math.exp(-(t - 0.2) * 9.0)
                    + Strike.key(t, 0.4, 0.5, 2.1, 0.5, 2.3, 0.0)
                    + Strike.key(t, 2.3, 0.0, 2.4, 1.8, 3.4, 1.4, 3.55, 0.0)
                    + (t > 3.5 && !released ? 0.6 : 0.0)
                    + heave * 2.5;
                LocalPlayer me = Minecraft.getInstance().player;
                if (landed) {
                    double lying = t - landedTime;
                    double up = ease((lying - 3.0) / 1.4);
                    shake += 7.0 * Math.exp(-lying * 7.0);
                    float rollT = 78.0F * (float)(1.0 - up);
                    float pitchT = (float)((6.0 + 3.0 * Math.sin(lying * 0.9)) * (1.0 - up));
                    float yawT = lyingYaw + (float)(3.0 * Math.sin(lying * 0.7) * (1.0 - up));
                    float f = (float)(1.0 - Math.exp(-(lying < 3.0 ? 22 : 8) * dt));
                    camYaw = Mth.rotLerp(f, camYaw, yawT);
                    camPitch = Mth.lerp(f, camPitch, pitchT);
                    roll = Mth.lerp(f, roll, rollT);
                    if (up >= 1.0 && Math.abs(roll) < 0.5) {
                        risen = true;
                    }
                } else if (grabbedBy != null) {
                    TripodRig gr = grabbedBy.rig;
                    Vec3 mouth = gr != null && gr.hull != null ? gr.hull.add(gr.up.scale(-16.72F)) : roots();
                    Vec3 d = mouth.subtract(event.getCamera().getPosition());
                    float yaw = (float)(Mth.atan2(-d.x, d.z) * (180.0F / (float)Math.PI));
                    float pitch = (float)(-Math.atan2(d.y, d.horizontalDistance()) * (180.0F / (float)Math.PI));
                    float f = (float)(1.0 - Math.exp(-2.5 * dt));
                    camYaw = Mth.rotLerp(f, camYaw, yaw + (float)(6.0 * Math.sin(t * 0.7)));
                    camPitch = Mth.lerp(f, camPitch, pitch);
                    roll = Mth.lerp(f, roll, (float)(14.0 * Math.sin(t * 0.45)));
                } else if (!released && mob.rig != null && mob.rig.head != null) {
                    Vec3 look = lookPoint(mob.rig, t);
                    if (look != null) {
                        Vec3 d = look.subtract(event.getCamera().getPosition());
                        float yaw = (float)(Mth.atan2(-d.x, d.z) * (180.0F / (float)Math.PI));
                        float pitch = (float)(-Math.atan2(d.y, d.horizontalDistance()) * (180.0F / (float)Math.PI));
                        float f = (float)(1.0 - Math.exp(-(t < 2.3 ? 7 : (t < 3.5 ? 25 : 4)) * dt));
                        camYaw = Mth.rotLerp(f, camYaw, yaw);
                        camPitch = Mth.lerp(f, camPitch, pitch);
                    }

                    if (t > 3.5) {
                        roll = Mth.lerp((float)(1.0 - Math.exp(-2.0 * dt)), roll, (float)(10.0 * Math.sin(t * 0.6)));
                    }
                }

                if (me != null) {
                    me.setYRot(camYaw);
                    me.setXRot(Mth.clamp(camPitch, -90.0F, 90.0F));
                }

                event.setYaw(camYaw + (float)(shake * wobble(t * 37.0)));
                event.setPitch(camPitch + (float)(shake * wobble(t * 41.0 + 9.0)));
                event.setRoll(roll + (float)(0.7 * shake * wobble(t * 29.0 + 5.0)));
            }
        }
    }

    private static Vec3 lookPoint(CrawlerRig r, double t) {
        if (r.strikeLeg >= 0 && !(t >= 2.0)) {
            CrawlerRig.Leg l = r.legs[r.strikeLeg];
            if (t < 0.45 || l.tip == null) {
                return null;
            } else if (t < 1.15) {
                return l.tip;
            } else if (t < 1.45) {
                return l.tip.lerp(l.knee, ease((t - 1.15) / 0.30000000000000004));
            } else {
                return t < 1.7 ? l.knee.lerp(l.hip, ease((t - 1.45) / 0.25)) : l.hip.lerp(r.head, ease((t - 1.7) / 0.30000000000000004));
            }
        } else {
            return r.head;
        }
    }

    private static void updateScreen(double t) {
        PostChain chain = Minecraft.getInstance().gameRenderer.currentEffect();
        if (chain != null && chain.getName().equals(POST.toString())) {
            double flash = t < 0.2 ? 0.0 : Math.exp(-(t - 0.2) * 5.0);
            double carried = t > 3.5 && !released ? Mth.clamp((t - 3.5) / 20.0, 0.0, 1.0) : 0.0;
            double beat = Math.exp(-((age - lastHeartbeat) % 14) * 0.5);
            double hurt = t < 0.2 ? 0.0 : (released ? 0.3 : 0.4 + 0.25 * carried + 0.15 * beat);
            double dizzy = Strike.key(t, 0.3, 0.0, 0.9, 0.25, 2.1, 0.25, 2.3, 0.0) + 0.2 + 0.4 * carried;
            double g = grabT(0.0F);
            if (g >= 4.0) {
                double up = Mth.clamp((g - 4.0) / 7.0, 0.0, 1.0);
                hurt = Math.max(hurt, 0.55 + 0.45 * up);
                dizzy = Math.max(dizzy, 0.5 + 0.5 * up);
            }

            if (released) {
                dizzy = 0.3;
            }

            if (landed) {
                double lying = t - landedTime;
                hurt = 0.9 * Strike.key(lying, 0.0, 1.0, 3.0, 0.8, 4.4, 0.0);
                dizzy = Strike.key(lying, 0.0, 1.0, 3.0, 0.9, 5.4, 0.0);
            }

            chain.setUniform("Scream", (float)Strike.key(t, 2.32, 0.0, 2.4, 1.0, 3.4, 0.85, 3.55, 0.0));
            chain.setUniform("Bleed", (float)Math.max(flash, hurt));
            chain.setUniform("Dizzy", (float)Math.min(1.0, dizzy));
            chain.setUniform("Clock", (float)t);
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFov event) {
        if (mob != null && event.usedConfiguredFov()) {
            double t = (age + event.getPartialTick()) / 20.0;
            if (!(t < 0.2)) {
                double punch = -10.0 * Math.exp(-(t - 0.2) * 6.0);
                double fov = punch + Strike.key(t, 0.4, 0.0, 1.0, -7.0, 2.0, -7.0, 2.3, 0.0) + Strike.key(t, 2.3, 0.0, 2.45, 14.0, 3.4, 12.0, 3.6, 0.0);
                if (t > 3.5 && !released) {
                    fov += 3.0 * Math.sin(t * 1.1) - heave * 3.0;
                }

                if (landed) {
                    fov += 5.0 * Math.sin((t - landedTime) * 1.3) * Strike.key(t - landedTime, 0.0, 1.0, 3.0, 1.0, 4.4, 0.0);
                }

                event.setFOV(event.getFOV() + fov);
            }
        }
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (takenOver(age / 20.0)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onHud(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (takenOver(age / 20.0) && !event.getName().equals(PROMPT)) {
            event.setCanceled(true);
        }
    }

    public static void renderPrompt(GuiGraphics g, DeltaTracker delta) {
        double t = age / 20.0;
        double gt = grabT(delta.getGameTimeDeltaPartialTick(false));
        if (gt > 8.4) {
            Minecraft mc = Minecraft.getInstance();
            int red = (int)(90.0 * Mth.clamp((gt - 8.4) / 1.3, 0.0, 1.0));
            g.fill(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), red << 24 | 9046534);
        }

        if (gt > 9.5) {
            Minecraft mc = Minecraft.getInstance();
            int a = (int)(255.0 * Mth.clamp((gt - 9.5) / 1.2, 0.0, 1.0));
            g.fill(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), a << 24);
        }

        if (onSpike(t) && !(t < 1.6)) {
            Minecraft mc = Minecraft.getInstance();
            int w = mc.getWindow().getGuiScaledWidth();
            int h = mc.getWindow().getGuiScaledHeight();
            Component text = Component.translatable("tripode.capture.struggle");
            int alpha = (int)(170.0 + 85.0 * Math.sin(t * 6.0));
            g.drawCenteredString(mc.font, text, w / 2, h - 52, alpha << 24 | 15259856);
            int bw = 120;
            int x = w / 2 - bw / 2;
            int y = h - 38;
            g.fill(x - 1, y - 1, x + bw + 1, y + 6, -1879048192);
            g.fill(x, y, x + (int)(bw * mob.struggleGauge()), y + 5, -525328352);
        }
    }

    private static double wobble(double x) {
        return (Math.sin(x) + Math.sin(2.3 * x + 1.0)) / 2.0;
    }

    private static double ease(double t) {
        t = Mth.clamp(t, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
