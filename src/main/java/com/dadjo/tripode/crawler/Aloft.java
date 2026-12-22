package com.dadjo.tripode.crawler;

import net.minecraft.server.level.ServerPlayer;

public final class Aloft {
    private Aloft() {
    }

    public static void hold(ServerPlayer p) {
        if (!p.getAbilities().mayfly) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }

        p.resetFallDistance();
    }

    public static void release(ServerPlayer p) {
        if (!p.isCreative() && !p.isSpectator() && p.getAbilities().mayfly) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }
}
