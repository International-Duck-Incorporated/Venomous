package net.venomous.meteoraddon.modules.combat;

record AimMath(double yaw, double pitch) {
    enum Mode { Snap, Smooth }

    static final boolean DEFAULT_HOLD = false;
    static final Mode DEFAULT_MODE = Mode.Snap;

    static boolean inputAllowed(boolean requireAttack, boolean attackDown) {
        return !requireAttack || attackDown;
    }

    AimMath turnFrom(double currentYaw, double currentPitch, double speed, Mode mode) {
        if (mode == Mode.Smooth) return stepFrom(currentYaw, currentPitch, speed);
        double nearestYaw = currentYaw + Math.IEEEremainder(yaw - currentYaw, 360);
        return new AimMath(nearestYaw, pitch);
    }

    // Minecraft faces +Z at yaw zero and uses positive pitch for looking down.
    static AimMath toward(double x, double y, double z, double currentYaw) {
        double horizontal = Math.hypot(x, z);
        double yaw = horizontal == 0 ? currentYaw : Math.toDegrees(Math.atan2(-x, z));
        return new AimMath(yaw, -Math.toDegrees(Math.atan2(y, horizontal)));
    }

    static double minimumDot(double fov) {
        return Math.cos(Math.toRadians(fov / 2));
    }

    AimMath stepFrom(double currentYaw, double currentPitch, double speed) {
        double dy = Math.IEEEremainder(yaw - currentYaw, 360);
        double dp = pitch - currentPitch;
        double scale = speed / Math.max(speed, Math.hypot(dy, dp));
        return new AimMath(currentYaw + dy * scale, Math.clamp(currentPitch + dp * scale, -90, 90));
    }
}
