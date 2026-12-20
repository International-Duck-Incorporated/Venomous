package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.utils.entity.DamageUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Client-side crystal exposure estimate for both single-player and remote worlds.
final class CrystalBlast {
    private static final double REACH_SQR = 12 * 12;
    private final Vec3 center;

    CrystalBlast(Vec3 center) {
        this.center = center;
    }

    float estimate(LivingEntity entity) {
        if (entity.distanceToSqr(center) > REACH_SQR) return 0;
        return DamageUtils.crystalDamage(entity, center);
    }
}
