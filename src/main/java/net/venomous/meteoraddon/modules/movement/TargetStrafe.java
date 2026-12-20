package net.venomous.meteoraddon.modules.movement;

import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixininterface.IVec3;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;
import net.venomous.meteoraddon.modules.combat.Aimbot;
import net.venomous.meteoraddon.modules.combat.CombatTargets;

public final class TargetStrafe extends Module {
    private final Setting<Double> radius = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("radius").description("Desired distance from the target in blocks.")
        .defaultValue(2.2).range(1, 5).sliderRange(1, 5).build());
    private final Setting<Double> range = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("range").description("Stop steering beyond this distance.")
        .defaultValue(4).range(1, 8).sliderRange(1, 8).build());
    private final Setting<Double> speed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("speed").description("Horizontal blocks per movement step.")
        .defaultValue(.18).range(.05, .35).sliderRange(.05, .35).build());
    private final Setting<Boolean> hold = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("hold-attack").description("Only circle while holding attack.").defaultValue(false).build());
    private int direction = 1;
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Draw the strafe radius in blue, or red when both paths are blocked.");
    private LivingEntity circling;
    private boolean blocked;

    public TargetStrafe() {
        super(VenomousAddon.CATEGORY, "target-strafe", "Circles Aimbot's target or the entity under your crosshair, on the ground or in the air.");
    }

    @Override
    public void onActivate() {
        direction = 1;
        circling = null;
    }

    @Override public void onDeactivate() { circling = null; }
    @EventHandler private void onLeave(GameLeftEvent event) { circling = null; }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        circling = null;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        preview.orbit(event, circling, Math.min(radius.get(), range.get()), blocked ? Tint.CORAL : Tint.ICE);
    }

    @EventHandler
    private void onMove(PlayerMoveEvent event) {
        if (event.type != MoverType.SELF || event.movement == Vec3.ZERO || !CombatTargets.canAct(mc)
            || (hold.get() && !mc.options.keyAttack.isDown())) return;
        var player = mc.player;
        var modules = Modules.get();
        if (player.isShiftKeyDown()
            || player.isInLiquid() || player.getAbilities().flying || player.isPassenger()
            || player.isFallFlying() || player.hurtTime > 0 || modules.isActive(AssertDominance.class)
            || modules.isActive(Bridge.class)) return;

        var aim = modules.get(Aimbot.class);
        LivingEntity target = aim.currentTarget();
        if (!aim.isActive() && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living) {
            target = living;
        }
        if (target == null || player.distanceToSqr(target) > range.get() * range.get()
            || !CombatTargets.valid(player, target, true) || target.isInvisible() || !player.hasLineOfSight(target)) return;

        var path = StrafePath.choose(player.position().subtract(target.position()), Math.min(radius.get(), range.get()),
            speed.get(), direction, this::safe);
        direction = path.direction();
        circling = target;
        blocked = path.step().equals(Vec3.ZERO);
        // Meteor posts the actual movement vector. Replacing the event field would leave vanilla movement unchanged.
        ((IVec3) (Object) event.movement).meteor$setXZ(path.step().x, path.step().z);
    }

    private boolean safe(Vec3 step) {
        var player = mc.player;
        var body = player.getBoundingBox();
        var swept = body.expandTowards(step);
        if (!mc.level.getWorldBorder().isWithinBounds(swept) || !mc.level.noCollision(player, swept)) return false;
        return !player.onGround()
            || !EdgeCrouch.nearGap(body.move(step), box -> mc.level.getBlockCollisions(player, box).iterator().hasNext());
    }
}
