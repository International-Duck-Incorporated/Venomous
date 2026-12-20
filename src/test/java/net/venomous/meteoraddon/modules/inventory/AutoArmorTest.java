package net.venomous.meteoraddon.modules.inventory;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AutoArmorTest extends VanillaItems {
    @Test void scoresActualArmorOnlyForItsEquipmentSlot() {
        var diamond = new ItemStack(Items.DIAMOND_CHESTPLATE);
        assertEquals(8.2, AutoArmor.protection(diamond, EquipmentSlot.CHEST), 1e-6);
        assertEquals(0, AutoArmor.protection(diamond, EquipmentSlot.HEAD));
        assertEquals(6, AutoArmor.protection(new ItemStack(Items.IRON_CHESTPLATE), EquipmentSlot.CHEST));
    }

    @Test void keepsElytraAndNamedGearEvenWhenUpgrading() {
        var chest = EquipmentSlot.CHEST;
        assertTrue(AutoArmor.replaceable(ItemStack.EMPTY, chest, false));
        assertFalse(AutoArmor.replaceable(new ItemStack(Items.ELYTRA), chest, true));
        var iron = new ItemStack(Items.IRON_CHESTPLATE);
        assertFalse(AutoArmor.replaceable(iron, chest, false));
        assertTrue(AutoArmor.replaceable(iron, chest, true));
        iron.set(DataComponents.CUSTOM_NAME, Component.literal("My armor"));
        assertFalse(AutoArmor.replaceable(iron, chest, true));
    }
}
