package com.dadjo.tripode.net;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.entity.ScannerPath;
import com.dadjo.tripode.entity.ScannerPath.Node;
import com.dadjo.tripode.entity.ScannerState;
import com.dadjo.tripode.entity.TripodEntity;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** keep == 0 denotes a self-contained snapshot, including the idle tombstone. */
public record ScannerSync(int id, int session, int sequence, ScannerState state, long since,
                          float crouch, float arm, float yaw, float pitch, boolean boundary,
                          int keep, List<Node> tail) implements CustomPacketPayload {
    public static final Type<ScannerSync> TYPE = new Type<>(Ids.of("tripode", "scanner"));
    private static final StreamCodec<FriendlyByteBuf, ScannerSync> CODEC = StreamCodec.of(ScannerSync::write, ScannerSync::read);
    public Type<ScannerSync> type() { return TYPE; }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, CODEC, (data, context) -> context.enqueueWork(() -> {
            if (context.player().level().getEntity(data.id) instanceof TripodEntity t) t.scanner.receive(data);
        }));
    }

    private static void write(FriendlyByteBuf b, ScannerSync s) {
        b.writeVarInt(s.id);
        b.writeInt(s.session);
        b.writeVarInt(s.sequence);
        b.writeEnum(s.state);
        b.writeVarLong(s.since);
        b.writeFloat(s.crouch);
        b.writeFloat(s.arm);
        b.writeFloat(s.yaw);
        b.writeFloat(s.pitch);
        b.writeBoolean(s.boundary);
        b.writeVarInt(s.keep);
        b.writeVarInt(s.tail.size());
        for (Node n : s.tail) {
            b.writeDouble(n.x());
            b.writeDouble(n.y());
            b.writeDouble(n.z());
            b.writeDouble(n.length());
        }
    }

    private static ScannerSync read(FriendlyByteBuf b) {
        int id = b.readVarInt(), session = b.readInt(), sequence = b.readVarInt();
        ScannerState state = b.readEnum(ScannerState.class);
        long since = b.readVarLong();
        float crouch = b.readFloat(), arm = b.readFloat(), yaw = b.readFloat(), pitch = b.readFloat();
        boolean boundary = b.readBoolean();
        int keep = b.readVarInt(), count = b.readVarInt();
        if (keep < 0 || keep > ScannerPath.MAX_NODES || count < 0 || count > ScannerPath.MAX_NODES - keep)
            throw new IllegalArgumentException("Invalid scanner path");
        Node[] nodes = new Node[count];
        for (int i = 0; i < count; i++)
            nodes[i] = new Node(b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble());
        return new ScannerSync(id, session, sequence, state, since, crouch, arm, yaw, pitch, boundary, keep, List.of(nodes));
    }
}
