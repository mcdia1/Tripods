package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.item.FlashlightItem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void thermalLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        ThermalLayer.register(event);
    }

    @SubscribeEvent
    public static void registerPilotKeys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        for (var key : PilotClient.KEYS) event.register(key);
    }

    @SubscribeEvent
    public static void onBlockColours(Block event) {
        int DEAD = 7301730;
        event.register(
            (state, level, pos, tint) -> VisionClient.deadLeaves()
                ? 7301730
                : (level != null && pos != null ? BiomeColors.getAverageFoliageColor(level, pos) : FoliageColor.getDefaultColor()),
            new net.minecraft.world.level.block.Block[]{Blocks.OAK_LEAVES, Blocks.JUNGLE_LEAVES, Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.VINE}
        );
        event.register(
            (state, level, pos, tint) -> VisionClient.deadLeaves() ? 7301730 : FoliageColor.getEvergreenColor(),
            new net.minecraft.world.level.block.Block[]{Blocks.SPRUCE_LEAVES}
        );
        event.register(
            (state, level, pos, tint) -> VisionClient.deadLeaves() ? 7301730 : FoliageColor.getBirchColor(),
            new net.minecraft.world.level.block.Block[]{Blocks.BIRCH_LEAVES}
        );
        event.register(
            (state, level, pos, tint) -> VisionClient.deadLeaves() ? 7301730 : FoliageColor.getMangroveColor(),
            new net.minecraft.world.level.block.Block[]{Blocks.MANGROVE_LEAVES}
        );
    }

    @SubscribeEvent
    public static void onShaders(RegisterShadersEvent event) throws IOException {
        ThermalRenderer.shaders(event);
        event.registerShader(
            new ShaderInstance(event.getResourceProvider(), Ids.of("tripode", "spot_light"), DefaultVertexFormat.POSITION), s -> SpotLights.shader = s
        );
        event.registerShader(
            new ShaderInstance(event.getResourceProvider(), Ids.of("tripode", "ash"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> Ash.shader = s
        );
        event.registerShader(
            new ShaderInstance(event.getResourceProvider(), Ids.of("tripode", "scan_beam"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> ScanLight.beams = s
        );
        event.registerShader(
            new ShaderInstance(event.getResourceProvider(), Ids.of("tripode", "scan_lines"), DefaultVertexFormat.POSITION), s -> ScanLight.lines = s
        );
    }

    @SubscribeEvent
    public static void onSetup(FMLClientSetupEvent event) {
        event.enqueueWork(
            () -> ItemProperties.register(
                (Item)Tripode.FLASHLIGHT.get(), Ids.of("tripode", "on"), (stack, level, holder, seed) -> FlashlightItem.isOn(stack) ? 1.0F : 0.0F
            )
        );
        event.enqueueWork(LambentLamps::register);
        ModList.get()
            .getModContainerById("tripode")
            .ifPresent(c -> c.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory)(container, parent) -> new TripodeConfigScreen(parent)));
    }

    @SubscribeEvent
    public static void onClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(FlashlightClient.EXTENSIONS, new Item[]{(Item)Tripode.FLASHLIGHT.get()});
    }

    @SubscribeEvent
    public static void onRenderers(RegisterRenderers event) {
        event.registerEntityRenderer(Tripode.TRIPOD.get(), TripodRenderer::new);
        event.registerEntityRenderer(Tripode.POD.get(), TripodPodRenderer::new);
        event.registerEntityRenderer(Tripode.CRAWLER.get(), CrawlerRenderer::new);
        event.registerEntityRenderer(Tripode.PROBE.get(), ProbeRenderer::new);
        event.registerEntityRenderer(Tripode.MECH.get(), MechRenderer::new);
        event.registerEntityRenderer(Tripode.TURRET.get(), TurretRenderer::new);
        event.registerEntityRenderer(Tripode.SHELL.get(), TurretRenderer.Shell::new);
        event.registerEntityRenderer(Tripode.SPIKE.get(), RootSpikeRenderer::new);
        event.registerEntityRenderer(Tripode.STALKER.get(), StalkerRenderer::new);
        event.registerEntityRenderer(Tripode.EMERGENCE.get(), NoopRenderer::new);
    }

    @SubscribeEvent
    public static void onReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) ThermalProfile::reload);
        event.registerReloadListener((ResourceManagerReloadListener) manager -> PilotHud.invalidateLids());
    }

    @SubscribeEvent
    public static void onGui(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("tripode", "robot"), MechHud::render);
        event.registerAboveAll(CaptureClient.PROMPT, CaptureClient::renderPrompt);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("tripode", "pilot"), PilotHud::render);
        event.registerBelowAll(ArrivalClient.FLASH, ArrivalClient::render);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("tripode", "paupieres"), RootStrikeClient::renderLids);
    }
}
