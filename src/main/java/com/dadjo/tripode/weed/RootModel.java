package com.dadjo.tripode.weed;

import com.dadjo.tripode.client.RootDetail;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

public final class RootModel implements BakedModel {
    static final ModelProperty<RootSnapshot> AROUND = new ModelProperty();
    private static final ChunkRenderTypeSet LAYERS = ChunkRenderTypeSet.of(new RenderType[]{RenderType.cutout(), RenderType.translucent()});
    private final TextureAtlasSprite sprite;
    private final TextureAtlasSprite drySprite;
    private final TextureAtlasSprite stain;
    private final TextureAtlasSprite dryStain;

    public RootModel(TextureAtlasSprite sprite, TextureAtlasSprite drySprite, TextureAtlasSprite stain, TextureAtlasSprite dryStain) {
        this.sprite = sprite;
        this.drySprite = drySprite;
        this.stain = stain;
        this.dryStain = dryStain;
    }

    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data.derive().with(AROUND, RootSnapshot.of(level, pos, RootDetail.at(pos))).build();
    }

    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        if (side != null) {
            return List.of();
        } else {
            RootSnapshot around = (RootSnapshot)data.get(AROUND);
            if (around == null) {
                return List.of();
            } else {
                boolean dry = RootSnapshot.dry(state);
                boolean film = type == RenderType.translucent();
                List<float[]> shape = film ? RootShape.stain(around, around.centre()) : RootShape.build(around, around.centre());
                List<BakedQuad> quads = new ArrayList<>(shape.size());
                TextureAtlasSprite tex = film ? (dry ? this.dryStain : this.stain) : (dry ? this.drySprite : this.sprite);

                for (float[] q : shape) {
                    quads.add(bake(q, tex));
                }

                return quads;
            }
        }
    }

    private static BakedQuad bake(float[] q, TextureAtlasSprite sprite) {
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(sprite);
        b.setShade(true);
        b.setHasAmbientOcclusion(false);
        b.setTintIndex(-1);
        b.setDirection(Direction.getNearest(q[5], q[6], q[7]));

        for (int i = 0; i < 4; i++) {
            int o = i * 8;
            b.addVertex(q[o], q[o + 1], q[o + 2]);
            b.setColor(255, 255, 255, 255);
            b.setUv(sprite.getU(q[o + 3]), sprite.getV(q[o + 4]));
            b.setUv2(0, 0);
            b.setNormal(q[o + 5], q[o + 6], q[o + 7]);
        }

        return b.bakeQuad();
    }

    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return this.getQuads(state, side, rand, ModelData.EMPTY, null);
    }

    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return LAYERS;
    }

    public boolean useAmbientOcclusion() {
        return false;
    }

    public boolean isGui3d() {
        return false;
    }

    public boolean usesBlockLight() {
        return true;
    }

    public boolean isCustomRenderer() {
        return false;
    }

    public TextureAtlasSprite getParticleIcon() {
        return this.sprite;
    }

    public ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
