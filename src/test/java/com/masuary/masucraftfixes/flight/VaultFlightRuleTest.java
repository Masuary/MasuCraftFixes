package com.masuary.masucraftfixes.flight;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VaultFlightRuleTest {

    @Test
    void disablesFlightOnlyForNonSpectatorNonOpPlayersInVaults() {
        assertTrue(VaultFlightRule.shouldDisableFlight(true, false, false));
        assertFalse(VaultFlightRule.shouldDisableFlight(true, true, false));
        assertFalse(VaultFlightRule.shouldDisableFlight(true, false, true));
        assertFalse(VaultFlightRule.shouldDisableFlight(false, false, false));
    }
}
