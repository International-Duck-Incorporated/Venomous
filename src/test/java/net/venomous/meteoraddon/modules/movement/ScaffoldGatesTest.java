package net.venomous.meteoraddon.modules.movement;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScaffoldGatesTest {
    @Test void exclusionsOverrideExplicitSelection() {
        assertFalse(ScaffoldGates.blockAllowed("stone", List.of("stone"), List.of("stone")));
    }

    @Test void exclusionsWorkWithAnEmptyAllowList() {
        assertFalse(ScaffoldGates.blockAllowed("gold", List.of(), List.of("gold")));
        assertTrue(ScaffoldGates.blockAllowed("stone", List.of(), List.of("gold")));
    }

    @Test void existingAllowListStillRestrictsMaterials() {
        assertFalse(ScaffoldGates.blockAllowed("dirt", List.of("stone"), List.of()));
        assertTrue(ScaffoldGates.blockAllowed("stone", List.of("stone"), List.of()));
    }

    @Test void pitchThresholdIncludesBoundaryAndZeroDisables() {
        assertTrue(ScaffoldGates.pitchAllows(-90, 0));
        assertFalse(ScaffoldGates.pitchAllows(69.99f, 70));
        assertTrue(ScaffoldGates.pitchAllows(70, 70));
    }
}
