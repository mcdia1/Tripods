package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.entity.TripodEntity;
import com.raiiiden.lambent.api.Beam;
import com.raiiiden.lambent.api.LightFrame;
import com.raiiiden.lambent.api.Point;
import com.raiiiden.lambent.client.LambentClient;
import com.raiiiden.lambent.client.LambentConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector3f;

final class LambentLink {
    private static final double ENTITY_SHADOWS_FAR = 64.0;
    private static final double BLOCK_SHADOWS_FAR = 128.0;
    private static final String TEST = System.getProperty("tripode.lights", "");

    private LambentLink() {
    }

    static void register() {
        LambentClient.register(100, LambentLink::collectMine);
        LambentClient.register(0, LambentLink::collectOthers);
    }

    static boolean drawingShadows() {
        return LambentClient.drawingShadows();
    }

    static boolean haze() {
        return LambentConfig.beamHaze();
    }

    static void setHaze(boolean haze) {
        LambentConfig.set(
            LambentConfig.lampDust(),
            haze,
            LambentConfig.lampEntityShadows(),
            LambentConfig.pointShadows(),
            LambentConfig.foliageShadows(),
            LambentConfig.shadowResolution(),
            LambentConfig.pixelLighting(),
            LambentConfig.pixelSize()
        );
    }

    private static Beam beam(LampBeam b) {
        float[] l = b.look();
        return l.length == 0
            ? new Beam(b.range(), b.edge(), b.dip(), b.intensity())
            : new Beam(b.range(), b.edge(), b.dip(), b.intensity(), l[0], l[1], l[2], l[3]);
    }

    private static void collectTubes(LightFrame frame) {
        long now = System.nanoTime();
        LambentLamps.TUBES.values().removeIf(tx -> now - tx.at() > 150000000L || tx.holder().isRemoved());
        if (!LambentLamps.TUBES.isEmpty()) {
            Vec3 eye = frame.eye();
            List<LambentLamps.Tube> list = new ArrayList<>(LambentLamps.TUBES.values());
            list.removeIf(tx -> tx.from().distanceToSqr(eye) > 12100.0);
            list.sort(Comparator.comparingDouble(tx -> tx.from().distanceToSqr(eye)));

            for (int i = 0; i < list.size() && i < 2 && frame.pointRoom(); i++) {
                LambentLamps.Tube t = list.get(i);
                Vector3f ambient = frame.ambient(t.from());
                float dark = 0.25F + 0.75F * Math.max(LightFrame.darkness(ambient), frame.weather());
                frame.point(
                    new Point(
                        frame.relative(t.from()),
                        new Vector3f(t.r() * dark, t.g() * dark, t.b() * dark),
                        t.reach(),
                        ambient,
                        90.0F,
                        new Vector3f(-1000000.0F),
                        new Vector3f(1000000.0F),
                        frame.relative(t.to()),
                        1.0F,
                        false
                    )
                );
            }
        }
    }

    private static void collectMine(LightFrame frame) {
        OwnBeams.applyHaze();
        collect(frame, true);
    }

    private static void collectOthers(LightFrame frame) {
        collect(frame, false);
        if (!TEST.equals("off") && !TEST.equals("notube")) {
            collectTubes(frame);
        }
    }

    private static void collect(LightFrame frame, boolean mine) {
        if (!TEST.equals("off")) {
            long now = System.nanoTime();
            LambentLamps.OFFERS.values().removeIf(ox -> now - ox.at() > 150000000L || ox.holder().isRemoved()
                || ox.holder() instanceof TripodEntity machine && !machine.lampsOn());
            Vec3 eye = frame.eye();
            List<LambentLamps.Offer> list = new ArrayList<>();

            for (LambentLamps.Offer o : LambentLamps.OFFERS.values()) {
                if (o.mine() == mine && (!TEST.equals("nopair") || o.last() == null) && (!TEST.equals("onlypair") || o.last() != null)) {
                    list.add(o);
                }
            }

            list.sort(Comparator.<LambentLamps.Offer>comparingInt(ox -> ox.last() == null ? 0 : 1).thenComparingDouble(ox -> ox.first().distanceToSqr(eye)));
            if (!mine) {
                LambentLamps.lastOffered = list.size();
                LambentLamps.lastHanded = frame.lamps();
            }

            for (LambentLamps.Offer ox : list) {
                if (!frame.lampRoom() || frame.lamps() >= TripodeConfig.maxLamps()) {
                    return;
                }

                hand(frame, ox);
            }
        }
    }

    private static void dazzle(LightFrame frame, LambentLamps.Offer o, float dark) {
        if (!o.mine() && !(o.holder() instanceof TripodEntity) && o.holder() != PilotClient.piloted()) {
            Vec3 glass = o.last() == null ? o.first() : o.first().add(o.last()).scale(0.5);
            Vec3 cam = frame.eye();
            Vec3 toCam = cam.subtract(glass);
            double dist = toCam.length();
            if (!(dist < 0.3) && !(dist > o.beam().range())) {
                Vec3 dir = toCam.scale(1.0 / dist);
                double cos = o.dir().dot(dir);
                if (!(cos <= 0.0)) {
                    double angle = Math.acos(Math.min(1.0, cos));
                    double cone = o.beam().edge();
                    double inBeam = Math.exp(-Math.pow(angle / (cone * 1.3), 2.0));
                    if (!(inBeam < 0.02)) {
                        if (o.holder().level().clip(new ClipContext(glass, cam, Block.VISUAL, Fluid.NONE, o.holder())).getType() != Type.BLOCK) {
                            Vec3 look = new Vec3(frame.camera().getLookVector());
                            double facing = Math.max(0.0, -look.dot(dir));
                            double scale = o.beam().range() / 30.0;
                            double glare = o.shine() * inBeam * (0.25 + 0.75 * Math.pow(facing, 6.0)) / (1.0 + dist / (28.0 * scale)) * (0.5 + 0.5 * dark);
                            Glare.report(Math.min(1.0, glare));
                        }
                    }
                }
            }
        }
    }

    private static double beamDistance(Vec3 glass, Vec3 dir, double range, Vec3 p) {
        double t = Math.max(0.0, Math.min(range, p.subtract(glass).dot(dir)));
        return p.distanceTo(glass.add(dir.scale(t)));
    }

    private static void hand(LightFrame frame, LambentLamps.Offer o) {
        Vec3 mid = o.last() == null ? o.first() : o.first().add(o.last()).scale(0.5);
        Vector3f ambient = frame.ambient(mid);
        float dark = Math.max(LightFrame.darkness(ambient), frame.weather());
        float k = (float)(o.shine() * (0.2 + 0.8 * dark)) * frame.fade(o.key(), 0.12F);
        if (!(k < 0.005F)) {
            dazzle(frame, o, dark);
            Vector3f color = new Vector3f(o.r() * k, o.g() * k, o.b() * k);
            Vector3f dir = o.dir().toVector3f();
            boolean entityShadows = !TEST.equals("noshadow");
            boolean blockShadows = !TEST.equals("noshadow");
            if (!TripodeConfig.farShadows()) {
                double far = beamDistance(mid, o.dir(), o.beam().range(), frame.eye());
                entityShadows &= far < 64.0;
                blockShadows &= far < 128.0;
            }

            if (o.last() == null) {
                frame.spot(
                    o.key(),
                    beam(o.beam()),
                    o.holder(),
                    frame.relative(o.first()),
                    dir,
                    1.0F,
                    color,
                    ambient,
                    !o.mine() && !o.noGlare() ? 1.0F : 0.0F,
                    o.handheld(),
                    entityShadows,
                    blockShadows
                );
            } else {
                Vector3f up = (o.up() == null ? new Vec3(0.0, 1.0, 0.0) : o.up()).toVector3f();
                frame.pair(
                    o.key(),
                    beam(o.beam()),
                    o.holder(),
                    frame.relative(o.first()),
                    frame.relative(o.last()),
                    dir,
                    up,
                    dir,
                    1.0F,
                    dir,
                    1.0F,
                    color,
                    ambient,
                    entityShadows,
                    blockShadows
                );
            }
        }
    }
}
