package com.dadjo.tripode.weed;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RedRootBlock extends Block {
    public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 3);
    public static final int NONE = 26;
    public static final IntegerProperty FROM = IntegerProperty.create("from", 0, 26);
    public static final IntegerProperty LEFT = IntegerProperty.create("left", 0, 15);
    public static final BooleanProperty DRY = BooleanProperty.create("dry");
    private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 10.0, 13.0);
    public static final MapCodec<RedRootBlock> CODEC = simpleCodec(RedRootBlock::new);
    static final float DRY_CHANCE = 0.15F;
    static final float CRUMBLE_CHANCE = 0.08F;

    public RedRootBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(
            (BlockState)((BlockState)((BlockState)((BlockState)((BlockState)this.stateDefinition.any()).setValue(AGE, 1)).setValue(FROM, 26)).setValue(LEFT, 0))
                .setValue(DRY, false)
        );
    }

    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        builder.add(new Property[]{AGE, FROM, LEFT, DRY});
    }

    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos p = ctx.getClickedPos();

        for (int i = 0; i < RootShape.DIRS.length; i++) {
            int[] d = RootShape.DIRS[i];
            if (ctx.getLevel().getBlockState(p.offset(d[0], d[1], d[2])).getBlock() instanceof RedRootBlock) {
                return (BlockState)this.defaultBlockState().setValue(FROM, i);
            }
        }

        return this.defaultBlockState();
    }

    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if ((Integer)state.getValue(LEFT) > 0 && !(Boolean)state.getValue(DRY) && !level.isClientSide) {
            level.scheduleTick(pos, this, Weed.growDelay(level.getRandom()));
        }
    }

    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if ((Integer)state.getValue(LEFT) > 0 && !(Boolean)state.getValue(DRY)) {
            if (!Weed.alive(level, pos)) {
                level.scheduleTick(pos, this, Weed.growDelay(random) * 4);
            } else {
                RootGrowth.step(level, pos, state, random);
            }
        }
    }

    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!Weed.alive(level, pos)) {
            if (!(Boolean)state.getValue(DRY)) {
                if (random.nextFloat() < 0.15F) {
                    level.setBlock(pos, (BlockState)((BlockState)state.setValue(DRY, true)).setValue(LEFT, 0), 3);
                }
            } else if (random.nextFloat() < 0.08F) {
                level.destroyBlock(pos, false);
            }
        }
    }
}
