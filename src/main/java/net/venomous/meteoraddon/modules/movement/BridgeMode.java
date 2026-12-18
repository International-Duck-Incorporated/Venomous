package net.venomous.meteoraddon.modules.movement;

enum BridgeMode {
    Standard, GodBridge;

    boolean guardLedge(boolean autoCrouch) {
        return this == GodBridge || autoCrouch;
    }

    // Aim at mid-height on the face that will be exposed as the player
    // moves a quarter block beyond the edge. Sideways input changes that face.
    static float approachPitch(double eyeHeight, float yaw, double left, double forward) {
        double heading = Math.toRadians(yaw);
        double sin = Math.sin(heading);
        double cos = Math.cos(heading);
        double dx = left * cos - forward * sin;
        double dz = forward * cos + left * sin;
        double normal = Math.abs(dx) > Math.abs(dz) ? Math.abs(sin) : Math.abs(cos);
        return (float) Math.toDegrees(Math.atan2((eyeHeight + .5) * normal, .25));
    }
}
