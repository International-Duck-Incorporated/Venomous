package net.venomous.meteoraddon.modules.movement;

import net.minecraft.core.BlockPos;

final class BridgeRetry {
    private BlockPos pending;
    private int attempts;
    private int retryAt;
    private int nextPlacement;

    void attempted(BlockPos pos, int tick, int delay, int retry) {
        attempts = pos.equals(pending) ? Math.min(attempts + 1, 4) : 1;
        pending = pos;
        nextPlacement = tick + delay + 1;
        retryAt = tick + Math.min(20, retry * attempts);
    }

    boolean ready(BlockPos pos, int tick) {
        return tick >= nextPlacement && (!pos.equals(pending) || tick >= retryAt);
    }

    BlockPos pending() {
        return pending;
    }

    void resolved() {
        pending = null;
        attempts = 0;
    }

    void reset() {
        resolved();
        nextPlacement = 0;
    }
}
