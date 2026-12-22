package net.venomous.meteoraddon.modules.automation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.automation.PlacementLook.Angles;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlacementLookTest {
    @Test void turnAcceleratesBrakesAndSettlesWithoutOvershooting() {
        var current = new Angles(0, 0);
        var goal = new Angles(135, 60);
        double speed = 0, peak = 0;
        for (int i = 0; i < 30 && current.distance(goal) > .001; i++) {
            var next = current.step(goal, speed, 20);
            double step = current.distance(next);
            assertTrue(step <= Math.min(20, speed + 6) + .001);
            assertTrue(next.distance(goal) < current.distance(goal));
            assertTrue(next.yaw() <= goal.yaw() && next.pitch() <= goal.pitch());
            peak = Math.max(peak, step);
            current = next;
            speed = step;
        }
        assertEquals(0, current.distance(goal), .001);
        assertTrue(peak > 15 && speed < 2);
    }

    @Test void wrapsAcrossNorthAndKeepsYawWhenLookingStraightDown() {
        var current = new Angles(179, 0);
        assertTrue(current.step(new Angles(-179, 0), 0, 20).yaw() > 179);
        assertEquals(new Angles(123, 90), PlacementLook.toward(new Vec3(0, -4, 0), 123));
    }

    @Test void slowerSettingCapsTheWholeTurnEvenWhenChangedMidFlight() {
        var from = new Angles(-40, 20);
        var goal = new Angles(85, -70);
        for (int cap : new int[]{1, 4, 12, 36, 60})
            assertEquals(cap, from.distance(from.step(goal, 60, cap)), .001);
    }

    @Test void wrongFaceOcclusionAndMissBlockPlacement() {
        var pos = new BlockPos(2, 1, 0);
        var eye = Vec3.atCenterOf(pos);
        var desired = new BlockHitResult(eye, Direction.UP, pos, false);
        assertTrue(PlacementLook.matches(desired, desired));
        assertFalse(PlacementLook.matches(desired, new BlockHitResult(eye, Direction.DOWN, pos, false)));
        assertFalse(PlacementLook.matches(desired, new BlockHitResult(eye, Direction.UP, pos.west(), false)));
        assertFalse(PlacementLook.matches(desired, new BlockHitResult(eye, Direction.UP, pos, true)));
        assertFalse(PlacementLook.matches(desired, BlockHitResult.miss(eye, Direction.UP, pos)));
        assertFalse(PlacementLook.matches(desired, null));
    }
}
