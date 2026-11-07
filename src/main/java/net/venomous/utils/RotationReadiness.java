package net.venomous.utils;

// whether the rotation the server has already received is close enough to fire a deferred action.
// split out of PreRotate so it runs without a game.
// the yaw only counts when yawMatters: a caller whose yaw is the camera's own moves with the
// mouse, and waiting for it measures the mouse. the yaw comparison wraps the circle (359 to 1 is
// 2 degrees); pitch is clamped to -90..90 by the game so a plain difference is already the shortest
public final class RotationReadiness {
    private RotationReadiness() {
    }

    public static boolean isReady(double serverYaw, double serverPitch,
                                  float targetYaw, float targetPitch,
                                  boolean yawMatters, float toleranceDegrees) {
        if (yawMatters && Math.abs(wrapDegrees((float) (serverYaw - targetYaw))) > toleranceDegrees) {
            return false;
        }

        return Math.abs((float) serverPitch - targetPitch) <= toleranceDegrees;
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360.0F;
        if (wrapped >= 180.0F) {
            wrapped -= 360.0F;
        }
        if (wrapped < -180.0F) {
            wrapped += 360.0F;
        }
        return wrapped;
    }
}
