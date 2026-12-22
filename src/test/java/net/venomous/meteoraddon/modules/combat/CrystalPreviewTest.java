package net.venomous.meteoraddon.modules.combat;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static net.venomous.meteoraddon.modules.combat.CrystalPreview.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class CrystalPreviewTest {
    private static final CrystalPreview.Site PLACE = new CrystalPreview.Site(BlockPos.ZERO, 0, 7);
    private static final CrystalPreview.Site BREAK = new CrystalPreview.Site(BlockPos.ZERO, 3, 7);
    private static final CrystalPreview.Limits LIMITS = new CrystalPreview.Limits(6, 6, 6, false);
    private static final CrystalPreview.Limits TOTEM_LIMITS = new CrystalPreview.Limits(6, 6, 6, true);

    private CrystalPreview sample(float damage, float self, float hp) {
        return CrystalPreview.evaluate(PLACE, "Husk", damage, self, hp, true, LIMITS);
    }

    @Test void lethalDamageStopsActionsWithoutOverrideEvenWithoutAReserve() {
        var loose = new CrystalPreview.Limits(1, 40, 0, false);
        for (var site : new CrystalPreview.Site[]{PLACE, BREAK}) {
            var fatal = CrystalPreview.evaluate(site, "Husk", 40, 10, 10, true, loose);
            assertEquals(LETHAL, fatal.status());
            assertFalse(fatal.canAct(fatal));
            assertTrue(fatal.status().warning());
        }
        assertEquals(0, sample(40, 44, 20).remaining());
    }

    @Test void exactHealthAndDamageLimitsAreInclusive() {
        var exact = sample(6, 6, 12);
        assertTrue(exact.canAct(exact));
        assertEquals(EXCESS, sample(6, 6.01f, 20).status());
        assertEquals(RESERVE, sample(6, 6, 11.99f).status());
        assertEquals(LOW_DAMAGE, sample(5.99f, 1, 20).status());
    }

    @Test void unavailableOrInvalidEstimatesFailClosed() {
        for (float invalid : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertEquals(UNKNOWN, sample(7, invalid, 20).status());
            assertEquals(UNKNOWN, sample(invalid, 2, 20).status());
        }
        assertEquals(UNKNOWN, sample(7, 2, Float.NaN).status());
    }

    @Test void onlyThePreviewedActionSiteAndTargetCanBeConfirmed() {
        var ready = sample(10, 2, 20);
        assertFalse(ready.canAct(null));
        for (var site : new CrystalPreview.Site[]{BREAK, new CrystalPreview.Site(BlockPos.ZERO.above(), 0, 7),
            new CrystalPreview.Site(BlockPos.ZERO, 0, 8)}) {
            assertFalse(ready.canAct(CrystalPreview.evaluate(site, "Husk", 10, 2, 20, true, LIMITS)));
        }
        assertTrue(ready.canAct(sample(11, 3, 20)));
        assertFalse(sample(10, 12, 10).canAct(ready));
    }

    @Test void placementNeedsACrystalButBreakingDoesNot() {
        assertEquals(NO_ITEM, CrystalPreview.evaluate(PLACE, "Husk", 7, 2, 20, false, LIMITS).status());
        var breaking = CrystalPreview.evaluate(BREAK, "Husk", 7, 2, 20, false, LIMITS);
        assertTrue(breaking.canAct(breaking));
    }

    @Test void noTargetStillShowsTheSelfDamageWarning() {
        var site = new CrystalPreview.Site(BlockPos.ZERO, 0, 0);
        var idle = CrystalPreview.evaluate(site, "", 0, 2, 20, false, LIMITS);
        assertEquals(NO_TARGET, idle.status());
        assertFalse(idle.canAct(idle));
        assertEquals(LETHAL, CrystalPreview.evaluate(site, "", 0, 21, 20, false, LIMITS).status());
    }

    @Test void availableSiteBeatsDangerousSiteAndTiesFavorLessSelfDamage() {
        var ready = sample(8, 3, 20);
        var risk = sample(30, 12, 20);
        assertTrue(ready.preferredTo(risk));
        assertFalse(risk.preferredTo(ready));
        assertTrue(ready.preferredTo(sample(8, 5, 20)));
        assertTrue(sample(9, 5, 20).preferredTo(ready));
    }

    @Test void hudLabelsTheTargetSelfAndRemainingHealthInHp() {
        assertEquals("Husk 11.5   Self 3.5   Left 16.5 HP", sample(11.5f, 3.5f, 20).readout());
        var player = CrystalPreview.evaluate(PLACE, "Alex", 9, 2, 20, true, LIMITS);
        assertEquals("Alex 9.0   Self 2.0   Left 18.0 HP", player.readout());
        assertTrue(player.canAct(player));
    }

    @Test void totemAllowsAllThreeHealthRisksOnBothActionsUntilRemovedOrDisabled() {
        for (var site : new CrystalPreview.Site[]{PLACE, BREAK}) {
            for (float self : new float[]{5, 8, 10, 20}) {
                var override = CrystalPreview.evaluate(site, "Husk", 9, self, 10, true, TOTEM_LIMITS);
                var normal = CrystalPreview.evaluate(site, "Husk", 9, self, 10, true, LIMITS);
                assertEquals(TOTEM, override.status());
                assertTrue(override.canAct(override));
                assertTrue(override.preferredTo(normal));
                assertFalse(normal.canAct(override));
                assertTrue(normal.status().warning());
                assertEquals(normal.readout(), override.readout());
            }
        }
    }

    @Test void totemDoesNotSkipOtherRequirements() {
        var empty = new CrystalPreview.Site(BlockPos.ZERO, 0, 0);
        assertEquals(NO_TARGET, CrystalPreview.evaluate(empty, "", 0, 22, 10, true, TOTEM_LIMITS).status());
        assertEquals(NO_ITEM, CrystalPreview.evaluate(PLACE, "Husk", 8, 22, 10, false, TOTEM_LIMITS).status());
        assertEquals(LOW_DAMAGE, CrystalPreview.evaluate(BREAK, "Husk", 5, 22, 10, false, TOTEM_LIMITS).status());
        assertEquals(UNKNOWN, CrystalPreview.evaluate(BREAK, "Husk", 8, Float.NaN, 10, false, TOTEM_LIMITS).status());
    }

    @Test void newlyRiskyActionNeedsAFreshPreview() {
        var safe = CrystalPreview.evaluate(PLACE, "Husk", 9, 2, 20, true, TOTEM_LIMITS);
        var risky = CrystalPreview.evaluate(PLACE, "Husk", 9, 22, 20, true, TOTEM_LIMITS);
        assertEquals(READY, safe.status());
        assertFalse(risky.canAct(safe));
        assertFalse(risky.canAct(null));
    }
}
