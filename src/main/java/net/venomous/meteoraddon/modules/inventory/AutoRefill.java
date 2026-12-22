package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.venomous.meteoraddon.modules.automation.Automation;

import java.util.Arrays;
import java.util.function.IntFunction;

public final class AutoRefill extends Automation {
    private final Setting<String> slots = settings.getDefaultGroup().add(new StringSetting.Builder()
        .name("slots").description("Hotbar slot numbers to restock, e.g. 1239.").defaultValue("123456789").build());
    private final Setting<Integer> threshold = number("threshold", "Swap low stacks for larger matching stacks.", 4, 0, 32);
    private final ItemStack[] remembered = new ItemStack[9];

    public AutoRefill() {
        super("venom-auto-refill", "Restocks consumed hotbar stacks from matching inventory stacks.");
    }

    @Override protected void reset() {
        super.reset();
        Arrays.fill(remembered, null);
    }

    static int source(ItemStack wanted, int count, IntFunction<ItemStack> item) {
        int best = -1;
        for (int i = 9; i < 36; i++) {
            var candidate = item.apply(i);
            if (candidate.getCount() > count && ItemStack.isSameItemSameComponents(wanted, candidate)) {
                best = i;
                count = candidate.getCount();
            }
        }
        return best;
    }

    @EventHandler(priority = -25)
    private void tick(TickEvent.Pre event) {
        if (mc.gui.screen() != null) {
            reset(); // Manual inventory edits replace the remembered layout.
            return;
        }
        if (!ready("auto-replenish") || mc.gameMode.isDestroying()) return;
        var inv = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            var stack = inv.getItem(i);
            if (slots.get().indexOf('1' + i) < 0 || (!stack.isEmpty() && (stack.isDamageableItem() || stack.getCustomName() != null))) {
                remembered[i] = null;
                continue;
            }
            if (!stack.isEmpty() && (remembered[i] == null || !ItemStack.isSameItemSameComponents(stack, remembered[i]))) {
                remembered[i] = stack.copyWithCount(1);
            }
            if (remembered[i] == null || stack.getCount() > threshold.get() || (!stack.isEmpty() && !stack.isStackable())) continue;
            int slot = source(remembered[i], stack.getCount(), inv::getItem);
            if (slot < 0) continue;
            InventoryActions.click(mc, slot, i, ContainerInput.SWAP);
            next = mc.player.tickCount + 4;
            return;
        }
    }
}
