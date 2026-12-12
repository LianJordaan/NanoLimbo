package ua.nanit.limbo.world.schematic;

import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Detached, bounded Sponge v3 data. No server worlds or mutable byte buffers are retained. */
public final class StaticSchematic {
    public static final long MAX_COMPRESSED_BYTES = 8L * 1024 * 1024;
    public static final long MAX_INFLATED_BYTES = 32L * 1024 * 1024;
    private final int width, height, length, dataVersion;
    private final Map<Integer, String> palette;
    private final int[] blocks;
    private final List<CompoundBinaryTag> signs;

    private StaticSchematic(int width, int height, int length, int dataVersion,
                            Map<Integer, String> palette, int[] blocks, List<CompoundBinaryTag> signs) {
        this.width = width; this.height = height; this.length = length; this.dataVersion = dataVersion;
        this.palette = Collections.unmodifiableMap(new HashMap<>(palette));
        this.blocks = blocks.clone(); this.signs = List.copyOf(signs);
    }

    public static StaticSchematic load(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > MAX_COMPRESSED_BYTES
                || Files.size(path) == 0) throw new IOException("Missing or oversized Limbo schematic");
        try (InputStream input = Files.newInputStream(path)) {
            CompoundBinaryTag root = BinaryTagIO.reader(MAX_INFLATED_BYTES).read(input, BinaryTagIO.Compression.GZIP);
            return parse(root);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid Limbo schematic: " + e.getMessage(), e);
        }
    }

    static StaticSchematic parse(CompoundBinaryTag root) {
        if (root.contains("Schematic", BinaryTagTypes.COMPOUND)) root = root.getCompound("Schematic");
        if (!root.contains("Version", BinaryTagTypes.INT) || root.getInt("Version") != 3
                || !root.contains("DataVersion", BinaryTagTypes.INT) || root.getInt("DataVersion") <= 0
                || !root.contains("Width", BinaryTagTypes.SHORT) || !root.contains("Height", BinaryTagTypes.SHORT)
                || !root.contains("Length", BinaryTagTypes.SHORT) || !root.contains("Blocks", BinaryTagTypes.COMPOUND))
            throw new IllegalArgumentException("Expected a versioned Sponge v3 schematic");
        int width = Short.toUnsignedInt(root.getShort("Width"));
        int height = Short.toUnsignedInt(root.getShort("Height"));
        int length = Short.toUnsignedInt(root.getShort("Length"));
        CompoundBinaryTag data = root.getCompound("Blocks");
        if (!data.contains("Palette", BinaryTagTypes.COMPOUND) || !data.contains("Data", BinaryTagTypes.BYTE_ARRAY))
            throw new IllegalArgumentException("Block palette or data missing");
        CompoundBinaryTag encodedPalette = data.getCompound("Palette");
        Map<Integer, String> palette = new HashMap<>();
        for (Map.Entry<String, ? extends BinaryTag> entry : encodedPalette) {
            String name = entry.getKey();
            if (!name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+(?:\\[[a-z0-9_=,.-]+\\])?")
                    || name.length() > 512 || !entry.getValue().type().equals(BinaryTagTypes.INT))
                throw new IllegalArgumentException("Malformed block state");
            int id = encodedPalette.getInt(name);
            if (id < 0 || palette.putIfAbsent(id, name) != null || palette.size() > 65_536)
                throw new IllegalArgumentException("Invalid block palette");
        }
        int[] blocks = SpongeBlockData.decode(width, height, length, data.getByteArray("Data"), palette.keySet());
        List<CompoundBinaryTag> signs = new ArrayList<>();
        if (data.contains("BlockEntities")) {
            if (!data.contains("BlockEntities", BinaryTagTypes.LIST)) throw new IllegalArgumentException("Invalid block entities");
            ListBinaryTag entries = data.getList("BlockEntities");
            if (entries.size() > 4096 || !entries.isEmpty() && !entries.elementType().equals(BinaryTagTypes.COMPOUND))
                throw new IllegalArgumentException("Too many or invalid block entities");
            java.util.Set<Integer> positions = new java.util.HashSet<>();
            for (int i = 0; i < entries.size(); i++) {
                CompoundBinaryTag sign = entries.getCompound(i);
                String id = sign.getString("Id", "");
                int[] pos = sign.getIntArray("Pos");
                if (!(id.equals("minecraft:sign") || id.equals("minecraft:hanging_sign"))
                        || pos.length != 3 || pos[0] < 0 || pos[0] >= width || pos[1] < 0 || pos[1] >= height
                        || pos[2] < 0 || pos[2] >= length || !sign.contains("Data", BinaryTagTypes.COMPOUND))
                    throw new IllegalArgumentException("Unsupported or invalid block entity");
                int index = (pos[1] * length + pos[2]) * width + pos[0];
                if (!positions.add(index)) throw new IllegalArgumentException("Duplicate block entity");
                signs.add(sign);
            }
        }
        if (root.contains("Entities") && (!root.contains("Entities", BinaryTagTypes.LIST)
                || !root.getList("Entities").isEmpty())) throw new IllegalArgumentException("Entities are not supported");
        return new StaticSchematic(width, height, length, root.getInt("DataVersion"), palette, blocks, signs);
    }

    public int width() { return width; }
    public int height() { return height; }
    public int length() { return length; }
    public int dataVersion() { return dataVersion; }
    public Map<Integer, String> palette() { return palette; }
    public List<CompoundBinaryTag> signs() { return signs; }
    public int block(int x, int y, int z) {
        if (x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= length)
            throw new IndexOutOfBoundsException("Outside schematic");
        return blocks[(y * length + z) * width + x];
    }
}
