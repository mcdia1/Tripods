package com.raiiiden.lambent.api;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public interface LightFrame {
    Camera camera();
    Vec3 eye();
    Vector3f ambient(Vec3 pos);
    Vector3f relative(Vec3 pos);
    float fade(int key, float speed);
    boolean lampRoom();
    int lamps();
    boolean pointRoom();
    boolean point(Point point);
    float weather();
    boolean spot(int key, Beam beam, Entity holder, Vector3f pos, Vector3f dir,
                 float scale, Vector3f color, Vector3f ambient, float glare, boolean handheld,
                 boolean entityShadows, boolean blockShadows);
    boolean pair(int key, Beam beam, Entity holder, Vector3f first, Vector3f last, Vector3f dir,
                 Vector3f up, Vector3f firstDir, float firstScale, Vector3f lastDir, float lastScale,
                 Vector3f color, Vector3f ambient, boolean entityShadows, boolean blockShadows);

    static float darkness(Vector3f ambient) {
        throw new UnsupportedOperationException("Compile-only Lambent signature");
    }
}
