package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

final class EdgeCrouch {
    private int remaining;

    static boolean nearGap(AABB body, Predicate<AABB> supported) {
        double x0 = body.minX - .05, x1 = body.maxX + .05;
        double z0 = body.minZ - .05, z1 = body.maxZ + .05;
        double y = body.minY;
        return !supported.test(probe(x0, y, z0)) || !supported.test(probe(x0, y, z1))
            || !supported.test(probe(x1, y, z0)) || !supported.test(probe(x1, y, z1));
    }

    private static AABB probe(double x, double y, double z) {
        return new AABB(x - .01, y - .08, z - .01, x + .01, y - .001, z + .01);
    }

    Input apply(Input input, boolean gap, int delay) {
        if (gap) remaining = delay;
        else if (remaining > 0) remaining--;
        else return input;
        if (input.shift()) return input;
        return new Input(input.forward(), input.backward(), input.left(), input.right(),
            input.jump(), true, input.sprint());
    }

    void reset() {
        remaining = 0;
    }
}
