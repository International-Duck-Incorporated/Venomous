package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Input;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GodBridgeRunTest {
    private final GodBridgeRun run = new GodBridgeRun();
    private final Input keys = new Input(false, true, true, false, false, false, false);
    private final BlockPos start = new BlockPos(-8, -54, 2);

    @Test void onlyDiagonalAimAndSingleStrafeKeyArmTheRhythm() {
        for (int yaw : new int[]{45, -45, 135, -135, 405}) assertTrue(GodBridgeRun.linedUp(keys, yaw));
        assertFalse(GodBridgeRun.linedUp(keys, 0));
        assertFalse(GodBridgeRun.linedUp(new Input(false,true,false,false,false,false,false), 45));
        assertFalse(GodBridgeRun.linedUp(new Input(false,true,true,true,false,false,false), 45));
        assertFalse(GodBridgeRun.linedUp(new Input(false,true,true,false,false,true,false), 45));
    }

    @Test void jumpsAfterSevenThenEightDistinctBlocks() {
        for (int i = 1; i <= 7; i++) {
            run.confirmed(start.east(i));
            run.confirmed(start.east(i));
            assertEquals(i == 7, run.due(start.east(i), 8));
        }
        var input = run.jump(keys, start.east(7), 100);
        assertTrue(input.jump() && input.backward() && input.left());
        assertFalse(input.shift());
        for (int i = 8; i <= 15; i++) {
            var next = start.east(i);
            run.floor(next.above(), i >= 11, 100 + (i - 7) * 4);
            run.confirmed(next);
            assertEquals(i == 15, run.due(next, 8));
        }
    }

    @Test void tracksTheOriginalFloorOnlyDuringAShortBridgeJump() {
        assertNull(run.floor(start.above(2), false, 1));
        run.jump(keys, start, 10);
        assertEquals(start.east(), run.floor(start.east().above(2), false, 15));
        assertEquals(start.east(2), run.floor(start.east(2).above(), true, 22));
        assertNull(run.floor(start.east(2).above(), false, 23));
        run.jump(keys, start, 30);
        assertNull(run.floor(start, false, 34));
        run.jump(keys, start, 40);
        assertNull(run.floor(start.above(), false, 61));
    }

    @Test void changingHeightOrSkippingCellsRestartsTheCount() {
        for (int i = 1; i <= 6; i++) run.confirmed(start.east(i));
        assertTrue(run.due(start.east(6), 6));
        assertFalse(run.due(start.east(5), 6));
        run.confirmed(start.east(7).above());
        assertFalse(run.due(start.east(7).above(), 6));
        run.reset();
        assertFalse(run.due(start.east(6), 6));
    }
}
