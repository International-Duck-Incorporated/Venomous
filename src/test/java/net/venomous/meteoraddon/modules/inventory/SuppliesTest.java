package net.venomous.meteoraddon.modules.inventory;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SuppliesTest extends VanillaItems {
    @Test void avoidsRiskyFoodsAndReservesApples() {
        for (var item : new net.minecraft.world.item.Item[]{Items.ROTTEN_FLESH, Items.PUFFERFISH, Items.CHORUS_FRUIT,
            Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE, Items.SUSPICIOUS_STEW, Items.POISONOUS_POTATO}) {
            assertEquals(0, AutoEat.score(new ItemStack(item), 10, false), item.toString());
        }
        assertTrue(AutoEat.score(new ItemStack(Items.GOLDEN_APPLE), 0, true) > 0);
        assertEquals(0, AutoEat.score(new ItemStack(Items.BREAD), 0, true));
    }

    @Test void ranksNutritionAndSaturation() {
        assertTrue(AutoEat.score(new ItemStack(Items.COOKED_BEEF), 10, false)
            > AutoEat.score(new ItemStack(Items.APPLE), 10, false));
    }

    @Test void swapsOnlyForLargerMatchingStorageStacks() {
        var stone = new ItemStack(Items.STONE);
        assertEquals(29, AutoRefill.source(stone, 2, i -> new ItemStack(Items.STONE, i == 29 ? 48 : 5)));
        assertEquals(-1, AutoRefill.source(stone, 2, i -> stone));
        assertEquals(-1, AutoRefill.source(stone, 0, i -> i < 9 || i >= 36 ? stone : ItemStack.EMPTY));
    }

    @Test void refillDistinguishesPotionComponents() {
        var heal = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING);
        var poison = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.POISON);
        assertEquals(35, AutoRefill.source(heal, 0, i -> i == 35 ? heal : poison));
        assertEquals(-1, AutoRefill.source(heal, 0, i -> poison));
    }

    @Test void ranksDurabilityAndRespectsWingsChoice() {
        var fresh = new ItemStack(Items.DIAMOND_CHESTPLATE);
        var worn = fresh.copy();
        var wings = new ItemStack(Items.ELYTRA);
        var chest = EquipmentSlot.CHEST;
        worn.setDamageValue(150);
        assertTrue(AutoArmor.score(fresh, chest, 5, false) > AutoArmor.score(worn, chest, 5, false));
        worn.setDamageValue(worn.getMaxDamage() - 3);
        assertEquals(0, AutoArmor.score(worn, chest, 5, false));
        assertEquals(0, AutoArmor.score(wings, chest, 5, false));
        assertTrue(AutoArmor.score(wings, chest, 5, true) > AutoArmor.score(fresh, chest, 5, true));
    }
}
