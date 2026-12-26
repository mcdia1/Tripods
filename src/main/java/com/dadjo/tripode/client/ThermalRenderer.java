package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

@EventBusSubscriber(modid = "tripode", value = Dist.CLIENT)
public final class ThermalRenderer {
    private record Source(ResourceLocation texture, float heat, MeshData mesh, AABB bounds) {}
    private static final List<Source> sources = new ArrayList<>();
    private static ShaderInstance palette, maskShader;
    private static TextureTarget mask, output;
    private static ByteBufferBuilder storage;
    private static boolean enabled, collecting;
    private static long frameStart, elapsed;
    private static int frames;

    static boolean enabled() { return enabled; }

    static void shaders(RegisterShadersEvent event) {
        release();
        maskShader = palette = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Ids.of("tripode", "thermal"),
                DefaultVertexFormat.POSITION_TEX), s -> palette = s);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Ids.of("tripode", "thermal_mask"),
                DefaultVertexFormat.NEW_ENTITY), s -> maskShader = s);
        } catch (IOException | RuntimeException ex) {
            LogUtils.getLogger().warn("Scanner shaders unavailable", ex);
        }
    }

    static void toggle() {
        if (enabled) off();
        else {
            enabled = true;
            frames = 0;
            elapsed = 0;
        }
    }

    static void off() {
        enabled = false;
        frames = 0;
        elapsed = 0;
        release();
    }

    private static void release() {
        collecting = false;
        sources.clear();
        if (storage != null) storage.close();
        if (mask != null) mask.destroyBuffers();
        if (output != null) output.destroyBuffers();
        storage = null;
        mask = output = null;
    }

    private static void fail(Exception failure) {
        if (failure != null) LogUtils.getLogger().warn("Scanner thermal pass disabled", failure);
        off();
        var mc = Minecraft.getInstance();
        mc.getMainRenderTarget().bindWrite(true);
        if (mc.player != null) mc.player.displayClientMessage(Component.translatable("tripode.scanner.unavailable"), true);
    }

    static boolean collecting(LivingEntity e) {
        if (!collecting || !enabled || !e.isAlive() || e.isSpectator() || e.isInvisible()) return false;
        Minecraft mc = Minecraft.getInstance();
        return e != mc.player && e != PilotClient.piloted() && !e.isInvisibleTo(mc.player);
    }

    static void capture(PoseStack pose, EntityModel<?> model, LivingEntity e, ResourceLocation texture) {
        try {
            var b = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            PoseStack copy = new PoseStack();
            copy.last().pose().set(pose.last().pose());
            copy.last().normal().set(pose.last().normal());
            model.renderToBuffer(copy, b, 0, 0, -1);
            MeshData mesh = b.build();
            if (mesh != null) sources.add(new Source(texture, ThermalProfile.of(e), mesh, e.getBoundingBox()));
        } catch (RuntimeException ex) {
            fail(ex);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(RenderLevelStageEvent event) {
        if (!PilotClient.observing()) {
            if (enabled) off();
            return;
        }
        if (event.getStage() == Stage.AFTER_SKY) {
            frameStart = System.nanoTime();
            if (!enabled) return;
            if (Shaders.active() || palette == null || maskShader == null) {
                fail(null);
                return;
            }
            if (storage == null) storage = new ByteBufferBuilder(262144);
            storage.discard();
            sources.clear();
            collecting = true;
        } else if (event.getStage() == Stage.AFTER_LEVEL) {
            int count = sources.size();
            if (enabled) {
                if (!collecting) {
                    fail(null);
                    return;
                }
                collecting = false;
                try {
                    compose(event);
                } catch (RuntimeException ex) {
                    fail(ex);
                } finally {
                    sources.clear();
                }
            }
            if (frameStart != 0) {
                elapsed += System.nanoTime() - frameStart;
                frameStart = 0;
                if (++frames == 120) {
                    long bytes = mask == null ? 0 : (long)mask.width * mask.height * (mask.isStencilEnabled() ? 13 : 9);
                    LogUtils.getLogger().debug("Scanner {} average {} ms/frame, target bytes {}, model count {}",
                        enabled ? "thermal" : "optical", elapsed / 120_000_000.0, bytes, count);
                    elapsed = frames = 0;
                }
            }
        }
    }

    private static void targets(RenderTarget main) {
        if (!main.useDepth || main.getDepthTextureId() <= 0 || main.width <= 0 || main.height <= 0)
            throw new IllegalStateException("No scene depth");
        if (mask != null && main.width == mask.width && main.height == mask.height
            && mask.isStencilEnabled() == main.isStencilEnabled()) return;
        if (mask != null) mask.destroyBuffers();
        if (output != null) output.destroyBuffers();
        mask = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (main.isStencilEnabled()) mask.enableStencil();
        RenderSystem.bindTexture(mask.getColorTextureId());
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, main.width, main.height,
            0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, null);
        mask.bindWrite(false);
        mask.checkStatus();
        mask.setClearColor(0, 0, 0, 0);
        output = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
    }

    private static void compose(RenderLevelStageEvent event) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        var oldShader = RenderSystem.getShader();
        int tex0 = RenderSystem.getShaderTexture(0), tex1 = RenderSystem.getShaderTexture(1), tex2 = RenderSystem.getShaderTexture(2);
        try {
            targets(main);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            mask.clear(Minecraft.ON_OSX);
            mask.copyDepthFrom(main);
            if (GL11.glGetError() != GL11.GL_NO_ERROR) throw new IllegalStateException("Unreliable scene depth");
            mask.bindWrite(true);
            RenderSystem.setShader(() -> maskShader);
            maskShader.safeGetUniform("CameraView").set(event.getModelViewMatrix());
            maskShader.safeGetUniform("CameraProjection").set(event.getProjectionMatrix());
            var blocks = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            var materials = new ThermalMaterials(blocks);
            var camera = event.getCamera().getPosition();
            sources.removeIf(source -> {
                if (materials.cover(camera, source.bounds())) return false;
                source.mesh().close();
                return true;
            });
            materials.collect(camera, event.getFrustum());
            MeshData material = blocks.build();
            if (material != null) {
                RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
                maskShader.safeGetUniform("Heat").set(-1.0f);
                BufferUploader.drawWithShader(material);
            }
            for (var source : sources) {
                RenderSystem.setShaderTexture(0, source.texture());
                maskShader.safeGetUniform("Heat").set(source.heat());
                BufferUploader.drawWithShader(source.mesh());
            }

            // Read the scene and the fresh mask only while an independent output is bound.
            output.bindWrite(true);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.setShader(() -> palette);
            RenderSystem.setShaderTexture(0, main.getColorTextureId());
            RenderSystem.setShaderTexture(1, mask.getColorTextureId());
            RenderSystem.setShaderTexture(2, main.getDepthTextureId());
            var b = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            b.addVertex(-1, -1, 0).setUv(0, 0);
            b.addVertex(1, -1, 0).setUv(1, 0);
            b.addVertex(1, 1, 0).setUv(1, 1);
            b.addVertex(-1, 1, 0).setUv(0, 1);
            BufferUploader.drawWithShader(b.buildOrThrow());
            if (GL11.glGetError() != GL11.GL_NO_ERROR) throw new IllegalStateException("Invalid scanner render pass");
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, output.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        } finally {
            main.bindWrite(true);
            RenderSystem.setShaderTexture(0, tex0);
            RenderSystem.setShaderTexture(1, tex1);
            RenderSystem.setShaderTexture(2, tex2);
            RenderSystem.setShader(() -> oldShader);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }
}
