package ua.nanit.limbo.protocol.packets.play;

import ua.nanit.limbo.connection.ClientConnection;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.PacketIn;
import ua.nanit.limbo.protocol.registry.Version;
import ua.nanit.limbo.server.LimboServer;

/** 26.3 client information, including the player's own enabled skin parts. */
public final class PacketClientInformation implements PacketIn {
    private int skinParts;
    int skinParts() { return skinParts; }
    @Override public void decode(ByteMessage msg, Version version) {
        msg.readString(16); msg.readByte(); msg.readVarInt(); msg.readBoolean();
        skinParts = msg.readUnsignedByte() & 0x7f;
        msg.readVarInt(); msg.readBoolean(); msg.readBoolean(); msg.readVarInt();
    }
    @Override public void handle(ClientConnection conn, LimboServer server) { conn.setSkinParts(skinParts); }
}
