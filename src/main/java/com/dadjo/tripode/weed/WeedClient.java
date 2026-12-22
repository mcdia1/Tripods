package com.dadjo.tripode.weed;

import com.dadjo.tripode.Ids;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT},
    bus = Bus.MOD
)
public final class WeedClient {
    private WeedClient() {
    }

    @SubscribeEvent
    public static void onBaked(ModifyBakingResult event) {
        TextureAtlasSprite bark = (TextureAtlasSprite)event.getTextureGetter()
            .apply(new Material(InventoryMenu.BLOCK_ATLAS, Ids.of("tripode", "block/racine_rouge")));
        TextureAtlasSprite dry = (TextureAtlasSprite)event.getTextureGetter()
            .apply(new Material(InventoryMenu.BLOCK_ATLAS, Ids.of("tripode", "block/racine_seche")));
        TextureAtlasSprite stain = (TextureAtlasSprite)event.getTextureGetter()
            .apply(new Material(InventoryMenu.BLOCK_ATLAS, Ids.of("tripode", "block/racine_tache")));
        TextureAtlasSprite dryStain = (TextureAtlasSprite)event.getTextureGetter()
            .apply(new Material(InventoryMenu.BLOCK_ATLAS, Ids.of("tripode", "block/racine_tache_seche")));
        RootModel model = new RootModel(bark, dry, stain, dryStain);
        for (BlockState state : Weed.ROOT.get().getStateDefinition().getPossibleStates()) {
            event.getModels().put(BlockModelShaper.stateToModelLocation(state), model);
        }
    }
}
