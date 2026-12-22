package com.dadjo.tripode.stalker;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class StalkerLamps {
    public static final double STAND = 2.0;
    public static final Vec3[] PIVOT = new Vec3[]{new Vec3(-3.16, -3.718, 9.952), new Vec3(3.16, -3.718, 9.952)};
    public static final Vec3 REST = new Vec3(0.0, -0.3219, 0.9468);
    public static final double CONE = 0.2;
    public static final double MOUTH = 0.09375;
    public static final double REACH = 30.0;
    public static final double TURN = Math.toRadians(55.0);

    public static Vec3[] frame(float yawDeg) {
        double yaw = yawDeg * (float) (Math.PI / 180.0);
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        return new Vec3[]{fwd, new Vec3(0.0, 1.0, 0.0), new Vec3(fwd.z, 0.0, -fwd.x)};
    }

    public static Vec3 at(Vec3 shell, Vec3 fwd, Vec3 up, Vec3 left, Vec3 m) {
        return shell.add(left.scale(m.x / 16.0)).add(up.scale(m.y / 16.0)).add(fwd.scale(m.z / 16.0));
    }

    public static Vec3 want(int k, Vec3 look, Vec3 fwd, Vec3 up, Vec3 left) {
        Vec3 aim = look.add(0.0, -0.2, 0.0).normalize().add(left.scale(Math.signum(PIVOT[k].x) * 0.1)).normalize();
        Vec3 rest = fwd.scale(REST.z).add(up.scale(REST.y)).normalize();
        double ang = Math.acos(Mth.clamp(aim.dot(rest), -1.0, 1.0));
        if (ang <= TURN) {
            return aim;
        } else {
            Vec3 side = aim.subtract(rest.scale(aim.dot(rest))).normalize();
            return rest.scale(Math.cos(TURN)).add(side.scale(Math.sin(TURN))).normalize();
        }
    }

    public static Vec3 glass(Vec3 pivot, Vec3 aim) {
        return pivot.add(aim.scale(0.071875));
    }
}
