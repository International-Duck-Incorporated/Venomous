package net.venomous.meteoraddon.modules.inventory;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class AutoToolTest extends VanillaItems {
    private final ArrayList<ItemStack> slots = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));

    @Test void prioritizesHarvestabilityOverRawSpeed() {
        slots.set(1, new ItemStack(Items.GOLDEN_PICKAXE));
        slots.set(8, new ItemStack(Items.DIAMOND_PICKAXE));
        assertEquals(8, AutoTool.bestSlot(Blocks.OBSIDIAN.defaultBlockState(), slots::get, 1, 0));
        assertEquals(1, AutoTool.bestSlot(Blocks.STONE.defaultBlockState(), slots::get, 8, 0));
    }

    @Test void skipsFragileToolsAndPreservesCurrentSlotOnTies() {
        var axe = new ItemStack(Items.DIAMOND_AXE);
        axe.setDamageValue(axe.getMaxDamage() - 2);
        slots.set(0, axe);
        slots.set(2, new ItemStack(Items.IRON_AXE));
        slots.set(4, new ItemStack(Items.IRON_AXE));
        assertEquals(4, AutoTool.bestSlot(Blocks.OAK_LOG.defaultBlockState(), slots::get, 4, 2));
        assertEquals(0, AutoTool.bestSlot(Blocks.OAK_LOG.defaultBlockState(), slots::get, 4, 1));
        assertEquals(6, AutoTool.bestSlot(Blocks.DIRT.defaultBlockState(), slots::get, 6, 2));
    }
}
