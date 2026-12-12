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

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import ua.nanit.limbo.protocol.ByteMessage;
import ua.nanit.limbo.protocol.registry.Version;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketPlayerInfoTest {

    @Test
    void encodesHatActionAtBitSevenForModernClients() {
        PacketPlayerInfo info = new PacketPlayerInfo();
        info.setUsername("Player");
        info.setUuid(UUID.randomUUID());
        info.setGameMode(2);
        info.setTextures("eyJ0ZXh0dXJlcyI6e319");
        info.setTexturesSignature("signature");

        ByteMessage message = new ByteMessage(Unpooled.buffer());
        try {
            info.encode(message, Version.V26_3);
            byte[] bytes = message.toByteArray();

            // Actions mask: Add Player (0x01) | Update Game Mode (0x04) | Update Listed (0x08) | Update Hat (0x80)
            assertEquals(0x8D, Byte.toUnsignedInt(bytes[0]));

            ByteMessage reader = new ByteMessage(Unpooled.wrappedBuffer(bytes));
            try {
                reader.readByte(); // actions
                assertEquals(1, reader.readVarInt()); // array length
                reader.readUuid();
                assertEquals("Player", reader.readString());
                assertEquals(1, reader.readVarInt()); // properties count
                assertEquals("textures", reader.readString());
                assertEquals("eyJ0ZXh0dXJlcyI6e319", reader.readString());
                assertTrue(reader.readBoolean()); // signature present
                assertEquals("signature", reader.readString());
                assertEquals(2, reader.readVarInt()); // game mode
                assertTrue(reader.readBoolean()); // listed
                assertTrue(reader.readBoolean()); // show hat
            } finally {
                reader.release();
            }
        } finally {
            message.release();
        }
    }
}
