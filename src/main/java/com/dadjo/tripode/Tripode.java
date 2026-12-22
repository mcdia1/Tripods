package com.dadjo.tripode;

import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.crawler.Struggle;
import com.dadjo.tripode.entity.ProbeEntity;
import com.dadjo.tripode.entity.TripodEmergence;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.entity.RayFire;
import com.dadjo.tripode.entity.TripodPod;
import com.dadjo.tripode.item.CarnetItem;
import com.dadjo.tripode.item.FlashlightItem;
import com.dadjo.tripode.item.LinkItem;
import com.dadjo.tripode.item.TripodController;
import com.dadjo.tripode.item.StandbyTripodSpawner;
import com.dadjo.tripode.mech.MechEntity;
import com.dadjo.tripode.mech.MechItem;
import com.dadjo.tripode.net.EmergenceSignal;
import com.dadjo.tripode.net.FarTripod;
import com.dadjo.tripode.net.PilotInput;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.dadjo.tripode.turret.ShellEntity;
import com.dadjo.tripode.turret.TurretEntity;
import com.dadjo.tripode.turret.TurretItem;
import com.dadjo.tripode.vision.Vision;
import com.dadjo.tripode.weed.RootSpikeEntity;
import com.dadjo.tripode.weed.Weed;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Items;

@Mod("tripode")
public class Tripode {
    public static final String MOD_ID = "tripode";
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "tripode");
    public static final Items ITEMS = DeferredRegister.createItems("tripode");
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, "tripode");
    public static final DeferredHolder<SoundEvent, SoundEvent> HORN = SOUNDS.register(
        "horn", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "horn"))
    );
    public static final DeferredHolder<EntityType<?>, EntityType<TripodEntity>> TRIPOD = ENTITIES.register(
        "tripode",
        () -> Builder.of(TripodEntity::new, MobCategory.MONSTER).sized(22.0F, 13.0F).clientTrackingRange(32).updateInterval(2).fireImmune().build("tripode")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<TripodPod>> POD = ENTITIES.register(
        "capsule", () -> Builder.of(TripodPod::new, MobCategory.MISC).sized(1.5F, 1.5F).clientTrackingRange(32).updateInterval(1).fireImmune().build("capsule")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<TripodEmergence>> EMERGENCE = ENTITIES.register(
        "emergence",
        () -> Builder.of(TripodEmergence::new, MobCategory.MISC).sized(1.0F, 1.0F).clientTrackingRange(64).updateInterval(20).fireImmune().build("emergence")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<ProbeEntity>> PROBE = ENTITIES.register(
        "sonde", () -> Builder.of(ProbeEntity::new, MobCategory.MISC).sized(1.2F, 1.2F).clientTrackingRange(16).updateInterval(1).fireImmune().build("sonde")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<CrawlerEntity>> CRAWLER = ENTITIES.register(
        "traqueur", () -> Builder.of(CrawlerEntity::new, MobCategory.MONSTER).sized(0.9F, 0.9F).clientTrackingRange(10).build("traqueur")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<StalkerEntity>> STALKER = ENTITIES.register(
        "guetteur", () -> Builder.of(StalkerEntity::new, MobCategory.MONSTER).sized(1.1F, 2.6F).clientTrackingRange(10).build("guetteur")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<MechEntity>> MECH = ENTITIES.register(
        "robot", () -> Builder.of(MechEntity::new, MobCategory.MISC).sized(0.9F, 0.9F).clientTrackingRange(10).updateInterval(1).build("robot")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<TurretEntity>> TURRET = ENTITIES.register(
        "tourelle", () -> Builder.of(TurretEntity::new, MobCategory.MISC).sized(1.8F, 2.1F).clientTrackingRange(10).updateInterval(1).build("tourelle")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<ShellEntity>> SHELL = ENTITIES.register(
        "obus", () -> Builder.of(ShellEntity::new, MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(16).updateInterval(1).build("obus")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<RootSpikeEntity>> SPIKE = ENTITIES.register(
        "epine_rouge",
        () -> Builder.of(RootSpikeEntity::new, MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(8)
            .updateInterval(2)
            .noSave()
            .fireImmune()
            .build("epine_rouge")
    );
    public static final DeferredItem<Item> CORE = ITEMS.registerSimpleItem("noyau");
    public static final DeferredItem<Item> SERVO = ITEMS.registerSimpleItem("servomoteur");
    public static final DeferredItem<Item> PLATE = ITEMS.registerSimpleItem("blindage");
    public static final DeferredItem<Item> BULB = ITEMS.registerSimpleItem("ampoule");
    public static final DeferredItem<Item> ROBOT = ITEMS.register("robot", () -> new MechItem(new Properties()));
    public static final DeferredItem<Item> CARNET = ITEMS.register("carnet", () -> new CarnetItem(new Properties()));
    public static final DeferredItem<Item> FLASHLIGHT = ITEMS.register("lampe_torche", () -> new FlashlightItem(new Properties()));
    public static final DeferredItem<Item> TRIPOD_CONTROLLER = ITEMS.register("tripod_controller", () -> new TripodController(new Properties()));
    public static final DeferredItem<Item> STANDBY_SPAWNER = ITEMS.register("standby_tripod_spawner", () -> new StandbyTripodSpawner(new Properties()));
    public static final DeferredItem<Item> TERMINAL = ITEMS.register("terminal", () -> new LinkItem(new Properties()));
    public static final DeferredItem<Item> TURRET_ITEM = ITEMS.register("tourelle", () -> new TurretItem(new Properties()));
    public static final DeferredItem<Item> SHELL_ITEM = ITEMS.register("obus", () -> new Item(new Properties().stacksTo(16)));
    public static final DeferredItem<Item> TRIPOD_EGG = ITEMS.register(
        "tripode_spawn_egg", () -> new DeferredSpawnEggItem(TRIPOD, 2369066, 11538448, new Properties())
    );
    public static final DeferredItem<Item> STALKER_EGG = ITEMS.register(
        "guetteur_spawn_egg", () -> new DeferredSpawnEggItem(STALKER, 1842722, 15262928, new Properties())
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMP = SOUNDS.register(
        "stomp", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stomp"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> SCREAM = SOUNDS.register(
        "scream", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "scream"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> CRY = SOUNDS.register(
        "cry", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "cry"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> PROWL = SOUNDS.register(
        "prowl", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "prowl"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> HURT = SOUNDS.register(
        "hurt", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "hurt"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH = SOUNDS.register(
        "death", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "death"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> TRACKER = SOUNDS.register(
        "tracker", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "tracker"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAWLER_WALK = SOUNDS.register(
        "crawler_walk", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "crawler_walk"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> CLICK = SOUNDS.register(
        "click", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "click"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_SPOT = SOUNDS.register(
        "stalker_spot", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_spot"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_CHARGE = SOUNDS.register(
        "stalker_charge", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_charge"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_HUM = SOUNDS.register(
        "stalker_hum", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_hum"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_IMPACT = SOUNDS.register(
        "stalker_impact", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_impact"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_IMPACT_WOOD = SOUNDS.register(
        "stalker_impact_wood", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_impact_wood"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_STEP = SOUNDS.register(
        "stalker_step", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_step"))
    );
    public static final DeferredHolder<SoundEvent, SoundEvent> STALKER_TWITCH = SOUNDS.register(
        "stalker_twitch", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("tripode", "stalker_twitch"))
    );

    public Tripode(IEventBus modBus, ModContainer container) {
        container.registerConfig(Type.COMMON, TripodeConfig.SPEC);
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        SOUNDS.register(modBus);
        Weed.register(modBus);
        RayFire.register(modBus);
        Vision.register(modBus);
        modBus.addListener(this::onAttributes);
        modBus.addListener(this::onCreativeTab);
        modBus.addListener(Struggle::register);
        modBus.addListener(EmergenceSignal::register);
        modBus.addListener(FarTripod::register);
        modBus.addListener(PilotInput::register);
    }

    private void onAttributes(EntityAttributeCreationEvent event) {
        event.put((EntityType)TRIPOD.get(), TripodEntity.createAttributes().build());
        event.put((EntityType)CRAWLER.get(), CrawlerEntity.createAttributes().build());
        event.put((EntityType)PROBE.get(), ProbeEntity.createAttributes().build());
        event.put((EntityType)MECH.get(), MechEntity.createAttributes().build());
        event.put((EntityType)STALKER.get(), StalkerEntity.createAttributes().build());
    }

    private void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept((ItemLike)TRIPOD_EGG.get());
            event.accept((ItemLike)STALKER_EGG.get());
        }

        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept((ItemLike)CORE.get());
            event.accept((ItemLike)SERVO.get());
            event.accept((ItemLike)PLATE.get());
            event.accept((ItemLike)BULB.get());
        }

        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept((ItemLike)ROBOT.get());
            event.accept((ItemLike)CARNET.get());
            event.accept((ItemLike)FLASHLIGHT.get());
            event.accept((ItemLike)TERMINAL.get());
            event.accept(TRIPOD_CONTROLLER.get());
            event.accept(STANDBY_SPAWNER.get());
        }

        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept((ItemLike)TURRET_ITEM.get());
            event.accept((ItemLike)SHELL_ITEM.get());
        }
    }
}
