package ua.nanit.limbo.protocol.packets.play;

import ua.nanit.limbo.connection.ClientConnection;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.PacketIn;
import ua.nanit.limbo.protocol.registry.Version;
import ua.nanit.limbo.server.LimboServer;

/** 26.3 Move Player Pos Rot packet. */
public final class PacketMovePositionRotation implements PacketIn {
    private double x, y, z;
    private float yaw, pitch;
    @Override public void decode(ByteMessage msg, Version version) {
        x = msg.readDouble(); y = msg.readDouble(); z = msg.readDouble();
        yaw = msg.readFloat(); pitch = msg.readFloat(); msg.readByte();
    }
    @Override public void handle(ClientConnection connection, LimboServer server) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) { connection.rejectInvalidMovement(); return; }
        connection.checkLimboMovement(x, y, z);
    }
}
