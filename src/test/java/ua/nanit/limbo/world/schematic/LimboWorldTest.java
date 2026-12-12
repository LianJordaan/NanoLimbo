package ua.nanit.limbo.world.schematic;

import com.google.gson.JsonObject;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.packets.play.PacketChunkWithLight;
import ua.nanit.limbo.protocol.registry.Version;
import ua.nanit.limbo.server.data.NamespacedKey;
import ua.nanit.limbo.world.Dimension;
import ua.nanit.limbo.world.VersionedDimension;

import static org.junit.jupiter.api.Assertions.*;

class LimboWorldTest {
    @TempDir Path directory;

    @Test void authenticatesReleaseAndRejectsTampering() throws Exception {
        CompoundBinaryTag data = CompoundBinaryTag.builder().put("Palette", CompoundBinaryTag.builder()
                .putInt("minecraft:air", 0).putInt("minecraft:stone", 1).build())
                .putByteArray("Data", new byte[]{1, 0, 0}).build();
        CompoundBinaryTag root = CompoundBinaryTag.builder().putInt("Version", 3).putInt("DataVersion", 5000)
                .putShort("Width", (short) 1).putShort("Height", (short) 3).putShort("Length", (short) 1)
                .put("Blocks", data).build();
        Path file = directory.resolve("area.schem");
        BinaryTagIO.writer().write(root, file, BinaryTagIO.Compression.GZIP);
        JsonObject document = new JsonObject();
        document.addProperty("schemaVersion", 1); document.addProperty("minecraftVersion", "26.3");
        document.addProperty("dataVersion", 5000);
        document.addProperty("nativeStateBits", 15);
        document.addProperty("signTypeId", 7); document.addProperty("hangingSignTypeId", 8);
        document.addProperty("schematicSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));
        JsonObject states = new JsonObject(); states.addProperty("minecraft:air", 0); states.addProperty("minecraft:stone", 1);
        JsonObject spawn = new JsonObject(); spawn.addProperty("x", .5); spawn.addProperty("y", 1);
        spawn.addProperty("z", .5); spawn.addProperty("yaw", 0); spawn.addProperty("pitch", 0);
        document.add("nativeStates", states); document.add("spawn", spawn);
        Files.writeString(directory.resolve("manifest.json"), document.toString());
        LimboWorld world = LimboWorld.load(directory);
        assertEquals(65, world.spawnY()); assertEquals(1, world.nativeState(1));
        assertTrue(world.containsPosition(.5, 65, .5));
        assertFalse(world.containsPosition(-.01, 65, .5));
        assertFalse(world.containsPosition(.5, 61.9, .5));
        assertFalse(world.containsPosition(Double.NaN, 65, .5));
        var key = NamespacedKey.minecraft("overworld");
        var codec = CompoundBinaryTag.builder().putInt("min_y", -64).build();
        var dimension = new VersionedDimension(key, 0, Map.of(Version.V26_3, new Dimension(key, 0, 384, codec, codec)));
        var packet = new PacketChunkWithLight();
        packet.setX(0); packet.setZ(0); packet.setDimension(dimension); packet.setStaticWorld(world);
        ByteMessage encoded = ByteMessage.create();
        try {
            packet.encode(encoded, Version.V26_3);
            assertEquals(0, encoded.readInt()); assertEquals(0, encoded.readInt());
            assertEquals(1, encoded.readVarInt()); assertEquals(4, encoded.readVarInt());
            assertEquals(37, encoded.readVarInt()); for (int i = 0; i < 37; i++) encoded.readLong();
            int dataBytes = encoded.readVarInt(), start = encoded.readerIndex();
            for (int section = 0; section < 24; section++) {
                int count = encoded.readUnsignedShort(); encoded.readUnsignedShort();
                int bits = encoded.readUnsignedByte();
                if (section == 8) {
                    assertEquals(1, count); assertEquals(4, bits);
                    assertEquals(2, encoded.readVarInt()); assertEquals(1, encoded.readVarInt()); assertEquals(0, encoded.readVarInt());
                    assertEquals(0x1111111111111110L, encoded.readLong());
                    for (int i = 1; i < 256; i++) encoded.readLong();
                } else {
                    assertEquals(0, count); assertEquals(0, bits); assertEquals(0, encoded.readVarInt());
                }
                assertEquals(0, encoded.readUnsignedByte()); assertEquals(0, encoded.readVarInt());
            }
            assertEquals(dataBytes, encoded.readerIndex() - start);
            assertEquals(0, encoded.readVarInt()); // no block entities
        } finally { encoded.release(); }
        document.addProperty("schematicSha256", "0".repeat(64));
        Files.writeString(directory.resolve("manifest.json"), document.toString());
        assertThrows(IOException.class, () -> LimboWorld.load(directory));
    }
}
