package net.venomous.meteoraddon.modules.movement;

import org.junit.jupiter.api.Test;
import static net.venomous.meteoraddon.modules.movement.AssertDominance.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class OrbitTrackerTest {
    private final OrbitTracker<Object> tracker = new OrbitTracker<>();
    private final Object a = new Object();
    private final Object b = new Object();

    @Test void previewFollowsTargetChangesAndClearsOnReset() {
        assertNull(tracker.current());
        tracker.track(a, Orbit, 1, 0);
        assertSame(a, tracker.current());
        tracker.track(b, Velocity, 0, 1);
        assertSame(b, tracker.current());
        tracker.reset();
        assertNull(tracker.current());
    }

    @Test void entersOrbitFromCurrentSideInAllQuadrants() {
        for (double start : new double[] { 0, Math.PI / 2, Math.PI, -Math.PI / 2 }) {
            tracker.reset();
            tracker.track(a, Orbit, Math.cos(start), Math.sin(start));
            double next = tracker.advance(.1);
            assertEquals(Math.cos(start + .1), Math.cos(next), 1e-9);
            assertEquals(Math.sin(start + .1), Math.sin(next), 1e-9);
        }
    }

    @Test void preservesProgressForSameTargetButReanchorsWhenSwitching() {
        tracker.track(a, Orbit, 1, 0);
        tracker.advance(.1);
        tracker.track(a, Orbit, 1, 0);
        assertEquals(.2, tracker.advance(.1), 1e-9);
        tracker.track(b, Orbit, 0, -1);
        assertEquals(-Math.PI / 2 + .1, tracker.advance(.1), 1e-9);
    }

    @Test void newTargetGetsFullRandomDelay() {
        tracker.track(a, Random, 1, 0);
        assertFalse(tracker.ready(2));
        tracker.track(b, Random, 1, 0);
        assertFalse(tracker.ready(2));
        assertTrue(tracker.ready(2));
        assertFalse(tracker.ready(2));
    }

    @Test void changingModeRestartsDelayAndReanchors() {
        tracker.track(a, Random, 1, 0);
        assertFalse(tracker.ready(2));
        tracker.track(a, Velocity, 1, 0);
        tracker.track(a, Random, 1, 0);
        assertFalse(tracker.ready(2));
        tracker.track(a, Orbit, -1, 0);
        assertEquals(Math.PI + .1, tracker.advance(.1), 1e-9);
    }

    @Test void resetClearsTargetAndHandlesOverlappingPositions() {
        tracker.track(a, Orbit, 0, 1);
        tracker.reset();
        tracker.track(a, Orbit, 0, 0);
        assertEquals(.1, tracker.advance(.1), 1e-9);
    }
}
