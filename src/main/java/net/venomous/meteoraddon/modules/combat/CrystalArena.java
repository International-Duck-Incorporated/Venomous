package net.venomous.meteoraddon.modules.combat;

import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.UUID;
import java.util.function.BooleanSupplier;

// The entire sample, including the final safety check, runs on the private world's server thread.
final class CrystalArena {
    record Result(CrystalPreview preview, boolean attempted) {}

    private record Choice(CrystalPreview preview, BlockHitResult hit, EndCrystal crystal) {}

    static boolean privateWorld(boolean published, int playerCount) {
        return !published && playerCount == 1;
    }

    static Result sample(IntegratedServer server, UUID id, ResourceKey<Level> dimension, CrystalPreview.Limits limits,
                         CrystalPreview.Site confirmed, BooleanSupplier stillHeld) {
        if (!privateWorld(server.isPublished(), server.getPlayerCount())) return new Result(null, false);
        var player = server.getPlayerList().getPlayer(id);
        if (player == null || player.level().dimension() != dimension || !player.isAlive() || player.isSpectator()
            || player.isSleeping() || player.isPassenger() || player.isUsingItem() || player.containerMenu != player.inventoryMenu) {
            return new Result(null, false);
        }

        var mob = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(9),
            m -> m instanceof Enemy && m.isAlive() && !m.isPermanentlyInvulnerable()
                && !player.isAlliedTo(m) && player.distanceToSqr(m) <= 81)
            .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        var hand = crystalHand(player);
        var choice = choose(player, mob, hand != null, limits);
        if (choice == null) return new Result(null, false);
        var preview = choice.preview();
        if (!preview.canAct(confirmed) || !stillHeld.getAsBoolean() || server.isPublished()) return new Result(preview, false);

        if (choice.crystal() != null) {
            player.attack(choice.crystal());
            player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), true);
        } else if (hand != null) {
            var stack = player.getItemInHand(hand);
            var swing = stack.getInteractAnimation();
            var result = player.gameMode.useItemOn(player, player.level(), stack, hand, choice.hit());
            if (result.consumesAction()) player.swing(hand, swing, true);
        }
        return new Result(preview, true);
    }

    private static InteractionHand crystalHand(ServerPlayer player) {
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            if (stack.is(Items.END_CRYSTAL) && !player.getCooldowns().isOnCooldown(stack)) return hand;
        }
        return null;
    }

    private static Choice choose(ServerPlayer player, Mob mob, boolean held, CrystalPreview.Limits limits) {
        var level = player.level();
        Choice best = null;
        for (var crystal : level.getEntitiesOfClass(EndCrystal.class, player.getBoundingBox().inflate(5))) {
            if (!crystal.isAlive() || crystal.isInvulnerable() || !player.hasLineOfSight(crystal)
                || !player.isWithinAttackRange(player.getMainHandItem(), crystal.getBoundingBox(), 0)) continue;
            var site = new CrystalPreview.Site(crystal.blockPosition().below(), crystal.getId(), mob == null ? 0 : mob.getId());
            var preview = preview(player, mob, site, crystal.position(), held, limits);
            if (best == null || preview.preferredTo(best.preview())) best = new Choice(preview, null, crystal);
        }
        // Never stack another crystal while a reachable one still needs attention.
        if (best != null) return best;

        int sampled = 0;
        var origin = player.blockPosition();
        for (var pos : BlockPos.betweenClosed(origin.offset(-4, -2, -4), origin.offset(4, 2, 4))) {
            var state = level.getBlockState(pos);
            if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) continue;
            if (!player.isWithinBlockInteractionRange(pos, 0) || !level.mayInteract(player, pos)
                || !level.getWorldBorder().isWithinBounds(pos)) continue;
            var above = pos.above();
            if (!level.isEmptyBlock(above) || !level.getEntities(null, new AABB(above).expandTowards(0, 1, 0)).isEmpty()) continue;
            var center = Vec3.atBottomCenterOf(above);
            var box = EntityTypes.END_CRYSTAL.getDimensions().makeBoundingBox(center);
            if (!player.isWithinAttackRange(player.getMainHandItem(), box, 0)) continue;
            var hit = level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(pos),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos) || hit.isInside()) continue;
            var site = new CrystalPreview.Site(pos.immutable(), 0, mob == null ? 0 : mob.getId());
            var preview = preview(player, mob, site, center, held, limits);
            if (best == null || preview.preferredTo(best.preview())) best = new Choice(preview, hit, null);
            if (++sampled == 8) break; // Bound exposure raycasts on large obsidian floors.
        }
        return best;
    }

    private static CrystalPreview preview(ServerPlayer player, Mob mob, CrystalPreview.Site site, Vec3 center,
                                          boolean held, CrystalPreview.Limits limits) {
        var blast = new CrystalBlast(player, center);
        return CrystalPreview.evaluate(site, mob == null ? "" : mob.getType().getDescription().getString(),
            mob == null ? 0 : blast.estimate(mob), blast.estimate(player),
            player.getHealth() + player.getAbsorptionAmount(), held, limits);
    }
}
