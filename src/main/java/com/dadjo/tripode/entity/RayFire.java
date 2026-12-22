package com.dadjo.tripode.entity;

import com.mojang.serialization.MapCodec;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Non-spreading fire left by a personal tripod. Ownership must survive chunk saves. */
public final class RayFire extends BaseFireBlock implements EntityBlock {
    private static final MapCodec<RayFire> CODEC = simpleCodec(RayFire::new);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("tripode");
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "tripode");
    static final DeferredBlock<RayFire> BLOCK = BLOCKS.register("ray_fire", () ->
        new RayFire(BlockBehaviour.Properties.of().noCollission().noOcclusion().replaceable().instabreak()
            .sound(SoundType.WOOL).lightLevel(s -> 15).noLootTable().pushReaction(PushReaction.DESTROY)));
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Source>> SOURCE = TYPES.register("ray_fire",
        () -> BlockEntityType.Builder.of(Source::new, BLOCK.get()).build(null));

    private RayFire(BlockBehaviour.Properties properties) { super(properties, 1.0F); }
    @Override protected MapCodec<RayFire> codec() { return CODEC; }
    @Override protected boolean canBurn(BlockState state) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Source(pos, state); }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
    }

    static void ignite(ServerLevel level, Vec3 hit, TripodEntity machine) {
        if (machine.ownerUUID() == null || !machine.griefingNow()) return;
        BlockPos center = BlockPos.containing(hit);
        // Search the crater floor after the explosion, not the now-destroyed surface.
        for (int i = 0; i < 5; i++) {
            BlockPos column = i == 0 ? center : center.relative(Direction.from2DDataValue(i - 1));
            if (!level.hasChunkAt(column)) continue;
            for (int dy = 1; dy >= -5; dy--) {
                BlockPos pos = column.above(dy);
                if (level.isOutsideBuildHeight(pos) || !level.isEmptyBlock(pos) || !supported(level, pos)) continue;
                if (level.setBlockAndUpdate(pos, BLOCK.get().defaultBlockState())
                    && level.getBlockEntity(pos) instanceof Source source) {
                    source.owner = machine.ownerUUID();
                    source.machine = machine.getUUID();
                    source.setChanged();
                }
                break;
            }
        }
    }

    private static boolean supported(Level level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide) level.scheduleTick(pos, this, 120);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, net.minecraft.world.level.LevelAccessor level,
                                     BlockPos pos, BlockPos other) {
        return side == Direction.DOWN && !neighbor.isFaceSturdy(level, other, Direction.UP)
            ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof Source source)
            || source.owner == null || TripodSafety.friendly(source.owner, entity)) return;
        if (!entity.fireImmune() && !entity.isOnFire()) entity.igniteForSeconds(4);
        super.entityInside(state, level, pos, entity);
    }

    static final class Source extends BlockEntity {
        private UUID owner, machine;

        Source(BlockPos pos, BlockState state) { super(SOURCE.get(), pos, state); }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (owner != null && machine != null) {
                tag.putUUID("Owner", owner);
                tag.putUUID("Machine", machine);
            }
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.hasUUID("Owner") && tag.hasUUID("Machine")) {
                owner = tag.getUUID("Owner");
                machine = tag.getUUID("Machine");
            }
        }
    }
}
