package com.dadjo.tripode.client;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.net.FarTripod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class FarTripods {
    private static final Map<Integer, FarTripods.Ghost> ghosts = new HashMap<>();
    private static ClientLevel level;
    private static final int FORGET_AFTER = 40;

    private FarTripods() {
    }

    public static void receive(FarTripod p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            if (mc.level != level) {
                ghosts.clear();
                level = mc.level;
            }

            FarTripods.Ghost g = ghosts.get(p.id());
            if (g == null) {
                TripodEntity e = (TripodEntity)((EntityType)Tripode.TRIPOD.get()).create(mc.level);
                if (e == null) {
                    return;
                }

                e.moveTo(p.x(), p.y(), p.z(), p.yaw(), 0.0F);
                e.setYHeadRot(p.yaw());
                g = new FarTripods.Ghost();
                g.e = e;
                ghosts.put(p.id(), g);
            }

            g.target = new Vec3(p.x(), p.y(), p.z());
            g.yaw = p.yaw();
            g.heard = 0;
            g.e.applyFar(p);
        }
    }

    public static boolean shown(int id) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getEntity(id) instanceof TripodEntity t && t.footsReady() ? true : ghosts.containsKey(id);
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level == level) {
            Iterator<FarTripods.Ghost> it = ghosts.values().iterator();

            while (it.hasNext()) {
                FarTripods.Ghost g = it.next();
                if (++g.heard > 40) {
                    it.remove();
                } else {
                    TripodEntity e = g.e;
                    e.xo = e.getX();
                    e.yo = e.getY();
                    e.zo = e.getZ();
                    e.yRotO = e.getYRot();
                    e.yHeadRotO = e.getYHeadRot();
                    Vec3 at = e.position().lerp(g.target, 0.4);
                    e.setPos(at.x, at.y, at.z);
                    float yaw = Mth.rotLerp(0.3F, e.getYRot(), g.yaw);
                    e.setYRot(yaw);
                    e.setYHeadRot(yaw);
                    e.tickCount++;
                    e.updateParts();
                }
            }
        } else {
            ghosts.clear();
            level = mc.level;
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_ENTITIES && !ghosts.isEmpty() && !VisionClient.alone()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                Vec3 cam = event.getCamera().getPosition();
                double far = mc.gameRenderer.getDepthFar() * 0.8;
                BufferSource buffers = mc.renderBuffers().bufferSource();
                EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
                float fogStart = RenderSystem.getShaderFogStart();
                float fogEnd = RenderSystem.getShaderFogEnd();

                for (Entry<Integer, FarTripods.Ghost> entry : ghosts.entrySet()) {
                    if (!(mc.level.getEntity(entry.getKey()) instanceof TripodEntity real && real.footsReady())) {
                        TripodEntity e = entry.getValue().e;
                        Vec3 rel = e.getPosition(pt).subtract(cam);
                        double dist = rel.length();
                        if (!(dist < 1.0)) {
                            double shown = Math.min(dist, far);
                            float s = (float)(shown / dist);
                            if (FarView.visible(event.getFrustum(), cam, s, e.getBoundingBoxForCulling(), e.syncedSpot(), 30.0)) {
                                RenderSystem.setShaderFogStart((float)(shown * 0.9));
                                RenderSystem.setShaderFogEnd((float)(shown * 3.2));
                                PoseStack ps = new PoseStack();
                                ps.scale(s, s, s);
                                dispatcher.render(e, rel.x, rel.y, rel.z, e.getViewYRot(pt), pt, ps, buffers, LightTexture.pack(0, 12));
                                buffers.endBatch();
                            }
                        }
                    }
                }

                RenderSystem.setShaderFogStart(fogStart);
                RenderSystem.setShaderFogEnd(fogEnd);
            }
        }
    }

    private static final class Ghost {
        TripodEntity e;
        Vec3 target;
        float yaw;
        int heard;
    }
}
