package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

record StrafePath(Vec3 step, int direction) {
    static StrafePath choose(Vec3 offset, double radius, double speed, int direction, Predicate<Vec3> safe) {
        double distance = Math.hypot(offset.x, offset.z);
        if (distance > 1e-5 && Double.isFinite(distance)) {
            double x = offset.x / distance, z = offset.z / distance;
            double radial = Math.clamp((radius - distance) * .4, -speed, speed);
            double tangent = Math.sqrt(Math.max(0, speed * speed - radial * radial));
            for (int sign : new int[] {direction, -direction}) {
                Vec3 step = new Vec3(x * radial - sign * z * tangent, 0, z * radial + sign * x * tangent);
                if (safe.test(step)) return new StrafePath(step, sign);
            }
        }
        return new StrafePath(Vec3.ZERO, direction);
    }
}
