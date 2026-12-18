package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

record BridgeFace(BlockPos support, Direction face) {
    BlockPos placement(BlockHitResult hit, Vec3 eye, List<BridgePath> path, int floorY) {
        if (!matches(hit) || !visibleFrom(eye)) return null;
        BlockPos target = support.relative(face);
        if (target.getY() != floorY) return null;
        return path.contains(new BridgePath(target.getX(), target.getZ())) ? target : null;
    }

    boolean visibleFrom(Vec3 eye) {
        Vec3 center = center();
        return (eye.x - center.x) * face.getStepX()
            + (eye.y - center.y) * face.getStepY()
            + (eye.z - center.z) * face.getStepZ() > 0;
    }

    Vec3 center() {
        return Vec3.atCenterOf(support).add(face.getStepX() * .5, face.getStepY() * .5, face.getStepZ() * .5);
    }

    boolean matches(BlockHitResult hit) {
        return hit.getType() == HitResult.Type.BLOCK && !hit.isInside() && !hit.isWorldBorderHit()
            && hit.getBlockPos().equals(support) && hit.getDirection() == face;
    }
}
