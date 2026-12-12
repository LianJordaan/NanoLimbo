package ua.nanit.limbo.world.schematic;

import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StaticSchematicTest {
    private static CompoundBinaryTag sample() {
        return CompoundBinaryTag.builder().putInt("Version", 3).putInt("DataVersion", 5000)
                .putShort("Width", (short) 2).putShort("Height", (short) 1).putShort("Length", (short) 1)
                .put("Blocks", CompoundBinaryTag.builder()
                        .put("Palette", CompoundBinaryTag.builder().putInt("minecraft:air", 0)
                                .putInt("minecraft:stone", 1).build())
                        .putByteArray("Data", new byte[]{0, 1}).build()).build();
    }

    @Test void loadsDetachedBlockPaletteInSpongeOrder() {
        StaticSchematic schematic = StaticSchematic.parse(sample());
        assertEquals(2, schematic.width());
        assertEquals("minecraft:air", schematic.palette().get(schematic.block(0, 0, 0)));
        assertEquals("minecraft:stone", schematic.palette().get(schematic.block(1, 0, 0)));
        assertThrows(IndexOutOfBoundsException.class, () -> schematic.block(2, 0, 0));
        assertThrows(UnsupportedOperationException.class, () -> schematic.palette().put(2, "minecraft:bedrock"));
    }

    @Test void rejectsUnsupportedOrMalformedContent() {
        CompoundBinaryTag root = sample();
        assertThrows(IllegalArgumentException.class, () -> StaticSchematic.parse(root.putInt("Version", 2)));
        assertThrows(IllegalArgumentException.class, () -> StaticSchematic.parse(root.put("Entities",
                ListBinaryTag.builder().add(CompoundBinaryTag.empty()).build())));
        CompoundBinaryTag invalidTile = CompoundBinaryTag.builder().putString("Id", "minecraft:chest")
                .putIntArray("Pos", new int[]{0, 0, 0}).put("Data", CompoundBinaryTag.empty()).build();
        CompoundBinaryTag data = root.getCompound("Blocks").put("BlockEntities",
                ListBinaryTag.builder().add(invalidTile).build());
        assertThrows(IllegalArgumentException.class, () -> StaticSchematic.parse(root.put("Blocks", data)));
        assertThrows(IllegalArgumentException.class, () -> StaticSchematic.parse(root.put("Blocks",
                root.getCompound("Blocks").putByteArray("Data", new byte[]{0, 99}))));
    }
}
