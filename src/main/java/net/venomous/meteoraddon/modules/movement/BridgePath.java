package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.function.Predicate;

record BridgePath(int x, int z) {
    static BlockPos firstGap(List<BridgePath> path, int floorY, Predicate<BlockPos> replaceable) {
        for (var cell : path) {
            var pos = new BlockPos(cell.x, floorY, cell.z);
            if (replaceable.test(pos)) return pos;
        }
        return null;
    }

    // At most one block ahead. Visit the first crossed face before a diagonal cell.
    static List<BridgePath> cells(double x, double z, double left, double forward, double yaw, double ahead) {
        int startX = (int) Math.floor(x);
        int startZ = (int) Math.floor(z);
        var start = new BridgePath(startX, startZ);
        double length = Math.hypot(left, forward);
        if (length < 1e-6 || ahead == 0) return List.of(start);

        double radians = Math.toRadians(yaw);
        double dx = (left * Math.cos(radians) - forward * Math.sin(radians)) * ahead / length;
        double dz = (forward * Math.cos(radians) + left * Math.sin(radians)) * ahead / length;
        int endX = (int) Math.floor(x + (Math.abs(dx) < 1e-9 ? 0 : dx));
        int endZ = (int) Math.floor(z + (Math.abs(dz) < 1e-9 ? 0 : dz));
        var end = new BridgePath(endX, endZ);
        if (start.equals(end)) return List.of(start);
        if (startX == endX || startZ == endZ) return List.of(start, end);

        double crossX = (Math.max(startX, endX) - x) / dx;
        double crossZ = (Math.max(startZ, endZ) - z) / dz;
        var step = crossX <= crossZ ? new BridgePath(endX, startZ) : new BridgePath(startX, endZ);
        return List.of(start, step, end);
    }
}
