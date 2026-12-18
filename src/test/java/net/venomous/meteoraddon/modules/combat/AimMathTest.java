package net.venomous.meteoraddon.modules.combat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AimMathTest {
    @Test void moduleToggleAloneEnablesAimByDefault() {
        assertTrue(AimMath.inputAllowed(AimMath.DEFAULT_HOLD, false));
    }

    @Test void optionalHoldStillRequiresAttack() {
        assertFalse(AimMath.inputAllowed(true, false));
        assertTrue(AimMath.inputAllowed(true, true));
    }

    @Test void defaultSnapReachesTargetInOneTickEvenAtLowSpeed() {
        var target = new AimMath(22, -9);
        assertEquals(target, target.turnFrom(0, 0, 1, AimMath.DEFAULT_MODE));
    }

    @Test void snapCrossesYawSeamWithoutSpinning() {
        assertEquals(new AimMath(181, 10), new AimMath(-179, 10).turnFrom(179, 0, 1, AimMath.Mode.Snap));
    }

    @Test void smoothModeStillLimitsTurn() {
        assertEquals(new AimMath(3, 4), new AimMath(6, 8).turnFrom(0, 0, 5, AimMath.Mode.Smooth));
    }

    @Test void eastIsNegativeYaw() {
        assertEquals(-90, AimMath.toward(1, 0, 0, 0).yaw(), 1e-9);
    }

    @Test void aboveIsNegativePitch() {
        assertEquals(-45, AimMath.toward(0, 1, 1, 0).pitch(), 1e-9);
    }

    @Test void verticalTargetKeepsHeading() {
        assertEquals(new AimMath(42, -90), AimMath.toward(0, 3, 0, 42));
    }

    @Test void takesShortPathAcrossYawSeam() {
        assertEquals(181, new AimMath(-179, 0).stepFrom(179, 0, 4).yaw(), 1e-9);
        assertEquals(-181, new AimMath(179, 0).stepFrom(-179, 0, 4).yaw(), 1e-9);
    }

    @Test void diagonalTurnSharesSpeedLimit() {
        assertEquals(new AimMath(3, 4), new AimMath(6, 8).stepFrom(0, 0, 5));
    }

    @Test void doesNotOvershootOrDrift() {
        var target = new AimMath(8, 4);
        assertEquals(target, target.stepFrom(7, 5, 6));
        assertEquals(target, target.stepFrom(8, 4, 6));
    }

    @Test void fieldOfViewIsFullWidth() {
        double cutoff = AimMath.minimumDot(60);
        assertTrue(Math.cos(Math.toRadians(29)) > cutoff);
        assertTrue(Math.cos(Math.toRadians(31)) < cutoff);
    }
}
