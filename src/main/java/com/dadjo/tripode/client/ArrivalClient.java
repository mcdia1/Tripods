package com.dadjo.tripode.client;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.entity.TripodEmergence;
import com.dadjo.tripode.net.EmergenceSignal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class ArrivalClient {
    static final ResourceLocation FLASH = Ids.of("tripode", "arrival_flash");
    private static final int END = 1400;
    private static final List<ArrivalClient.Site> sites = new ArrayList<>();
    private static ArrivalClient.Site nearest;
    private static double nearness;

    private ArrivalClient() {
    }

    public static void signal(EmergenceSignal s) {
        add(new ArrivalClient.Site(new Vec3(s.x(), s.y(), s.z()), s.start()));
    }

    private static void add(ArrivalClient.Site s) {
        for (ArrivalClient.Site o : sites) {
            if (o.start == s.start && o.at.distanceToSqr(s.at) < 4.0) {
                return;
            }
        }

        sites.add(s);
    }

    private static double age(ArrivalClient.Site s, float pt) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? -1.0 : (float)(mc.level.getGameTime() - s.start) + pt;
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof TripodEmergence a) {
                    add(new ArrivalClient.Site(a.surface(), a.start()));
                }
            }

            sites.removeIf(s -> age(s, 0.0F) > 1400.0 || age(s, 0.0F) < -200.0);
            nearest = null;
            double best = Double.MAX_VALUE;

            for (ArrivalClient.Site s : sites) {
                double d = s.at.distanceTo(mc.player.position());
                if (d < best) {
                    best = d;
                    nearest = s;
                }
            }

            if (nearest != null) {
                nearness = Mth.clamp(1.15 - best / 900.0, 0.25, 1.0);
                int t = (int)age(nearest, 0.0F);
                int rise = 380;
                if (t >= 220 && t < rise + 260 && t % 7 == 0) {
                    double power;
                    if (t < rise) {
                        power = 1.5 + 4 * (t - 220) / 160.0;
                    } else {
                        power = 6.5 - 3 * (t - rise) / 260.0;
                    }

                    GroundShake.impact(nearest.at, power);
                }

                if (t == rise + 104) {
                    GroundShake.impact(nearest.at, 9.0);
                }
            }
        } else {
            sites.clear();
            nearest = null;
        }
    }

    private static double dark(float pt) {
        if (nearest == null) {
            return 0.0;
        } else {
            double t = age(nearest, pt);
            if (t < 0.0) {
                return 0.0;
            } else {
                double clear = 1120.0;
                double d = t < 80.0 ? t / 80.0 : (t < clear ? 1.0 : 1.0 - (t - clear) / (1400.0 - clear));
                return Mth.clamp(d, 0.0, 1.0) * nearness;
            }
        }
    }

    private static double flash(float pt) {
        if (nearest == null) {
            return 0.0;
        } else {
            double t = age(nearest, pt);
            double f = 0.0;

            for (int s : TripodEmergence.STRIKES) {
                double since = t - s;
                if (since < 0.0) {
                    break;
                }

                if (!(since > 8.0)) {
                    f = Math.max(f, Math.exp(-since * 0.55) * (0.65 + 0.35 * Math.cos(since * 2.6)));
                }
            }

            return f * nearness;
        }
    }

    @SubscribeEvent
    public static void onFog(ComputeFogColor event) {
        float pt = (float)event.getPartialTick();
        double d = dark(pt);
        double f = flash(pt);
        if (!(d <= 0.0) || !(f <= 0.0)) {
            float r = (float)Mth.lerp(d * 0.85, event.getRed(), 0.06);
            float g = (float)Mth.lerp(d * 0.85, event.getGreen(), 0.07);
            float b = (float)Mth.lerp(d * 0.85, event.getBlue(), 0.09);
            event.setRed((float)Mth.lerp(f * 0.8, r, 0.75));
            event.setGreen((float)Mth.lerp(f * 0.8, g, 0.8));
            event.setBlue((float)Mth.lerp(f * 0.8, b, 0.95));
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (nearest != null) {
            Minecraft mc = Minecraft.getInstance();
            float pt = delta.getGameTimeDeltaPartialTick(false);
            int w = mc.getWindow().getGuiScaledWidth();
            int h = mc.getWindow().getGuiScaledHeight();
            int dark = (int)(dark(pt) * 85.0);
            if (dark > 0) {
                g.fill(0, 0, w, h, dark << 24 | 329483);
            }

            int light = (int)(flash(pt) * 110.0);
            if (light > 2) {
                g.fill(0, 0, w, h, light << 24 | 14542591);
            }
        }
    }

    private record Site(Vec3 at, long start) {
    }
}
