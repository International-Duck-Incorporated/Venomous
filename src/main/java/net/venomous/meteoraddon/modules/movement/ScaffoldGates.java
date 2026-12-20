package net.venomous.meteoraddon.modules.movement;

import java.util.Collection;

final class ScaffoldGates {
    private ScaffoldGates() {}

    static <T> boolean blockAllowed(T block, Collection<T> allowed, Collection<T> excluded) {
        return !excluded.contains(block) && (allowed.isEmpty() || allowed.contains(block));
    }

    static boolean pitchAllows(float pitch, int minimum) {
        return minimum == 0 || pitch >= minimum;
    }
}
