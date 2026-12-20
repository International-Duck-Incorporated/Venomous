package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Input;

final class GodBridgeRun {
    private BlockPos last;
    private BlockPos takeoff;
    private int deadline;
    private int count;
    private boolean first = true;

    static boolean linedUp(Input input, float yaw) {
        return input.backward() && !input.forward() && input.left() != input.right()
            && !input.shift() && Math.abs(Math.abs(yaw % 90f) - 45f) <= 1f;
    }

    void confirmed(BlockPos pos) {
        if (pos.equals(last)) return;
        if (last == null || last.getY() != pos.getY() || last.distManhattan(pos) != 1) reset();
        last = pos;
        count++;
    }

    boolean due(BlockPos floor, int interval) {
        return takeoff == null && floor.equals(last) && count >= (first ? Math.min(7, interval) : interval);
    }

    Input jump(Input input, BlockPos floor, int tick) {
        takeoff = floor;
        deadline = tick + 20;
        count = 0;
        first = false;
        return new Input(input.forward(), input.backward(), input.left(), input.right(), true, input.shift(), input.sprint());
    }

    // Only track a jump we started on the bridge. Ordinary falls must never start air placement.
    BlockPos floor(BlockPos feet, boolean grounded, int tick) {
        if (grounded) {
            takeoff = null;
            return feet.below();
        }
        if (takeoff == null || tick > deadline || feet.getY() <= takeoff.getY() || !feet.closerThan(takeoff, 6)) {
            reset();
            return null;
        }
        return feet.atY(takeoff.getY());
    }

    void reset() {
        takeoff = last = null;
        count = 0;
        first = true;
    }
}
