package com.dadjo.tripode.client;

import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class RootDetail {
    static final double NEAR = 28.0;
    static final double FAR = 72.0;
    private static final double HOLD = 8.0;
    private static final Map<Long, Integer> MADE = new ConcurrentHashMap<>();
    private static Level madeIn;

    private RootDetail() {
    }

    private static int detail(double dist) {
        return dist < 28.0 ? 0 : (dist < 72.0 ? 1 : 2);
    }

    private static double toSection(Vec3 eye, long section) {
        double x0 = SectionPos.sectionToBlockCoord(SectionPos.x(section));
        double y0 = SectionPos.sectionToBlockCoord(SectionPos.y(section));
        double z0 = SectionPos.sectionToBlockCoord(SectionPos.z(section));
        double dx = Math.max(0.0, Math.max(x0 - eye.x, eye.x - (x0 + 16.0)));
        double dy = Math.max(0.0, Math.max(y0 - eye.y, eye.y - (y0 + 16.0)));
        double dz = Math.max(0.0, Math.max(z0 - eye.z, eye.z - (z0 + 16.0)));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static int at(BlockPos p) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.gameRenderer == null ? null : mc.gameRenderer.getMainCamera().getPosition();
        if (eye == null) {
            return 0;
        } else {
            long section = SectionPos.asLong(p);
            int d = detail(toSection(eye, section));
            MADE.put(section, d);
            return d;
        }
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != madeIn) {
            MADE.clear();
            madeIn = mc.level;
        }

        if (mc.level != null && mc.levelRenderer != null && mc.level.getGameTime() % 5L == 0L) {
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            double gone = (mc.options.getEffectiveRenderDistance() + 2) * 16.0;
            Iterator<Entry<Long, Integer>> it = MADE.entrySet().iterator();

            while (it.hasNext()) {
                Entry<Long, Integer> e = it.next();
                long s = e.getKey();
                double dist = toSection(eye, s);
                if (dist > gone) {
                    it.remove();
                } else {
                    int made = e.getValue();
                    if (detail(dist) < made || detail(dist - 8.0) > made) {
                        it.remove();
                        mc.levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
                    }
                }
            }
        }
    }
}
