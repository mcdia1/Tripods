package com.dadjo.tripode.weed;

import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.world.Invasion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent.Post;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Blocks;
import net.neoforged.neoforge.registries.DeferredRegister.Items;

public final class Weed {
    public static final Blocks BLOCKS = DeferredRegister.createBlocks("tripode");
    public static final Items ITEMS = DeferredRegister.createItems("tripode");
    public static final DeferredBlock<RedRootBlock> ROOT = BLOCKS.register(
        "racine_rouge",
        () -> new RedRootBlock(
            Properties.of()
                .mapColor(MapColor.CRIMSON_STEM)
                .noCollission()
                .noOcclusion()
                .strength(0.4F)
                .sound(SoundType.ROOTS)
                .speedFactor(0.6F)
                .pushReaction(PushReaction.DESTROY)
                .randomTicks()
        )
    );
    public static final DeferredItem<BlockItem> ROOT_ITEM = ITEMS.register(
        "racine_rouge", () -> new BlockItem((Block)ROOT.get(), new net.minecraft.world.item.Item.Properties())
    );
    static final double NEAR = 300.0;
    static final int GROW_EVERY = 200;
    static final int GROW_MORE = 400;
    static final int SPACING = 3;
    public static Boolean forceAlive;
    public static int testGrowEvery;
    private static final Map<ResourceKey<Level>, List<Vec3>> TRIPODS = new HashMap<>();

    private Weed() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(Weed::onCreativeTab);
        NeoForge.EVENT_BUS.addListener(Weed::onLevelTick);
        WeedHooks.footfall = Weed::footfall;
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept((ItemLike)ROOT_ITEM.get());
        }
    }

    private static void onLevelTick(Post event) {
        if (event.getLevel() instanceof ServerLevel sl && sl.getGameTime() % 100L == 0L) {
            List<Vec3> at = new ArrayList<>();

            for (TripodEntity t : sl.getEntities(EntityTypeTest.forClass(TripodEntity.class), e -> e.isAlive() && !e.dying())) {
                at.add(t.position());
            }

            TRIPODS.put(sl.dimension(), at);
        }
    }

    static boolean on(ServerLevel l) {
        if (!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return false;
        } else {
            try {
                return (Boolean)TripodeConfig.WEED.get();
            } catch (IllegalStateException var2) {
                return true;
            }
        }
    }

    static boolean alive(ServerLevel l, BlockPos p) {
        if (forceAlive != null) {
            return forceAlive;
        } else if (Invasion.visitOn(l)) {
            return true;
        } else {
            for (Vec3 t : TRIPODS.getOrDefault(l.dimension(), List.of())) {
                if (Math.hypot(t.x - p.getX(), t.z - p.getZ()) < 300.0) {
                    return true;
                }
            }

            return false;
        }
    }

    static int growDelay(RandomSource r) {
        return testGrowEvery > 0 ? testGrowEvery : 200 + r.nextInt(400);
    }

    private static void footfall(ServerLevel l, Vec3 foot, RandomSource r) {
        if (on(l)) {
            double chance;
            try {
                chance = (Double)TripodeConfig.WEED_SEED.get();
            } catch (IllegalStateException var11) {
                chance = 0.08;
            }

            if (!(r.nextDouble() >= chance)) {
                double a = r.nextDouble() * Math.PI * 2.0;
                double d = 3.0 + r.nextDouble() * 3.0;
                BlockPos p = BlockPos.containing(foot.x + Math.cos(a) * d, foot.y + 0.5, foot.z + Math.sin(a) * d);

                for (int k = 0; k < 4 && !RootGrowth.free(l, p); k++) {
                    p = p.above();
                }

                for (int k = 0; k < 4 && RootGrowth.free(l, p.below()); k++) {
                    p = p.below();
                }

                if (RootGrowth.clearAround(l, p, 3)) {
                    RootGrowth.seed(l, p);
                }
            }
        }
    }
}
