package com.dadjo.tripode;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class TripodeConfig {
    public static final ModConfigSpec SPEC;
    public static final BooleanValue INVASIONS;
    public static final IntValue FIRST_NIGHT_MIN;
    public static final IntValue FIRST_NIGHT_MAX;
    public static final IntValue STAY_MIN;
    public static final IntValue STAY_MAX;
    public static final IntValue AWAY_MIN;
    public static final IntValue AWAY_MAX;
    public static final IntValue MAX_AT_ONCE;
    public static final BooleanValue TRACES;
    public static final BooleanValue WEED;
    public static final DoubleValue WEED_SEED;
    public static final BooleanValue STALKER_ROAM;
    public static final BooleanValue STALKER_WRECKS;
    public static final IntValue STALKER_MAX;
    public static final IntValue STALKER_WRECK_SPACING;
    public static final DoubleValue STALKER_WAKE;
    public static final IntValue QUALITY;
    public static final BooleanValue FAR_SHADOWS;
    public static final BooleanValue HULL_LIGHTS;
    public static final IntValue LAMP_STYLE;
    public static final IntValue MAX_LAMPS;
    public static final IntValue LIGHTING;
    private static Boolean lambent;

    public static int quality() {
        try {
            return (Integer)QUALITY.get();
        } catch (IllegalStateException var1) {
            return 1;
        }
    }

    public static int lampStyle() {
        String forced = System.getProperty("tripode.lampStyle", "");
        if (!forced.isEmpty()) {
            return Integer.parseInt(forced);
        } else {
            try {
                return (Integer)LAMP_STYLE.get();
            } catch (IllegalStateException var2) {
                return 0;
            }
        }
    }

    public static boolean hasLambent() {
        if (lambent == null) {
            ModList mods = ModList.get();
            if (mods == null) {
                return false;
            }

            lambent = mods.isLoaded("lambent");
        }

        return lambent;
    }

    public static int lighting() {
        if (!hasLambent()) {
            return 0;
        } else {
            String forced = System.getProperty("tripode.lighting", "");
            if (!forced.isEmpty()) {
                return Integer.parseInt(forced);
            } else {
                try {
                    return (Integer)LIGHTING.get();
                } catch (IllegalStateException var2) {
                    return 0;
                }
            }
        }
    }

    public static boolean hullLights() {
        String forced = System.getProperty("tripode.hullLights", "");
        if (!forced.isEmpty()) {
            return Boolean.parseBoolean(forced);
        } else {
            try {
                return (Boolean)HULL_LIGHTS.get();
            } catch (IllegalStateException var2) {
                return false;
            }
        }
    }

    public static boolean classicLight() {
        return lighting() == 0;
    }

    public static boolean ownBeams() {
        return lighting() == 2;
    }

    public static boolean farShadows() {
        try {
            return (Boolean)FAR_SHADOWS.get();
        } catch (IllegalStateException var1) {
            return false;
        }
    }

    public static int maxLamps() {
        try {
            return (Integer)MAX_LAMPS.get();
        } catch (IllegalStateException var1) {
            return 3;
        }
    }

    private TripodeConfig() {
    }

    static {
        Builder b = new Builder();
        b.comment(
                "Visits: by night tripods come, out of sight, a good way off; they stay some days, goes, and after a day or more without, they come back (by night) for some days again."
            )
            .push("invasion");
        INVASIONS = b.comment("Tripods come on their own at all.").define("enabled", true);
        FIRST_NIGHT_MIN = b.comment("The first comes on one of these nights (1 = the world's first night).").defineInRange("firstNightMin", 1, 1, 1000);
        FIRST_NIGHT_MAX = b.defineInRange("firstNightMax", 1, 1, 1000);
        STAY_MIN = b.comment("A visit lasts this many whole days (they go on the morning after the last).").defineInRange("stayDaysMin", 3, 1, 1000);
        STAY_MAX = b.defineInRange("stayDaysMax", 4, 1, 1000);
        AWAY_MIN = b.comment("Then this many whole days without any, before the next comes (by night).").defineInRange("awayDaysMin", 1, 1, 1000);
        AWAY_MAX = b.defineInRange("awayDaysMax", 2, 1, 1000);
        MAX_AT_ONCE = b.comment("Most tripods in one visit.").defineInRange("maxAtOnce", 3, 1, 6);
        b.pop();
        b.comment("What they leave behind them (only with the mobGriefing game rule on).").push("traces");
        TRACES = b.comment("Trees laid flat where their legs go through, rubble where they go through buildings, ground burnt where their rays strike.")
            .define("enabled", true);
        b.pop();
        b.comment(
                "The red weed: roots that take where their feet come down, and grow while they are about; then dry out and crumble once they are gone (only with mobGriefing on)."
            )
            .push("weed");
        WEED = b.comment("The red weed grows at all.").define("enabled", true);
        WEED_SEED = b.comment("Chance that a seed takes, each time a tripod's foot comes down (never within 3 blocks of a root).")
            .defineInRange("seedChance", 0.08, 0.0, 1.0);
        b.pop();
        b.comment("The Stalker, the small tripod that hunts by night.").push("stalker");
        STALKER_ROAM = b.comment("They roam about by night, anywhere on the surface (woods, fields, towns), a way off from each player.").define("roam", true);
        STALKER_MAX = b.comment("At most this many about one player at once (one more while the tripods are visiting).").defineInRange("maxNear", 2, 0, 10);
        STALKER_WRECKS = b.comment("Broken ones lie about the land, half sunk in the ground: coming near one may wake it.").define("wrecks", true);
        STALKER_WRECK_SPACING = b.comment("No two wrecks within this many blocks of each other.").defineInRange("wreckSpacing", 250, 32, 5000);
        STALKER_WAKE = b.comment("The chance a wreck wakes as someone comes near it (each time they come near).").defineInRange("wakeChance", 0.2, 0.0, 1.0);
        b.pop();
        b.comment("How they look on this computer.").push("look");
        HULL_LIGHTS = b.comment(
                "The great tripod's coloured lights, as up to 0.5.0, while it is calm: triangles beating round its edge, sparks along its flanks, rings turning on its brow. They go out when it hunts: it is then the same either way."
            )
            .define("hullLights", false);
        LAMP_STYLE = b.comment(
                "The great tripod's searchlights: 0 alien, a white crystal in the grip of three claws; 1 alien machines, a broad lens in floating rings of steel that slide apart as it hunts."
            )
            .defineInRange("lampStyle", 0, 0, 1);
        b.pop();
        b.comment("Performance.").push("performance");
        QUALITY = b.comment(
                "How finely the machines and their searchlights are drawn on this computer: 0 low (fastest), 1 medium, 2 high (the most detail, the most costly)."
            )
            .defineInRange("quality", 1, 0, 2);
        LIGHTING = b.comment(
                "Their lights. 0 classic: Tripode's own, as before Lambent (the lightest). 1 Lambent: its lit haze, light and shadows (the most costly). 2 mixed: Tripode's own beams through the air, Lambent lighting what they land on and its shadows (while so, Lambent's beam haze is off for every mod's lights)."
            )
            .defineInRange("lighting", 0, 0, 2);
        MAX_LAMPS = b.comment(
                "At most this many of their lamps lit by Lambent at once (the big searchlights first, the nearest first): each costs a good deal. A flashlight in your hand counts."
            )
            .defineInRange("maxLamps", 3, 1, 4);
        FAR_SHADOWS = b.comment("Lamps far off still cast shadows (off: none from entities past 64 blocks, none at all past 128; faster).")
            .define("farShadows", false);
        b.pop();
        SPEC = b.build();
    }
}
