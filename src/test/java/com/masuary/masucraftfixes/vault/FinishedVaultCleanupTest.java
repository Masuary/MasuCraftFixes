package com.masuary.masucraftfixes.vault;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinishedVaultCleanupTest {

    @Test
    void shouldCleanWorldOnlyWhenFinishedPresentAndNotAlreadyMarked() {
        assertTrue(FinishedVaultCleanup.shouldCleanWorld(true, true, false));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(true, true, true));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(true, false, false));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(true, false, true));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(false, true, false));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(false, true, true));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(false, false, false));
        assertFalse(FinishedVaultCleanup.shouldCleanWorld(false, false, true));
    }

    @Test
    void deadVaultRescueResetsNonOpSpectatorAndInvulnerabilityOnly() {
        assertTrue(DeadVaultRescue.shouldResetSpectatorToSurvival(true, false));
        assertFalse(DeadVaultRescue.shouldResetSpectatorToSurvival(true, true));
        assertFalse(DeadVaultRescue.shouldResetSpectatorToSurvival(false, false));
        assertFalse(DeadVaultRescue.shouldResetSpectatorToSurvival(false, true));

        assertTrue(DeadVaultRescue.shouldClearInvulnerability(true, false, false));
        assertFalse(DeadVaultRescue.shouldClearInvulnerability(true, true, false));
        assertFalse(DeadVaultRescue.shouldClearInvulnerability(true, false, true));
        assertFalse(DeadVaultRescue.shouldClearInvulnerability(true, true, true));
        assertFalse(DeadVaultRescue.shouldClearInvulnerability(false, false, false));
    }
}
