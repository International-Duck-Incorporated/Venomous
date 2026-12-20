package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.mixin.MinecraftAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.venomous.meteoraddon.VenomousAddon;

public final class TriggerBot extends Module {
    private final CombatTargets targets = new CombatTargets(settings.getDefaultGroup());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("reaction-ticks").description("Full ticks to wait on the same target before each attack.")
        .defaultValue(2).range(0, 20).sliderRange(0, 20).build());
    private final TriggerDelay timer = new TriggerDelay();

    public TriggerBot() {
        super(VenomousAddon.CATEGORY, "trigger-bot", "Attacks the entity under your crosshair at full charge.");
    }

    @Override
    public void onDeactivate() {
        timer.reset();
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        timer.reset();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (!CombatTargets.canAct(mc) || !(mc.hitResult instanceof EntityHitResult hit)
            || !(hit.getEntity() instanceof LivingEntity target)
            || !mc.player.isWithinEntityInteractionRange(target, 0)
            || !targets.accepts(mc.player, target)) {
            timer.reset();
            return;
        }

        if (!timer.ready(target, delay.get(), mc.player.getAttackStrengthScale(0.5f))) return;
        timer.reset();
        ((MinecraftAccessor) mc).meteor$leftClick();
    }
}
