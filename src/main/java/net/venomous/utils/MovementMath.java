package net.venomous.utils;

// pure movement math, no minecraft types. angles are minecraft yaw degrees (0 = +Z, 90 = -X)
public final class MovementMath {
    private MovementMath() {
    }

    // vanilla-accurate horizontal velocity: the same normalised forward/strafe rotation the client
    // uses, so diagonals are not sqrt(2) faster than cardinals (anticheats flag that as Speed Prediction)
    public static double[] velocity(double yaw, double fwd, double str, double speed) {
        double length = Math.sqrt(fwd * fwd + str * str);
        if (length < 1.0E-6 || speed <= 0.0) {
            return new double[] {0.0, 0.0};
        }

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
