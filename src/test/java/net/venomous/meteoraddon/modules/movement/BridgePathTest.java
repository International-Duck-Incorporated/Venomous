package net.venomous.meteoraddon.modules.movement;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BridgePathTest {
    private final BridgePath origin = new BridgePath(0, 0);

    @Test void stationaryOnlyChecksFeet() {
        assertEquals(List.of(origin), BridgePath.cells(.5, .5, 0, 0, 0, 1));
    }

    @Test void walkingBackwardsAtNegativeCoordinates() {
        assertEquals(List.of(new BridgePath(-1, -1), new BridgePath(-1, -2)),
            BridgePath.cells(-.5, -.8, 0, -1, 0, .8));
    }

    @Test void sneakingUsesDirectionRegardlessOfInputMagnitude() {
        assertEquals(List.of(origin, new BridgePath(-1, 0)), BridgePath.cells(.3, .5, 0, .1, 90, .8));
    }

    @Test void strafeLeftFacesPositiveXAtYawZero() {
        assertEquals(List.of(origin, new BridgePath(1, 0)), BridgePath.cells(.5, .5, 1, 0, 0, .8));
    }

    @Test void diagonalPlacesSupportInCrossingOrder() {
        var end = new BridgePath(1, 1);
        assertEquals(List.of(origin, new BridgePath(0, 1), end), BridgePath.cells(.5, .8, 1, 1, 0, 1));
        assertEquals(List.of(origin, new BridgePath(1, 0), end), BridgePath.cells(.8, .5, 1, 1, 0, 1));
    }

    @Test void zeroLookAheadStaysUnderfoot() {
        assertEquals(List.of(origin), BridgePath.cells(.9, .9, 1, 1, 0, 0));
    }
}
