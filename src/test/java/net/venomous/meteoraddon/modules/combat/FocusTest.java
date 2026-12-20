package net.venomous.meteoraddon.modules.combat;

import org.junit.jupiter.api.Test;
import static net.venomous.meteoraddon.modules.combat.Focus.Priority.*;
import static net.venomous.meteoraddon.modules.combat.Focus.Reach.*;
import static org.junit.jupiter.api.Assertions.*;

class FocusTest {
    private final Focus near = new Focus(true, false, .91, 4, 18);
    private final Focus far = new Focus(false, false, 1, 49, 2);

    @Test void distantCrosshairTargetLosesInEitherOrder() {
        assertFalse(far.beats(near, Prefer, Crosshair));
        assertTrue(near.beats(far, Prefer, Crosshair));
    }

    @Test void reachableTargetDisplacesDistantLock() {
        var distantLock = new Focus(false, true, 1, 49, 2);
        assertTrue(near.beats(distantLock, Prefer, Crosshair));
        assertFalse(distantLock.beats(near, Prefer, Crosshair));
    }

    @Test void lockSurvivesCloserCompetitor() {
        var lock = new Focus(true, true, .88, 8, 20);
        for (var priority : Focus.Priority.values()) {
            assertFalse(near.beats(lock, Prefer, priority));
            assertTrue(lock.beats(near, Prefer, priority));
        }
    }

    @Test void strictReachRejectsLoneDistantTarget() {
        assertFalse(far.beats(null, Only, Crosshair));
        assertTrue(far.beats(null, Prefer, Crosshair));
    }

    @Test void prioritiesChooseDifferentTargets() {
        assertTrue(far.beats(near, Ignore, Crosshair));
        assertTrue(far.beats(near, Ignore, LowestHealth));
        assertFalse(far.beats(near, Ignore, Nearest));
    }
}
