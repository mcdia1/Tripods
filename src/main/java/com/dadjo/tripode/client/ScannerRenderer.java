package com.dadjo.tripode.client;

import com.dadjo.tripode.entity.ManualScanner;
import java.util.ArrayList;
import net.minecraft.world.phys.Vec3;

final class ScannerRenderer {
    /** Combine collinear samples into mechanical links. Never smooth across a bend. */
    static Vec3[] chain(ManualScanner scanner, float partialTick) {
        var samples = scanner.visiblePath(partialTick);
        var out = new ArrayList<Vec3>();
        for (int i = 0; i < samples.size(); i++) {
            Vec3 here = ManualScanner.point(samples.get(i));
            if (i > 0 && i + 1 < samples.size()) {
                Vec3 next = ManualScanner.point(samples.get(i + 1));
                Vec3 from = out.getLast();
                if (next.distanceToSqr(from) <= .75 * .75
                    && here.distanceTo(from) + here.distanceTo(next) - from.distanceTo(next) < 1e-8) continue;
            }
            out.add(here);
        }
        return out.toArray(Vec3[]::new);
    }
}
