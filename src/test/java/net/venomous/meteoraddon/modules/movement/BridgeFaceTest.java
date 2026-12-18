package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BridgeFaceTest {
    private final BlockPos support = new BlockPos(-1, 63, 0);
    private final BridgeFace east = new BridgeFace(support, Direction.EAST);

    @Test void cannotClickFarSideFromOnTop() {
        assertFalse(east.visibleFrom(new Vec3(-.2, 65.5, .5)));
        assertFalse(east.visibleFrom(new Vec3(0, 65.5, .5)));
        assertTrue(east.visibleFrom(new Vec3(.1, 65.5, .5)));
    }

    @Test void eachFaceRequiresEyesOnOutside() {
        for (Direction side : Direction.values()) {
            var face = new BridgeFace(support, side);
            assertFalse(face.visibleFrom(Vec3.atCenterOf(support)));
            assertTrue(face.visibleFrom(Vec3.atCenterOf(support.relative(side))));
        }
    }

    @Test void minecraftRayHitsTopBeforeEdgeAndSideAfterCrossing() {
        var cube = List.of(new AABB(0, 0, 0, 1, 1, 1));
        for (double x : new double[] { -.2, .05, .25 }) {
            var eye = new Vec3(x, 65.27, .5);
            var end = eye.add(east.center().subtract(eye).scale(1.05));
            var hit = AABB.clip(cube, eye, end, support);
            assertNotNull(hit);
            assertEquals(x < 0 ? Direction.UP : Direction.EAST, hit.getDirection());
            assertEquals(east.visibleFrom(eye), east.matches(hit));
        }
    }

    @Test void steadyViewExtendsBridgeAcrossSuccessiveEdges() {
        var cube = List.of(new AABB(0, 0, 0, 1, 1, 1));
        for (int x = -3; x <= 3; x++) {
            var block = new BlockPos(x, 63, 0);
            var eye = new Vec3(x + 1.27, 65.27, .45);
            var aim = BridgePitch.find(block.east(), eye, 90, 4, block::equals);
            assertNotNull(aim);
            var ray = Vec3.directionFromRotation(aim.pitch(), 90).scale(4);
            var hit = AABB.clip(cube, eye, eye.add(ray), block);
            assertNotNull(hit);
            var path = BridgePath.cells(eye.x, eye.z, 0, -1, 90, .8);
            var face = new BridgeFace(hit.getBlockPos(), hit.getDirection());
            assertEquals(block.east(), face.placement(hit, eye, path, 63));
        }
    }

    @Test void realRayReachesEachSideAcrossOffsetsAndEyeHeights() {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (double offset : new double[] { .04, .16, .29 }) {
                for (double height : new double[] { 1.27, 1.62 }) {
                    var face = new BridgeFace(support, side);
                    Vec3 eye = face.center().add(side.getStepX() * offset, height + .5, side.getStepZ() * offset);
                    float yaw = (float) Math.toDegrees(Math.atan2(side.getStepX(), -side.getStepZ())) + 12;
                    var aim = BridgePitch.find(support.relative(side), eye, yaw, 4, support::equals);
                    assertNotNull(aim);
                    var ray = Vec3.directionFromRotation(aim.pitch(), yaw).scale(4);
                    var hit = AABB.clip(List.of(new AABB(0, 0, 0, 1, 1, 1)), eye, eye.add(ray), support);
                    assertNotNull(hit);
                    assertTrue(face.matches(hit));
                    // Minecraft quantizes view angles, especially noticeable near vertical.
                    assertEquals(63.5, hit.getLocation().y, .02);
                }
            }
        }
    }

    @Test void noTurnWhenSupportIsBehindMissingOrTooFar() {
        Vec3 eye = new Vec3(.22, 65.27, .5);
        assertNull(BridgePitch.find(support.east(), eye, -90, 4, support::equals));
        assertNull(BridgePitch.find(support.east(), eye, 90, 4, pos -> false));
        assertNull(BridgePitch.find(support.east(), eye, 90, 1, support::equals));
    }

    @Test void offPathAndWrongHeightStayUntouched() {
        var hit = new BlockHitResult(east.center(), Direction.EAST, support, false);
        var eye = new Vec3(.25, 65.27, .5);
        assertNull(east.placement(hit, eye, List.of(new BridgePath(0, 1)), 63));
        assertNull(east.placement(hit, eye, List.of(new BridgePath(0, 0)), 64));
    }

    @Test void exactFaceOnly() {
        var hit = new BlockHitResult(east.center(), Direction.EAST, support, false);
        assertTrue(east.matches(hit));
        assertFalse(east.matches(hit.withDirection(Direction.UP)));
        assertFalse(east.matches(hit.withPosition(support.north())));
        assertFalse(east.matches(hit.hitBorder()));
    }

    @Test void rejectsMissAndInsideHits() {
        assertFalse(east.matches(BlockHitResult.miss(east.center(), Direction.EAST, support)));
        assertFalse(east.matches(new BlockHitResult(east.center(), Direction.EAST, support, true)));
    }
}
