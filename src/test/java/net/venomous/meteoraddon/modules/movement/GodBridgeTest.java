package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GodBridgeTest {
    @Test void standingModeKeepsLedgeProtectionWithoutAutoCrouch() {
        assertTrue(BridgeMode.GodBridge.guardLedge(false));
        assertFalse(BridgeMode.Standard.guardLedge(false));
        assertTrue(BridgeMode.Standard.guardLedge(true));
    }

    @Test void backingStraightHitsEachSide() {
        for (int yaw = 0; yaw < 360; yaw += 90) checkRun(yaw, 0);
    }

    @Test void diagonalStanceWorksWithBothStrafeKeys() {
        for (int yaw = 45; yaw < 360; yaw += 90) {
            checkRun(yaw, -1);
            checkRun(yaw, 1);
        }
    }

    private void checkRun(int yaw, int left) {
        double heading = Math.toRadians(yaw);
        int dx = (int) Math.round((left * Math.cos(heading) + Math.sin(heading)) / Math.hypot(left, 1));
        int dz = (int) Math.round((-Math.cos(heading) + left * Math.sin(heading)) / Math.hypot(left, 1));
        float angle = BridgeMode.approachPitch(1.62, yaw, left, -1);
        var ray = Vec3.directionFromRotation(angle, yaw).scale(4);
        for (int i = 0; i < 12; i++) {
            var support = new BlockPos(dx * i, 63, dz * i);
            var expected = support.offset(dx, 0, dz);
            double distance = .7 + (i % 3) * .045;
            var eye = Vec3.atCenterOf(support).add(dx * distance, 2.12, dz * distance);
            var hit = AABB.clip(List.of(new AABB(0, 0, 0, 1, 1, 1)), eye, eye.add(ray), support);
            assertNotNull(hit);
            assertNotEquals(Direction.UP, hit.getDirection());
            var face = new BridgeFace(hit.getBlockPos(), hit.getDirection());
            var path = BridgePath.cells(eye.x, eye.z, left, -1, yaw, .8);
            assertEquals(expected, face.placement(hit, eye, path, 63));
        }
    }

    @Test void manualPitchTakesPrecedenceUntilReset() {
        var pitch = new BridgePitch();
        assertEquals(15f, pitch.toward(0, 80));
        assertEquals(12f, pitch.toward(12, 80));
        pitch.reset();
        assertEquals(27f, pitch.toward(12, 80));
    }
}
