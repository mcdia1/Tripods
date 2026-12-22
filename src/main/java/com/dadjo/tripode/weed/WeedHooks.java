package com.dadjo.tripode.weed;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public final class WeedHooks {
    public static WeedHooks.Footfall footfall = (level, foot, random) -> {};

    private WeedHooks() {
    }

    public interface Footfall {
        void at(ServerLevel var1, Vec3 var2, RandomSource var3);
    }
}
