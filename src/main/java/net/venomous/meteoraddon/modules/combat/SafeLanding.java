package net.venomous.meteoraddon.modules.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// where to nudge the player after the smash so the landing doesn't cost health: tries 8 offsets
// around the base position and rejects hazards, entities and cells without collision support
final class SafeLanding {
    private SafeLanding() {
    }

    // returns base when nothing safe is found
    public static Vec3 applySafeOffset(Vec3 base, double horizOffset, double vertOffset,
            Player player, Level level) {
        Vec3[] offsets = new Vec3[] {
            base.add(horizOffset, vertOffset, 0.0),
            base.add(-horizOffset, vertOffset, 0.0),
            base.add(0.0, vertOffset, horizOffset),
            base.add(0.0, vertOffset, -horizOffset),
            base.add(horizOffset, vertOffset, horizOffset),
            base.add(-horizOffset, vertOffset, -horizOffset),
            base.add(-horizOffset, vertOffset, horizOffset),
            base.add(horizOffset, vertOffset, -horizOffset)
        };

        for (Vec3 pos : offsets) {
            if (!isUnsafe(pos, player, level)) {
                return pos;
            }
        }

        Vec3 noHoriz = base.add(0.0, vertOffset, 0.0);
        return !isUnsafe(noHoriz, player, level) ? noHoriz : base;
    }

    private static boolean isUnsafe(Vec3 pos, Player player, Level level) {
        double clamped = Mth.clamp(pos.y, level.getMinY(), level.getMaxY() - 1);
        if (clamped != pos.y) return true;

        BlockPos floored = BlockPos.containing(pos);
        if (!level.hasChunk(floored.getX() >> 4, floored.getZ() >> 4)) return true;

        AABB box = player.getBoundingBox().move(pos.subtract(player.position()));
        MutableBlockPos mutablePos = new MutableBlockPos();

        // 3x3x3 hazard scan around the landing cell
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    mutablePos.set(floored.getX() + x, floored.getY() + y, floored.getZ() + z);
                    BlockState state = level.getBlockState(mutablePos);
                    if (state.is(Blocks.LAVA)
                        || state.is(Blocks.FIRE)
                        || state.is(Blocks.SOUL_FIRE)
                        || state.is(Blocks.MAGMA_BLOCK)
                        || state.is(Blocks.CAMPFIRE)
                        || state.is(Blocks.SWEET_BERRY_BUSH)
                        || state.is(Blocks.POWDER_SNOW)) {
                        return true;
                    }
                }
            }
        }

        for (Entity e : level.getEntities(player, box, ex -> true)) {
            if (e.isPickable()) return true;
        }

        return !level.noCollision(player, box);
    }
}
