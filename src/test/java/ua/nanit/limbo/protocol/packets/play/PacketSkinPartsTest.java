package ua.nanit.limbo.protocol.packets.play;

import org.junit.jupiter.api.Test;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.registry.Version;
import static org.junit.jupiter.api.Assertions.*;

class PacketSkinPartsTest {
    @Test void parsesClientSettingsIncludingSkinParts() {
        ByteMessage in = ByteMessage.create();
        try {
            in.writeString("en_us"); in.writeByte(10); in.writeVarInt(0); in.writeBoolean(true);
            in.writeByte(0x55); in.writeVarInt(1); in.writeBoolean(false); in.writeBoolean(true); in.writeVarInt(0);
            PacketClientInformation packet = new PacketClientInformation();
            packet.decode(in, Version.V26_3);
            assertEquals(0x55, packet.skinParts());
            assertEquals(0, in.readableBytes());
        } finally { in.release(); }
    }
    @Test void writesNativeAvatarModelCustomisationMetadata() {
        ByteMessage out = ByteMessage.create();
        try {
            new PacketSkinParts(123, 0x55).encode(out, Version.V26_3);
            assertEquals(123, out.readVarInt());
            assertEquals(16, out.readUnsignedByte());
            assertEquals(0, out.readVarInt());
            assertEquals(0x55, out.readUnsignedByte());
            assertEquals(255, out.readUnsignedByte());
            assertEquals(0, out.readableBytes());
        } finally { out.release(); }
    }
}
