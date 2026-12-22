package net.venomous.meteoraddon.modules.automation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.inventory.VanillaItems;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AutomationTest extends VanillaItems {
    @Test void surroundNeverFillsPlayerCell() {
        var center = new BlockPos(-1, 64, 15);
        var cells = Walls.plan(center, false);
        assertEquals(4, cells.stream().distinct().count());
        for (var pos : cells) {
            assertEquals(1, pos.distManhattan(center));
            assertEquals(center.getY(), pos.getY());
        }
    }

    @Test void trapLeavesBodyClearAndOrdersRoofAfterSupports() {
        var cells = Walls.plan(BlockPos.ZERO, true);
        assertEquals(13, cells.stream().distinct().count());
        assertFalse(cells.contains(BlockPos.ZERO));
        assertFalse(cells.contains(BlockPos.ZERO.above()));
        assertEquals(BlockPos.ZERO.above(2), cells.getLast());
    }

    @Test void minerProtectsBothBlocksAcrossAnEdge() {
        var body = new AABB(.7, 1, .2, 1.3, 2.8, .8);
        assertTrue(AutoMine.supportsPlayer(BlockPos.ZERO, body));
        assertTrue(AutoMine.supportsPlayer(BlockPos.ZERO.east(), body));
        assertFalse(AutoMine.supportsPlayer(BlockPos.ZERO.south(), body));
    }

    @Test void bucketRespectsEvaporationAndSelectedMaterial() {
        assertFalse(BucketClutch.water(BucketClutch.Material.WaterOrHay, true, true));
        assertFalse(BucketClutch.water(BucketClutch.Material.Hay, false, true));
        assertFalse(BucketClutch.water(BucketClutch.Material.Water, false, false));
        assertTrue(BucketClutch.water(BucketClutch.Material.WaterOrHay, false, true));
    }

    @Test void pearlReservesHealthAndAppliesDragAndGravity() {
        assertFalse(PearlEscape.eligible(6, 10));
        assertTrue(PearlEscape.eligible(10, 10));
        assertFalse(PearlEscape.eligible(11, 10));
        var v = PearlEscape.advance(new Vec3(1.5, 0, 0));
        assertEquals(1.485, v.x, .0001);
        assertEquals(-.0297, v.y, .0001);
    }

    @Test void fishReelsOnBiteOrTimeout() {
        assertFalse(AutoFish.reel(false, false, 899));
        assertTrue(AutoFish.reel(true, false, 30));
        assertTrue(AutoFish.reel(false, true, 30));
        assertTrue(AutoFish.reel(false, false, 900));
    }

    @Test void farmRecognizesOnlyMatureSupportedCrops() {
        assertNull(AutoFarm.seed(Blocks.WHEAT.defaultBlockState()));
        assertNull(AutoFarm.seed(Blocks.GRASS_BLOCK.defaultBlockState()));
        assertEquals(Items.WHEAT_SEEDS, AutoFarm.seed(((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).getStateForAge(7)));
        assertEquals(Items.BEETROOT_SEEDS, AutoFarm.seed(((net.minecraft.world.level.block.CropBlock) Blocks.BEETROOTS).getStateForAge(3)));
    }
}
