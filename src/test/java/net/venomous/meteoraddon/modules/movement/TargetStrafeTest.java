package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TargetStrafeTest {
    @Test void circlesWithoutVerticalMovement() {
        var path = StrafePath.choose(new Vec3(2, 1, 0), 2, .2, 1, v -> true);
        assertEquals(new Vec3(0, 0, .2), path.step());
    }

    @Test void retreatsOrClosesWithoutExceedingSpeed() {
        assertEquals(.2, StrafePath.choose(new Vec3(1, 0, 0), 2, .2, 1, v -> true).step().x);
        assertEquals(-.2, StrafePath.choose(new Vec3(3, 0, 0), 2, .2, 1, v -> true).step().x);
    }

    @Test void reversesAtAnEdgeAndStopsIfBothDirectionsAreUnsafe() {
        var offset = new Vec3(2, 0, 0);
        var path = StrafePath.choose(offset, 2, .2, 1, v -> v.z < 0);
        assertEquals(-1, path.direction());
        assertEquals(-.2, path.step().z);
        assertEquals(Vec3.ZERO, StrafePath.choose(offset, 2, .2, 1, v -> false).step());
        assertEquals(Vec3.ZERO, StrafePath.choose(Vec3.ZERO, 2, .2, 1, v -> true).step());
    }
}
