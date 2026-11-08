package net.venomous.utils;

// where a moving entity lands if it keeps doing what it is doing now. vanilla per-tick constants,
// velocity carries with drag, gravity bends it, ground friction flattens it. this is a projection
// of the last seen velocity, not a simulation of the target's brain
public final class EntityPredict {
    public static final double GRAVITY = 0.08;
    public static final double VERTICAL_DRAG = 0.98;
    public static final double AIR_DRAG = 0.91;

    // slipperiness 0.6 through the 0.91
    public static final double GROUND_FRICTION = 0.546;

    private EntityPredict() {
    }

    public static double[] predict(double x, double y, double z,
                                   double vx, double vy, double vz,
                                   boolean onGround, int ticks) {
        for (int i = 0; i < ticks; i++) {
            x += vx;
            z += vz;

            if (onGround) {
                vy = 0.0;
                vx *= GROUND_FRICTION;
                vz *= GROUND_FRICTION;
            } else {
                y += vy;
                vy = (vy - GRAVITY) * VERTICAL_DRAG;
                vx *= AIR_DRAG;
                vz *= AIR_DRAG;
            }
        }

        return new double[] {x, y, z};
    }
}
