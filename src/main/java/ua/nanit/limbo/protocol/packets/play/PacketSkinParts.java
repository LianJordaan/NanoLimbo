package ua.nanit.limbo.protocol.packets.play;

import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.PacketOut;
import ua.nanit.limbo.protocol.registry.Version;

/** The 26.3 Avatar model-customisation byte, sent only to the owning player. */
public final class PacketSkinParts implements PacketOut {
    private final int entityId, parts;
    public PacketSkinParts() { this(0, 0); }
    public PacketSkinParts(int entityId, int parts) { this.entityId = entityId; this.parts = parts & 0x7f; }
    @Override public void encode(ByteMessage msg, Version version) {
        if (version != Version.V26_3) throw new IllegalArgumentException("Unsupported skin metadata protocol");
        msg.writeVarInt(entityId); msg.writeByte(16); msg.writeVarInt(0); msg.writeByte(parts); msg.writeByte(255);
    }
}
