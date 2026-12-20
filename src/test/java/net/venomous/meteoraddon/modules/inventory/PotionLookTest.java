package net.venomous.meteoraddon.modules.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PotionLookTest {
    @Test void defaultCurveEasesInAndOutAndReversesExactly() {
        var look = new PotionLook(-26, 4);
        assertFalse(look.ready());
        assertEquals(-7.875f, look.advance());
        assertEquals(32, look.advance());
        assertEquals(71.875f, look.advance());
        assertFalse(look.ready());
        assertEquals(90, look.advance());
        assertTrue(look.ready());

        look.turnBack();
        assertFalse(look.ready());
        assertEquals(71.875f, look.advance());
        assertEquals(32, look.advance());
        assertEquals(-7.875f, look.advance());
        assertEquals(-26, look.advance());
        assertTrue(look.finished());
    }

    @Test void everyDurationIsMonotonicAndBoundedFromEveryStartingAngle() {
        for (int ticks = 3; ticks <= 10; ticks++) {
            for (float start : new float[]{ -90, -16.7f, 0, 68, 89.99f }) {
                var look = new PotionLook(start, ticks);
                float last = start;
                for (int i = 0; i < ticks; i++) {
                    assertFalse(look.ready());
                    float next = look.advance();
                    assertTrue(next >= last && next <= 90);
                    last = next;
                }
                assertTrue(look.ready());
                assertEquals(90, last);
                look.turnBack();
                for (int i = 0; i < ticks; i++) {
                    assertFalse(look.finished());
                    float next = look.advance();
                    assertTrue(next <= last && next >= start);
                    last = next;
                }
                assertEquals(start, last);
                assertTrue(look.finished());
            }
        }
    }

    @Test void interruptedDescentRetracesOnlyTheCompletedSteps() {
        var look = new PotionLook(12.5f, 6);
        float first = look.advance();
        look.advance();
        look.turnBack();
        assertEquals(first, look.advance());
        assertFalse(look.ready());
        assertEquals(12.5f, look.advance());
        assertTrue(look.finished());
    }

    @Test void manualPitchWinsOverAutomaticRestorationOnEitherLeg() {
        var look = new PotionLook(-10, 4);
        assertEquals(-10, look.release(look.advance()));
        assertFalse(look.owns(18));
        assertEquals(18, look.release(18));
        for (int step = 1; step < 4; step++) look.advance();
        assertTrue(look.ready());
        look.turnBack();
        look.advance();
        assertEquals(21, look.release(21));
        assertEquals(-10, look.release(look.pitch()));
    }

    @Test void alreadyLookingAtFeetNeedsNoExtraDelayOrMovement() {
        var look = new PotionLook(90, 4);
        assertTrue(look.ready());
        look.turnBack();
        assertEquals(90, look.advance());
        assertTrue(look.finished());
    }
}
