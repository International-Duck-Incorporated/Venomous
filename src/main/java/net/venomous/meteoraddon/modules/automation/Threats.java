package net.venomous.meteoraddon.modules.automation;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.venomous.meteoraddon.modules.combat.CombatTargets;

import java.util.Comparator;

final class Threats {
    static boolean valid(LocalPlayer self, LivingEntity target, double range) {
        return target != null && (target instanceof Enemy || target instanceof Player)
            && self.distanceToSqr(target) <= range * range && !target.isInvisible()
            && CombatTargets.valid(self, target, true) && self.hasLineOfSight(target);
    }

    static LivingEntity nearest(LocalPlayer self, double range) {
        return self.level().getEntitiesOfClass(LivingEntity.class, self.getBoundingBox().inflate(range),
            e -> valid(self, e, range)).stream().min(Comparator.comparingDouble(self::distanceToSqr)).orElse(null);
    }

    static boolean crystal(LocalPlayer self, double range) {
        return !self.level().getEntitiesOfClass(EndCrystal.class, self.getBoundingBox().inflate(range),
            e -> e.isAlive() && self.distanceToSqr(e) <= range * range).isEmpty();
    }
}
