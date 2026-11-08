package net.venomous.utils;

// rotation deltas a real mouse cannot produce. a mouse reports integer counts and the client turns
// them into degrees through the sensitivity curve, so every genuine delta is a multiple of the
// sensitivity gcd. writing rotation directly (setYRot(current + 7.0F)) gives a step no hand can.
// formula: f = sensitivity * 0.6 + 0.2, gcd = f^3 * 1.2
public final class RotationGcd {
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

    // snaps onto the grid measured from what the server already holds: checks validate the step
    // between consecutive rotations, not the absolute angle, and the server's rotation is rarely a
    // grid multiple itself.
    // a real step that rounds to zero becomes one whole grid step in that direction - the smallest
    // move a mouse can make, and a rotation that repeats exactly is its own fingerprint (grim
    // AimDuplicateLook). a genuinely zero step stays zero
    // snaps an absolute angle onto the grid, for direct camera writes: consecutive quantized
    // angles step by whole grid units, which is what the checks see on the wire
    public static float quantize(double sensitivity, float angle) {
        double gcd = factor(sensitivity);

        if (gcd <= 0.0001) {
            return angle;
        }

        return (float)(Math.round(angle / gcd) * gcd);
    }

    public static float quantizeFrom(double sensitivity, float anchor, float target) {
        double gcd = factor(sensitivity);

        if (gcd <= 0.0001) {
            return target;
        }

        float delta = target - anchor;
        float snapped = (float)(Math.round(delta / gcd) * gcd);

        if (snapped == 0.0F && delta != 0.0F) {
            snapped = delta > 0.0F ? (float) gcd : (float) -gcd;
        }

        return anchor + snapped;
    }
}
