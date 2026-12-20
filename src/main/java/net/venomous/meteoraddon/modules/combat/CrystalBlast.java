package net.venomous.meteoraddon.modules.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;

// Sample vanilla exposure without exploding anything, damaging armor or applying effects.
final class CrystalBlast {
    private static final ExplosionDamageCalculator CALCULATOR = new ExplosionDamageCalculator();
    private final ServerExplosion blast;

    CrystalBlast(ServerPlayer player, Vec3 center) {
        var source = player.damageSources().explosion(null, player);
        blast = new ServerExplosion(player.level(), null, source, CALCULATOR, center, 6, false, Explosion.BlockInteraction.KEEP);
    }

    float estimate(LivingEntity entity) {
        if (entity instanceof ServerPlayer player && player.isCreative()) return 0;
        if (entity.distanceToSqr(blast.center()) > 144) return 0;
        var source = blast.getDamageSource();
        float exposure = ServerExplosion.getSeenPercent(blast.center(), entity);
        float damage = CALCULATOR.getEntityDamageAmount(blast, entity, exposure);
        if (entity instanceof ServerPlayer && source.scalesWithDifficulty()) {
            damage = scale(damage, blast.level().getDifficulty());
        }
        damage = CombatRules.getDamageAfterAbsorb(entity, damage, source, entity.getArmorValue(),
            (float) entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        var resistance = entity.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) damage *= Math.max(0, 4 - resistance.getAmplifier()) / 5f;
        float protection = EnchantmentHelper.getDamageProtection(blast.level(), entity, source);
        return CombatRules.getDamageAfterMagicAbsorb(damage, protection);
    }

    static float scale(float damage, Difficulty difficulty) {
        return switch (difficulty) {
            case PEACEFUL -> 0;
            case EASY -> Math.min(damage, damage / 2 + 1);
            case NORMAL -> damage;
            case HARD -> damage * 1.5f;
        };
    }
}
