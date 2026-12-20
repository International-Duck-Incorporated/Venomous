package net.venomous.meteoraddon.modules.movement;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AssertDominanceTest {
    @Test void tangentAtRequestedRadius() {
        var velocity = OrbitMath.velocity(new Vec3(2, 0, 0), 2, .15);
        assertEquals(0, velocity.x, 1e-9);
        assertEquals(.15, velocity.z, 1e-9);
    }

    @Test void correctsRadialAndVerticalErrorWithoutExceedingBounds() {
        var far = OrbitMath.velocity(new Vec3(0, 8, 10), 2, .1);
        assertEquals(-.5, far.z);
        assertEquals(-.3, far.y);
        assertTrue(OrbitMath.velocity(new Vec3(0, -2, 1), 2, .1).z > 0);
    }

    @Test void samePositionProducesFiniteMotion() {
        var velocity = OrbitMath.velocity(Vec3.ZERO, .5, .1);
        assertEquals(.2, velocity.x, 1e-9);
        assertEquals(.1, velocity.z, 1e-9);
    }

    @Test void smallRadiusDoesNotCreateAnInvalidRandomInterval() {
        var random = new Random(7);
        assertEquals(.5, OrbitMath.randomDistance(random, .5));
        assertEquals(.75, OrbitMath.randomDistance(random, .75));
        for (int i = 0; i < 100; i++) {
            double d = OrbitMath.randomDistance(random, 2);
            assertTrue(d >= .75 && d < 2);
        }
    }
}
