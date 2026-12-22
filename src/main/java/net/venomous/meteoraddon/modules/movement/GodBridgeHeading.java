package net.venomous.meteoraddon.modules.movement;

import net.minecraft.world.entity.player.Input;

final class GodBridgeHeading {
    record Frame(Input keys, float yaw) {}

    private boolean aligned;
    private boolean manual;
    private float original;
    private float diagonal;
    private float expected;
    private boolean left;

    boolean turning() { return aligned && expected != diagonal; }

    Frame apply(Input input, float yaw, double x, double z, boolean grounded, float maxTurn) {
        if (!input.backward() || input.forward()) return new Frame(input, release(yaw));
        if (input.left() || input.right() || input.shift() || (aligned && yaw != expected)) {
            manual = true;
            aligned = false;
        }
        if (manual) return new Frame(input, yaw);

        if (!aligned) {
            if (!grounded) return new Frame(input, yaw);
            original = yaw;
            float axis = Math.round(yaw / 90f) * 90f;
            // Keep the ray pointed into the supporting block when starting near a side edge.
            double angle = Math.toRadians(axis);
            double offset = (x - Math.floor(x) - .5) * Math.cos(angle)
                + (z - Math.floor(z) - .5) * Math.sin(angle);
            left = Math.abs(offset) > .12 ? offset < 0 : yaw < axis;
            diagonal = axis + (left ? -45 : 45);
            aligned = true;
        }

        float delta = diagonal - yaw;
        expected = Math.abs(delta) <= maxTurn ? diagonal : yaw + Math.copySign(maxTurn, delta);
        // Only add the compensating strafe once our movement will be straight.
        if (turning()) return new Frame(input, expected);
        return new Frame(new Input(false, true, left, !left, input.jump(), false, input.sprint()), expected);
    }

    float release(float yaw) {
        float restored = aligned && yaw == expected ? original : yaw;
        aligned = manual = false;
        return restored;
    }
}
