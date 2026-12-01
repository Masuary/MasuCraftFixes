package com.masuary.masucraftfixes.casinocraft;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CasinoCraftAuditTest {

    @Test
    void playerActionsAreNamedLikeTheBlackjackButtons() {
        assertEquals("hit", CasinoCraftAudit.actionName(false, 0));
        assertEquals("stand", CasinoCraftAudit.actionName(false, 1));
        assertEquals("split", CasinoCraftAudit.actionName(false, 2));
        assertEquals("double", CasinoCraftAudit.actionName(false, 3));
        assertEquals("game_action_7", CasinoCraftAudit.actionName(false, 7));
    }

    @Test
    void systemStatesNameTheTableControl() {
        assertEquals("toggle_pause", CasinoCraftAudit.actionName(true, -1));
        assertEquals("reset_game", CasinoCraftAudit.actionName(true, -2));
        assertEquals("reset_players", CasinoCraftAudit.actionName(true, -3));
        assertEquals("clear_reward_0", CasinoCraftAudit.actionName(true, 10));
        assertEquals("clear_reward_3", CasinoCraftAudit.actionName(true, 13));
        assertEquals("set_turnstate_4", CasinoCraftAudit.actionName(true, 4));
        assertEquals("set_turnstate_-4", CasinoCraftAudit.actionName(true, -4));
    }

    @Test
    void onlyTheThreeTableMenusCountAsAdminMenus() {
        assertTrue(CasinoCraftAudit.isAdminMenu("mod.casinocraft.menu.block.MenuCardTable"));
        assertTrue(CasinoCraftAudit.isAdminMenu("mod.casinocraft.menu.block.MenuArcade"));
        assertTrue(CasinoCraftAudit.isAdminMenu("mod.casinocraft.menu.block.MenuSlotMachine"));
        assertFalse(CasinoCraftAudit.isAdminMenu("mod.casinocraft.menu.MenuCasino"));
    }

    @Test
    void quotedTextEscapesQuotesBackslashesAndLineBreaks() {
        assertEquals("\"null\"", CasinoCraftAuditLog.quoted(null));
        assertEquals("\"a \\\"b\\\" c\\\\d\\r\\ne\"", CasinoCraftAuditLog.quoted("a \"b\" c\\d\r\ne"));
    }
}
