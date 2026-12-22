package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.tags.ItemTags;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.mixin.MinecraftAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.automation.PlacementLook;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;

public final class TriggerBot extends Module {
    private final CombatTargets targets = new CombatTargets(settings.getDefaultGroup());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("reaction-ticks").description("Full ticks to wait on the same target before each attack.")
        .defaultValue(2).range(0, 20).sliderRange(0, 20).build());
    private final TriggerDelay timer = new TriggerDelay();
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Mark the valid crosshair target with a gold inner ring.");
    private LivingEntity focused;

    public TriggerBot() {
        super(VenomousAddon.CATEGORY, "trigger-bot", "Attacks the entity under your crosshair at full charge.");
    }

    @Override
    public void onDeactivate() {
        focused = null;
        timer.reset();
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        focused = null;
        timer.reset();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == focused) {
            preview.target(event, focused, .12, Tint.GOLD);
        }
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (PlacementLook.INSTANCE.busy() || !CombatTargets.canAct(mc)
            || (mc.player.getMainHandItem().is(ItemTags.SPEARS) && Modules.get().isActive(SpearKill.class))
            || !(mc.hitResult instanceof EntityHitResult hit)
            || !(hit.getEntity() instanceof LivingEntity target)
            || !mc.player.isWithinEntityInteractionRange(target, 0)
            || !targets.accepts(mc.player, target)) {
            focused = null;
            timer.reset();
            return;
        }

        focused = target;
        if (!timer.ready(target, delay.get(), mc.player.getAttackStrengthScale(0.5f))) return;
        timer.reset();
        ((MinecraftAccessor) mc).meteor$leftClick();
    }
}
