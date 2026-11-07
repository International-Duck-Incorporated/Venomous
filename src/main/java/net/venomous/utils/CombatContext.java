package net.venomous.utils;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// shared target selection for the combat modules; killaura, aimbot and triggerbot will reuse it.
// ties go to the first seen: strict < comparison, same order as the original hand-written loops
public final class CombatContext {
    private CombatContext() {
    }

    // lower ordinal = higher priority
    public enum TargetPriority {
        NEAREST,
        LOWEST_HEALTH
    }

    public static <T extends Entity> Optional<T> findBestEntity(Iterable<Entity> entities,
            Player player, double range, Predicate<? super T> filter, TargetPriority priority) {
        T best = null;
        double bestScore = Double.MAX_VALUE;

        if (player == null) return Optional.empty();

        for (Entity e : entities) {
            @SuppressWarnings("unchecked")
            T cast = (T) e;
            if (!filter.test(cast)) continue;

            double distSq = cast.distanceToSqr(player);
            if (distSq > range * range) continue;

            double score = switch (priority) {
                case NEAREST -> distSq;
                case LOWEST_HEALTH -> {
                    if (cast instanceof LivingEntity le) {
                        yield le.getHealth() / le.getMaxHealth();
                    }
                    yield distSq;
                }
            };

            if (best == null || score < bestScore) {
                best = cast;
                bestScore = score;
            }
        }

        return Optional.ofNullable(best);
    }
}
