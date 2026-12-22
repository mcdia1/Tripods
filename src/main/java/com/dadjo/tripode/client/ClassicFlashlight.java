package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.item.FlashlightItem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Vector3f;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class ClassicFlashlight {
    private static final double MOUTH = 0.05;
    private static final double BRIGHT = 1.6;
    private static final double SCALE = 1.5;
    private static final Map<Integer, BeamLight> pools = new HashMap<>();
    private static final double NDC_X = 0.354;
    private static final double NDC_Y = -0.524;
    private static final double DEPTH = 0.6;

    private ClassicFlashlight() {
    }

    private static Vec3 heldGlass(Minecraft mc, Camera camera, Player p, InteractionHand hand, Vec3 cam, Vec3 look) {
        double t = Math.tan(Math.toRadians(((Integer)mc.options.fov().get()).intValue()) / 2.0);
        double aspect = (double)mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        Vector3f l = camera.getLeftVector();
        Vector3f u = camera.getUpVector();
        double side = FlashlightItem.rightSide(p, hand) ? 1.0 : -1.0;
        Vec3 left = new Vec3(l.x(), l.y(), l.z());
        Vec3 up = new Vec3(u.x(), u.y(), u.z());
        return cam.add(look.scale(0.6)).add(left.scale(-side * 0.6 * 0.354 * t * aspect)).add(up.scale(-0.3144 * t));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_ENTITIES) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && TripodeConfig.classicLight()) {
                float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                Camera camera = event.getCamera();
                Vec3 cam = camera.getPosition();
                BufferSource buffers = mc.renderBuffers().bufferSource();
                EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
                Set<Integer> seen = new HashSet<>();

                for (Player p : mc.level.players()) {
                    InteractionHand hand = FlashlightItem.litHand(p);
                    if (hand != null && !p.isSpectator() && p.isAlive() && (!VisionClient.alone() || p == mc.player) && !(p.distanceToSqr(cam) > 25600.0)) {
                        boolean mine = p == mc.player && mc.options.getCameraType().isFirstPerson();
                        Vec3 base;
                        Vec3 look;
                        if (mine) {
                            base = cam;
                            Vector3f lv = camera.getLookVector();
                            look = new Vec3(lv.x(), lv.y(), lv.z());
                        } else {
                            base = p.getEyePosition(pt);
                            look = p.getViewVector(pt);
                        }

                        Vec3 eye = mine ? heldGlass(mc, camera, p, hand, cam, look) : FlashlightItem.glass(p, hand, base, look);
                        look = FlashlightItem.aim(p, base, look, eye);
                        BlockHitResult hit = mc.level.clip(new ClipContext(eye, eye.add(look.scale(32.0)), Block.VISUAL, Fluid.NONE, p));
                        boolean lands = hit.getType() == Type.BLOCK;
                        double len = lands ? eye.distanceTo(hit.getLocation()) : 32.0;
                        Vec3 u = TripodRenderer.perp(new Vec3(0.0, 1.0, 0.0), look);
                        Vec3 v = look.cross(u);
                        BeamLight pool = pools.computeIfAbsent(p.getId(), k -> new BeamLight(0.36));
                        seen.add(p.getId());
                        ClassicLight.Lamp lamp = new ClassicLight.Lamp(eye, look, len, lands, pool, 0.36, 0.05, 1.6, 1.5, true);
                        PoseStack ps = new PoseStack();
                        ClassicLight.shaftScale = 0.0;
                        ClassicLight.noGlass = p == mc.player;
                        ClassicLight.hazeOnly = true;
                        ClassicLight.render(p, pt, ps, buffers, cam, new ClassicLight.Lamp[]{lamp}, 1.0, dispatcher);
                        ClassicLight.shaftScale = 1.0;
                        ClassicLight.noGlass = false;
                        ClassicLight.hazeOnly = false;
                        buffers.endBatch();
                    }
                }

                pools.keySet().retainAll(seen);
            }
        }
    }
}
