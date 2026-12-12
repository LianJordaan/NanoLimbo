package ua.nanit.limbo.world.schematic;

import java.util.Set;

/** Bounded decoder for Sponge's uncompressed, VarInt-encoded block palette indices. */
public final class SpongeBlockData {
    public static final int MAX_BLOCKS = 1_000_000;

    private SpongeBlockData() {}

    /**
     * Decode in Sponge's x-fastest, z-next, y-last order. This method handles no
     * decompression and owns no world resources; the caller must separately bound
     * compressed and inflated NBT before parsing it.
     */
    public static int[] decode(int width, int height, int length, byte[] data, Set<Integer> palette) {
        if (width <= 0 || height <= 0 || length <= 0 || data == null || palette == null || palette.isEmpty()) {
            throw new IllegalArgumentException("Schematic dimensions, block data and palette must be present");
        }
        long plane = (long) width * length;
        if (plane > MAX_BLOCKS || height > MAX_BLOCKS / plane) {
            throw new IllegalArgumentException("Schematic exceeds the block limit");
        }
        int volume = (int) (plane * height);
        // At least one byte per block; reject truncation before allocating output.
        if (data.length < volume || data.length > (long) volume * 5) {
            throw new IllegalArgumentException("Invalid schematic block data length");
        }
        int[] blocks = new int[volume];
        int offset = 0;
        for (int index = 0; index < volume; index++) {
            int value = 0;
            int count = 0;
            while (true) {
                if (offset == data.length || count == 5) {
                    throw new IllegalArgumentException("Truncated or overlong block palette index");
                }
                int octet = data[offset++] & 0xff;
                // Palette IDs are nonnegative signed integers. Values above 2^31-1
                // and continuation beyond the fifth byte are not accepted.
                if (count == 4 && (octet & 0xf8) != 0) {
                    throw new IllegalArgumentException("Block palette index exceeds the supported range");
                }
                value |= (octet & 0x7f) << (count * 7);
                count++;
                if ((octet & 0x80) == 0) {
                    if (count > 1 && (octet & 0x7f) == 0) {
                        throw new IllegalArgumentException("Noncanonical block palette index");
                    }
                    break;
                }
            }
            if (!palette.contains(value)) throw new IllegalArgumentException("Block references a missing palette entry");
            blocks[index] = value;
        }
        if (offset != data.length) throw new IllegalArgumentException("Trailing schematic block data");
        return blocks;
    }
}
