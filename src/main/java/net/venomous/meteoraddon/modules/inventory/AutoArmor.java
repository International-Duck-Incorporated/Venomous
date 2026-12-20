package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.venomous.meteoraddon.VenomousAddon;

import java.util.List;

public final class AutoArmor extends Module {
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS,
        EquipmentSlot.HEAD, EquipmentSlot.FEET);
    private final Setting<Boolean> upgrade = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("upgrade").description("Replace plain armor with stronger pieces. Storage upgrades require a free hotbar slot.")
        .defaultValue(false).build());

    public AutoArmor() {
        super(VenomousAddon.CATEGORY, "venom-auto-armor", "Fills empty armor slots with the strongest available protection.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (!InventoryActions.ready(mc, meteordevelopment.meteorclient.systems.modules.combat.AutoArmor.class)
            || mc.options.keyAttack.isDown() || mc.player.tickCount % 4 != 0) return;
        var player = mc.player;
        var menu = player.inventoryMenu;
        for (var part : ARMOR) {
            int destination = InventoryMenu.ARMOR_SLOT_END - 1 - part.getIndex();
            var equipped = menu.getSlot(destination);
            var worn = equipped.getItem();
            if (!replaceable(worn, part, upgrade.get()) || !equipped.mayPickup(player)) continue;
            double best = protection(worn, part);
            int source = -1;
            for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
                var stack = menu.getSlot(i).getItem();
                if (stack.isEmpty() || !equipped.mayPlace(stack)) continue;
                double score = protection(stack, part);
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
        return stack.isEmpty() || (upgrade && !stack.isEnchanted() && stack.getCustomName() == null
            && protection(stack, part) > 0);
    }

    static double protection(ItemStack stack, EquipmentSlot part) {
        var modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return modifiers.compute(Attributes.ARMOR, 0, part) + .1 * modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0, part);
    }
}
