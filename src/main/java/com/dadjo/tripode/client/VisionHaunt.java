package com.dadjo.tripode.client;

import com.dadjo.tripode.Tripode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class VisionHaunt {
    private static int nextHeart;
    private static int nextSteps;
    private static int nextHorn;
    private static boolean horned;
    private static final List<Object[]> LATER = new ArrayList<>();
    private static int tick;

    private VisionHaunt() {
    }

    static void begin(RandomSource r) {
        LATER.clear();
        tick = 0;
        nextHeart = 200 + r.nextInt(200);
        nextSteps = 200 + r.nextInt(300);
        nextHorn = 160 + r.nextInt(400);
        horned = r.nextInt(3) != 0;
    }

    static void end() {
        LATER.clear();
    }

    static void tick(Minecraft mc, LocalPlayer p) {
        RandomSource r = p.getRandom();
        tick++;
        if (--nextHeart <= 0) {
            nextHeart = 300 + r.nextInt(300);

            for (int i = 0; i < 5; i++) {
                later(i * (18 - i * 2), SoundEvents.WARDEN_HEARTBEAT, p.getX(), p.getY() + 1.0, p.getZ(), 0.55F + 0.08F * i, 0.8F);
            }
        }

        if (--nextSteps <= 0) {
            nextSteps = 400 + r.nextInt(500);
            double a = Math.toRadians(p.getYRot());
            double bx = p.getX() + Math.sin(a) * 5.0;
            double bz = p.getZ() - Math.cos(a) * 5.0;
            int n = 3 + r.nextInt(3);

            for (int i = 0; i < n; i++) {
                double sx = bx + (r.nextDouble() - 0.5);
                double sz = bz + (r.nextDouble() - 0.5);
                later(i * 9, SoundEvents.GRASS_STEP, sx, p.getY(), sz, 0.5F, 0.85F + 0.1F * r.nextFloat());
            }
        }

        if (horned && --nextHorn <= 0) {
            horned = false;
            double a = r.nextDouble() * Math.PI * 2.0;
            at(mc, (SoundEvent)Tripode.HORN.get(), p.getX() + Math.cos(a) * 120.0, p.getY() + 20.0, p.getZ() + Math.sin(a) * 120.0, 4.0F, 0.62F);
        }

        Iterator<Object[]> it = LATER.iterator();

        while (it.hasNext()) {
            Object[] l = it.next();
            if ((Integer)l[0] <= tick) {
                it.remove();
                at(mc, (SoundEvent)l[1], (Double)l[2], (Double)l[3], (Double)l[4], (Float)l[5], (Float)l[6]);
            }
        }
    }

    private static void later(int ticks, SoundEvent s, double x, double y, double z, float volume, float pitch) {
        LATER.add(new Object[]{tick + ticks, s, x, y, z, volume, pitch});
    }

    private static void at(Minecraft mc, SoundEvent s, double x, double y, double z, float volume, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(s, SoundSource.AMBIENT, volume, pitch, RandomSource.create(), x, y, z));
    }
}
