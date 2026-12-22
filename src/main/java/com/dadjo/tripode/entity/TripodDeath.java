package com.dadjo.tripode.entity;

import com.dadjo.tripode.Tripode;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class TripodDeath {
    public static final double AGONY = 2.4;
    public static final double BUCKLE = 2.4;
    public static final double FALL = 6.4;
    public static final double IMPACT = 9.0;
    public static final double WRECK = 14.0;
    public static final int WRECK_LASTS = 24000;
    public static final double RESTS_AT = 9.0;
    public static final double SLIDE = 7.0;
    public static final int LAMP = 0;
    public static final int HIP = 1;
    public static final int KNEE = 2;
    public static final int FLANK = 3;
    public static final int REAR = 4;
    public static final int TOP = 5;
    public static final int HIP2 = 6;
    public static final int KNEE3 = 7;
    public static final int LANDING = 8;
    public static final int HULL = 9;
    public static final double[] TIMES = new double[]{0.3, 0.9, 1.6, 2.4, 3.6, 4.8, 5.6, 6.4, 7.2, 8.0, 9.0, 9.35, 9.8, 10.5, 11.6, 13.0};
    public static final double[] POWER = new double[]{0.35, 0.35, 0.4, 1.7, 1.3, 1.5, 1.1, 1.5, 1.3, 1.2, 3.3, 1.1, 0.9, 1.5, 0.8, 1.0};
    public static final int[] WHERE = new int[]{0, 0, 0, 1, 2, 3, 4, 6, 5, 7, 8, 9, 9, 9, 9, 5};
    private static final double NOTICED = 48.0;
    private static final double SEEN_FROM = 320.0;

    private TripodDeath() {
    }

    public static double slide(double t) {
        return 7.0 * smooth((t - 6.4) / 2.5999999999999996);
    }

    public static double drop(double t, double fall) {
        if (t < 2.4 || fall <= 0.0) {
            return 0.0;
        } else if (t < 6.4) {
            double s = (t - 2.4) / 4.0;
            double lurch = 0.07 * smooth((t - 2.4) / 0.35) + 0.03 * smooth((t - 3.6) / 0.3) + 0.03 * smooth((t - 4.8) / 0.3);
            return fall * (lurch + 0.06 * s * s);
        } else {
            double before = 0.19;
            if (t < 9.0) {
                return fall * (before + (1.0 - before) * Math.pow((t - 6.4) / 2.5999999999999996, 2.3));
            } else {
                double s = t - 9.0;
                return fall - 1.6 * Math.exp(-s * 4.0) * Math.abs(Math.sin(s * 9.0));
            }
        }
    }

    public static int fallingLeg(TripodEntity t) {
        return Math.floorMod(t.getId() * 7 + 1, 3);
    }

    private static double smooth(double x) {
        x = Mth.clamp(x, 0.0, 1.0);
        return x * x * (3.0 - 2.0 * x);
    }

    static Vec3 where(TripodEntity t, int kind, RandomSource rnd) {
        Vec3 c = t.hullCenter().add(0.0, t.bodyLift(), 0.0);
        Vec3 fwd = TripodEntity.forward(t.getYRot());
        Vec3 left = new Vec3(fwd.z, 0.0, -fwd.x);
        int f = fallingLeg(t);

        return switch (kind) {
            case 0 -> c.add(fwd.scale(20.0)).add(0.0, -4.0, 0.0);
            case 1 -> t.hipWorld(f);
            case 2 -> t.hipWorld(f).lerp(t.plantedFoot(f), 0.4);
            case 3 -> c.add(left.scale(rnd.nextBoolean() ? 15.0 : -15.0)).add(0.0, 3.0, 0.0);
            case 4 -> c.add(fwd.scale(-25.0)).add(0.0, 6.0, 0.0);
            case 5 -> c.add(0.0, 14.0, 0.0).add(fwd.scale(4.0));
            case 6 -> t.hipWorld((f + 1) % 3);
            case 7 -> t.hipWorld((f + 2) % 3).lerp(t.plantedFoot((f + 2) % 3), 0.4);
            case 8 -> {
                Vec3 to = t.plantedFoot(f).subtract(c);
                to = new Vec3(to.x, 0.0, to.z);
                yield c.add(0.0, -8.0, 0.0).add(to.lengthSqr() < 0.001 ? Vec3.ZERO : to.normalize().scale(11.0));
            }
            default -> c.add(rnd.nextGaussian() * 12.0, 4.0 + rnd.nextDouble() * 6.0, rnd.nextGaussian() * 12.0);
        };
    }

    static void begin(ServerLevel sl, TripodEntity t) {
        t.harvest.releaseAll(sl);
        Vec3 c = t.hullCenter().add(0.0, t.bodyLift(), 0.0);
        sl.playSound(null, c.x, c.y, c.z, (SoundEvent)Tripode.HORN.get(), SoundSource.HOSTILE, 30.0F, 0.5F);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.WARDEN_DEATH, SoundSource.HOSTILE, 16.0F, 0.4F);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 16.0F, 0.4F);
    }

    static void tick(ServerLevel sl, TripodEntity t) {
        double now = t.dyingTime(0.0F);
        double before = now - 0.05;
        RandomSource rnd = t.getRandom();
        Vec3 c = t.hullCenter().add(0.0, t.bodyLift(), 0.0);
        if (now > 1.0 && now < 9.0 && t.tickCount % 7 == 0) {
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.HOSTILE, 12.0F, 0.3F + 0.2F * rnd.nextFloat());
        }

        if (crossed(before, now, 2.4499999999999997)) {
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_DESTROY, SoundSource.HOSTILE, 16.0F, 0.35F);
        }

        if (crossed(before, now, 6.5)) {
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_DESTROY, SoundSource.HOSTILE, 16.0F, 0.3F);
        }

        if (crossed(before, now, 6.800000000000001)) {
            sl.playSound(null, c.x, c.y, c.z, (SoundEvent)Tripode.HORN.get(), SoundSource.HOSTILE, 20.0F, 0.42F);
        }

        for (int k = 0; k < TIMES.length; k++) {
            if (crossed(before, now, TIMES[k])) {
                Vec3 at = where(t, WHERE[k], rnd);
                blast(sl, t, at, POWER[k]);
                if (WHERE[k] == 8) {
                    landed(sl, t, c);
                }
            }
        }

        if (now > 9.0 && now - 9.0 < 60.0 && t.tickCount % 40 == 0) {
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_AMBIENT, SoundSource.HOSTILE, 8.0F, 0.5F);
        }
    }

    private static boolean crossed(double before, double now, double at) {
        return before < at && now >= at;
    }

    static void blast(ServerLevel sl, TripodEntity t, Vec3 at, double power) {
        RandomSource rnd = t.getRandom();
        float vol = (float)(6.0 + 7.0 * power);
        sl.playSound(null, at.x, at.y, at.z, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, vol, 0.35F + 0.15F * rnd.nextFloat());
        sl.playSound(null, at.x, at.y, at.z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, vol * 0.7F, 0.45F + 0.2F * rnd.nextFloat());
        if (power > 1.0) {
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.HOSTILE, vol * 0.6F, 0.5F);
        }

        double reach = 5.0 * power;

        for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach), vx -> !(vx instanceof TripodEntity) && !t.friendly(vx))) {
            double d = v.position().distanceTo(at);
            if (!(d > reach)) {
                float hurt = (float)(12.0 * power * (1.0 - d / reach));
                v.hurt(sl.damageSources().explosion(t, t), hurt);
                v.igniteForSeconds(4.0F);
                Vec3 push = v.position().subtract(at).normalize().scale(1.3 * power * (1.0 - d / reach));
                v.push(push.x, 0.35 + push.y * 0.5, push.z);
            }
        }

        // Detached fire and falling debris have no reliable damage source after landing.
        if (t.griefingNow() && !t.personal()) {
            for (int k = 0; k < (int)(2.0 * power); k++) {
                double gx = at.x + rnd.nextGaussian() * 3.0 * power;
                double gz = at.z + rnd.nextGaussian() * 3.0 * power;
                double y = TripodEntity.groundAt(sl, gx, gz, at.y + 6.0);
                if (!Double.isNaN(y)) {
                    BlockPos f = BlockPos.containing(gx, y, gz);
                    if (sl.getBlockState(f).isAir() && at.y - y < 8.0 * power) {
                        sl.setBlockAndUpdate(f, Blocks.FIRE.defaultBlockState());
                    }
                }
            }

            if (power >= 1.4) {
                for (int kx = 0; kx < (int)(power * 2.0); kx++) {
                    BlockState metal = rnd.nextInt(3) == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
                    BlockPos p = BlockPos.containing(at.x + rnd.nextGaussian(), at.y + 1.0, at.z + rnd.nextGaussian());
                    if (sl.getBlockState(p).isAir()) {
                        FallingBlockEntity piece = FallingBlockEntity.fall(sl, p, metal);
                        Vec3 d = new Vec3(rnd.nextGaussian(), 0.6 + rnd.nextDouble(), rnd.nextGaussian())
                            .normalize()
                            .scale(0.6 + rnd.nextDouble() * 0.9 * power);
                        piece.setDeltaMovement(d);
                        piece.dropItem = false;
                    }
                }
            }
        }
    }

    private static void landed(ServerLevel sl, TripodEntity t, Vec3 c) {
        double ground = c.y - 9.0;

        for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(22.0, 14.0, 22.0), vx -> !(vx instanceof TripodEntity) && !t.friendly(vx))) {
            double d = Math.hypot(v.getX() - c.x, v.getZ() - c.z);
            if (d < 13.0) {
                v.hurt(sl.damageSources().fallingBlock(t), 60.0F);
            } else if (d < 22.0) {
                v.push((v.getX() - c.x) / d * 1.2, 0.6, (v.getZ() - c.z) / d * 1.2);
            }
        }

        sl.playSound(null, c.x, ground, c.z, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 48.0F, 0.28F);
        sl.playSound(null, c.x, ground, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 30.0F, 0.45F);
        sl.playSound(null, c.x, ground, c.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 48.0F, 0.45F);
        sl.playSound(null, c.x, ground, c.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 24.0F, 0.3F);
    }

    static boolean seen(ServerLevel sl, TripodEntity t) {
        Vec3 c = t.hullCenter().add(0.0, t.bodyLift(), 0.0);

        for (ServerPlayer p : sl.players()) {
            Vec3 eye = p.getEyePosition();
            Vec3 to = c.subtract(eye);
            double d = to.length();
            if (!(d > 320.0)) {
                if (d < 48.0) {
                    return true;
                }

                if (!(p.getViewVector(1.0F).dot(to) / d < 0.25)) {
                    for (Vec3 aim : new Vec3[]{c, c.add(0.0, 12.0, 0.0)}) {
                        if (sl.clip(new ClipContext(eye, aim, Block.VISUAL, Fluid.NONE, p)).getType() == Type.MISS) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    static void search(ServerLevel sl, TripodEntity t, Player p) {
        RandomSource rnd = t.getRandom();
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.NEUTRAL, 1.2F, 0.6F);
        give(p, new ItemStack((ItemLike)Tripode.CORE.get(), 1));
        give(p, new ItemStack((ItemLike)Tripode.PLATE.get(), 3 + rnd.nextInt(4)));
        give(p, new ItemStack((ItemLike)Tripode.SERVO.get(), 2 + rnd.nextInt(3)));
        give(p, new ItemStack((ItemLike)Tripode.BULB.get(), 1 + rnd.nextInt(2)));
        p.displayClientMessage(Component.translatable("tripode.epave_tripode.fouillee"), true);
    }

    private static void give(Player p, ItemStack s) {
        if (!p.getInventory().add(s)) {
            p.drop(s, false);
        }
    }
}
