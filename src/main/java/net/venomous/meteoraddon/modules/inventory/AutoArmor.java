package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.venomous.meteoraddon.VenomousAddon;

import java.util.List;

public final class AutoArmor extends Module {
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS,
        EquipmentSlot.HEAD, EquipmentSlot.FEET);
    private final Setting<Boolean> upgrade = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("upgrade").description("Compare defense, protection enchantments and durability. Storage upgrades need a free hotbar slot.")
        .defaultValue(false).build());
    private final Setting<Boolean> enchanted = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("replace-enchanted").description("Allow upgrading enchanted gear. Named and bound gear stays equipped.")
        .defaultValue(false).visible(upgrade::get).build());
    private final Setting<Boolean> wings = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("prefer-elytra").description("Prefer usable Elytra over chest armor. Equipped wings are always preserved.")
        .defaultValue(false).build());
    private final Setting<Integer> reserve = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("durability-reserve").description("Avoid pieces at or below this remaining durability percentage.")
        .defaultValue(5).range(0, 50).sliderRange(0, 50).build());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("delay").description("Ticks between equipment checks.").defaultValue(4).range(1, 40).sliderRange(1, 40).build());

    public AutoArmor() {
        super(VenomousAddon.CATEGORY, "venom-auto-armor", "Fills empty armor slots with the strongest available protection.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (!InventoryActions.ready(mc, meteordevelopment.meteorclient.systems.modules.combat.AutoArmor.class)
            || mc.options.keyAttack.isDown() || mc.player.tickCount % delay.get() != 0) return;
        var player = mc.player;
        var menu = player.inventoryMenu;
        for (var part : ARMOR) {
            int destination = InventoryMenu.ARMOR_SLOT_END - 1 - part.getIndex();
            var equipped = menu.getSlot(destination);
            var worn = equipped.getItem();
            if (!replaceable(worn, part, upgrade.get(), enchanted.get()) || !equipped.mayPickup(player)) continue;
            double best = score(worn, part, reserve.get(), wings.get());
            int source = -1;
            for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
                var stack = menu.getSlot(i).getItem();
                if (stack.isEmpty() || !equipped.mayPlace(stack)) continue;
                double score = score(stack, part, reserve.get(), wings.get());
                if (stack.getCount() == 1 && score > best && !stack.nextDamageWillBreak()
                    && !EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
                    source = i;
                    best = score;
                }
            }
            if (source < 0) continue;
            if (worn.isEmpty()) {
                InventoryActions.click(mc, source, 0, ContainerInput.QUICK_MOVE);
            } else if (source >= InventoryMenu.USE_ROW_SLOT_START) {
                InventoryActions.click(mc, destination, source - InventoryMenu.USE_ROW_SLOT_START, ContainerInput.SWAP);
            } else {
                // Stage an upgrade without picking up an item. Re-evaluate the entire menu next time.
                int free = player.getInventory().getFreeSlot();
                if (free < 0 || free >= 9) continue;
                InventoryActions.click(mc, source, free, ContainerInput.SWAP);
            }
            return;
        }
    }

    static boolean replaceable(ItemStack stack, EquipmentSlot part, boolean upgrade) {
        return replaceable(stack, part, upgrade, false);
    }

    static boolean replaceable(ItemStack stack, EquipmentSlot part, boolean upgrade, boolean enchanted) {
        return stack.isEmpty() || (upgrade && (enchanted || !stack.isEnchanted()) && stack.getCustomName() == null
            && protection(stack, part) > 0);
    }

    static double score(ItemStack stack, EquipmentSlot part, int reserve, boolean wings) {
        if (stack.isEmpty()) return 0;
        double remaining = stack.isDamageableItem() ? 1 - (double) stack.getDamageValue() / stack.getMaxDamage() : 1;
        if (remaining * 100 <= reserve || stack.nextDamageWillBreak()) return 0;
        if (stack.is(Items.ELYTRA)) return wings && part == EquipmentSlot.CHEST ? 100 : 0;
        double value = protection(stack, part);
        if (value <= 0) return 0;
        var enchantments = stack.getEnchantments();
        for (var key : enchantments.keySet()) {
            double weight = key.is(Enchantments.PROTECTION) ? .65
                : key.is(Enchantments.BLAST_PROTECTION) || key.is(Enchantments.FIRE_PROTECTION)
                    || key.is(Enchantments.PROJECTILE_PROTECTION) ? .25 : 0;
            value += weight * enchantments.getLevel(key);
        }
        return value + .15 * remaining;
    }

    static double protection(ItemStack stack, EquipmentSlot part) {
        var modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return modifiers.compute(Attributes.ARMOR, 0, part) + .1 * modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0, part);
    }
}
