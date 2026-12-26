package com.dadjo.tripode.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Capture only the base model in its actual render pose, before the renderer pops its matrix. */
final class ThermalLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private ThermalLayer(LivingEntityRenderer<T, M> renderer) { super(renderer); }

    private static <T extends LivingEntity, M extends EntityModel<T>> void attach(LivingEntityRenderer<T, M> renderer) {
        renderer.addLayer(new ThermalLayer<>(renderer));
    }

    static void register(EntityRenderersEvent.AddLayers event) {
        for (var type : event.getEntityTypes()) {
            if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?> renderer) attach(renderer);
        }
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof LivingEntityRenderer<?, ?> renderer) attach(renderer);
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing,
                       float amount, float pt, float age, float yaw, float pitch) {
        if (ThermalRenderer.collecting(entity)) {
            ThermalRenderer.capture(pose, getParentModel(), entity, getTextureLocation(entity));
        }
    }
}
