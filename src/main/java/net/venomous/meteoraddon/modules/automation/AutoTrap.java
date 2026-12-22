package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.LivingEntity;

public final class AutoTrap extends Walls {
    private final Setting<Integer> range = number("range", "Maximum distance to the trap target.", 4, 1, 6);
    private LivingEntity target;

    public AutoTrap() {
        super("venom-auto-trap", "Build walls and a roof around one visible opponent using accessible supports.");
    }

    @Override protected void reset() {
        super.reset();
        target = null;
    }

    @EventHandler(priority = 10)
    private void tick(TickEvent.Pre event) {
        if (!ready("auto-trap") || !mc.player.onGround() || mc.gameMode.isDestroying()) return;
        if (!Threats.valid(mc.player, target, range.get())) target = Threats.nearest(mc.player, range.get());
        if (target == null || target.blockPosition().equals(mc.player.blockPosition())) return;
        // Stationary remote entities may have no recent movement update. Check physical support.
        var feet = target.getBoundingBox().move(0, -.06, 0);
        if (mc.level.getBlockCollisions(target, feet).iterator().hasNext()) build(target.blockPosition(), true);
    }
}
