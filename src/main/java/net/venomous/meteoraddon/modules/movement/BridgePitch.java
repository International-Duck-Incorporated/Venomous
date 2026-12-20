package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

final class BridgePitch {
    private static final List<AABB> FULL_BLOCK = List.of(new AABB(0, 0, 0, 1, 1, 1));
    private float last = Float.NaN;
    private boolean overridden;

    record Aim(BridgeFace face, float pitch) {}

    // Intersect the player's horizontal heading with the side of a supporting cube.
    // Pitch alone can then reach the midpoint of that side without redirecting movement.
    static Aim find(BlockPos gap, Vec3 eye, float yaw, double reach, Predicate<BlockPos> supported) {
        double heading = Math.toRadians(yaw);
        Vec3 start = new Vec3(eye.x, gap.getY() + .5, eye.z);
        Vec3 end = start.add(-Math.sin(heading) * reach, 0, Math.cos(heading) * reach);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos support = gap.relative(side);
            if (!supported.test(support)) continue;
            var hit = AABB.clip(FULL_BLOCK, start, end, support);
            if (hit == null || hit.getDirection() != side.getOpposite()) continue;
            var face = new BridgeFace(support, hit.getDirection());
            Vec3 point = hit.getLocation();
            if (!face.visibleFrom(eye) || eye.distanceToSqr(point) > reach * reach) continue;
            double angle = Math.atan2(eye.y - point.y, start.distanceTo(point));
            return new Aim(face, (float) Math.toDegrees(angle));
        }
        return null;
    }

    float update(float current, Aim aim) {
        if (aim == null) return current;
        return toward(current, aim.pitch());
    }

    float toward(float current, float target) {
        return toward(current, target, 15);
    }

    float toward(float current, float target, float maxTurn) {
        if (!Float.isNaN(last) && current != last) overridden = true;
        if (overridden) return current;
        last = current + Math.clamp(target - current, -maxTurn, maxTurn);
        return last;
    }

    boolean overridden() {
        return overridden;
    }

    void reset() {
        last = Float.NaN;
        overridden = false;
    }
}
