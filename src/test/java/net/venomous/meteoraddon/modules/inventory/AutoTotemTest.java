package net.venomous.meteoraddon.modules.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AutoTotemTest {
    @Test void onlyAnIdlePlayerInventoryCanBeUsed() {
        assertTrue(InventoryActions.safeMenu(false, true, true));
        assertFalse(InventoryActions.safeMenu(true, true, true));
        assertFalse(InventoryActions.safeMenu(false, false, true));
        assertFalse(InventoryActions.safeMenu(false, true, false));
    }

    @Test void dangerAndThresholdsAreIndependent() {
        assertFalse(AutoTotem.needed(11, 10, 7.99, 8, false));
        assertTrue(AutoTotem.needed(10, 10, 0, 8, false));
        assertTrue(AutoTotem.needed(20, 10, 8, 8, false));
        assertFalse(AutoTotem.needed(20, 10, 100, 0, false));
        assertTrue(AutoTotem.needed(20, 10, 0, 0, true));
    }

    @Test void prefersStorageThenIncludesBothEndsOfTheHotbar() {
        assertEquals(9, AutoTotem.findTotem(i -> i == 9 || i == 36));
        assertEquals(36, AutoTotem.findTotem(i -> i == 36));
        assertEquals(44, AutoTotem.findTotem(i -> i == 44));
        assertEquals(-1, AutoTotem.findTotem(i -> i < 9 || i >= 45));
    }
}
