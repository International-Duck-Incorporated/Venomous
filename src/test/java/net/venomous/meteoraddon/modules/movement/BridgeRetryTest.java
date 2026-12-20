package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BridgeRetryTest {
    private final BridgeRetry retry = new BridgeRetry();
    private final BlockPos gap = new BlockPos(-1, 63, 2);

    @Test void onlyAnUnfilledGapHasAnIncreasingWait() {
        retry.attempted(gap, 10, 0, 2);
        assertFalse(retry.ready(gap, 11));
        assertTrue(retry.ready(gap.east(), 11));
        assertTrue(retry.ready(gap, 12));
        retry.attempted(gap, 12, 0, 2);
        assertFalse(retry.ready(gap, 15));
        assertTrue(retry.ready(gap, 16));
        retry.resolved();
        assertNull(retry.pending());
        retry.attempted(gap, 17, 0, 2);
        assertTrue(retry.ready(gap, 19));
    }

    @Test void successfulPlacementStillRespectsGlobalDelay() {
        retry.attempted(gap, 10, 2, 1);
        retry.resolved();
        assertFalse(retry.ready(gap.east(), 12));
        assertTrue(retry.ready(gap.east(), 13));
        retry.reset();
        assertTrue(retry.ready(gap, 0));
    }

    @Test void repeatedFailuresHaveABoundedDelay() {
        retry.attempted(gap, 0, 0, 15);
        retry.attempted(gap, 15, 0, 15);
        assertFalse(retry.ready(gap, 34));
        assertTrue(retry.ready(gap, 35));
    }

    @Test void profilesLimitMovementAndRespectMouseOverride() {
        assertEquals(.65f, BridgeProfile.Careful.speed(100));
        assertEquals(1f, BridgeProfile.Balanced.speed(20));
        assertEquals(.4f, BridgeProfile.Custom.speed(40));
        var pitch = new BridgePitch();
        assertEquals(8, pitch.toward(0, 82, BridgeProfile.Careful.pitch(30)));
        assertEquals(12, pitch.toward(8, 82, BridgeProfile.Custom.pitch(4)));
        assertEquals(14, pitch.toward(14, 82, BridgeProfile.Fast.pitch(10)));
    }
}
