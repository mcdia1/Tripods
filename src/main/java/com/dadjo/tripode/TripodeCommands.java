package com.dadjo.tripode;

import com.dadjo.tripode.entity.ProbeEntity;
import com.dadjo.tripode.entity.TripodEmergence;
import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.weed.RedRootBlock;
import com.dadjo.tripode.weed.RootGrowth;
import com.dadjo.tripode.weed.RootStrike;
import com.dadjo.tripode.weed.Weed;
import com.dadjo.tripode.world.Invasion;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Comparator;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(
    modid = "tripode"
)
public final class TripodeCommands {
    private TripodeCommands() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tripod")
            .then(Commands.literal("come").executes(TripodeCommands::come))
            .then(Commands.literal("release").executes(ctx -> {
                List<TripodEntity> all = tripods(ctx.getSource().getPlayerOrException());
                all.forEach(t -> t.orderedSpot = null);
                return all.size();
            }))
            .then(Commands.literal("status").executes(ctx -> {
                List<TripodEntity> all = tripods(ctx.getSource().getPlayerOrException());
                all.forEach(
                    t -> ctx.getSource()
                        .sendSuccess(() -> Component.literal(t.brain.describe()), false)
                );
                return all.size();
            }))
            .then(Commands.literal("fire").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                List<TripodEntity> all = tripods(player);
                all.forEach(t -> {
                    t.brain.notice(player);
                    t.brain.fireSoon();
                });
                return all.size();
            }))
            .then(Commands.literal("weed")
                .requires(s -> s.hasPermission(2))
                .executes(ctx -> weed(ctx.getSource(), !TripodeConfig.WEED.get()))
                .then(Commands.literal("on").executes(ctx -> weed(ctx.getSource(), true)))
                .then(Commands.literal("off").executes(ctx -> weed(ctx.getSource(), false))))
            .then(Commands.literal("wake").executes(ctx -> wakeAhead(ctx.getSource())))
            .then(Commands.literal("invasion").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                int n = Invasion.hunt(player.serverLevel(), player, 3).size();
                if (n == 0) {
                    ctx.getSource()
                        .sendFailure(Component.literal("Nowhere to bring one in without you seeing it."));
                }

                return n;
            }).then(Commands.literal("wake").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                if (Invasion.first(player.serverLevel(), player) != null) {
                    return 1;
                } else {
                    ctx.getSource()
                        .sendFailure(Component.literal("No open ground around: only water or buildings."));
                    return 0;
                }
            })).then(Commands.literal("status").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                ctx.getSource()
                    .sendSuccess(() -> Component.literal(Invasion.describe(player.serverLevel())), false);
                return 1;
            })))
            .then(Commands.literal("heatray").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                List<TripodEntity> all = tripods(player);
                all.forEach(t -> t.brain.notice(player));
                return all.size();
            }))
            .then(Commands.literal("racines").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                int n = RootGrowth.grow(player.serverLevel(), player.blockPosition(), player.getRandom(), 160);
                ctx.getSource().sendSuccess(() -> Component.literal(n + " blocks of red root."), false);
                return n;
            }))
            .then(Commands.literal("probe").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                TripodEntity t = tripods(player).stream().min(Comparator.comparingDouble(x -> x.distanceToSqr(player))).orElse(null);
                if (t == null) {
                    ctx.getSource().sendFailure(Component.literal("No tripod near."));
                    return 0;
                } else if (!t.brain.probeAt(player.serverLevel(), player.position(), player.getUUID())) {
                    ctx.getSource()
                        .sendFailure(Component.literal("No way in to you from it: " + ProbeEntity.why));
                    return 0;
                } else {
                    return 1;
                }
            }))
            .then(Commands.literal("kill").requires(s -> s.hasPermission(2)).executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                TripodEntity t = tripods(player).stream().min(Comparator.comparingDouble(x -> x.distanceToSqr(player))).orElse(null);
                if (t == null) {
                    ctx.getSource().sendFailure(Component.literal("No tripod near."));
                    return 0;
                } else {
                    int far = (int)Math.sqrt(t.distanceToSqr(player));
                    if (t.dying()) {
                        t.discard();
                    } else {
                        t.startDying();
                    }

                    ctx.getSource()
                        .sendSuccess(() -> Component.literal("Tripod destroyed (" + far + " blocks away)."), true);
                    return 1;
                }
            }))
            .then(
                Commands.literal("health").requires(s -> s.hasPermission(2))
                    .executes(
                        ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            TripodEntity t = tripods(player)
                                .stream()
                                .filter(x -> !x.dying())
                                .min(Comparator.comparingDouble(x -> x.distanceToSqr(player)))
                                .orElse(null);
                            if (t == null) {
                                ctx.getSource().sendFailure(Component.literal("No tripod near."));
                                return 0;
                            } else {
                                int far = (int)Math.sqrt(t.distanceToSqr(player));
                                int hp = (int)Math.ceil(t.getHealth());
                                int max = (int)t.getMaxHealth();
                                ctx.getSource()
                                    .sendSuccess(
                                        () -> Component.literal(
                                            "Tripod: "
                                                + hp
                                                + " / "
                                                + max
                                                + " HP ("
                                                + Math.round(100.0 * hp / max)
                                                + "%), "
                                                + far
                                                + " blocks away."
                                        ),
                                        false
                                    );
                                return hp;
                            }
                        }
                    )
            )
            .then(Commands.literal("epine").requires(s -> s.hasPermission(2)).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                ServerLevel sl = p.serverLevel();
                BlockPos root = null;

                for (BlockPos q : BlockPos.betweenClosed(p.blockPosition().offset(-2, -1, -2), p.blockPosition().offset(2, 1, 2))) {
                    if (sl.getBlockState(q).getBlock() instanceof RedRootBlock) {
                        root = q.immutable();
                        break;
                    }
                }

                if (root == null) {
                    Vec3 look = p.getLookAngle();
                    root = BlockPos.containing(p.getX() + look.x * 1.2, p.getY(), p.getZ() + look.z * 1.2);
                    if (!sl.getBlockState(root).isAir()) {
                        root = p.blockPosition();
                    }

                    sl.setBlock(root, ((RedRootBlock)Weed.ROOT.get()).defaultBlockState(), 3);
                }

                RootStrike.strike(sl, p, root);
                return 1;
            }))
            .then(Commands.literal("horn").executes(ctx -> {
                List<TripodEntity> all = tripods(ctx.getSource().getPlayerOrException())
                    .stream()
                    .filter(x -> !x.dying())
                    .toList();
                all.forEach(TripodEntity::sound);
                return all.size();
            })));
    }

    private static int come(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getViewVector(1.0F).scale(400.0)), Block.COLLIDER, Fluid.NONE, player));
        if (hit.getType() == Type.MISS) {
            ctx.getSource().sendFailure(Component.literal("Look at a block."));
            return 0;
        } else {
            List<TripodEntity> all = tripods(player);
            all.forEach(t -> t.orderedSpot = hit.getLocation());
            ctx.getSource().sendSuccess(() -> Component.literal(all.size() + " tripod(s) on the way."), false);
            return all.size();
        }
    }

    private static int wakeAhead(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 flat = new Vec3(look.x, 0.0, look.z).normalize();
        Vec3 at = player.position().add(flat.scale(140.0));
        Vec3 spot = TripodEmergence.findSpot(player.serverLevel(), at.x, at.z, 90.0);
        if (spot == null) {
            source.sendFailure(Component.literal("No open ground that way: only water or buildings."));
            return 0;
        } else {
            TripodEmergence.wake(player.serverLevel(), spot);
            return 1;
        }
    }

    private static int weed(CommandSourceStack source, boolean on) {
        TripodeConfig.WEED.set(on);
        TripodeConfig.WEED.save();
        source.sendSuccess(() -> Component.translatable(on ? "tripode.weed.on" : "tripode.weed.off"), true);
        return on ? 1 : 0;
    }

    private static List<TripodEntity> tripods(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(TripodEntity.class, player.getBoundingBox().inflate(512.0),
            t -> !t.personal() || t.isOwner(player) && t.autonomous());
    }
}
