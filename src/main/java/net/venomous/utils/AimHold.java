package net.venomous.utils;

// how long the smoothed pitch rests after a placement instead of chasing the next face. a hand
// aims, holds and corrects; a pitch that moves every tick at a steady clip is none of those.
// durations ported from Raven B4's scaffold. no minecraft types
public final class AimHold {
    public static final int SPRINTING_HOLD_MS = 710;
    public static final int MOVING_HOLD_MS = 110;
    public static final int IDLE_HOLD_MS = 460;

    private AimHold() {
    }

    public static long duration(boolean sprinting, boolean moving) {
        if (sprinting) return SPRINTING_HOLD_MS;
        if (moving) return MOVING_HOLD_MS;
        return IDLE_HOLD_MS;
    }

    // a pending placement turns the hold off: the pitch has to be working when the ray gate judges it
    public static boolean shouldHold(boolean placementPending, long msSinceLastPlacement,
                                     boolean sprinting, boolean moving) {
        if (placementPending) return false;
        return msSinceLastPlacement < duration(sprinting, moving);
    }
}
