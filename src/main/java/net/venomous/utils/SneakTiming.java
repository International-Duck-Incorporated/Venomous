package net.venomous.utils;

// how long v-scaffold holds a crouch at a bridge edge, no minecraft types.
// crouch-while-edge / stand-the-moment-it-clears snaps, and the snap is the tell:
// AntiCheat-Addition Scaffold.parts.Safewalk.Timing (20 VL) fires on
// moved-within-355ms && !moved-within-175ms && !(sneaked-within-175ms && sneak held > 148ms).
// same idea as Vape's "sneak delay" (100/200/500 presets, 30ms floor) - nobody lands on a new
// block and stands up instantly
public final class SneakTiming {
    // vape's middle preset
    public static final int DEFAULT_SNEAK_DELAY_MS = 200;

    // without a floor a one-tick edge blip presses and releases inside the same tick: a
    // zero-length sneak no hand produces
    public static final int MINIMUM_SNEAK_MS = 30;

    private SneakTiming() {
    }

    // only decides; the module owns the timestamp
    public static boolean shouldHold(boolean atEdge, boolean onGround, boolean currentlyHeld,
                                     long heldForMs, int delayMs) {
        // a mid-air crouch is meaningless
        if (!onGround) return false;

        // at the edge: always crouch
        if (atEdge) return true;

        // clear of the edge but not held long enough yet
        return currentlyHeld && heldForMs < Math.max(MINIMUM_SNEAK_MS, delayMs);
    }
}
