package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.platform.NativeImage.Format;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class VisionFog {
    private static final ResourceLocation NOISE = Ids.of("tripode", "textures/effect/vision_noise.png");
    private static final int NOISE_SIZE = 64;
    private static final int NOISE_GRID = 8;
    private static final int NOISE_UNIT = 7;
    private static final float NEAR_PLANE = 0.05F;
    private static final float DENSITY = 0.09F;
    private static final float FALLOFF = 0.09090909F;
    private static final float HAZE = 0.004F;
    private static final float PATCHES = 0.85F;
    private static final float NEAR_CELLS = 192.0F;
    private static final float FAR_CELLS = 512.0F;
    private static final float LAYER_SCALE = 1.37F;
    private static final float FLATTEN = 2.2F;
    private static final float WIND_NEAR_A = 2.4F;
    private static final float WIND_NEAR_B = 4.2F;
    private static final float WIND_FAR_A = 4.5F;
    private static final float WIND_FAR_B = 7.5F;
    private static final float WIND_TURN = 0.0021F;
    private static EffectInstance veil;
    private static EffectInstance mist;
    private static TextureTarget veilTarget;
    private static TextureTarget depth;
    private static int noise = -1;
    private static int noiseLocation = -1;
    private static boolean failed;
    private static final double[] windNearA = new double[3];
    private static final double[] windNearB = new double[3];
    private static final double[] windFarA = new double[3];
    private static final double[] windFarB = new double[3];
    private static double windTime;
    private static long lastNanos;
    private static float strength;
    private static float ground = Float.NaN;
    private static float camHeight;

    private VisionFog() {
    }

    @SubscribeEvent(
        priority = EventPriority.LOW
    )
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_LEVEL) {
            long now = System.nanoTime();
            float dt = lastNanos == 0L ? 0.0F : Mth.clamp((float)(now - lastNanos) / 1.0E9F, 0.0F, 0.25F);
            lastNanos = now;
            strength = VisionClient.alone() && !Shaders.active() ? Math.min(1.0F, strength + dt / 0.3F) : 0.0F;
            if (!(strength <= 0.001F)) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null) {
                    if (!failed && prepare(mc)) {
                        try {
                            draw(event, mc, dt);
                        } catch (Exception var6) {
                            LogUtils.getLogger().warn("The vision's fog could not be drawn", var6);
                            failed = true;
                        }
                    }
                }
            }
        }
    }

    private static void draw(RenderLevelStageEvent event, Minecraft mc, float dt) {
        Vec3 cam = event.getCamera().getPosition();
        float g = mc.level.getHeight(Types.MOTION_BLOCKING, Mth.floor(cam.x), Mth.floor(cam.z));
        ground = Float.isNaN(ground) ? g : ground + (g - ground) * (1.0F - (float)Math.exp(-dt / 2.5F));
        camHeight = (float)cam.y - ground;
        windTime += dt;
        double turn = windTime * 0.0021F;
        drift(windNearA, Math.cos(turn), 0.04, Math.sin(turn), dt * 2.4F);
        drift(windNearB, -Math.sin(turn * 1.3), -0.06, Math.cos(turn * 1.3), dt * 4.2F);
        drift(windFarA, Math.cos(turn * 0.7), 0.02, -Math.sin(turn * 0.7), dt * 4.5F);
        drift(windFarB, -Math.cos(turn * 1.7), 0.03, Math.sin(turn * 1.7), dt * 7.5F);
        float nearScale = 0.0052083335F;
        float farScale = 0.001953125F;
        RenderTarget main = mc.getMainRenderTarget();
        RenderTarget translucent = mc.levelRenderer.getTranslucentTarget();
        depth.copyDepthFrom(translucent != null ? translucent : main);
        float far = mc.gameRenderer.getDepthFar();
        Matrix4f view = new Matrix4f(event.getModelViewMatrix());
        Matrix4f inverse = new Matrix4f(event.getProjectionMatrix()).mul(view).invert();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.resetTextureMatrix();
        veil.safeGetUniform("InvViewProj").set(inverse);
        veil.safeGetUniform("FarPlane").set(far);
        origin(veil, "NearOriginA", windNearA, nearScale);
        origin(veil, "NearOriginB", windNearB, nearScale * 1.37F);
        origin(veil, "FarOriginA", windFarA, farScale);
        origin(veil, "FarOriginB", windFarB, farScale * 1.37F);
        veil.safeGetUniform("NearScale").set(nearScale);
        veil.safeGetUniform("FarScale").set(farScale);
        veil.safeGetUniform("CamHeight").set(camHeight);
        veil.safeGetUniform("Density").set(0.09F);
        veil.safeGetUniform("Falloff").set(0.09090909F);
        veil.safeGetUniform("Haze").set(0.004F);
        veil.safeGetUniform("Patches").set(0.85F);
        veilTarget.bindWrite(true);
        veil.apply();
        RenderSystem.activeTexture(33991);
        GL11.glBindTexture(32879, noise);
        RenderSystem.activeTexture(33984);
        GL20.glUniform1i(noiseLocation, 7);
        quad();
        veil.clear();
        RenderSystem.activeTexture(33991);
        GL11.glBindTexture(32879, 0);
        RenderSystem.activeTexture(33984);
        mist.safeGetUniform("InvViewProj").set(inverse);
        mist.safeGetUniform("FarPlane").set(far);
        mist.safeGetUniform("DepthPlanes").set(0.1F * far, far + 0.05F, far - 0.05F);
        mist.safeGetUniform("FogLow").set(0.4F, 0.082F, 0.07F);
        mist.safeGetUniform("FogHigh").set(0.28F, 0.045100003F, 0.049F);
        mist.safeGetUniform("Strength").set(strength);
        mist.safeGetUniform("FogNear").set(0.15F, 0.045F, 0.04F);
        mist.safeGetUniform("LanternColor").set(0.17F, 0.06F, 0.045F);
        mist.setSampler("DepthSampler", depth::getDepthTextureId);
        mist.setSampler("VeilSampler", veilTarget::getColorTextureId);
        main.bindWrite(true);
        mist.apply();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE);
        quad();
        mist.clear();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    static void ready(Minecraft mc) {
        if (!failed && veil == null) {
            prepare(mc);
        }
    }

    private static boolean prepare(Minecraft mc) {
        if (veil == null) {
            try {
                veil = new EffectInstance(mc.getResourceManager(), "tripode:vision_veil");
                mist = new EffectInstance(mc.getResourceManager(), "tripode:vision_mist");
                noiseLocation = GL20.glGetUniformLocation(veil.getId(), "NoiseSampler");
                noise = loadNoise(mc);
            } catch (Exception var4) {
                LogUtils.getLogger().warn("The vision's fog could not be loaded", var4);
                failed = true;
                return false;
            }
        }

        RenderTarget main = mc.getMainRenderTarget();
        int w = Math.max(1, (main.width + 3) / 4);
        int h = Math.max(1, (main.height + 3) / 4);
        if (veilTarget == null) {
            veilTarget = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            veilTarget.setFilterMode(9729);
        } else if (veilTarget.width != w || veilTarget.height != h) {
            veilTarget.resize(w, h, Minecraft.ON_OSX);
            veilTarget.setFilterMode(9729);
        }

        if (depth == null) {
            depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (depth.width != main.width || depth.height != main.height) {
            depth.resize(main.width, main.height, Minecraft.ON_OSX);
        }

        return true;
    }

    private static int loadNoise(Minecraft mc) throws IOException {
        ByteBuffer data = BufferUtils.createByteBuffer(262144);

        try (InputStream stream = mc.getResourceManager().open(NOISE)) {
            NativeImage image = NativeImage.read(Format.RGBA, stream);

            try {
                for (int z = 0; z < 64; z++) {
                    int ox = z % 8 * 64;
                    int oy = z / 8 * 64;

                    for (int y = 0; y < 64; y++) {
                        for (int x = 0; x < 64; x++) {
                            data.put((byte)image.getPixelRGBA(ox + x, oy + y));
                        }
                    }
                }
            } catch (Throwable var11) {
                if (image != null) {
                    try {
                        image.close();
                    } catch (Throwable var10) {
                        var11.addSuppressed(var10);
                    }
                }

                throw var11;
            }

            if (image != null) {
                image.close();
            }
        }

        data.flip();
        int id = GL11.glGenTextures();
        RenderSystem.activeTexture(33991);
        GL11.glBindTexture(32879, id);
        GL11.glTexParameteri(32879, 10241, 9729);
        GL11.glTexParameteri(32879, 10240, 9729);
        GL11.glTexParameteri(32879, 10242, 10497);
        GL11.glTexParameteri(32879, 10243, 10497);
        GL11.glTexParameteri(32879, 32882, 10497);
        GL11.glPixelStorei(3317, 1);
        GL11.glPixelStorei(3314, 0);
        GL11.glPixelStorei(3315, 0);
        GL11.glPixelStorei(3316, 0);
        GL12.glTexImage3D(32879, 0, 33321, 64, 64, 64, 0, 6403, 5121, data);
        GL11.glPixelStorei(3317, 4);
        GL11.glBindTexture(32879, 0);
        RenderSystem.activeTexture(33984);
        return id;
    }

    private static void drift(double[] wind, double x, double y, double z, double distance) {
        wind[0] += x * distance;
        wind[1] += y * distance;
        wind[2] += z * distance;
    }

    private static void origin(EffectInstance e, String name, double[] wind, double scale) {
        e.safeGetUniform(name).set(wrap(-wind[0] * scale), wrap(-wind[1] * 2.2F * scale), wrap(-wind[2] * scale));
    }

    private static float wrap(double v) {
        return (float)(v - Math.floor(v));
    }

    private static void quad() {
        BufferBuilder bb = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION);
        bb.addVertex(0.0F, 0.0F, 0.0F);
        bb.addVertex(1.0F, 0.0F, 0.0F);
        bb.addVertex(1.0F, 1.0F, 0.0F);
        bb.addVertex(0.0F, 1.0F, 0.0F);
        BufferUploader.draw(bb.buildOrThrow());
    }
}
