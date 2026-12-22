package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.vision.Vision;
import com.dadjo.tripode.weed.RedRootBlock;
import com.dadjo.tripode.weed.RootGrowth;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.event.RenderLivingEvent.Pre;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor;
import net.neoforged.neoforge.client.event.ViewportEvent.RenderFog;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class VisionClient {
    static final ResourceLocation POST = Ids.of("tripode", "shaders/post/vision.json");
    private static final double RISE = 0.3;
    private static final double FALL = 0.55;
    private static final int AROUND = 34;
    private static final int PATCHES = 46;
    private static final int MOST = 3000;
    private static int phase;
    private static long tearAt;
    private static boolean other;
    private static final Map<BlockPos, BlockState> COVERED = new LinkedHashMap<>();
    private static ClientLevel coveredIn;
    private static Boolean savedShadows;
    private static Double savedGamma;
    private static int ticks;
    private static int toGrow;
    private static final int A_TICK = 5;
    private static final long NIGHT = 13000L;
    private static long realTime;
    private static long realAt;
    static final float FOG_R = 0.4F;
    static final float FOG_G = 0.082F;
    static final float FOG_B = 0.07F;
    private static final float TOP_R = 0.15F;
    private static final float TOP_G = 0.018F;
    private static final float TOP_B = 0.03F;
    private static final float FOG_START = 34.0F;
    private static final float FOG_END = 135.0F;
    private static final float FOG_SWELL = 10.0F;
    private static final ResourceLocation SMOKE = Ids.of("tripode", "textures/entity/tripode_blast_smoke.png");
    private static final int WISPS = 34;
    private static final double[][] WISP = new double[34][];

    private VisionClient() {
    }

    public static boolean alone() {
        return other;
    }

    private static double since() {
        return (System.nanoTime() - tearAt) / 1.0E9;
    }

    private static double tear() {
        if (phase != 0 && phase != 2) {
            double t = since();
            return t < 0.3 ? t / 0.3 : Math.max(0.0, 1.0 - (t - 0.3) / 0.55);
        } else {
            return 0.0;
        }
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p != null && mc.level != null) {
            if (coveredIn != null && coveredIn != mc.level) {
                COVERED.clear();
                coveredIn = null;
            }

            boolean seeing = Vision.seeing(p);
            if (!seeing || phase != 0 && phase != 3) {
                if (phase == 1 && !other) {
                    VisionFog.ready(mc);
                }
            } else {
                phase = 1;
                tearAt = System.nanoTime();
                startScreen(mc);
                VisionSights.ready();
                mc.getMusicManager().stopPlaying();
                play(mc, SoundEvents.BEACON_DEACTIVATE, 0.5F, 0.9F);
            }

            if (phase == 1 && since() >= 0.3 && !other) {
                turnOver(mc, p);
            }

            if (phase == 1 && since() >= 0.8500000000000001) {
                phase = 2;
            }

            if (!seeing && (phase == 1 || phase == 2)) {
                phase = 3;
                tearAt = System.nanoTime();
                play(mc, SoundEvents.BEACON_DEACTIVATE, 0.5F, 1.3F);
            }

            if (phase == 3 && since() >= 0.3 && other) {
                turnBack(mc);
            }

            if (phase == 3 && since() >= 0.8500000000000001) {
                phase = 0;
                stopScreen(mc);
            }

            if (other) {
                inside(mc, p);
            }
        } else {
            COVERED.clear();
            coveredIn = null;
            other = false;
            phase = 0;
            restoreShadows(mc);
            VisionHaunt.end();
            VisionSights.end();
        }
    }

    private static void turnOver(Minecraft mc, LocalPlayer p) {
        other = true;
        realTime = mc.level.getDayTime();
        realAt = mc.level.getGameTime();
        nightNow(mc);
        ClientLevel level = mc.level;
        leavesAgain(mc, p, 11);
        RandomSource r = RandomSource.create(System.nanoTime());
        COVERED.clear();
        coveredIn = level;
        toGrow = 46;
        if (savedShadows == null) {
            savedShadows = (Boolean)mc.options.entityShadows().get();
            mc.options.entityShadows().set(false);
        }

        if (savedGamma == null) {
            savedGamma = (Double)mc.options.gamma().get();
            mc.options.gamma().set(0.0);
        }

        VisionHaunt.begin(r);
        VisionSights.begin(level, p, r);
        VisionSky.begin(r);
    }

    private static void leavesAgain(Minecraft mc, LocalPlayer p, int chunks) {
        ClientLevel level = mc.level;
        int cx = p.getBlockX() >> 4;
        int cz = p.getBlockZ() >> 4;

        for (int x = cx - chunks; x <= cx + chunks; x++) {
            for (int z = cz - chunks; z <= cz + chunks; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk != null) {
                    LevelChunkSection[] sections = chunk.getSections();

                    for (int i = 0; i < sections.length; i++) {
                        if (!sections[i].hasOnlyAir() && sections[i].maybeHas(VisionClient::turnsDead)) {
                            mc.levelRenderer.setSectionDirty(x, level.getSectionYFromSectionIndex(i), z);
                        }
                    }
                }
            }
        }
    }

    private static boolean turnsDead(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(Blocks.VINE);
    }

    private static void growRoots(ClientLevel level, LocalPlayer p) {
        RandomSource r = p.getRandom();
        RootGrowth.beforePut = (pos, was) -> COVERED.putIfAbsent(pos, was);

        try {
            for (int k = 0; k < 5 && toGrow > 0 && COVERED.size() < 3000; k++) {
                toGrow--;
                double a = r.nextDouble() * Math.PI * 2.0;
                double d = 2.0 + Math.sqrt(r.nextDouble()) * 34.0;
                int x = Mth.floor(p.getX() + Math.cos(a) * d);
                int z = Mth.floor(p.getZ() + Math.sin(a) * d);
                int y = level.getHeight(Types.MOTION_BLOCKING, x, z);
                if (!(Math.abs(y - p.getY()) > 24.0)) {
                    RootGrowth.grow(level, new BlockPos(x, y, z), r, 50 + r.nextInt(90));
                }
            }
        } finally {
            RootGrowth.beforePut = null;
        }
    }

    private static void turnBack(Minecraft mc) {
        other = false;
        if (mc.level != null) {
            mc.level.setDayTime(realTime + (mc.level.getGameTime() - realAt));
            if (mc.player != null) {
                leavesAgain(mc, mc.player, mc.options.getEffectiveRenderDistance() + 1);
            }
        }

        if (coveredIn == mc.level) {
            List<Entry<BlockPos, BlockState>> back = new ArrayList<>(COVERED.entrySet());

            for (int i = back.size() - 1; i >= 0; i--) {
                Entry<BlockPos, BlockState> e = back.get(i);
                if (mc.level.getBlockState(e.getKey()).getBlock() instanceof RedRootBlock) {
                    mc.level.setBlock(e.getKey(), e.getValue(), 3);
                }
            }
        }

        COVERED.clear();
        coveredIn = null;
        restoreShadows(mc);
        VisionHaunt.end();
        VisionSights.end();
    }

    private static void restoreShadows(Minecraft mc) {
        if (savedGamma != null) {
            mc.options.gamma().set(savedGamma);
            savedGamma = null;
        }

        if (savedShadows != null) {
            mc.options.entityShadows().set(savedShadows);
            savedShadows = null;
        }
    }

    private static void inside(Minecraft mc, LocalPlayer p) {
        RandomSource r = p.getRandom();

        for (int i = 0; i < 14; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 24.0;
            double y = p.getY() + r.nextDouble() * 10.0 - 2.0;
            double z = p.getZ() + (r.nextDouble() - 0.5) * 24.0;
            mc.level.addParticle(i % 3 == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.CRIMSON_SPORE, x, y, z, 0.0, -0.005, 0.0);
        }

        if (toGrow > 0 && coveredIn == mc.level) {
            growRoots(mc.level, p);
        }

        VisionHaunt.tick(mc, p);
        VisionSights.tick(mc, p);
    }

    private static void play(Minecraft mc, SoundEvent s, float pitch, float volume) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static boolean ours(PostChain chain) {
        return chain != null && chain.getName().equals(POST.toString());
    }

    private static void startScreen(Minecraft mc) {
        PostChain chain = mc.gameRenderer.currentEffect();
        if (chain == null) {
            mc.gameRenderer.loadEffect(POST);
        }
    }

    private static void stopScreen(Minecraft mc) {
        if (ours(mc.gameRenderer.currentEffect())) {
            mc.gameRenderer.shutdownEffect();
        }
    }

    private static void nightNow(Minecraft mc) {
        if (other && mc.level != null && mc.level.getDayTime() != 13000L) {
            mc.level.setDayTime(13000L);
        }
    }

    @SubscribeEvent
    public static void onRenderFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        nightNow(Minecraft.getInstance());
    }

    public static boolean deadLeaves() {
        return other;
    }

    @SubscribeEvent
    public static void onFrame(ComputeCameraAngles event) {
        if (phase != 0) {
            PostChain chain = Minecraft.getInstance().gameRenderer.currentEffect();
            if (ours(chain)) {
                float clock = (float)(System.nanoTime() / 1.0E9 % 1000.0);
                chain.setUniform("Shift", (float)tear());
                chain.setUniform("Mood", other ? 1.0F : 0.0F);
                chain.setUniform("Clock", clock);
            }
        }
    }

    private static double clock() {
        return System.nanoTime() / 1.0E9 % 10000.0;
    }

    @SubscribeEvent
    public static void onFogColour(ComputeFogColor event) {
        if (other) {
            event.setRed(0.4F);
            event.setGreen(0.082F);
            event.setBlue(0.07F);
        }
    }

    @SubscribeEvent
    public static void onFog(RenderFog event) {
        if (other) {
            float end = 135.0F + 10.0F * (float)Math.sin(clock() * 0.35);
            event.setNearPlaneDistance(34.0F);
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), end));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (other) {
            if (event.getStage() == Stage.AFTER_SKY) {
                sky(event);
            } else if (event.getStage() == Stage.AFTER_TRANSLUCENT_BLOCKS) {
                VisionSights.render(event);
                wisps(event);
            }
        }
    }

    private static void sky(RenderLevelStageEvent event) {
        Matrix4f m = new Matrix4f(event.getModelViewMatrix());
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        int AROUND_N = 24;
        int UP_N = 8;
        float R = 60.0F;
        BufferBuilder bb = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (int j = 0; j < 8; j++) {
            double e0 = (-Math.PI / 2) + Math.PI * j / 8.0;
            double e1 = (-Math.PI / 2) + Math.PI * (j + 1) / 8.0;

            for (int i = 0; i < 24; i++) {
                double a0 = (Math.PI * 2) * i / 24.0;
                double a1 = (Math.PI * 2) * (i + 1) / 24.0;
                skyVertex(bb, m, 60.0F, a0, e0);
                skyVertex(bb, m, 60.0F, a1, e0);
                skyVertex(bb, m, 60.0F, a1, e1);
                skyVertex(bb, m, 60.0F, a0, e1);
            }
        }

        BufferUploader.drawWithShader(bb.buildOrThrow());
        VisionSky.draw(m);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void skyVertex(BufferBuilder bb, Matrix4f m, float r, double a, double e) {
        float x = (float)(Math.cos(e) * Math.cos(a) * r);
        float y = (float)(Math.sin(e) * r);
        float z = (float)(Math.cos(e) * Math.sin(a) * r);
        float up = (float)Math.max(0.0, Math.sin(e));
        float k = (float)Math.pow(up, 0.6);
        float cr = Mth.lerp(k, 0.4F, 0.15F);
        float cg = Mth.lerp(k, 0.082F, 0.018F);
        float cb = Mth.lerp(k, 0.07F, 0.03F);
        bb.addVertex(m, x, y, z).setColor(cr, cg, cb, 1.0F);
    }

    private static void wisps(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p != null) {
            Vec3 cam = event.getCamera().getPosition();
            double t = clock();
            RandomSource r = p.getRandom();

            for (int i = 0; i < 34; i++) {
                double[] w = WISP[i];
                double dx = w == null ? 1.0E9 : w[0] - p.getX();
                double dz = w == null ? 1.0E9 : w[1] - p.getZ();
                if (dx * dx + dz * dz > 1156.0) {
                    double a = r.nextDouble() * Math.PI * 2.0;
                    double d = 4.0 + r.nextDouble() * 28.0;
                    w = WISP[i] = new double[]{
                        p.getX() + Math.cos(a) * d,
                        p.getZ() + Math.sin(a) * d,
                        0.4 + r.nextDouble() * 2.2,
                        7.0 + r.nextDouble() * 9.0,
                        r.nextDouble() * 6.28,
                        r.nextDouble() * 6.28
                    };
                }

                w[0] += 0.012;
                w[1] += 0.006 * Math.sin(t * 0.1 + w[4]);
            }

            PoseStack ps = new PoseStack();
            Pose pose = ps.last();
            BufferSource buffers = mc.renderBuffers().bufferSource();
            RenderType type = Ash.of(SMOKE);
            VertexConsumer vc = Late.inWorld(buffers, type);
            Vector3f look = event.getCamera().getLookVector();
            Vec3 to = new Vec3(-look.x(), -look.y(), -look.z());
            Vec3 side = to.cross(new Vec3(0.0, 1.0, 0.0));
            if (side.lengthSqr() < 1.0E-4) {
                side = new Vec3(1.0, 0.0, 0.0);
            }

            side = side.normalize();
            Vec3 up = side.cross(to).normalize();
            double lit = 0.1616 * to.x - 0.5657 * to.z;
            double over = 0.8082 * to.y;
            double shade = Math.min(1.0, (Math.max(0.0, over + lit) + Math.max(0.0, over - lit)) * 0.6 + 0.4);
            int colour = (int)(150.0 * shade) << 16 | (int)(52.0 * shade) << 8 | (int)(46.0 * shade);
            ViewCone.update(event.getCamera());

            for (double[] w : WISP) {
                int gy = mc.level.getHeight(Types.MOTION_BLOCKING, Mth.floor(w[0]), Mth.floor(w[1]));
                if (ViewCone.sees(w[0], gy + w[2], w[1], w[3] * 0.65)) {
                    Vec3 c = new Vec3(w[0], gy + w[2], w[1]).subtract(cam);
                    double size = w[3] * (1.0 + 0.08 * Math.sin(t * 0.4 + w[4]));
                    double a = w[5] + t * 0.03;
                    Vec3 ax = side.scale(Math.cos(a)).add(up.scale(Math.sin(a))).scale(size / 2.0);
                    Vec3 ay = up.scale(Math.cos(a)).subtract(side.scale(Math.sin(a))).scale(size / 2.0 * 0.55);
                    double near = Mth.clamp((c.length() - 2.0) / 8.0, 0.0, 1.0);
                    int alpha = (int)(76.5 * near);
                    if (alpha >= 2) {
                        Ash.vertex(vc, pose, c.subtract(ax).subtract(ay), 0.0F, 1.0F, alpha << 24 | colour);
                        Ash.vertex(vc, pose, c.add(ax).subtract(ay), 1.0F, 1.0F, alpha << 24 | colour);
                        Ash.vertex(vc, pose, c.add(ax).add(ay), 1.0F, 0.0F, alpha << 24 | colour);
                        Ash.vertex(vc, pose, c.subtract(ax).add(ay), 0.0F, 0.0F, alpha << 24 | colour);
                    }
                }
            }

            buffers.endBatch();
        }
    }

    @SubscribeEvent
    public static void onLiving(Pre<?, ?> event) {
        if (other && event.getEntity() != Minecraft.getInstance().player) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        if (phase != 0 && event.getSound() != null) {
            SoundInstance s = event.getSound();
            SoundSource src = s.getSource();
            if (src == SoundSource.MUSIC) {
                event.setSound(null);
            } else if (other) {
                LocalPlayer p = Minecraft.getInstance().player;
                boolean someone = src == SoundSource.HOSTILE
                    || src == SoundSource.NEUTRAL
                    || src == SoundSource.PLAYERS && p != null && p.distanceToSqr(s.getX(), s.getY(), s.getZ()) > 9.0;
                if (someone) {
                    event.setSound(null);
                }
            }
        }
    }
}
