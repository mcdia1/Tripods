package com.dadjo.tripode.net;

import com.dadjo.tripode.client.FarTripods;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record FarTripod(
    int id,
    double x,
    double y,
    double z,
    float yaw,
    float[] feet,
    float[] bends,
    float[] look,
    byte swing,
    int stepTicks,
    byte raised,
    boolean awake,
    int awakeAt,
    boolean alarm,
    boolean deploying,
    boolean lamps,
    boolean shield
) implements CustomPacketPayload {
    public static final double RANGE = 640.0;
    public static final int EVERY = 4;
    public static final Type<FarTripod> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tripode", "far_tripod"));
    public static final StreamCodec<FriendlyByteBuf, FarTripod> CODEC = StreamCodec.of(FarTripod::write, FarTripod::read);

    private static void write(FriendlyByteBuf b, FarTripod p) {
        b.writeVarInt(p.id);
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
        b.writeFloat(p.yaw);

        for (float f : p.feet) {
            b.writeFloat(f);
        }

        for (float f : p.bends) {
            b.writeFloat(f);
        }

        for (float f : p.look) {
            b.writeFloat(f);
        }

        b.writeByte(p.swing);
        b.writeVarInt(p.stepTicks);
        b.writeByte(p.raised);
        b.writeBoolean(p.awake);
        b.writeInt(p.awakeAt);
        b.writeBoolean(p.alarm);
        b.writeBoolean(p.deploying);
        b.writeBoolean(p.lamps);
        b.writeBoolean(p.shield);
    }

    private static FarTripod read(FriendlyByteBuf b) {
        int id = b.readVarInt();
        double x = b.readDouble();
        double y = b.readDouble();
        double z = b.readDouble();
        float yaw = b.readFloat();
        float[] feet = new float[9];
        float[] bends = new float[3];
        float[] look = new float[3];

        for (int i = 0; i < 9; i++) {
            feet[i] = b.readFloat();
        }

        for (int i = 0; i < 3; i++) {
            bends[i] = b.readFloat();
        }

        for (int i = 0; i < 3; i++) {
            look[i] = b.readFloat();
        }

        return new FarTripod(
            id, x, y, z, yaw, feet, bends, look, b.readByte(), b.readVarInt(), b.readByte(), b.readBoolean(), b.readInt(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean()
        );
    }

    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").optional().playToClient(TYPE, CODEC, FarTripod::handle);
    }

    private static void handle(FarTripod p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> FarTripods.receive(p));
    }
}
