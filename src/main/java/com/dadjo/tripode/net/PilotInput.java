package com.dadjo.tripode.net;

import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.item.LinkItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PilotInput(int machine, int session, int sequence, byte direction, byte turn,
                         float yaw, float pitch, byte flags, byte action, int unit, int scannerSession, byte scannerKeys) implements CustomPacketPayload {
    public static final Type<PilotInput> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tripode", "pilot_input_v5"));
    public static final StreamCodec<FriendlyByteBuf, PilotInput> CODEC = StreamCodec.of(PilotInput::write, PilotInput::read);

    public Type<PilotInput> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        ScannerSync.register(event.registrar("5"));
        event.registrar("5").playToServer(TYPE, CODEC, PilotInput::handle);
    }

    private static void handle(PilotInput in, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                TripodEntity t = LinkItem.piloted(p);
                if (t != null) t.acceptInput(p, in);
            }
        });
    }

    private static void write(FriendlyByteBuf b, PilotInput p) {
        b.writeVarInt(p.machine);
        b.writeInt(p.session);
        b.writeVarInt(p.sequence);
        b.writeByte(p.direction);
        b.writeByte(p.turn);
        b.writeFloat(p.yaw);
        b.writeFloat(p.pitch);
        b.writeByte(p.flags);
        b.writeByte(p.action);
        b.writeVarInt(p.unit);
        b.writeInt(p.scannerSession);
        b.writeByte(p.scannerKeys);
    }

    private static PilotInput read(FriendlyByteBuf b) {
        return new PilotInput(b.readVarInt(), b.readInt(), b.readVarInt(), b.readByte(), b.readByte(),
            b.readFloat(), b.readFloat(), b.readByte(), b.readByte(), b.readVarInt(), b.readInt(), b.readByte());
    }
}
