package net.venomous.utils;

// angle math for aiming at a point in the world. minecraft's own conventions, yaw 0 faces +Z and
// grows towards -X, looking down is positive pitch. pitch delegates to ScaffoldAim.pitchToPoint
// so every module that aims agrees on what an angle means
public final class AimMath {
    private AimMath() {
    }

    // dx and dz are offsets from the eye, not absolute positions
    public static float yawTo(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    public static float pitchTo(double eyeX, double eyeY, double eyeZ,
                                double pointX, double pointY, double pointZ) {
        return ScaffoldAim.pitchToPoint(eyeX, eyeY, eyeZ, pointX, pointY, pointZ);
    }

    // fov is the whole cone. half of it is the tolerance either side, wrapped at 180 so a target
    // one degree past due north counts as one degree from a camera facing south
    public static boolean withinFov(float cameraYaw, float targetYaw, double fovDegrees) {
        if (fovDegrees >= 360.0D) {
            return true;
        }

        return Math.abs(wrapDegrees(targetYaw - cameraYaw)) <= fovDegrees / 2.0D;
    }

    // wraps into [-180, 180)
    public static double wrapDegrees(double angle) {
        angle %= 360.0D;
        if (angle >= 180.0D) angle -= 360.0D;
        if (angle < -180.0D) angle += 360.0D;
        return angle;
    }
}
