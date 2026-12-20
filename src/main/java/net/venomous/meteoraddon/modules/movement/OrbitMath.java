package net.venomous.meteoraddon.modules.movement;

import java.util.Random;
import net.minecraft.world.phys.Vec3;

final class OrbitMath {
    private OrbitMath() {}

    static Vec3 velocity(Vec3 offset, double radius, double speed) {
        double distance = Math.hypot(offset.x, offset.z);
        // Coincident positions have no radial direction. Start along positive X.
        double ux = distance < 1e-4 ? 1 : offset.x / distance;
        double uz = distance < 1e-4 ? 0 : offset.z / distance;
        double correction = Math.clamp((radius - distance) * .4, -.5, .5);
        double vertical = Math.clamp(-offset.y * .3, -.3, .3);
        return new Vec3(ux * correction - uz * speed, vertical, uz * correction + ux * speed);
    }

    static double randomDistance(Random random, double radius) {
        return radius <= .75 ? Math.max(0, radius) : random.nextDouble(.75, radius);
    }
}
