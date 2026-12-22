package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.venomous.meteoraddon.modules.automation.Automation;
import net.venomous.meteoraddon.modules.movement.Bridge;

public final class AutoEat extends Automation {
    private final Setting<Integer> hunger = number("hunger", "Eat at or below this food level.", 14, 1, 19);
    private final Setting<Integer> health = number("health", "Eat earlier below this HP threshold. Zero disables.", 8, 0, 20);
    private final Setting<Boolean> apples = flag("golden-apples", "Allow regular golden apples when low on health.", false);
    private LocalPlayer owner;
    private int original, selected, deadline;

    public AutoEat() {
        super("venom-auto-eat", "Eats safe hotbar food and restores your selection.");
    }

    static double score(ItemStack stack, int missing, boolean allowApple) {
        if (allowApple && stack.is(Items.GOLDEN_APPLE)) return 100;
        var food = stack.get(DataComponents.FOOD);
        var use = stack.get(DataComponents.CONSUMABLE);
        if (missing <= 0 || food == null || use == null || !use.onConsumeEffects().isEmpty()
            || stack.is(Items.ENCHANTED_GOLDEN_APPLE) || stack.is(Items.SUSPICIOUS_STEW)
            || stack.is(Items.CHORUS_FRUIT) || stack.getCustomName() != null) return 0;
        return Math.min(missing, food.nutrition()) + .3 * food.saturation()
            - .25 * Math.max(0, food.nutrition() - missing);
    }

    private boolean interrupted() {
        return mc.gui.screen() != null || mc.gui.overlay() != null || mc.isPaused() || !mc.isWindowActive()
            || mc.options.keyAttack.isDown() || mc.player.hurtTime > 0 || !mc.player.onGround()
            || Modules.get().isActive(Bridge.class) || Modules.get().isActive(meteordevelopment.meteorclient.systems.modules.player.AutoEat.class);
    }

    @EventHandler(priority = 15)
    private void tick(TickEvent.Pre event) {
        var p = mc.player;
        if (owner != null) {
            if (owner != p || !p.isAlive() || interrupted() || !p.isUsingItem() || p.tickCount >= deadline
                || p.getInventory().getSelectedSlot() != selected || !mc.options.keyUse.isDown()) reset();
            return;
        }
        if (!ready("auto-eat") || interrupted() || mc.gameMode.isDestroying() || p.fishing != null) return;
        int level = p.getFoodData().getFoodLevel();
        boolean low = p.getHealth() <= health.get();
        if (level > hunger.get() && !low) return;
        int slot = -1;
        double best = 0;
        for (int i = 0; i < 9; i++) {
            var stack = p.getInventory().getItem(i);
            double value = score(stack, 20 - level, low && apples.get());
            if (value > best && !p.getCooldowns().isOnCooldown(stack)) {
                best = value;
                slot = i;
            }
        }
        if (slot < 0) return;
        original = p.getInventory().getSelectedSlot();
        if (!InvUtils.swap(slot, false)) return;
        owner = p;
        selected = slot;
        deadline = p.tickCount + 80;
        InventoryActions.markAction(mc);
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        if (p.isUsingItem()) mc.options.keyUse.setDown(true);
        else reset();
    }

    @Override protected void reset() {
        super.reset();
        if (owner == null) return;
        boolean manual = Input.isPressed(mc.options.keyUse);
        mc.options.keyUse.setDown(manual);
        if (owner == mc.player && mc.gameMode != null && !manual) {
            if (owner.isUsingItem() && owner.getUsedItemHand() == InteractionHand.MAIN_HAND) mc.gameMode.releaseUsingItem(owner);
            if (owner.getInventory().getSelectedSlot() == selected) InvUtils.swap(original, false);
            next = owner.tickCount + 6;
        }
        owner = null;
    }
}
