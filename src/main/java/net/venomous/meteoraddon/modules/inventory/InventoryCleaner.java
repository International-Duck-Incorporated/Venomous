package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.misc.InventoryTweaks;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.venomous.meteoraddon.VenomousAddon;

import java.util.List;

public final class InventoryCleaner extends Module {
    private final Setting<List<Item>> junk = settings.getDefaultGroup().add(new ItemListSetting.Builder()
        .name("junk").description("Only these plain stackable items in storage can be dropped.")
        .defaultValue().build());
    private final Setting<Boolean> preview = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("preview-only").description("Report the next matching stack. Disabling this drops one full stack per second.")
        .defaultValue(true).build());
    private int reportedSlot = -1;
    private Item reportedItem;

    public InventoryCleaner() {
        super(VenomousAddon.CATEGORY, "inventory-cleaner", "Previews or drops selected junk from storage. Always skips the hotbar.");
    }

    @Override
    public void onActivate() {
        reportedSlot = -1;
        reportedItem = null;
    }

    @EventHandler(priority = -100)
    private void onTick(TickEvent.Pre event) {
        if (junk.get().isEmpty() || !InventoryActions.ready(mc, InventoryTweaks.class)
            || mc.player.tickCount % 20 != 0 || mc.options.keyAttack.isDown()) return;
        var menu = mc.player.inventoryMenu;
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++) {
            var slot = menu.getSlot(i);
            var stack = slot.getItem();
            if (!eligible(i, stack, junk.get()) || !slot.mayPickup(mc.player)) continue;
            if (preview.get()) {
                if (reportedSlot != i || reportedItem != stack.getItem()) {
                    info("Preview: %d x %s in slot %d.", stack.getCount(), stack.getHoverName().getString(), i);
                    reportedSlot = i;
                    reportedItem = stack.getItem();
                }
            } else {
                InventoryActions.click(mc, i, 1, ContainerInput.THROW);
            }
            return;
        }
        reportedSlot = -1;
    }

    static boolean eligible(int slot, ItemStack stack, List<Item> allowed) {
        return slot >= InventoryMenu.INV_SLOT_START && slot < InventoryMenu.INV_SLOT_END
            && !stack.isEmpty() && stack.isStackable() && !stack.isDamageableItem()
            && stack.getComponentsPatch().isEmpty() && allowed.contains(stack.getItem());
    }
}
