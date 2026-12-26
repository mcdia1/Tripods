package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;

final class ThermalProfile {
    private static final Map<ResourceLocation, Float> types = new LinkedHashMap<>();
    private static final Map<TagKey<EntityType<?>>, Float> tags = new LinkedHashMap<>();
    private static float fallback = .52f;

    static void reload(ResourceManager resources) {
        types.clear();
        tags.clear();
        fallback = .52f;
        try (var reader = resources.openAsReader(Ids.of("tripode", "thermal_profiles.json"))) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            fallback = heat(root, "unknown");
            var exact = root.getAsJsonObject("types");
            for (String id : exact.keySet()) types.put(ResourceLocation.parse(id), heat(exact, id));
            var byTag = root.getAsJsonObject("tags");
            for (String id : byTag.keySet())
                tags.put(TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(id)), heat(byTag, id));
        } catch (Exception ex) {
            LogUtils.getLogger().warn("Invalid thermal profiles", ex);
        }
    }

    private static float heat(JsonObject config, String key) {
        float n = config.get(key).getAsFloat();
        if (!Float.isFinite(n)) throw new IllegalArgumentException(key);
        return Math.clamp(n, 0, 1);
    }

    static float of(LivingEntity entity) {
        if (entity.isOnFire()) return 1;
        Float override = types.get(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        if (override != null) return override;
        for (var e : tags.entrySet()) if (entity.getType().is(e.getKey())) return e.getValue();
        if (entity instanceof Player) return .93f;
        if (entity instanceof AbstractVillager) return .84f;
        if (entity instanceof Animal) return .72f;
        return fallback;
    }
}
