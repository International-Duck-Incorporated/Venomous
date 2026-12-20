package net.venomous.meteoraddon.modules.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AntiBotTest {
    @Test void missingOrMismatchedRosterEntryIsRejected() {
        assertFalse(AntiBot.eligible(6, 5, false, true, "Ana", null));
        assertFalse(AntiBot.eligible(6, 5, false, true, "Ana", "Bob"));
        assertTrue(AntiBot.eligible(6, 5, false, false, "Ana", null));
    }

    @Test void spawnDelayExpiresAtTheConfiguredTick() {
        assertFalse(AntiBot.eligible(4, 5, false, true, "Ana", "Ana"));
        assertTrue(AntiBot.eligible(5, 5, false, true, "Ana", "Ana"));
        assertFalse(AntiBot.eligible(5, 5, true, false, "Ana", null));
    }
}
