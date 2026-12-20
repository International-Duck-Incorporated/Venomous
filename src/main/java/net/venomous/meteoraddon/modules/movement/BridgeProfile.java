package net.venomous.meteoraddon.modules.movement;

enum BridgeProfile {
    Careful(.65f, 8), Balanced(1, 15), Fast(1, 30), Custom(1, 15);

    private final float speed;
    private final float pitch;

    BridgeProfile(float speed, float pitch) {
        this.speed = speed;
        this.pitch = pitch;
    }

    float speed(int percent) {
        return this == Custom ? percent / 100f : speed;
    }

    float pitch(int degrees) {
        return this == Custom ? degrees : pitch;
    }
}
