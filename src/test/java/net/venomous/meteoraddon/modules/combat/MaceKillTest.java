package net.venomous.meteoraddon.modules.combat;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaceKillTest {
    @Test void verticalLaunchHasNoDrift() {
        assertEquals(new Vec3(0, 2.5, 0), SlamTrajectory.computeLaunchVelocity(new Vec3(0, 22, 0), 1, 2.5));
    }

    @Test void horizontalCorrectionIsIndependentOfVerticalDistance() {
        var close = SlamTrajectory.computeLaunchVelocity(new Vec3(3, 1, 4), 1, 2);
        var high = SlamTrajectory.computeLaunchVelocity(new Vec3(3, 30, 4), 1, 2);
        assertEquals(close.x, high.x);
        assertEquals(close.z, high.z);
        assertEquals(.7, Math.hypot(high.x, high.z), 1e-8);
    }

    @Test void slamDescendsAndTracksTarget() {
        var velocity = SlamTrajectory.computeSlamVelocity(new Vec3(-2, -10, 4), 1, 5);
        assertEquals(-5, velocity.y);
        assertTrue(velocity.x < 0 && velocity.z > 0);
        assertEquals(1.25, Math.hypot(velocity.x, velocity.z), 1e-8);
    }

    @Test void phasesHaveBoundedTimeoutsAtLowSpeeds() {
        assertEquals(960, SlamTrajectory.getMaxLaunchTicks(22, 0));
        assertEquals(304, SlamTrajectory.getMaxSlamTicks(22, 0));
        assertEquals(20, SlamTrajectory.getMaxLaunchTicks(1, 100));
    }

    @Test void invalidSensitivityDoesNotCorruptAngles() {
        assertEquals(33f, RotationGcd.quantize(Double.NaN, 33f));
    }
}
