package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.item.Items;
import net.venomous.meteoraddon.mixin.FishingHookAccessor;

public final class AutoFish extends Automation {
    private final Setting<Integer> recast = number("recast-delay", "Ticks to wait after reeling in.", 16, 5, 80);
    private final Setting<Integer> reserve = number("reserve", "Stop before the rod reaches this durability.", 3, 1, 30);
    private int castAt = -1;

    public AutoFish() {
        super("venom-auto-fish", "Cast the selected rod, reel on a bite and recast.");
    }

    @Override protected void reset() {
        super.reset();
        castAt = -1;
    }

    static boolean reel(boolean bite, boolean caught, int elapsed) {
        return bite || caught || elapsed >= 900;
    }

    @EventHandler(priority = -15)
    private void tick(TickEvent.Pre event) {
        if (!ready("auto-fish") || mc.gameMode.isDestroying()) return;
        var p = mc.player;
        var rod = p.getMainHandItem();
        if (!rod.is(Items.FISHING_ROD) || rod.getMaxDamage() - rod.getDamageValue() <= reserve.get()) {
            castAt = -1;
            return;
        }
        var hook = p.fishing;
        int slot = p.getInventory().getSelectedSlot();
        if (hook == null) {
            if (use(slot, null, 20)) castAt = p.tickCount;
        } else {
            if (castAt < 0) castAt = p.tickCount;
            if (reel(((FishingHookAccessor) hook).venomous$isBiting(), hook.getHookedIn() != null, p.tickCount - castAt)) {
                use(slot, null, recast.get());
                castAt = -1;
            }
        }
    }
}
