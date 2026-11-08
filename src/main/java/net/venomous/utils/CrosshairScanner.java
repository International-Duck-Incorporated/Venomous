package net.venomous.utils;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// crosshair raycast shared across modules. returns the first entity the look vector hits, and
// the ray dies on the first wall it meets, so nothing gets picked through blocks
public final class CrosshairScanner {
    private CrosshairScanner() {
    }

    public static Entity raycastEntities(Player player, Level level, double reach) {
        if (player == null || level == null) return null;

        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 end = eyePos.add(lookVec.x * reach, lookVec.y * reach, lookVec.z * reach);

        BlockHitResult blockHit = level.clip(
            new ClipContext(eyePos, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getLocation();
        }

        double rayDistSqr = eyePos.distanceToSqr(end);
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0);

        EntityHitResult result = ProjectileUtil.getEntityHitResult(
            player, eyePos, end, searchBox,
            e -> !e.isSpectator() && e.isPickable() && e != player, rayDistSqr);

        return result != null ? result.getEntity() : null;
    }
}
