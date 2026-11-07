package net.venomous.utils;

/**
 * Pure movement math.
 *
 * <p>Deliberately free of any Minecraft types so the logic can be unit tested on a plain JVM.
 * All angles are in Minecraft yaw degrees (0 = +Z, 90 = -X).</p>
 */
public final class MovementMath {
    private MovementMath() {
    }

    /**
    * Vanilla-accurate horizontal velocity for the given input.
    *
    * <p>Unlike the old ad-hoc angle juggling, this uses the same normalised
    * forward/strafe rotation the vanilla client uses, so diagonal movement is not
    * faster than straight movement — a very common reason anticheats flag
    * "Speed (Prediction)".</p>
    *
    * @param yaw    player yaw in degrees
    * @param fwd    forward input, -1..1
    * @param str    strafe input, -1..1 (positive = left, matching vanilla key presses)
    * @param speed  desired horizontal speed in blocks/tick
    * @return {velocityX, velocityZ}; {0,0} when there is no input
    */
    public static double[] velocity(double yaw, double fwd, double str, double speed) {
        double length = Math.sqrt(fwd * fwd + str * str);
        if (length < 1.0E-6 || speed <= 0.0) {
            return new double[] {0.0, 0.0};
        }

        // Normalise so diagonals are not sqrt(2) faster than cardinals.
        fwd /= length;
        str /= length;

        double rad = Math.toRadians(yaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        double x = (str * cos - fwd * sin) * speed;
        double z = (fwd * cos + str * sin) * speed;
        return new double[] {x, z};
    }
}
