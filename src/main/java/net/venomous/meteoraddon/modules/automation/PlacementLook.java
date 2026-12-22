package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.inventory.InventoryActions;

/** A single visible camera turn shared by placement modules. All requests run on the client thread. */
public final class PlacementLook {
    public static final PlacementLook INSTANCE = new PlacementLook();
    private LocalPlayer owner;
    private Angles goal, applied;
    private double speed;
    private int lastTick, manualUntil;
    private int limit;

    private PlacementLook() {}

    public static Setting<Integer> speed(SettingGroup group, int initial) {
        return group.add(new IntSetting.Builder().name("turn-speed")
            .description("Maximum camera turn in degrees per tick. Slow turns can miss time-sensitive placements.")
            .defaultValue(initial).range(1, 60).sliderRange(1, 60).build());
    }

    record Angles(float yaw, float pitch) {
        double distance(Angles to) {
            return Math.hypot(Mth.wrapDegrees(to.yaw - yaw), to.pitch - pitch);
        }

        Angles step(Angles to, double previousSpeed, int limit) {
            double remaining = distance(to);
            if (remaining < .01) return new Angles(yaw + Mth.wrapDegrees(to.yaw - yaw), to.pitch);
            double cap = Math.min(limit, previousSpeed + Math.max(1, limit * .3));
            double fraction = Math.min(1, Math.min(cap, .55 * remaining + .6) / remaining);
            return new Angles((float) (yaw + Mth.wrapDegrees(to.yaw - yaw) * fraction),
                (float) (pitch + (to.pitch - pitch) * fraction));
        }
    }

    @EventHandler(priority = 1000)
    private void begin(TickEvent.Pre event) {
        goal = null;
        var p = Minecraft.getInstance().player;
        if (p != owner) {
            clear();
            owner = p;
        }
    }

    @EventHandler private void leave(GameLeftEvent event) { clear(); }

    private void clear() {
        owner = null;
        applied = goal = null;
        speed = 0;
        manualUntil = 0;
    }

    public boolean busy() { return goal != null; }

    static Angles toward(Vec3 delta, float yaw) {
        double horizontal = delta.horizontalDistance();
        float facing = horizontal < .02 ? yaw : (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        return new Angles(facing, (float) Math.toDegrees(Math.atan2(-delta.y, horizontal)));
    }

    boolean aim(Minecraft mc, Angles angles, int limit) {
        var p = mc.player;
        if (owner != p || p == null || goal != null || p.tickCount < manualUntil) return false;
        Angles current = new Angles(p.getYRot(), p.getXRot());
        if (applied != null && p.tickCount - lastTick <= 5 && current.distance(applied) > .05) {
            applied = null;
            speed = 0;
            manualUntil = p.tickCount + 10;
            return false;
        }
        if (p.tickCount - lastTick > 1) speed = 0;
        this.limit = limit;
        goal = angles;
        InventoryActions.markAction(mc);
        return current.distance(goal) <= 1;
    }

    @EventHandler(priority = -80)
    private void finish(TickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (goal == null || owner != mc.player || mc.gui.screen() != null || !mc.isWindowActive()
            || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) return;
        var current = new Angles(owner.getYRot(), owner.getXRot());
        applied = current.step(goal, speed, limit);
        speed = current.distance(applied);
        lastTick = owner.tickCount;
        owner.setYRot(applied.yaw);
        owner.setXRot(applied.pitch);
    }

    public static boolean matches(BlockHitResult desired, HitResult actual) {
        return actual instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && !hit.isInside() && !hit.isWorldBorderHit() && hit.getBlockPos().equals(desired.getBlockPos())
            && hit.getDirection() == desired.getDirection();
    }

    public static BlockHitResult crosshair(Minecraft mc, BlockHitResult desired) {
        if (!matches(desired, mc.hitResult)) return null;
        var fresh = mc.player.pick(mc.player.blockInteractionRange(), 1, false);
        return matches(desired, fresh) ? (BlockHitResult) fresh : null;
    }

    public boolean aimAt(Minecraft mc, Vec3 point, int limit) {
        var p = mc.player;
        return aim(mc, toward(point.subtract(p.getEyePosition()), p.getYRot()), limit);
    }

    public BlockHitResult face(Minecraft mc, BlockHitResult desired, int limit) {
        return aimAt(mc, desired.getLocation(), limit) ? crosshair(mc, desired) : null;
    }
}
