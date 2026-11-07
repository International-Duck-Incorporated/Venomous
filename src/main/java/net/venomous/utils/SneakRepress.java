package net.venomous.utils;

// whether a fresh crouch may start this tick, given when the last placement left. no minecraft types.
// re-pressing the instant the edge returns after every placement sends one sneak toggle per
// placement - a metronome at the bridge cadence. a re-press that waits settles the toggles into
// bursts at the places a player actually squeezes: long edges, corners, restarts.
// timing ported from Raven B4's scaffold (sincePlace() > 90L on a 1.8 anticheat mix). releases are
// never delayed: a crouch held past its point walks the player into the air
public final class SneakRepress {
    // longer than a placement window, shorter than a re-press a slow hand would notice
    public static final int DEFAULT_DELAY_MS = 90;

    // below this the press lands inside the same movement window as the placement it follows
    public static final int MINIMUM_DELAY_MS = 30;

    private SneakRepress() {
    }

    // only decides; the module owns the timestamps
    public static boolean allowsPress(long msSinceLastPlacement, int delayMs) {
        return msSinceLastPlacement >= Math.max(MINIMUM_DELAY_MS, delayMs);
    }
}
