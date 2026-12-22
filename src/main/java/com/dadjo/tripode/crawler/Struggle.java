package com.dadjo.tripode.crawler;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record Struggle() implements CustomPacketPayload {
    public static final Type<Struggle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tripode", "struggle"));
    public static final StreamCodec<ByteBuf, Struggle> CODEC = StreamCodec.unit(new Struggle());

    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, Struggle::handle);
    }

    private static void handle(Struggle s, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                for (CrawlerEntity c : p.serverLevel().getEntitiesOfClass(CrawlerEntity.class, p.getBoundingBox().inflate(12.0))) {
                    c.struggle(p);
                }
            }
        });
    }
}
