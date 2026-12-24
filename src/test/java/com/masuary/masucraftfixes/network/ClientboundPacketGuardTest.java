package com.masuary.masucraftfixes.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientboundPacketGuardTest {

    @Test
    void readsValidBoundedList() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(2);
        buffer.writeFloat(1.0F);
        buffer.writeFloat(2.0F);
        buffer.writeFloat(3.0F);
        buffer.writeFloat(4.0F);
        buffer.writeFloat(5.0F);
        buffer.writeFloat(6.0F);

        List<Vec3> points = ClientboundPacketGuard.readBoundedList(
                buffer,
                pointBuffer -> new Vec3(pointBuffer.readFloat(), pointBuffer.readFloat(), pointBuffer.readFloat()),
                256,
                Float.BYTES * 3
        );

        assertEquals(2, points.size());
        assertEquals(new Vec3(1.0F, 2.0F, 3.0F), points.get(0));
        assertEquals(new Vec3(4.0F, 5.0F, 6.0F), points.get(1));
    }

    @Test
    void rejectsOversizedOrNegativeOrTruncatedCountsBeforeAllocating() {
        FriendlyByteBuf oversized = new FriendlyByteBuf(Unpooled.buffer());
        oversized.writeVarInt(Integer.MAX_VALUE);
        assertThrows(
                IllegalArgumentException.class,
                () -> ClientboundPacketGuard.readBoundedList(oversized, FriendlyByteBuf::readFloat, 256, 12)
        );

        FriendlyByteBuf negative = new FriendlyByteBuf(Unpooled.buffer());
        negative.writeVarInt(-1);
        assertThrows(
                IllegalArgumentException.class,
                () -> ClientboundPacketGuard.readBoundedList(negative, FriendlyByteBuf::readFloat, 256, 12)
        );

        FriendlyByteBuf truncated = new FriendlyByteBuf(Unpooled.buffer());
        truncated.writeVarInt(10);
        truncated.writeFloat(1.0F);
        assertThrows(
                IllegalArgumentException.class,
                () -> ClientboundPacketGuard.readBoundedList(truncated, FriendlyByteBuf::readFloat, 256, 12)
        );
    }

    @Test
    void rateLimitsRepeatedWarningsPerKey() {
        String key = "test-packet:test-player-" + System.nanoTime();
        long start = 1_000_000_000L;
        assertTrue(ClientboundPacketGuard.shouldLog(key, start));
        assertFalse(ClientboundPacketGuard.shouldLog(key, start + 10_000_000_000L));
        assertTrue(ClientboundPacketGuard.shouldLog(key, start + 61_000_000_000L));
    }
}
