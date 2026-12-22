package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.entity.player.Input;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GodBridgeHeadingTest {
    private static final Input BACK = new Input(false, true, false, false, false, false, false);
    private final GodBridgeHeading heading = new GodBridgeHeading();

    @Test void backAloneBuildsStraightAlongAllFourAxes() {
        checkDirection(0, 0, -1);
        checkDirection(-34, 0, -1);
        checkDirection(73, 1, 0);
        checkDirection(179, 0, 1);
        checkDirection(-107, -1, 0);
        checkDirection(726, 0, -1);
        checkDirection(-540, 0, 1);
    }

    private void checkDirection(float yaw, int dx, int dz) {
        var frame = heading.apply(BACK, yaw, .5, .5, true, 90);
        assertTrue(GodBridgeRun.linedUp(frame.keys(), frame.yaw()));
        var path = BridgePath.cells(.5, .5, frame.keys().left() ? 1 : -1, -1, frame.yaw(), 1);
        assertEquals(new BridgePath(dx, dz), path.getLast());
        assertEquals(yaw, heading.release(frame.yaw()));
    }

    @Test void holdsTheChosenSideAcrossAirborneTicksAndReleasesImmediately() {
        var first = heading.apply(BACK, 18, .5, .5, true, 90);
        assertEquals(45, first.yaw());
        assertTrue(first.keys().right());
        assertEquals(first, heading.apply(BACK, 45, .05, -.4, false, 90));
        var stopped = heading.apply(Input.EMPTY, 45, .05, -.4, false, 90);
        assertEquals(18, stopped.yaw());
        assertSame(Input.EMPTY, stopped.keys());
        assertSame(BACK, heading.apply(BACK, 18, .05, -.4, false, 90).keys());
    }

    @Test void startsLookingInwardNearEitherEdgeIncludingNegativeCoordinates() {
        assertEquals(-45, heading.apply(BACK, 0, -2.95, .5, true, 90).yaw());
        heading.release(-45);
        assertEquals(45, heading.apply(BACK, 0, -.05, .5, true, 90).yaw());
    }

    @Test void respectsManualStrafingSneakingAndMouseOverride() {
        for (var input : new Input[] {
            new Input(false, true, true, false, false, false, false),
            new Input(false, true, false, true, false, false, false),
            new Input(false, true, false, false, false, true, false),
            new Input(true, true, false, false, false, false, false)
        }) {
            var manual = heading.apply(input, 19, .5, .5, true, 90);
            assertSame(input, manual.keys());
            assertEquals(19, manual.yaw());
            heading.release(19);
        }
        heading.apply(BACK, 0, .5, .5, true, 90);
        assertSame(BACK, heading.apply(BACK, 32, .5, .5, true, 90).keys());
        assertSame(BACK, heading.apply(BACK, 32, .5, .5, true, 90).keys());
        assertEquals(32, heading.release(32));
    }

    @Test void yawSpeedCanChangeMidTurnAndStrafeWaitsForAlignment() {
        var first = heading.apply(BACK, 0, .5, .5, true, 10);
        assertEquals(10, first.yaw());
        assertTrue(heading.turning());
        assertSame(BACK, first.keys());
        assertEquals(12, heading.apply(BACK, 10, .5, .5, true, 2).yaw());
        var last = heading.apply(BACK, 12, .5, .5, true, 40);
        assertEquals(45, last.yaw());
        assertFalse(heading.turning());
        assertTrue(last.keys().right());
        assertEquals(0, heading.release(45));
    }

    @Test void manualYawDuringAlignmentReleasesBrakeAndKeepsManualHeading() {
        heading.apply(BACK, 0, .5, .5, true, 5);
        assertEquals(-8, heading.apply(BACK, -8, .5, .5, true, 5).yaw());
        assertFalse(heading.turning());
        assertEquals(-8, heading.release(-8));
    }
}
