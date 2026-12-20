package net.venomous.meteoraddon.modules.inventory;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InventoryCleanerTest extends VanillaItems {
    @Test void onlyExplicitlyListedStorageItemsAreEligible() {
        var stack = new ItemStack(Items.DIRT, 64);
        assertFalse(InventoryCleaner.eligible(9, stack, List.of()));
        assertFalse(InventoryCleaner.eligible(9, stack, List.of(Items.COBBLESTONE)));
        for (int i = 0; i <= 45; i++) {
            assertEquals(i >= 9 && i <= 35, InventoryCleaner.eligible(i, stack, List.of(Items.DIRT)));
        }
    }

    @Test void protectsCustomStacksToolsAndTotems() {
        var dirt = new ItemStack(Items.DIRT);
        dirt.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
        assertFalse(InventoryCleaner.eligible(9, dirt, List.of(Items.DIRT)));
        assertFalse(InventoryCleaner.eligible(9, new ItemStack(Items.DIAMOND_AXE), List.of(Items.DIAMOND_AXE)));
        assertFalse(InventoryCleaner.eligible(9, new ItemStack(Items.TOTEM_OF_UNDYING), List.of(Items.TOTEM_OF_UNDYING)));
    }
}
