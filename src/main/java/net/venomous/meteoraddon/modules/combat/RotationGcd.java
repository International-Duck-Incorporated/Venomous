package net.venomous.meteoraddon.modules.combat;

// rotation deltas a real mouse cannot produce. a mouse reports integer counts and the client turns
// them into degrees through the sensitivity curve, so every genuine delta is a multiple of the
// sensitivity gcd. writing rotation directly (setYRot(current + 7.0F)) gives a step no hand can.
// formula: f = sensitivity * 0.6 + 0.2, gcd = f^3 * 1.2
final class RotationGcd {
    private RotationGcd() {
    }

    // the grid step for a sensitivity, in degrees. sensitivity 0 is legal (the slider goes there)
    // and still gives a real grid of 0.0096 degrees. returns 0 when the sensitivity is unusable
    public static double factor(double sensitivity) {
        if (!Double.isFinite(sensitivity) || sensitivity < 0.0) {
            return 0.0;
        }

        double f = sensitivity * 0.6 + 0.2;
        return f * f * f * 1.2;
    }

    // snaps an absolute angle onto the grid, for direct camera writes: consecutive quantized
    // angles step by whole grid units, which is what the checks see on the wire
    public static float quantize(double sensitivity, float angle) {
        double gcd = factor(sensitivity);

        if (gcd <= 0.0001) {
            return angle;
        }

        return (float)(Math.round(angle / gcd) * gcd);
    }
}
