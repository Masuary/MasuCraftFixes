package com.masuary.masucraftfixes.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class ClientboundPacketGuard {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final long LOG_INTERVAL_NANOS = 60_000_000_000L;
    private static final int MAX_TRACKED_KEYS = 512;
    private static final Map<String, Long> LAST_LOGGED_NANOS = new ConcurrentHashMap<>();

    private ClientboundPacketGuard() {
    }

    public static boolean rejectIfServerBound(NetworkEvent.Context context, String packetName) {
        if (context == null) {
            return false;
        }
        NetworkDirection direction = context.getDirection();
        if (direction == null || !direction.getReceptionSide().isServer()) {
            return false;
        }
        context.setPacketHandled(true);
        ServerPlayer sender = context.getSender();
        String senderLabel = sender == null ? "unknown" : sender.getGameProfile().getName();
        if (shouldLog(packetName + ":" + senderLabel, System.nanoTime())) {
            LOGGER.warn("Dropped forged client-to-server {} packet from {}", packetName, senderLabel);
        }
        return true;
    }

    public static <T> List<T> readBoundedList(
            FriendlyByteBuf buffer,
            Function<FriendlyByteBuf, T> reader,
            int maxElements,
            int minBytesPerElement
    ) {
        if (maxElements < 0 || minBytesPerElement < 0) {
            throw new IllegalArgumentException("Bounds must be non-negative");
        }
        int count = buffer.readVarInt();
        int readableBytes = buffer.readableBytes();
        validateListCount(count, readableBytes, maxElements, minBytesPerElement);
        List<T> items = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            items.add(reader.apply(buffer));
        }
        return items;
    }

    static void validateListCount(int count, int readableBytes, int maxElements, int minBytesPerElement) {
        if (count < 0) {
            throw new IllegalArgumentException("Packet list count cannot be negative: " + count);
        }
        if (count > maxElements) {
            throw new IllegalArgumentException("Packet list count " + count + " exceeds maximum " + maxElements);
        }
        if ((long) count * minBytesPerElement > readableBytes) {
            throw new IllegalArgumentException(
                    "Packet list count " + count + " requires at least " + ((long) count * minBytesPerElement)
                            + " bytes, only " + readableBytes + " readable"
            );
        }
    }

    static boolean shouldLog(String key, long nowNanos) {
        if (LAST_LOGGED_NANOS.size() > MAX_TRACKED_KEYS) {
            LAST_LOGGED_NANOS.entrySet().removeIf(entry -> nowNanos - entry.getValue() >= LOG_INTERVAL_NANOS);
        }
        boolean[] allowed = {false};
        LAST_LOGGED_NANOS.compute(key, (ignored, lastNanos) -> {
            if (lastNanos == null || nowNanos - lastNanos >= LOG_INTERVAL_NANOS) {
                allowed[0] = true;
                return nowNanos;
            }
            return lastNanos;
        });
        return allowed[0];
    }
}
