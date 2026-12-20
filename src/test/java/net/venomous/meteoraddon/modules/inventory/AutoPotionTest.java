package net.venomous.meteoraddon.modules.inventory;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AutoPotionTest extends VanillaItems {
    private final List<ItemStack> slots = new ArrayList<>(Collections.nCopies(Inventory.SLOT_OFFHAND + 1, ItemStack.EMPTY));
    private final ItemCooldowns cooldowns = new ItemCooldowns();

    private int healingSlot(boolean offhand) {
        return AutoPotion.findPotion(List.of(MobEffects.INSTANT_HEALTH, MobEffects.REGENERATION),
            slots::get, offhand, cooldowns);
    }

    @Test void thresholdIncludesExactPercentageAndScalesWithMaxHealth() {
        assertTrue(AutoPotion.needsHealing(12, 20, 60));
        assertFalse(AutoPotion.needsHealing(12.01f, 20, 60));
        assertTrue(AutoPotion.needsHealing(24, 40, 60));
        assertFalse(AutoPotion.needsHealing(20, 20, 100));
        assertFalse(AutoPotion.needsHealing(0, 20, 60));
    }

    @Test void regenerationIsAvailableEvenWhenInstantHealthIsEnabled() {
        slots.set(4, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_REGENERATION));
        assertEquals(4, healingSlot(true));
        slots.set(8, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING));
        assertEquals(8, healingSlot(true));
    }

    @Test void offhandWinsTiesButNeverOverridesHealingPriorityOrTheToggle() {
        slots.set(Inventory.SLOT_OFFHAND, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.REGENERATION));
        assertEquals(-1, healingSlot(false));
        slots.set(0, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING));
        assertEquals(0, healingSlot(true));
        slots.set(Inventory.SLOT_OFFHAND, slots.get(0).copy());
        assertEquals(Inventory.SLOT_OFFHAND, healingSlot(true));
        assertEquals(0, healingSlot(false));
        slots.set(Inventory.SLOT_OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        assertEquals(0, healingSlot(true));
    }

    @Test void ignoresDrinksLingeringWaterHarmfulAndStoragePotions() {
        slots.set(0, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
        slots.set(1, PotionContents.createItemStack(Items.LINGERING_POTION, Potions.HEALING));
        slots.set(2, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.WATER));
        slots.set(3, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HARMING));
        slots.set(4, new ItemStack(Items.SPLASH_POTION));
        slots.set(9, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING));
        assertEquals(-1, healingSlot(true));
    }

    @Test void aHarmfulExtraEffectDisqualifiesTheWholePotion() {
        var mixed = new ItemStack(Items.SPLASH_POTION);
        mixed.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.HEALING)
            .withEffectAdded(new MobEffectInstance(MobEffects.POISON, 200)));
        slots.set(1, mixed);
        assertEquals(-1, healingSlot(true));
        slots.set(2, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.REGENERATION));
        assertEquals(2, healingSlot(true));
    }

    @Test void respectsVanillaItemCooldownUntilItExpires() {
        var potion = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING);
        slots.set(5, potion);
        cooldowns.addCooldown(potion, 2);
        assertEquals(-1, healingSlot(true));
        cooldowns.tick();
        assertEquals(-1, healingSlot(true));
        cooldowns.tick();
        assertEquals(5, healingSlot(true));
    }

    @Test void onlyRequestedBuffsAreEligibleInPriorityOrder() {
        slots.set(0, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SWIFTNESS));
        slots.set(1, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_STRENGTH));
        slots.set(2, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.FIRE_RESISTANCE));
        assertEquals(-1, healingSlot(true));
        assertEquals(2, AutoPotion.findPotion(List.of(MobEffects.FIRE_RESISTANCE, MobEffects.STRENGTH, MobEffects.SPEED),
            slots::get, true, cooldowns));
        assertEquals(1, AutoPotion.findPotion(List.of(MobEffects.STRENGTH, MobEffects.SPEED), slots::get, false, cooldowns));
        assertEquals(0, AutoPotion.findPotion(List.of(MobEffects.SPEED), slots::get, false, cooldowns));
    }
}
