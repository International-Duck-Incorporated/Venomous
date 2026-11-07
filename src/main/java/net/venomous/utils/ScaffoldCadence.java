package net.venomous.utils;

// placement cadence arithmetic for v-scaffold, no minecraft types.
// AntiCheat-Addition's ScaffoldAverageBatchProcessor averages the real gaps of a straight-line run
// and wants >= placement_delay, default 238ms (diagonals get 138ms, sneaking modifies it further).
// the old default of 3 ticks + jitter averaged 200ms: under the floor by construction
public final class ScaffoldCadence {
    // AntiCheat-Addition Scaffold.placement_delay default
    public static final double ACADDITION_MIN_STRAIGHT_DELAY_MS = 238.0;

    // the setting keeps its "ticks at 20 TPS" meaning for the player; what's enforced is wall clock
    public static final double DEFAULT_TICKS_PER_SECOND = 20.0;

    public static final int DEFAULT_PLACE_DELAY = 5;

    // ms, not ticks: at 4fps a tick is 250ms and a tick-stepped jitter lands past the next tick
    // boundary, doubling the real gap
    public static final int CADENCE_JITTER_MS = 12;

    // headroom above the floor: the anticheat averages a batch of up to six gaps and low fps adds slop
    public static final double MIN_GAP_MARGIN_MS = 12.0;

    private ScaffoldCadence() {
    }

    // the gap the configuration asks for, before jitter
    public static double nominalGapMillis(int placeDelay) {
        int base = Math.max(1, placeDelay);
        double nominal = base * (1000.0 / DEFAULT_TICKS_PER_SECOND);

        return Math.max(nominal, ACADDITION_MIN_STRAIGHT_DELAY_MS + MIN_GAP_MARGIN_MS);
    }

    // the gap to wait after a placement. jitter pulls down from nominal, never below the floor and
    // never up: at low fps a higher request lands past the tick boundary and waits another whole
    // tick. anything in [238, 250] produces the same real 250ms gap at 4fps, so sit at the bottom
    public static double delayMillis(int placeDelay, int jitterRollMs) {
        double nominal = nominalGapMillis(placeDelay);
        int jitter = Math.max(0, Math.min(jitterRollMs, CADENCE_JITTER_MS));

        return Math.max(nominal - (CADENCE_JITTER_MS - jitter),
            ACADDITION_MIN_STRAIGHT_DELAY_MS);
    }
}
