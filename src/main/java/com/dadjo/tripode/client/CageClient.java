package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.Harvest;
import com.dadjo.tripode.entity.TripodEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class CageClient {
    private static final double WALL = 0.55;
    private static final double HEAD = 0.1;
    private static final Map<Integer, Vec3> LAST = new HashMap<>();
    private static boolean inside;

    private CageClient() {
    }

    private static Vec3 cage(TripodEntity t) {
        double r = Math.toRadians(t.getYRot());
        return Harvest.cage(t.hullCenter().add(0.0, t.bodyLift(), 0.0), new Vec3(-Math.sin(r), 0.0, Math.cos(r)));
    }

    private static TripodEntity cageOf(LocalPlayer p) {
        if (!p.isCreative() && !p.isSpectator()) {
            for (TripodEntity t : p.level().getEntitiesOfClass(TripodEntity.class, p.getBoundingBox().inflate(60.0))) {
                Vec3 c = cage(t);
                double floor = c.y - 3.25;
                double top = c.y + 3.25;
                if (Math.hypot(p.getX() - c.x, p.getZ() - c.z) < 5.4 && p.getY() > floor - 2.5 && p.getY() < top) {
                    return t;
                }
            }

            return null;
        } else {
            return null;
        }
    }

    @SubscribeEvent
    public static void before(Pre event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) {
            TripodEntity t = cageOf(p);
            boolean was = inside;
            inside = t != null;
            if (!inside) {
                if (was) {
                    p.setNoGravity(false);
                }
            } else {
                Vec3 c = cage(t);
                Vec3 before = LAST.get(t.getId());
                if (was && before != null && before.distanceTo(c) < 3.0) {
                    Vec3 d = c.subtract(before);
                    p.setPos(p.getX() + d.x, p.getY() + d.y, p.getZ() + d.z);
                }

                LAST.put(t.getId(), c);
                p.setNoGravity(true);
                double floor = c.y - 3.25;
                if (p.getY() > floor + 0.01) {
                    p.setDeltaMovement(p.getDeltaMovement().add(0.0, -0.0784, 0.0));
                } else {
                    p.setOnGround(true);
                }

                keepIn(p, c);
            }
        }
    }

    @SubscribeEvent
    public static void afterTick(Post event) {
        after();
    }

    private static void after() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && inside) {
            TripodEntity t = cageOf(p);
            if (t != null) {
                keepIn(p, cage(t));
            }
        }
    }

    private static void keepIn(LocalPlayer p, Vec3 c) {
        double floor = c.y - 3.25;
        double top = c.y + 3.25 - 0.1;
        Vec3 v = p.getDeltaMovement();
        double x = p.getX();
        double y = p.getY();
        double z = p.getZ();
        if (y < floor) {
            y = floor;
            if (v.y < 0.0) {
                v = new Vec3(v.x, 0.0, v.z);
            }

            p.setOnGround(true);
        }

        if (y + p.getBbHeight() > top) {
            y = top - p.getBbHeight();
            if (v.y > 0.0) {
                v = new Vec3(v.x, 0.0, v.z);
            }
        }

        double dx = x - c.x;
        double dz = z - c.z;
        double d = Math.hypot(dx, dz);
        double room = 3.0620000000000003;
        if (d > room) {
            x = c.x + dx / d * room;
            z = c.z + dz / d * room;
            double out = (v.x * dx + v.z * dz) / d;
            if (out > 0.0) {
                v = v.subtract(dx / d * out, 0.0, dz / d * out);
            }
        }

        p.setDeltaMovement(v);
        if (x != p.getX() || y != p.getY() || z != p.getZ()) {
            p.setPos(x, y, z);
        }

        p.resetFallDistance();
    }
}
