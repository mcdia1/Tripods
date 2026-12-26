package com.dadjo.tripode.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.IdentityHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/** Reuse the actual pane, fire and fluid meshes. Glass writes depth even on fully transparent texels. */
final class ThermalMaterials implements VertexConsumer {
    static final int RANGE = 32;
    private static final int GLASS = 40;
    private final IdentityHashMap<BlockState, Integer> heat = new IdentityHashMap<>();
    private final RandomSource random = RandomSource.create();
    private final BufferBuilder out;
    private final LongOpenHashSet sections = new LongOpenHashSet();
    private int value;
    private float dx, dy, dz;

    ThermalMaterials(BufferBuilder out) { this.out = out; }

    private static int material(BlockState s) {
        if (s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES)
            || s.is(Blocks.GLASS) || s.is(Blocks.TINTED_GLASS) || s.is(Blocks.GLASS_PANE)) return GLASS;
        if (s.is(Blocks.LAVA) || s.is(BlockTags.FIRE)) return 255;
        if (s.is(Blocks.WATER) || s.is(BlockTags.ICE) || s.is(Blocks.SNOW)
            || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW)) return 16;
        return 0;
    }

    private int classify(BlockState s) {
        return heat.computeIfAbsent(s, ThermalMaterials::material);
    }

    // A distant model still needs glass occlusion even outside the local material radius.
    // Cover the whole sight corridor, including the edges of the model, not just its centre ray.
    boolean cover(Vec3 camera, AABB model) {
        Vec3 end = model.getCenter();
        double radius = 1 + Math.max(model.getXsize(), Math.max(model.getYsize(), model.getZsize())) / 2;
        if (radius > 16 || !Double.isFinite(radius)) return false;
        int steps = Math.max(1, (int)Math.ceil(camera.distanceTo(end) / 8));
        Vec3 a = camera;
        for (int i = 1; i <= steps; i++) {
            Vec3 b = camera.lerp(end, (double)i / steps);
            if (!include(new AABB(a, b).inflate(radius), true)) return false;
            a = b;
        }
        return true;
    }

    private boolean include(AABB box, boolean requireLoaded) {
        var level = Minecraft.getInstance().level;
        int lo = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(box.minY));
        int hi = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(box.maxY));
        for (int x = SectionPos.blockToSectionCoord(box.minX); x <= SectionPos.blockToSectionCoord(box.maxX); x++) {
            for (int z = SectionPos.blockToSectionCoord(box.minZ); z <= SectionPos.blockToSectionCoord(box.maxZ); z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) {
                    if (requireLoaded) return false;
                    continue;
                }
                for (int y = lo; y <= hi; y++) sections.add(SectionPos.asLong(x, y, z));
            }
        }
        return true;
    }

    void collect(Vec3 camera, net.minecraft.client.renderer.culling.Frustum frustum) {
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        var renderer = mc.getBlockRenderer();
        var center = BlockPos.containing(camera);
        var p = new BlockPos.MutableBlockPos();
        include(new AABB(camera, camera).inflate(RANGE + 1), false);
        PoseStack pose = new PoseStack();
        var it = sections.iterator();
        while (it.hasNext()) {
            long key = it.nextLong();
            int x = SectionPos.x(key) << 4, y = SectionPos.y(key) << 4, z = SectionPos.z(key) << 4;
            AABB bounds = new AABB(x, y, z, x + 16, y + 16, z + 16);
            if (!frustum.isVisible(bounds)) continue;
            boolean local = bounds.distanceToSqr(camera) <= (RANGE + 2) * (RANGE + 2);
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            var section = chunk.getSection(level.getSectionIndex(y));
            if (section.hasOnlyAir() || !section.maybeHas(s -> local ? classify(s) != 0 : classify(s) == GLASS)) continue;
            for (int i = 0; i < 4096; i++) {
                int u = i & 15, v = i >> 8, w = i >> 4 & 15;
                BlockState state = section.getBlockState(u, v, w);
                if (state.isAir() || (value = classify(state)) == 0) continue;
                p.set(x + u, y + v, z + w);
                if (value != GLASS && (!local || p.distSqr(center) > RANGE * RANGE)) continue;
                if (state.is(Blocks.WATER) || state.is(Blocks.LAVA)) {
                    dx = (float)(x - camera.x);
                    dy = (float)(y - camera.y);
                    dz = (float)(z - camera.z);
                    renderer.renderLiquid(p, level, this, state, state.getFluidState());
                } else {
                    dx = (float)(p.getX() - camera.x);
                    dy = (float)(p.getY() - camera.y);
                    dz = (float)(p.getZ() - camera.z);
                    pose.pushPose();
                    renderer.renderBatched(state, p, level, pose, this, true, random);
                    pose.popPose();
                }
            }
        }
    }

    public VertexConsumer addVertex(float x, float y, float z) {
        out.addVertex(x + dx, y + dy, z + dz).setColor(value, 0, 0, 255)
            .setUv1(0, 0).setUv2(0, 0).setNormal(0, 1, 0);
        return this;
    }
    public VertexConsumer setUv(float u, float v) {
        out.setUv(value == GLASS ? -1 : u, v);
        return this;
    }
    public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    public VertexConsumer setUv1(int u, int v) { return this; }
    public VertexConsumer setUv2(int u, int v) { return this; }
    public VertexConsumer setNormal(float x, float y, float z) { return this; }
}
