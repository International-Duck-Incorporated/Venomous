package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EdgeCrouchTest {
    private final EdgeCrouch edge = new EdgeCrouch();
    private final Input back = new Input(false, true, false, false, false, false, false);

    private static AABB player(double x, double z) {
        return new AABB(x - .3, 64, z - .3, x + .3, 65.8, z + .3);
    }

    @Test void tenSuccessiveBlocksCrouchBeforeCrossingAndReleaseOnSupport() {
        for (int i = -5; i < 5; i++) {
            var floor = new AABB(-8, 63, 0, i + 1, 64, 1);
            assertFalse(EdgeCrouch.nearGap(player(i + .5, .5), floor::intersects));
            for (double offset : new double[] { .7, .9, 1.05, 1.25 }) {
                boolean gap = EdgeCrouch.nearGap(player(i + offset, .5), floor::intersects);
                assertTrue(gap);
                assertTrue(edge.apply(back, gap, 2).shift());
            }
            var extended = new AABB(-8, 63, 0, i + 2, 64, 1);
            assertFalse(EdgeCrouch.nearGap(player(i + 1.5, .5), extended::intersects));
            assertTrue(edge.apply(back, false, 2).shift());
            assertTrue(edge.apply(back, false, 2).shift());
            assertSame(back, edge.apply(back, false, 2));
        }
    }

    @Test void missingCornerIsEnough() {
        assertTrue(EdgeCrouch.nearGap(player(1, 1), box -> box.minX < 1 || box.minZ < 1));
    }

    @Test void failedPlacementNeverReleasesAtEdge() {
        for (int i = 0; i < 100; i++) assertTrue(edge.apply(back, true, 0).shift());
        assertSame(back, edge.apply(back, false, 0));
    }

    @Test void preservesManualShiftOnRelease() {
        var held = new Input(false, true, true, false, false, true, false);
        assertSame(held, edge.apply(held, true, 1));
        assertSame(held, edge.apply(held, false, 1));
        assertSame(held, edge.apply(held, false, 1));
    }

    @Test void resetClearsDelayAndPreservesDirection() {
        assertEquals(new Input(false, true, false, false, false, true, false), edge.apply(back, true, 5));
        edge.reset();
        assertSame(back, edge.apply(back, false, 5));
    }
}
