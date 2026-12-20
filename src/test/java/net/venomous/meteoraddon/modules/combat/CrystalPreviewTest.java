package net.venomous.meteoraddon.modules.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import org.junit.jupiter.api.Test;

import static net.venomous.meteoraddon.modules.combat.CrystalPreview.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class CrystalPreviewTest {
    private static final CrystalPreview.Site PLACE = new CrystalPreview.Site(BlockPos.ZERO, 0, 7);
    private static final CrystalPreview.Site BREAK = new CrystalPreview.Site(BlockPos.ZERO, 3, 7);
    private static final CrystalPreview.Limits LIMITS = new CrystalPreview.Limits(6, 6, 6);

    private CrystalPreview sample(float damage, float self, float hp) {
        return CrystalPreview.evaluate(PLACE, "Husk", damage, self, hp, true, LIMITS);
    }

    @Test void onlyAPrivateWorldWithOnePlayerQualifies() {
        assertTrue(CrystalArena.privateWorld(false, 1));
        assertFalse(CrystalArena.privateWorld(true, 1));
        assertFalse(CrystalArena.privateWorld(true, 2));
        assertFalse(CrystalArena.privateWorld(false, 2));
        assertFalse(CrystalArena.privateWorld(false, 0));
    }

    @Test void lethalDamageAlwaysWinsEvenWithoutAReserve() {
        var loose = new CrystalPreview.Limits(1, 40, 0);
        for (var site : new CrystalPreview.Site[]{PLACE, BREAK}) {
            var fatal = CrystalPreview.evaluate(site, "Husk", 40, 10, 10, true, loose);
            assertEquals(LETHAL, fatal.status());
            assertFalse(fatal.canAct(site));
            assertTrue(fatal.status().warning());
        }
        assertEquals(0, sample(40, 44, 20).remaining());
    }

    @Test void exactHealthAndDamageLimitsAreInclusive() {
        assertTrue(sample(6, 6, 12).canAct(PLACE));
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

    @Test void onlyThePreviewedActionSiteAndMobCanBeConfirmed() {
        var ready = sample(10, 2, 20);
        assertFalse(ready.canAct(null));
        assertFalse(ready.canAct(BREAK));
        assertFalse(ready.canAct(new CrystalPreview.Site(BlockPos.ZERO.above(), 0, 7)));
        assertFalse(ready.canAct(new CrystalPreview.Site(BlockPos.ZERO, 0, 8)));
        assertTrue(ready.canAct(new CrystalPreview.Site(BlockPos.ZERO, 0, 7)));
        assertFalse(sample(10, 12, 10).canAct(ready.site()));
    }

    @Test void placementNeedsACrystalButBreakingDoesNot() {
        assertEquals(NO_ITEM, CrystalPreview.evaluate(PLACE, "Husk", 7, 2, 20, false, LIMITS).status());
        assertTrue(CrystalPreview.evaluate(BREAK, "Husk", 7, 2, 20, false, LIMITS).canAct(BREAK));
    }

    @Test void noMobStillShowsTheSelfDamageWarning() {
        var site = new CrystalPreview.Site(BlockPos.ZERO, 0, 0);
        var idle = CrystalPreview.evaluate(site, "", 0, 2, 20, false, LIMITS);
        assertEquals(NO_TARGET, idle.status());
        assertFalse(idle.canAct(site));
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

    @Test void playerDifficultyScalingMatchesVanillaBounds() {
        assertEquals(0, CrystalBlast.scale(20, Difficulty.PEACEFUL));
        assertEquals(1, CrystalBlast.scale(1, Difficulty.EASY));
        assertEquals(11, CrystalBlast.scale(20, Difficulty.EASY));
        assertEquals(20, CrystalBlast.scale(20, Difficulty.NORMAL));
        assertEquals(30, CrystalBlast.scale(20, Difficulty.HARD));
    }

    @Test void hudLabelsTheMobSelfAndRemainingHealthInHp() {
        assertEquals("Husk 11.5   Self 3.5   Left 16.5 HP", sample(11.5f, 3.5f, 20).readout());
    }
}
