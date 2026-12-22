package com.dadjo.tripode.net;

import com.dadjo.tripode.entity.TripodEntity;
import com.dadjo.tripode.item.LinkItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PilotInput(float forward, float yaw, float pitch, byte flags) implements CustomPacketPayload {
    public static final byte FIRE = 1;
    public static final byte HORN = 2;
    public static final byte LET_GO = 4;
    public static final byte CAPSULE = 8;
    public static final Type<PilotInput> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tripode", "pilot_input"));
    public static final StreamCodec<FriendlyByteBuf, PilotInput> CODEC = StreamCodec.of(PilotInput::write, PilotInput::read);

    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(TYPE, CODEC, PilotInput::handle);
    }

    private static void handle(PilotInput in, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                apply(p, in);
            }
        });
    }

    private static void write(FriendlyByteBuf b, PilotInput p) {
        b.writeFloat(p.forward);
        b.writeFloat(p.yaw);
        b.writeFloat(p.pitch);
        b.writeByte(p.flags);
    }

    private static PilotInput read(FriendlyByteBuf b) {
        return new PilotInput(b.readFloat(), b.readFloat(), b.readFloat(), b.readByte());
    }

    public static void apply(ServerPlayer p, PilotInput in) {
        if (!Float.isFinite(in.forward) || !Float.isFinite(in.yaw) || !Float.isFinite(in.pitch)
            || Math.abs(in.pitch) > 90 || (in.flags & ~(FIRE | HORN | LET_GO | CAPSULE)) != 0) return;
        if (p != null) {
            TripodEntity t = LinkItem.piloted(p);
            if (t != null) {
                if ((in.flags & 4) != 0) {
                    LinkItem.unlink(p, t);
                } else {
                    t.pilotForward = Math.max(0.0F, Math.min(1.0F, in.forward));
                    t.pilotLook = Vec3.directionFromRotation(in.pitch, in.yaw);
                    if ((in.flags & 1) != 0) {
                        if ((in.flags & 8) != 0) {
                            t.pilotCapsule();
                        } else {
                            t.heatRay.pilotFire(p.serverLevel());
                        }
                    }

                    if ((in.flags & 2) != 0) {
                        t.sound();
                    }
                }
            }
        }
    }
}
