package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;

public final class AutoSurround extends Walls {
    private final Setting<Integer> range = number("range", "Respond to visible opponents or nearby crystals within this distance.", 6, 1, 12);
    private final Setting<Boolean> always = flag("always", "Build even when no threat is nearby.", false);

    public AutoSurround() {
        super("venom-surround", "Protect your feet with four solid blocks when threatened.");
    }

    @EventHandler(priority = 30)
    private void tick(TickEvent.Pre event) {
        if (!ready("surround") || !mc.player.onGround() || mc.gameMode.isDestroying()) return;
        if (always.get() || Threats.crystal(mc.player, range.get()) || Threats.nearest(mc.player, range.get()) != null)
            build(mc.player.blockPosition(), false);
    }
}
