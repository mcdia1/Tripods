package com.dadjo.tripode.client;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.crawler.CrawlerEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;

public class CrawlerWalkSound extends AbstractTickableSoundInstance {
    private static final double FULL = 0.38;
    private static final double HEARD_FROM = 48.0;
    private final CrawlerEntity crawler;
    private Vec3 last;
    private double pace;

    private CrawlerWalkSound(CrawlerEntity crawler) {
        super((SoundEvent)Tripode.CRAWLER_WALK.get(), SoundSource.HOSTILE, crawler.getRandom());
        this.crawler = crawler;
        this.looping = true;
        this.delay = 0;
        this.volume = 1.0E-4F;
        this.pitch = 0.85F;
        this.last = crawler.position();
        this.x = crawler.getX();
        this.y = crawler.getY();
        this.z = crawler.getZ();
    }

    public boolean canStartSilent() {
        return true;
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!this.crawler.isRemoved() && this.crawler.isAlive() && mc.player != null && !(this.crawler.distanceTo(mc.player) > 56.0)) {
            Vec3 now = this.crawler.position();
            double speed = now.distanceTo(this.last);
            this.last = now;
            double want = this.crawler.quiet() ? 0.0 : Mth.clamp(speed / 0.38, 0.0, 1.2);
            this.pace = this.pace + (want - this.pace) * (want > this.pace ? 0.35 : 0.12);
            this.volume = (float)Math.max(1.0E-4, Math.min(1.3, this.pace * 1.3));
            this.pitch = (float)(0.82 + 0.4 * Math.min(1.0, this.pace));
            this.x = now.x;
            this.y = now.y;
            this.z = now.z;
        } else {
            this.stop();
        }
    }

    @EventBusSubscriber(
        modid = "tripode",
        value = {Dist.CLIENT}
    )
    public static final class Players {
        private static final Map<Integer, CrawlerWalkSound> playing = new HashMap<>();

        private Players() {
        }

        @SubscribeEvent
        public static void onTick(Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.player != null) {
                playing.values().removeIf(AbstractTickableSoundInstance::isStopped);

                for (Entity e : mc.level.entitiesForRendering()) {
                    if (e instanceof CrawlerEntity c && !playing.containsKey(c.getId()) && c.isAlive() && !(c.distanceTo(mc.player) > 48.0)) {
                        CrawlerWalkSound s = new CrawlerWalkSound(c);
                        playing.put(c.getId(), s);
                        mc.getSoundManager().play(s);
                    }
                }
            } else {
                playing.clear();
            }
        }
    }
}
