package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.automation.PlacementLook;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;

public final class Aimbot extends Module {
    private final SettingGroup general = settings.getDefaultGroup();
    private final CombatTargets targets = new CombatTargets(general);
    private final Setting<AimMath.Mode> mode = general.add(new EnumSetting.Builder<AimMath.Mode>()
        .name("mode").description("Snap turns immediately. Smooth limits the turn speed.")
        .defaultValue(AimMath.DEFAULT_MODE).build());
    private final Setting<Boolean> hold = general.add(new BoolSetting.Builder()
        .name("hold-attack").description("Aim only while holding the attack key.")
        .defaultValue(AimMath.DEFAULT_HOLD).build());
    private final Setting<Double> range = general.add(new DoubleSetting.Builder()
        .name("range").description("Maximum eye-to-eye distance in blocks.")
        .defaultValue(4.0).range(1, 12).sliderRange(1, 12).build());
    private final Setting<Double> fov = general.add(new DoubleSetting.Builder()
        .name("fov").description("Full angle of the targeting cone in degrees.")
        .defaultValue(60.0).range(1, 180).sliderRange(1, 180).build());
    private final Setting<Double> speed = general.add(new DoubleSetting.Builder()
        .name("speed").description("Maximum turn in degrees per tick.")
        .defaultValue(4.0).range(0.1, 45).sliderRange(0.1, 45)
        .visible(() -> mode.get() == AimMath.Mode.Smooth).build());

    private final Setting<Focus.Reach> reach = general.add(new EnumSetting.Builder<Focus.Reach>()
        .name("reach").description("Prefer attackable targets, require attack reach, or use the full search range equally.")
        .defaultValue(Focus.Reach.Prefer).build());
    private final Setting<Boolean> sticky = general.add(new BoolSetting.Builder()
        .name("lock-target").description("Keep the current target while valid, unless a higher reach priority applies.")
        .defaultValue(true).build());
    private final Setting<Focus.Priority> priority = general.add(new EnumSetting.Builder<Focus.Priority>()
        .name("priority").description("How to choose between equally eligible targets.")
        .defaultValue(Focus.Priority.Crosshair).build());
    private final WorldPreview preview = new WorldPreview(general, "Draw a mint ring around the current aim target.");
    private LivingEntity locked;

    public Aimbot() {
        super(VenomousAddon.CATEGORY, "aimbot", "Aims at visible targets with configurable reach priority and target lock.");
    }

    public LivingEntity currentTarget() {
        return isActive() ? locked : null;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        preview.target(event, currentTarget(), .26, Tint.MINT);
    }

    @Override
    public void onDeactivate() {
        locked = null;
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        locked = null;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (PlacementLook.INSTANCE.busy()) {
            locked = null;
            return;
        }
        if (!CombatTargets.canAct(mc) || !AimMath.inputAllowed(hold.get(), mc.options.keyAttack.isDown())) {
            locked = null;
            return;
        }

        var player = mc.player;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double radius = range.get();
        double cutoff = AimMath.minimumDot(fov.get());
        Focus best = null;
        LivingEntity winner = null;
        Vec3 chosen = null;
        for (var candidate : mc.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius))) {
            Vec3 delta = candidate.getEyePosition().subtract(eye);
            double distanceSq = delta.lengthSqr();
            if (distanceSq < 1e-8 || distanceSq > radius * radius) continue;
            double dot = look.dot(delta) / Math.sqrt(distanceSq);
            if (dot < cutoff || !targets.accepts(player, candidate)) continue;
            boolean reachable = player.isWithinAttackRange(player.getMainHandItem(), candidate.getBoundingBox(), 0);
            Focus next = new Focus(reachable, sticky.get() && locked == candidate, dot, distanceSq,
                candidate.getHealth() + candidate.getAbsorptionAmount());
            if (!next.beats(best, reach.get(), priority.get())) continue;
            best = next;
            winner = candidate;
            chosen = delta;
        }
        locked = winner;
        if (chosen == null) return;

        AimMath next = AimMath.toward(chosen.x, chosen.y, chosen.z, player.getYRot())
            .turnFrom(player.getYRot(), player.getXRot(), speed.get(), mode.get());
        player.setYRot((float) next.yaw());
        player.setXRot((float) next.pitch());
    }
}
