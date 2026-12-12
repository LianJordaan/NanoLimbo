package ua.nanit.limbo.world.schematic;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SpongeBlockDataTest {
    @Test void preservesBlockOrderAndMultibyteValues() {
        assertArrayEquals(new int[]{0, 127, 128, 16384}, SpongeBlockData.decode(2, 1, 2,
                new byte[]{0, 127, (byte) 0x80, 1, (byte) 0x80, (byte) 0x80, 1},
                Set.of(0, 127, 128, 16384)));
    }

    @Test void rejectsMalformedAndOutOfRangeData() {
        Set<Integer> palette = Set.of(0, 1, 128);
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(0, 1, 1, new byte[]{0}, palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(Integer.MAX_VALUE, Integer.MAX_VALUE, 2, new byte[0], palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(1, 1, 1, new byte[]{(byte) 0x80}, palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(1, 1, 1, new byte[]{(byte) 0x80, 0}, palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(1, 1, 1, new byte[]{2}, palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(1, 1, 1, new byte[]{0, 0}, palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(1, 1, 1,
                new byte[]{(byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 8}, palette));
        assertThrows(IllegalArgumentException.class, () -> SpongeBlockData.decode(1, 1, 1, new byte[]{0}, Set.of()));
    }
}
