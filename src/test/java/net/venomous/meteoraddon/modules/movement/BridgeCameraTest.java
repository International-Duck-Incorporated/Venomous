package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BridgeCameraTest {
    private final BridgeFace face = new BridgeFace(BlockPos.ZERO, Direction.WEST);
    private final BridgePitch.Aim aim = new BridgePitch.Aim(face, 83f);

    @Test void noTiltOnSolidGround() {
        assertEquals(12f, new BridgePitch().update(12f, null));
    }

    @Test void approachesBridgeAngleFromEitherDirection() {
        for (float start : new float[] { -90, 0, 80, 90 }) {
            var pitch = new BridgePitch();
            float angle = start;
            for (int i = 0; i < 12; i++) {
                float next = pitch.update(angle, aim);
                assertTrue(Math.abs(next - angle) <= 15);
                angle = next;
            }
            assertEquals(83f, angle);
        }
    }

    @Test void mouseOverrideLastsUntilRearmed() {
        var pitch = new BridgePitch();
        assertEquals(15f, pitch.update(0, aim));
        assertEquals(10f, pitch.update(10, aim));
        assertEquals(10f, pitch.update(10, null));
        assertEquals(10f, pitch.update(10, aim));
        pitch.reset();
        assertEquals(25f, pitch.update(10, aim));
    }

    @Test void completedPitchDoesNotPullViewBackOnEachBlock() {
        var pitch = new BridgePitch();
        assertEquals(83f, pitch.update(80, aim));
        assertEquals(40f, pitch.update(40, null));
        assertEquals(40f, pitch.update(40, aim));
    }

    @Test void nextFaceCanHaveADifferentPitch() {
        var pitch = new BridgePitch();
        assertEquals(83f, pitch.update(80, aim));
        assertEquals(83f, pitch.update(83, null));
        assertEquals(86f, pitch.update(83, new BridgePitch.Aim(face, 86f)));
    }

    @Test void bridgeNeverChangesHeading() throws Exception {
        var cameraWrites = Set.of("setYRot", "setRot", "turn", "lookAt", "setYHeadRot");
        try (var bytes = getClass().getResourceAsStream("Bridge.class")) {
            assertNotNull(bytes);
            var bridge = ClassFile.of().parse(bytes.readAllBytes());
            var writes = bridge.methods().stream()
                .flatMap(method -> method.code().stream())
                .flatMap(code -> code.elementStream())
                .filter(InvokeInstruction.class::isInstance)
                .map(InvokeInstruction.class::cast)
                .map(call -> call.name().stringValue())
                .filter(cameraWrites::contains)
                .toList();
            assertTrue(writes.isEmpty(), "Bridge changes heading through " + writes);
        }
    }
}
