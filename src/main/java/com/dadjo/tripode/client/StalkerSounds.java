package com.dadjo.tripode.client;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.dadjo.tripode.stalker.StalkerMind;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class StalkerSounds {
    private static final double NEAR = 40.0;
    private static final Map<Integer, StalkerSounds.Loop> hums = new HashMap<>();
    private static final Map<Integer, StalkerSounds.Loop> charges = new HashMap<>();

    private StalkerSounds() {
    }

    @SubscribeEvent
    public static void onTick(Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null && !mc.isPaused()) {
            hums.values().removeIf(AbstractTickableSoundInstance::isStopped);
            charges.values().removeIf(AbstractTickableSoundInstance::isStopped);

            for (Entity en : mc.level.entitiesForRendering()) {
                if (en instanceof StalkerEntity s && s.isAlive() && !(s.distanceToSqr(mc.player) > 1600.0)) {
                    if (humming(s) && !hums.containsKey(s.getId())) {
                        start(mc, hums, s, (SoundEvent)Tripode.STALKER_HUM.get(), StalkerSounds::humming, true);
                    }

                    if (charging(s) && !charges.containsKey(s.getId())) {
                        start(mc, charges, s, (SoundEvent)Tripode.STALKER_CHARGE.get(), StalkerSounds::charging, false);
                    }
                }
            }
        }
    }

    private static boolean humming(StalkerEntity s) {
        return s.lampsOn() && s.state() != StalkerMind.State.REBOOT;
    }

    private static boolean charging(StalkerEntity s) {
        return s.state() == StalkerMind.State.CHARGE;
    }

    private static void start(
        Minecraft mc, Map<Integer, StalkerSounds.Loop> playing, StalkerEntity s, SoundEvent sound, Predicate<StalkerEntity> holds, boolean hum
    ) {
        StalkerSounds.Loop l = new StalkerSounds.Loop(s, sound, holds, hum);
        playing.put(s.getId(), l);
        mc.getSoundManager().play(l);
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final StalkerEntity s;
        private final Predicate<StalkerEntity> holds;
        private final boolean hum;
        private float fade = 0.0F;
        private boolean ending;
        private int dropFor;

        Loop(StalkerEntity s, SoundEvent sound, Predicate<StalkerEntity> holds, boolean hum) {
            super(sound, SoundSource.HOSTILE, RandomSource.create());
            this.s = s;
            this.holds = holds;
            this.hum = hum;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.x = s.getX();
            this.y = s.getY() + 1.5;
            this.z = s.getZ();
        }

        public void tick() {
            if (!this.s.isRemoved() && this.s.isAlive()) {
                if (!this.ending && !this.holds.test(this.s)) {
                    this.ending = true;
                }

                this.fade = Math.max(0.0F, Math.min(1.0F, this.fade + (this.ending ? -0.2F : (this.hum ? 0.1F : 0.34F))));
                if (this.ending && this.fade <= 0.0F) {
                    this.stop();
                } else {
                    this.x = this.s.getX();
                    this.y = this.s.getY() + 1.5;
                    this.z = this.s.getZ();
                    if (this.hum) {
                        if (this.dropFor > 0) {
                            this.dropFor--;
                        } else if (this.random.nextInt(90) == 0) {
                            this.dropFor = 2 + this.random.nextInt(6);
                        }

                        float waver = 0.85F + 0.15F * (float)Math.sin(this.s.tickCount * 0.37 + this.s.getId());
                        this.volume = this.fade * (this.dropFor > 0 ? 0.12F : 0.7F * waver);
                        this.pitch = 0.96F + 0.06F * (float)Math.sin(this.s.tickCount * 0.11 + this.s.getId() * 3);
                    } else {
                        this.volume = this.fade * 0.95F;
                        this.pitch = 1.0F;
                    }
                }
            } else {
                this.stop();
            }
        }
    }
}
