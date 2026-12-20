package net.venomous.meteoraddon.modules.inventory;

// Walk the same curve backwards if a throw stops being valid partway down.
final class PotionLook {
    private final float start;
    private final int ticks;
    private int step;
    private boolean returning;

    PotionLook(float start, int ticks) {
        this.start = start;
        this.ticks = start == 90 ? 0 : ticks;
    }

    boolean ready() {
        return !returning && step == ticks;
    }

    void turnBack() {
        returning = true;
    }

    boolean returning() {
        return returning;
    }

    boolean finished() {
        return returning && step == 0;
    }

    float advance() {
        step = Math.clamp(step + (returning ? -1 : 1), 0, ticks);
        return pitch();
    }

    float pitch() {
        if (step == 0) return start;
        if (step == ticks) return 90;
        float t = (float) step / ticks;
        float eased = t * t * (3 - 2 * t);
        return start + (90 - start) * eased;
    }

    boolean owns(float current) {
        return Math.abs(current - pitch()) < 0.001f;
    }

    float release(float current) {
        return owns(current) ? start : current;
    }
}
