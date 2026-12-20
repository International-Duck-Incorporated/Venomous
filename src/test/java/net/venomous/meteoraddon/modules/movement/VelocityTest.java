package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VelocityTest {
    private final Vec3 current = new Vec3(2, 1, -2);
    private final Vec3 incoming = new Vec3(4, -3, 6);

    @Test void reducePreservesExistingMovementOnZeroAxes() {
        assertEquals(new Vec3(3, 1, 2), Velocity.scale(Velocity.Mode.Reduce, current, incoming, 50, 0));
        assertEquals(incoming, Velocity.scale(Velocity.Mode.Reduce, current, incoming, 100, 100));
    }

    @Test void packetScalesAbsoluteMotion() {
        assertEquals(new Vec3(2, -3, 3), Velocity.scale(Velocity.Mode.Packet, current, incoming, 50, 100));
    }

    @Test void cancelRetainsPlayerMotionAndNullifiesAddedImpulse() {
        assertEquals(current, Velocity.scale(Velocity.Mode.Cancel, current, incoming, 100, 100));
        assertEquals(Vec3.ZERO, Velocity.scale(Velocity.Mode.Cancel, Vec3.ZERO, incoming, 100, 100));
    }
}
