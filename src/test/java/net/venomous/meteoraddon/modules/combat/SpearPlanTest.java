package net.venomous.meteoraddon.modules.combat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.inventory.VanillaItems;
import org.junit.jupiter.api.Test;

import static net.venomous.meteoraddon.modules.combat.SpearPlan.Action.*;
import static net.venomous.meteoraddon.modules.combat.SpearPlan.Mode;
import static org.junit.jupiter.api.Assertions.*;

class SpearPlanTest extends VanillaItems {
    @Test void autoPrefersAJabAndDoesNotAdvanceInsideTheDeadZone() {
        assertEquals(Wait, SpearPlan.choose(Mode.Auto, false, 1.99, 2, 4.5, 8));
        assertEquals(Jab, SpearPlan.choose(Mode.Auto, true, 3, 2, 4.5, 8));
        assertEquals(Jab, SpearPlan.choose(Mode.Auto, true, 4.7, 2, 4.5, 8));
        assertEquals(Charge, SpearPlan.choose(Mode.Auto, false, 8, 2, 4.5, 8));
        assertEquals(Wait, SpearPlan.choose(Mode.Auto, false, 8.01, 2, 4.5, 8));
    }

    @Test void explicitModesNeverSubstituteTheOtherAction() {
        assertEquals(Wait, SpearPlan.choose(Mode.Jab, false, 7, 2, 4.5, 8));
        assertEquals(Wait, SpearPlan.choose(Mode.Charge, true, 3, 2, 4.5, 8));
        assertEquals(Charge, SpearPlan.choose(Mode.Charge, false, 7, 2, 4.5, 8));
    }

    @Test void movementIsHorizontalAndStopsAtTheChosenDistance() {
        assertEquals(Vec3.ZERO, SpearPlan.advance(Vec3.ZERO, 1, 3.25));
        assertEquals(Vec3.ZERO, SpearPlan.advance(new Vec3(0, .1, 3), 1, 3.25));
        assertEquals(.25, SpearPlan.advance(new Vec3(0, -.1, 3.5), 1, 3.25).z, 1e-6);
        var step = SpearPlan.advance(new Vec3(-6, .1, 8), .8, 3.25);
        assertEquals(0, step.y);
        assertEquals(-.48, step.x, 1e-6);
        assertEquals(.64, step.z, 1e-6);
    }

    @Test void allVanillaSpearsUseTheirOwnDamageWindow() {
        for (var item : new net.minecraft.world.item.Item[]{Items.WOODEN_SPEAR, Items.STONE_SPEAR,
            Items.COPPER_SPEAR, Items.IRON_SPEAR, Items.GOLDEN_SPEAR, Items.DIAMOND_SPEAR, Items.NETHERITE_SPEAR}) {
            var stack = new ItemStack(item);
            assertTrue(stack.is(ItemTags.SPEARS));
            var weapon = stack.get(DataComponents.KINETIC_WEAPON);
            assertNotNull(weapon);
            assertNotNull(stack.get(DataComponents.PIERCING_WEAPON));
            assertFalse(SpearPlan.active(weapon, weapon.delayTicks() - 1));
            assertTrue(SpearPlan.active(weapon, weapon.delayTicks()));
            assertTrue(SpearPlan.active(weapon, weapon.computeDamageUseDuration()));
            assertFalse(SpearPlan.active(weapon, weapon.computeDamageUseDuration() + 1));
        }
        assertFalse(new ItemStack(Items.TRIDENT).is(ItemTags.SPEARS));
    }

    @Test void brakeOnlyAppliesToDecayingForwardMotion() {
        var step = new Vec3(0, 0, .85);
        assertTrue(SpearPlan.residual(new Vec3(0, -.078, .46), step));
        assertFalse(SpearPlan.residual(new Vec3(.4, 0, .46), step));
        assertFalse(SpearPlan.residual(new Vec3(0, 0, -.3), step));
        assertFalse(SpearPlan.residual(new Vec3(0, 0, 1.5), step));
    }
}
