package com.dadjo.tripode.client;

import com.dadjo.tripode.turret.TurretEntity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class TurretClient {
    static float forcedCharge = -1.0F;
    private static final Map<TurretEntity, float[]> WAS = new WeakHashMap<>();

    private TurretClient() {
    }

    static double charge() {
        if (forcedCharge >= 0.0F) {
            return forcedCharge;
        } else {
            LocalPlayer p = Minecraft.getInstance().player;
            return p != null && p.getVehicle() instanceof TurretEntity ? p.getJumpRidingScale() : 0.0;
        }
    }

    public static void tick(TurretEntity e) {
        Level level = e.level();
        Minecraft mc = Minecraft.getInstance();
        boolean manned = e.gunner() != null;
        boolean mine = manned && e.gunner() == mc.player;
        float loaded = e.loaded(0.0F);
        float since = e.sinceShot(0.0F);
        float charge = mine ? (float)charge() : 0.0F;
        float[] was = WAS.computeIfAbsent(e, kx -> new float[]{manned ? 1.0F : 0.0F, loaded, 0.0F});
        Vec3 aim = e.aim();
        Vec3 side = aim.cross(new Vec3(0.0, 1.0, 0.0));
        side = side.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
        Vec3 pivot = e.position().add(0.0, 1.6875, 0.0);
        Vec3 muzzle = e.muzzle();
        if (manned && was[0] == 0.0F) {
            level.playLocalSound(e.getX(), e.getY(), e.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 0.7F, 1.7F, false);
        }

        if (!manned && was[0] == 1.0F) {
            level.playLocalSound(e.getX(), e.getY(), e.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.NEUTRAL, 0.7F, 1.7F, false);
        }

        if (charge > 0.02F) {
            int n = 1 + (int)(charge * 4.0F);

            for (int k = 0; k < n; k++) {
                double along = 0.4 + level.random.nextDouble() * 2.6;
                double across = (level.random.nextDouble() - 0.5) * 0.35;
                Vec3 p = pivot.add(aim.scale(along)).add(side.scale(across));
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, side.x * across * 0.3, 0.02, side.z * across * 0.3);
            }

            if (charge > 0.9F && level.random.nextInt(2) == 0) {
                level.addParticle(ParticleTypes.END_ROD, muzzle.x, muzzle.y, muzzle.z, aim.x * 0.05, aim.y * 0.05, aim.z * 0.05);
            }

            if (e.tickCount % 4 == 0) {
                level.playLocalSound(
                    e.getX(), e.getY() + 1.5, e.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 0.6F + 1.2F * charge, false
                );
            }

            if (was[2] <= 0.02F) {
                level.playLocalSound(e.getX(), e.getY() + 1.5, e.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.5F, 1.8F, false);
            }
        }

        if (since >= 1.0F && since < 45.0F) {
            if (since < 12.0F && e.tickCount % 2 == 0) {
                level.addParticle(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, aim.x * 0.03, 0.04, aim.z * 0.03);
            }

            if (since > 4.0F && e.tickCount % 3 == 0) {
                for (int s = -1; s <= 1; s += 2) {
                    double along = 0.6 + level.random.nextDouble() * 1.8;
                    Vec3 p = pivot.add(aim.scale(along)).add(side.scale(s * 0.42));
                    level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, side.x * s * 0.06, 0.03, side.z * s * 0.06);
                }
            }

            if (since >= 8.0F && since < 9.0F) {
                level.playLocalSound(e.getX(), e.getY() + 1.5, e.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.5F, 1.4F, false);
            }
        }

        if (manned && was[1] < 1.0F && loaded >= 1.0F) {
            level.playLocalSound(e.getX(), e.getY() + 1.5, e.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.5F, false);

            for (int k = 0; k < 6; k++) {
                Vec3 p = pivot.add(aim.scale(0.6 + k * 0.45));
                level.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0.0, 0.02, 0.0);
            }
        }

        was[0] = manned ? 1.0F : 0.0F;
        was[1] = loaded;
        was[2] = charge;
    }
}
