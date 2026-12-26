package com.dadjo.tripode.entity;

import com.dadjo.tripode.entity.ScannerPath.Node;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ScannerCollision {
    static final double RADIUS = .30;
    private final TripodEntity ship;
    boolean boundary;

    ScannerCollision(TripodEntity ship) { this.ship = ship; }

    boolean clear(Node a, Node b) {
        return clear(new AABB(a.x(), a.y(), a.z(), b.x(), b.y(), b.z()).inflate(RADIUS));
    }

    // A conservative sweep of the probe and segment, including both sides of a chunk seam.
    boolean clear(AABB box) {
        var level = ship.level();
        var border = level.getWorldBorder();
        if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
            || box.minX < border.getMinX() || box.maxX > border.getMaxX()
            || box.minZ < border.getMinZ() || box.maxZ > border.getMaxZ()) return false;
        ServerPlayer pilot = ship.pilot();
        for (int x = Mth.floor(box.minX) >> 4; x <= Mth.floor(box.maxX) >> 4; x++) {
            for (int z = Mth.floor(box.minZ) >> 4; z <= Mth.floor(box.maxZ) >> 4; z++) {
                if (!level.hasChunk(x, z) || (pilot != null && (!pilot.getChunkTrackingView().contains(x, z)
                    || pilot.connection.chunkSender.isPending(ChunkPos.asLong(x, z))))) {
                    boundary = true;
                    return false;
                }
            }
        }
        return !level.getBlockCollisions(ship, box).iterator().hasNext();
    }

    boolean socketClear(Vec3 root) {
        return clear(new AABB(root, root.add(0, -ManualScanner.EXTENSION, 0)).inflate(RADIUS));
    }

    boolean supported() {
        for (int i = 0; i < 3; i++) {
            Vec3 foot = ship.planted(i);
            if (foot == null || !ship.level().hasChunkAt(net.minecraft.core.BlockPos.containing(foot))) return false;
            double floor = TripodEntity.floorAt(ship.level(), foot.x, foot.z, foot.y + 1);
            if (!Double.isFinite(floor) || Math.abs(floor - foot.y) > .51) return false;
        }
        return true;
    }

    boolean canLower(double amount) {
        Vec3 hull = ship.hullCenter();
        Vec3 seat = ship.seat(ship.pilot());
        return clear(new AABB(hull.add(-12, -17 - amount, -12), hull.add(12, -16, 12)))
            && clear(new AABB(seat.add(-1, -amount - .2, -1), seat.add(1, 2, 1)));
    }

    // Keep all feet planted. Reduce the drop on slopes before abandoning the manoeuvre.
    int drop() {
        if (!supported()) return 0;
        Vec3 hull = ship.hullCenter();
        for (int d = 32; d >= 16; d -= 4) {
            Vec3 low = hull.add(0, -d, 0);
            Vec3 seat = ship.seat(ship.pilot());
            if (!clear(new AABB(low.add(-12, -17, -12), hull.add(12, 9, 12)))
                || !clear(new AABB(seat.add(-1, -d - 5, -2), seat.add(1, 2, 2)).inflate(1, 0, 1))
                || !socketClear(ship.scanner.socket().add(0, -d, 0))) continue;
            boolean stable = true;
            for (int i = 0; i < 3 && stable; i++) {
                Vec3 foot = ship.planted(i);
                Vec3 hip = ship.hipWorld(i);
                if (foot == null || hip.y - d - foot.y < LegSolver.FOOT_BELOW_HIP
                    || hip.distanceTo(foot) > LegSolver.REACH) {
                    stable = false;
                    break;
                }
                for (int j = 4; j <= d; j += 4) {
                    if (!LegSolver.clearAt(ship.level(), hip.add(0, -j, 0), foot,
                        LegSolver.outward(hull, foot), ship.syncedBend(i))) {
                        stable = false;
                        break;
                    }
                }
            }
            if (stable) return d;
        }
        return 0;
    }
}
