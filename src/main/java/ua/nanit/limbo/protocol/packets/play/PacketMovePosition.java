package ua.nanit.limbo.protocol.packets.play;

import ua.nanit.limbo.connection.ClientConnection;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.PacketIn;
import ua.nanit.limbo.protocol.registry.Version;
import ua.nanit.limbo.server.LimboServer;

/** 26.3 Move Player Pos packet. */
public final class PacketMovePosition implements PacketIn {
    private double x, y, z;
    @Override public void decode(ByteMessage msg, Version version) {
        x = msg.readDouble(); y = msg.readDouble(); z = msg.readDouble(); msg.readByte();
    }
    @Override public void handle(ClientConnection connection, LimboServer server) {
        connection.checkLimboMovement(x, y, z);
    }
}
