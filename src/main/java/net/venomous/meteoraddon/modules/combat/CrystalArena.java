package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.player.SwingMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

// Works from the local client world so the same sample runs in single-player and on remote servers.
final class CrystalArena {
    private CrystalArena() {}

    record Choice(CrystalPreview preview, BlockHitResult hit, EndCrystal crystal, InteractionHand hand) {}

    static Choice choose(LocalPlayer player, CrystalPreview.Limits limits) {
        var target = target(player);
        var hand = crystalHand(player);
        boolean hasCrystal = hand != null;
        Choice best = null;

        for (var crystal : player.level().getEntitiesOfClass(EndCrystal.class, player.getBoundingBox().inflate(5))) {
            if (!crystal.isAlive() || crystal.isInvulnerable() || !player.hasLineOfSight(crystal)
                || !player.isWithinAttackRange(player.getMainHandItem(), crystal.getBoundingBox(), 0)) continue;
            var site = new CrystalPreview.Site(crystal.blockPosition().below(), crystal.getId(), id(target));
            var preview = preview(player, target, site, crystal.position(), hasCrystal, limits);
            if (best == null || preview.preferredTo(best.preview())) best = new Choice(preview, null, crystal, null);
        }
        // Never stack another crystal while a reachable one still needs attention.
        if (best != null) return best;

        int sampled = 0;
        var origin = player.blockPosition();
        for (var pos : BlockPos.betweenClosed(origin.offset(-4, -2, -4), origin.offset(4, 2, 4))) {
            var state = player.level().getBlockState(pos);
            if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) continue;
            if (!player.isWithinBlockInteractionRange(pos, 0) || !player.level().mayInteract(player, pos)
                || !player.level().getWorldBorder().isWithinBounds(pos)) continue;
            var above = pos.above();
            if (!player.level().isEmptyBlock(above) || !player.level().getEntities(null, new AABB(above).expandTowards(0, 1, 0)).isEmpty()) continue;
            var center = Vec3.atBottomCenterOf(above);
            var box = EntityTypes.END_CRYSTAL.getDimensions().makeBoundingBox(center);
            if (!player.isWithinAttackRange(player.getMainHandItem(), box, 0)) continue;
            var hit = player.level().clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(pos),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos) || hit.isInside()) continue;
            var site = new CrystalPreview.Site(pos.immutable(), 0, id(target));
            var preview = preview(player, target, site, center, hasCrystal, limits);
            if (best == null || preview.preferredTo(best.preview())) best = new Choice(preview, hit, null, hand);
            if (++sampled == 8) break; // Bound exposure raycasts on large obsidian floors.
        }
        return best;
    }

    static boolean act(LocalPlayer player, Choice choice) {
        if (choice.crystal() != null) {
            var crystal = choice.crystal();
            if (!crystal.isAlive() || !player.hasLineOfSight(crystal)
                || !player.isWithinAttackRange(player.getMainHandItem(), crystal.getBoundingBox(), 0)) return false;
            player.connection.send(new ServerboundAttackPacket(crystal.getId()));
            SwingMode.Both.attackSwing(InteractionHand.MAIN_HAND);
            return true;
        }
        if (choice.hit() == null || choice.hand() == null) return false;
        var stack = player.getItemInHand(choice.hand());
        if (!stack.is(Items.END_CRYSTAL) || player.getCooldowns().isOnCooldown(stack)) return false;
        if (!MeteorClient.mc.gameMode.useItemOn(player, choice.hand(), choice.hit()).consumesAction()) return false;
        SwingMode.Both.interactSwing(choice.hand());
        return true;
    }

    private static LivingEntity target(LocalPlayer player) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(9),
                entity -> validTarget(player, entity))
            .stream()
            .min(Comparator.comparingDouble(player::distanceToSqr))
            .orElse(null);
    }

    private static boolean validTarget(LocalPlayer player, LivingEntity target) {
        if (target == player || !target.isAlive() || target.isRemoved() || target.isSpectator()
            || target.isInvisible() || target.isSleeping() || player.isAlliedTo(target)) return false;
        if (target instanceof Player) return CombatTargets.valid(player, target, true);
        return target instanceof Mob mob && mob instanceof Enemy && !mob.isPermanentlyInvulnerable();
    }

    private static InteractionHand crystalHand(LocalPlayer player) {
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            if (stack.is(Items.END_CRYSTAL) && !player.getCooldowns().isOnCooldown(stack)) return hand;
        }
        return null;
    }

    private static int id(LivingEntity target) {
        return target == null ? 0 : target.getId();
    }

    private static CrystalPreview preview(LocalPlayer player, LivingEntity target, CrystalPreview.Site site, Vec3 center,
                                          boolean hasCrystal, CrystalPreview.Limits limits) {
        var blast = new CrystalBlast(center);
        return CrystalPreview.evaluate(site, target == null ? "" : target.getName().getString(),
            target == null ? 0 : blast.estimate(target), blast.estimate(player),
            player.getHealth() + player.getAbsorptionAmount(), hasCrystal, limits);
    }
}
