package net.venomous.meteoraddon.modules.movement;

final class OrbitTracker<T> {
    private T current;
    private AssertDominance.Mode currentMode;
    private double angle;
    private int ticks;

    T current() {
        return current;
    }

    void track(T target, AssertDominance.Mode mode, double dx, double dz) {
        if (target == current && mode == currentMode) return;
        current = target;
        currentMode = mode;
        ticks = 0;
        angle = dx == 0 && dz == 0 ? 0 : Math.atan2(dz, dx);
    }

    double advance(double speed) {
        angle = (angle + speed) % (2 * Math.PI);
        return angle;
    }

    boolean ready(int delay) {
        if (++ticks < delay) return false;
        ticks = 0;
        return true;
    }

    void reset() {
        current = null;
        currentMode = null;
        angle = 0;
        ticks = 0;
    }
}
