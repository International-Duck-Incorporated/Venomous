package net.venomous.meteoraddon.modules.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// launch and slam velocity math for mace-kill
final class SlamTrajectory {
    private SlamTrajectory() {
    }

    // launch: rise at ~0.35 of the remaining height per tick, capped by upward-speed * velocity-speed;
    // horizontal follows at the same rate so you arrive above the target, not next to it
    public static Vec3 computeLaunchVelocity(Vec3 delta, double velocitySpeed, double upwardSpeed) {
        double horizontalDist = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        double yVelocity = Mth.clamp(delta.y * 0.35, 0.25, upwardSpeed * velocitySpeed);
        double horizontalVelocity = Math.min(horizontalDist * 0.35, Math.max(0.15, upwardSpeed * 0.35) * velocitySpeed);
        Vec3 horizontalMotion = horizontalDist > 0.05
            ? new Vec3(delta.x, 0, delta.z).scale(horizontalVelocity / horizontalDist)
            : Vec3.ZERO;
        return new Vec3(horizontalMotion.x, yVelocity, horizontalMotion.z);
    }

    // slam: fall at downward-speed (floor 1.0), horizontal tracking a bit more aggressive (0.45)
    public static Vec3 computeSlamVelocity(Vec3 delta, double velocitySpeed, double downwardSpeed) {
        double horizontalDist = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        double yVelocity = -Math.max(1.0, downwardSpeed * velocitySpeed);
        double horizontalVelocity = Math.min(horizontalDist * 0.45, Math.max(0.2, downwardSpeed * 0.25) * velocitySpeed);
        Vec3 horizontalMotion = horizontalDist > 0.05
            ? new Vec3(delta.x, 0, delta.z).scale(horizontalVelocity / horizontalDist)
            : Vec3.ZERO;
        return new Vec3(horizontalMotion.x, yVelocity, horizontalMotion.z);
    }

    // above-point clamped into the world height limits
    public static Vec3 clampAboveTarget(Vec3 targetCenter, double aboveHeight, Level level) {
        double ceiling = level.getMaxY() - 1;
        double y = Mth.clamp(targetCenter.y + aboveHeight, level.getMinY() + 1, ceiling);
        return new Vec3(targetCenter.x, y, targetCenter.z);
    }

    // phase budgets: enough ticks for the configured height at the configured speed, floor of 20
    public static int getMaxLaunchTicks(double aboveHeight, double upwardSpeed) {
        return Math.max(20, (int) Math.ceil((aboveHeight + 8.0) / Math.max(0.25, upwardSpeed) * 8.0));
    }

    public static int getMaxSlamTicks(double aboveHeight, double downwardSpeed) {
        return Math.max(20, (int) Math.ceil((aboveHeight + 16.0) / Math.max(1.0, downwardSpeed) * 8.0));
    }
}
