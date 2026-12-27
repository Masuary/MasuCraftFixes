package com.masuary.masucraftfixes.vault;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomShareGuardTest {

    @BeforeEach
    void resetCounters() {
        RoomShareGuard.resetCountersForTests();
    }

    @Test
    void nullVaultSkipsAndIncrementsCounter() {
        assertTrue(RoomShareGuard.shouldSkipShareEvent(null, UUID.randomUUID()));
        assertEquals(1L, RoomShareGuard.skippedMissingListenersSinceStart());
    }

    @Test
    void nullPlayerIdSkipsAndIncrementsCounter() {
        assertTrue(RoomShareGuard.shouldSkipShareEvent(null, id -> new Object()));
        assertEquals(1L, RoomShareGuard.skippedMissingListenersSinceStart());
    }

    @Test
    void missingListenersContainerSkipsAndIncrementsCounter() {
        assertTrue(RoomShareGuard.shouldSkipShareEvent(UUID.randomUUID(), null));
        assertEquals(1L, RoomShareGuard.skippedMissingListenersSinceStart());
    }

    @Test
    void exitedRunnerAbsentFromListenersSkipsAndIncrementsCounter() {
        assertTrue(RoomShareGuard.shouldSkipShareEvent(UUID.randomUUID(), id -> null));
        assertEquals(1L, RoomShareGuard.skippedMissingListenersSinceStart());
    }

    @Test
    void activeRunnerDoesNotSkipOrIncrementThenExitedRunnerDoes() {
        UUID activeId = UUID.randomUUID();
        UUID exitedId = UUID.randomUUID();

        assertFalse(RoomShareGuard.shouldSkipShareEvent(activeId, id -> id.equals(activeId) ? new Object() : null));
        assertEquals(0L, RoomShareGuard.skippedMissingListenersSinceStart());

        assertTrue(RoomShareGuard.shouldSkipShareEvent(exitedId, id -> id.equals(activeId) ? new Object() : null));
        assertEquals(1L, RoomShareGuard.skippedMissingListenersSinceStart());
    }
}
