package net.venomous.meteoraddon.modules.combat;

import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.phys.Vec3;

final class SpearPlan {
    enum Mode { Auto, Jab, Charge }
    enum Action { Wait, Jab, Charge }

    private SpearPlan() {}

    static Action choose(Mode mode, boolean inReach, double distance, double minimum, double maximum, double range) {
        if (distance < minimum || distance > range) return Action.Wait;
        if (inReach) return mode == Mode.Charge ? Action.Wait : Action.Jab;
        if (mode == Mode.Jab || distance <= maximum) return Action.Wait;
        return Action.Charge;
    }

    static boolean active(KineticWeapon weapon, int ticks) {
        return ticks >= weapon.delayTicks() && ticks <= weapon.computeDamageUseDuration();
    }

    static boolean residual(Vec3 velocity, Vec3 step) {
        var flat = velocity.multiply(1, 0, 1);
        return flat.lengthSqr() <= step.lengthSqr() && flat.normalize().dot(step.normalize()) > .9999;
    }

    static Vec3 advance(Vec3 delta, double speed, double stop) {
        var flat = delta.multiply(1, 0, 1);
        double distance = flat.length();
        if (distance <= stop) return Vec3.ZERO;
        return flat.scale(Math.min(speed, distance - stop) / distance);
    }
}
