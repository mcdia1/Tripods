package com.dadjo.tripode.net;

import com.dadjo.tripode.client.ArrivalClient;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EmergenceSignal(double x, double y, double z, long start) implements CustomPacketPayload {
    public static final double HEARD_FROM = 1200.0;
    public static final Type<EmergenceSignal> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tripode", "emergence"));
    public static final StreamCodec<ByteBuf, EmergenceSignal> CODEC = StreamCodec.composite(
        ByteBufCodecs.DOUBLE,
        EmergenceSignal::x,
        ByteBufCodecs.DOUBLE,
        EmergenceSignal::y,
        ByteBufCodecs.DOUBLE,
        EmergenceSignal::z,
        ByteBufCodecs.VAR_LONG,
        EmergenceSignal::start,
        EmergenceSignal::new
    );

    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, EmergenceSignal::handle);
    }

    private static void handle(EmergenceSignal s, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ArrivalClient.signal(s));
    }
}
