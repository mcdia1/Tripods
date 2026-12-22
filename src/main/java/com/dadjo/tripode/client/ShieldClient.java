package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.Shield;
import com.dadjo.tripode.entity.TripodEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class ShieldClient {
    private ShieldClient() {
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused()) {
            for (Entity en : mc.level.entitiesForRendering()) {
                if (en instanceof TripodEntity t && Shield.has(t) && t.rig != null && t.rig.ready()) {
                    Shield.Frame f = Shield.frame(t.rig.hull, t.rig.fwd, Shield.shape(t));
                    double reach = f.size() + 8.0;
                    AABB box = new AABB(f.c().x - reach, f.c().y - reach, f.c().z - reach, f.c().x + reach, f.c().y + reach, f.c().z + reach);

                    for (Projectile p : mc.level.getEntitiesOfClass(Projectile.class, box, x -> x.isAlive() && x.getOwner() != t)) {
                        Vec3 now = p.position();
                        Vec3 prev = new Vec3(p.xo, p.yo, p.zo);
                        if (!(f.local(now).lengthSqr() >= 1.0)) {
                            Vec3 in = Shield.entry(f, prev, now);
                            if (in != null) {
                                Vec3 v = now.subtract(prev);
                                Vec3 at = v.lengthSqr() > 1.0E-6 ? in.subtract(v.normalize().scale(0.3)) : in;
                                p.setPos(at.x, at.y, at.z);
                                p.xo = at.x;
                                p.yo = at.y;
                                p.zo = at.z;
                                p.setDeltaMovement(Vec3.ZERO);
                            }
                        }
                    }
                }
            }
        }
    }
}
