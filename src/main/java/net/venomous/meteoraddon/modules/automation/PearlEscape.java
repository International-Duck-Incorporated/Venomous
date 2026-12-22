package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.render.WorldPreview;

import java.util.ArrayList;
import java.util.List;

public final class PearlEscape extends Automation {
    private final Setting<Integer> turnSpeed = PlacementLook.speed(settings.getDefaultGroup(), 20);
    private final Setting<Boolean> armed = flag("armed", "Automatically spend one pearl per danger episode. Off shows only the prediction.", false);
    private final Setting<Integer> health = number("health", "Trigger at or below this HP including absorption. Requires more than 6 HP.", 10, 7, 30);
    private final Setting<Integer> range = number("range", "Respond to visible opponents within this distance.", 5, 2, 10);
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Show the predicted arc and landing area.");
    private static final Color LINE = new Color(0xff86caff);
    private record Route(float yaw, float pitch, List<Vec3> points, BlockPos floor) {}
    private Route route;
    private boolean spent;
    private int clearTicks;

    public PearlEscape() {
        super("venom-pearl-escape", "Escape low-health encounters to a clear landing area. Enable Armed to throw.");
    }

    @Override protected void reset() {
        super.reset();
        route = null;
        spent = false;
        clearTicks = 0;
    }

    static boolean eligible(double hp, int threshold) {
        return hp > 6 && hp <= threshold;
    }

    static Vec3 advance(Vec3 velocity) {
        return velocity.add(0, -.03, 0).scale(.99);
    }

    private boolean loaded(BlockPos pos) {
        return mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private boolean safe(BlockPos center) {
        for (var pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            if (!loaded(pos) || !mc.level.getWorldBorder().isWithinBounds(pos)) return false;
            var state = mc.level.getBlockState(pos);
            if (!state.isCollisionShapeFullBlock(mc.level, pos) || state.is(Blocks.MAGMA_BLOCK)
                || !mc.level.isEmptyBlock(pos.above()) || !mc.level.isEmptyBlock(pos.above(2))) return false;
        }
        var feet = Vec3.atBottomCenterOf(center.above());
        var box = mc.player.getBoundingBox().move(feet.subtract(mc.player.position())).inflate(.4, 0, .4);
        return mc.level.noCollision(mc.player, box);
    }

    private Route traceRoute(float yaw, float pitch) {
        var p = mc.player;
        Vec3 at = p.getEyePosition().add(0, -.1, 0);
        Vec3 velocity = Vec3.directionFromRotation(pitch, yaw).scale(1.5)
            .add(p.getDeltaMovement().multiply(1, 0, 1));
        var points = new ArrayList<Vec3>();
        points.add(at);
        for (int i = 0; i < 16; i++) {
            velocity = advance(velocity);
            Vec3 end = at.add(velocity);
            if (!loaded(BlockPos.containing(end))) return null;
            var hit = mc.level.clip(new ClipContext(at, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
            var area = new AABB(at, hit.getLocation()).inflate(.25);
            if (!mc.level.getEntities(p, area, e -> e.isPickable() && !e.isSpectator()).isEmpty()) return null;
            points.add(hit.getLocation());
            if (hit.getType() == HitResult.Type.BLOCK) {
                if (hit.getDirection() != Direction.UP || hit.getLocation().distanceTo(p.position()) < 7
                    || !safe(hit.getBlockPos())) return null;
                return new Route(yaw, pitch, points, hit.getBlockPos());
            }
            at = end;
        }
        return null;
    }

    @EventHandler(priority = 40)
    private void tick(TickEvent.Pre event) {
        if (!ready(null) || mc.gameMode.isDestroying() || !mc.player.onGround()) {
            route = null;
            return;
        }
        var p = mc.player;
        double hp = p.getHealth() + p.getAbsorptionAmount();
        var enemy = hp <= health.get() ? Threats.nearest(p, range.get()) : null;
        if (enemy == null || !eligible(hp, health.get())) {
            if (++clearTicks >= 40) spent = false;
            route = null;
            return;
        }
        clearTicks = 0;
        int slot = find(s -> s.is(Items.ENDER_PEARL));
        if (spent || slot < 0) { route = null; return; }
        Vec3 away = p.position().subtract(enemy.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-away.x, away.z));
        var previous = route;
        route = null;
        for (int offset : new int[]{0, 30, -30, 60, -60}) {
            route = traceRoute(yaw + offset, 2);
            if (route != null) break;
        }
        if (route == null) { next = p.tickCount + 4; return; }
        if (armed.get() && previous != null && previous.floor.closerThan(route.floor, 2)) {
            if (PlacementLook.INSTANCE.aim(mc, new PlacementLook.Angles(route.yaw, route.pitch), turnSpeed.get()))
                spent = use(slot, null, 20);
        }
    }

    @EventHandler private void render(Render3DEvent event) {
        if (route == null || !preview.visible()) return;
        preview.box(event, new AABB(route.floor), WorldPreview.Tint.ICE);
        for (int i = 1; i < route.points.size(); i++) {
            Vec3 from = route.points.get(i - 1), to = route.points.get(i);
            event.depthRenderer.line(from.x, from.y, from.z, to.x, to.y, to.z, LINE);
        }
    }
}
