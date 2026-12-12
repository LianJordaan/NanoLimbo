/*
 * Copyright (C) 2020 Nan1t
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package ua.nanit.limbo.protocol.packets.play;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import lombok.*;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.LongArrayBinaryTag;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.MetadataWriter;
import ua.nanit.limbo.protocol.PacketOut;
import ua.nanit.limbo.protocol.registry.Version;
import ua.nanit.limbo.world.VersionedDimension;
import ua.nanit.limbo.world.schematic.LimboWorld;
import ua.nanit.limbo.world.schematic.StaticSchematic;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PacketChunkWithLight implements PacketOut {

    private int x;
    private int z;
    private VersionedDimension dimension;
    private LimboWorld staticWorld;

    @Override
    public void encode(@NonNull ByteMessage buf, @NonNull Version version) {
        if (staticWorld != null) {
            encodeStatic(buf, version);
            return;
        }
        buf.writeInt(this.x);
        buf.writeInt(this.z);

        writeHeightmaps(buf, version, Map.of(HeightMapType.MOTION_BLOCKING, new long[37]));
        writeBlocksData(buf, version);

        // Skip block entities
        buf.writeVarInt(0);

        writeLightData(buf, version);
    }

    /** 26.3 packet layout; older clients must be translated by the qualified Proxy. */
    private void encodeStatic(ByteMessage out, Version version) {
        if (!version.equals(Version.V26_3)) throw new IllegalArgumentException("Static Limbo requires the 26.3 backend protocol");
        StaticSchematic schematic = staticWorld.schematic();
        int minY = dimension.getDefaultCodec(version).getInt("min_y");
        int sections = dimension.getChunkSections(version);
        out.writeInt(x); out.writeInt(z);
        long[] heightmap = new long[37];
        for (int localZ = 0; localZ < 16; localZ++) for (int localX = 0; localX < 16; localX++) {
            int worldX = x * 16 + localX, worldZ = z * 16 + localZ;
            int top = minY;
            if (worldX >= 0 && worldX < schematic.width() && worldZ >= 0 && worldZ < schematic.length()) {
                for (int y = schematic.height() - 1; y >= 0; y--) {
                    if (staticWorld.nativeState(schematic.block(worldX, y, worldZ)) != 0) { top = LimboWorld.BASE_Y + y + 1; break; }
                }
            }
            int column = localZ * 16 + localX;
            heightmap[column / 7] |= (long) Math.max(0, top - minY) << ((column % 7) * 9);
        }
        writeHeightmaps(out, version, Map.of(HeightMapType.MOTION_BLOCKING, heightmap));
        ByteMessage sectionData = ByteMessage.create();
        try {
            for (int section = 0; section < sections; section++) writeStaticSection(sectionData, version, minY + section * 16);
            out.writeVarInt(sectionData.readableBytes());
            out.writeBytes(sectionData);
        } finally { sectionData.release(); }
        List<CompoundBinaryTag> signs = new ArrayList<>();
        for (CompoundBinaryTag sign : schematic.signs()) {
            int[] pos = sign.getIntArray("Pos");
            if ((pos[0] >> 4) == x && (pos[2] >> 4) == z) signs.add(sign);
        }
        out.writeVarInt(signs.size());
        for (CompoundBinaryTag sign : signs) {
            int[] pos = sign.getIntArray("Pos");
            out.writeByte(((pos[0] & 15) << 4) | (pos[2] & 15));
            out.writeShort(LimboWorld.BASE_Y + pos[1]);
            out.writeVarInt(staticWorld.signTypeId("minecraft:hanging_sign".equals(sign.getString("Id"))));
            out.writeCompoundTag(sign.getCompound("Data"), version);
        }
        BitSet sky = new BitSet(sections + 2); sky.set(0, sections + 2);
        BitSet emptyBlock = new BitSet(sections + 2); emptyBlock.set(0, sections + 2);
        out.writeBitSet(sky, version); out.writeBitSet(null, version);
        out.writeBitSet(null, version); out.writeBitSet(emptyBlock, version);
        out.writeVarInt(sections + 2);
        byte[] light = new byte[2048]; java.util.Arrays.fill(light, (byte) 0xff);
        for (int i = 0; i < sections + 2; i++) { out.writeVarInt(light.length); out.writeBytes(light); }
        out.writeVarInt(0);
    }

    private void writeStaticSection(ByteMessage out, Version version, int baseY) {
        StaticSchematic schematic = staticWorld.schematic();
        int[] states = new int[4096];
        Map<Integer, Integer> localPalette = new LinkedHashMap<>();
        int count = 0, fluids = 0;
        for (int ly = 0; ly < 16; ly++) for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
            int wx = x * 16 + lx, wz = z * 16 + lz, sy = baseY + ly - LimboWorld.BASE_Y;
            int state = 0;
            if (wx >= 0 && wx < schematic.width() && wz >= 0 && wz < schematic.length() && sy >= 0 && sy < schematic.height()) {
                int paletteId = schematic.block(wx, sy, wz);
                state = staticWorld.nativeState(paletteId);
                String block = schematic.palette().get(paletteId);
                if (block.startsWith("minecraft:water[") || block.equals("minecraft:water")
                        || block.startsWith("minecraft:lava[") || block.equals("minecraft:lava")
                        || block.contains("waterlogged=true")) fluids++;
            }
            if (state != 0) count++;
            states[(ly << 8) | (lz << 4) | lx] = state;
            localPalette.computeIfAbsent(state, ignored -> localPalette.size());
        }
        out.writeShort(count); out.writeShort(fluids);
        if (localPalette.size() == 1) {
            out.writeByte(0); out.writeVarInt(localPalette.keySet().iterator().next());
        } else {
            boolean global = localPalette.size() > 256;
            int bits = global ? staticWorld.nativeStateBits()
                    : Math.max(4, 32 - Integer.numberOfLeadingZeros(localPalette.size() - 1));
            out.writeByte(bits);
            if (!global) {
                out.writeVarInt(localPalette.size());
                for (int state : localPalette.keySet()) out.writeVarInt(state);
            }
            int perWord = 64 / bits;
            long mask = (1L << bits) - 1;
            for (int first = 0; first < states.length; first += perWord) {
                long packed = 0;
                for (int offset = 0; offset < perWord && first + offset < states.length; offset++) {
                    int state = states[first + offset];
                    int value = global ? state : localPalette.get(state);
                    packed |= ((long) value & mask) << (offset * bits);
                }
                out.writeLong(packed);
            }
        }
        out.writeByte(0); out.writeVarInt(0); // single biome
    }

    @Override
    public String toString() {
        return getClass().getSimpleName();
    }

    private void writeBlocksData(@NonNull ByteMessage buf, @NonNull Version version) {
        int sections = this.dimension.getChunkSections(version);
        SinglePaletteFactory singlePaletteFactory = new SinglePaletteFactory(0);
        ByteBuf section = createEmptySection(version, singlePaletteFactory, singlePaletteFactory);
        try {
            buf.writeVarInt(section.readableBytes() * sections);
            for (int i = 0; i < sections; i++) {
                buf.writeBytes(section.duplicate());
            }
        } finally {
            section.release();
        }
    }

    private static ByteBuf createEmptySection(@NonNull Version version,
                                              @NonNull PaletteFactory blocksPalette,
                                              @NonNull PaletteFactory biomesPalette) {
        ByteMessage buf = new ByteMessage(ByteBufAllocator.DEFAULT.heapBuffer());
        buf.writeShort(0); // no empty blocks count
        if (version.moreOrEqual(Version.V26_1)) {
            buf.writeShort(0); // fluid count
        }
        long[] storage = new long[0];
        writePalette(buf, version, blocksPalette, storage);
        writePalette(buf, version, biomesPalette, storage);
        return buf;
    }

    private static void writePalette(@NonNull ByteMessage buf,
                                     @NonNull Version version,
                                     @NonNull PaletteFactory paletteFactory,
                                     long[] storage) {
        buf.writeByte(paletteFactory.getId());
        paletteFactory.writeData(buf, version);
        if (version.moreOrEqual(Version.V1_21_5)) {
            for (long data : storage) {
                buf.writeLong(data);
            }
            return;
        }
        buf.writeVarInt(storage.length);
        for (long data : storage) {
            buf.writeLong(data);
        }
    }

    private void writeLightData(@NonNull ByteMessage buf, @NonNull Version version) {
        int sections = this.dimension.getChunkSections(version);
        BitSet emptyBlocksYMask = new BitSet(sections + 2);
        emptyBlocksYMask.set(0, sections + 2);

        buf.writeBitSet(null, version); // Sky y mask
        buf.writeBitSet(null, version); // Block y mask
        buf.writeBitSet(null, version); // Empty sky y mask
        buf.writeBitSet(emptyBlocksYMask, version); // Empty block y mask

        // Skip sky updates
        buf.writeVarInt(0);
        // Skip block updates
        buf.writeVarInt(0);
    }

    private static void writeHeightmaps(@NonNull ByteMessage buf,
                                        @NonNull Version version,
                                        @NonNull Map<HeightMapType, long[]> heightMaps) {
        if (version.moreOrEqual(Version.V1_21_5)) {
            buf.writeVarInt(heightMaps.size());
            for (Map.Entry<HeightMapType, long[]> entry : heightMaps.entrySet()) {
                buf.writeVarInt(entry.getKey().ordinal());
                long[] bitSet = entry.getValue();
                buf.writeVarInt(bitSet.length);
                for (long l : bitSet) {
                    buf.writeLong(l);
                }
            }
            return;
        }
        CompoundBinaryTag.Builder tagBuilder = CompoundBinaryTag.builder();
        for (Map.Entry<HeightMapType, long[]> entry : heightMaps.entrySet()) {
            tagBuilder.put(entry.getKey().name(), LongArrayBinaryTag.longArrayBinaryTag(entry.getValue()));
        }
        CompoundBinaryTag rootTag = CompoundBinaryTag.builder()
                .put("root", tagBuilder.build()).build();
        buf.writeCompoundTag(rootTag, version);
    }

    public enum HeightMapType {
        WORLD_SURFACE_WG,
        WORLD_SURFACE,
        OCEAN_FLOOR_WG,
        OCEAN_FLOOR,
        MOTION_BLOCKING,
        MOTION_BLOCKING_NO_LEAVES
    }

    public interface PaletteFactory extends MetadataWriter {

        int getId();

    }

    @RequiredArgsConstructor
    public static class SinglePaletteFactory implements PaletteFactory {

        private final int data;

        @Override
        public int getId() {
            return 0;
        }

        @Override
        public void writeData(@NonNull ByteMessage message, @NonNull Version version) {
            message.writeVarInt(this.data);
        }
    }

}
