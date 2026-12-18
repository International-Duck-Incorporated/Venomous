package net.venomous.meteoraddon.modules.combat;

final class TriggerDelay {
    private Object target;
    private int ticks;

    // Count complete ticks on one target, including time spent recharging.
    boolean ready(Object current, int delay, float strength) {
        if (target != current) {
            reset();
            target = current;
        }
        if (current == null) return false;
        if (ticks < delay) {
            ticks++;
            return false;
        }
        return strength >= 1;
    }

    void reset() {
        target = null;
        ticks = 0;
    }
}
