package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class UndrawnLights {
    private UndrawnLights() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_SKY) {
            TripodRenderer.frame++;
        } else if (event.getStage() == Stage.AFTER_ENTITIES && !VisionClient.alone()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                Vec3 cam = event.getCamera().getPosition();
                BufferSource buffers = mc.renderBuffers().bufferSource();
                PoseStack ps = new PoseStack();

                for (Entity en : mc.level.entitiesForRendering()) {
                    if (en instanceof TripodEntity t) {
                        TripodRenderer.lightUndrawn(t, pt, ps, buffers, cam);
                    }
                }

                buffers.endBatch();
            }
        }
    }
}
