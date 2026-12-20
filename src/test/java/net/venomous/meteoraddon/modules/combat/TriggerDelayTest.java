package net.venomous.meteoraddon.modules.combat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TriggerDelayTest {
    private final TriggerDelay timer = new TriggerDelay();
    private final Object a = new Object();

    @Test void zeroDelayStillRequiresFullCharge() {
        assertFalse(timer.ready(a, 0, 0.99f));
        assertTrue(timer.ready(a, 0, 1));
    }

    @Test void countsFullTicksWhileRecharging() {
        assertFalse(timer.ready(a, 2, 0.6f));
        assertFalse(timer.ready(a, 2, 0.8f));
        assertTrue(timer.ready(a, 2, 1));
    }

    @Test void switchingTargetsRestartsDelay() {
        Object b = new Object();
        assertFalse(timer.ready(a, 1, 1));
        assertFalse(timer.ready(b, 1, 1));
        assertTrue(timer.ready(b, 1, 1));
    }

    @Test void losingTargetCancelsProgress() {
        timer.ready(a, 1, 1);
        assertFalse(timer.ready(null, 0, 1));
        assertFalse(timer.ready(a, 1, 1));
    }

    @Test void resetClearsReadyState() {
        timer.ready(a, 1, 1);
        timer.reset();
        assertFalse(timer.ready(a, 1, 1));
    }
}
