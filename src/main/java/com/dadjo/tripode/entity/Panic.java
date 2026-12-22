package com.dadjo.tripode.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Panic {
    static final double REACH = 64.0;
    static final long FRIGHT = 60L;

    private Panic() {
    }

    static void tick(ServerLevel sl, TripodEntity t) {
        if (t.tickCount % 20 == 0 && t.awake()) {
            Vec3 h = t.position();
            AABB near = new AABB(h.x - 64.0, h.y - 160.0, h.z - 64.0, h.x + 64.0, h.y + 40.0, h.z + 64.0);

            for (Villager v : sl.getEntitiesOfClass(Villager.class, near, vx -> vx.isAlive() && !vx.isSleeping())) {
                if (!(Math.hypot(v.getX() - h.x, v.getZ() - h.z) > 64.0)) {
                    Brain<Villager> brain = v.getBrain();
                    brain.setMemoryWithExpiry(MemoryModuleType.HURT_BY, t.damageSources().mobAttack(t), 60L);
                    brain.setMemoryWithExpiry(MemoryModuleType.HURT_BY_ENTITY, t, 60L);
                }
            }
        }
    }
}
