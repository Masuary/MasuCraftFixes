package com.masuary.masucraftfixes.vault;

import iskallia.vault.core.vault.Vault;
import iskallia.vault.core.vault.player.Listeners;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

public final class RoomShareGuard {

    private static final AtomicLong SKIPPED_MISSING_LISTENERS = new AtomicLong();

    private RoomShareGuard() {
    }

    public static long skippedMissingListenersSinceStart() {
        return SKIPPED_MISSING_LISTENERS.get();
    }

    static void resetCountersForTests() {
        SKIPPED_MISSING_LISTENERS.set(0L);
    }

    static boolean shouldSkipShareEvent(UUID playerId, Function<UUID, ?> listenerLookup) {
        if (playerId == null || listenerLookup == null || listenerLookup.apply(playerId) == null) {
            SKIPPED_MISSING_LISTENERS.incrementAndGet();
            return true;
        }
        return false;
    }

    public static boolean shouldSkipShareEvent(Vault vault, UUID playerId) {
        if (vault == null || playerId == null) {
            SKIPPED_MISSING_LISTENERS.incrementAndGet();
            return true;
        }
        Listeners listeners = vault.get(Vault.LISTENERS);
        return shouldSkipShareEvent(playerId, listeners == null ? null : listeners::get);
    }
}
