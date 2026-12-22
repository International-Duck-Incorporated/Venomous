package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.render.WorldPreview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

abstract class Walls extends Automation {
    private final Setting<Integer> turnSpeed = PlacementLook.speed(settings.getDefaultGroup(), 20);
    private final Setting<List<Block>> materials = settings.getDefaultGroup().add(new BlockListSetting.Builder()
        .name("materials").description("Allowed solid hotbar blocks.").defaultValue(Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN).build());
    private final Setting<Integer> delay = number("delay", "Ticks between placements.", 3, 1, 20);
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Mark the latest attempted placement.");
    private BlockPos marked;
    private WorldPreview.Tint tint;
    private int aimingSince;
    private int index;

    Walls(String name, String description) { super(name, description); }

    @Override protected void reset() {
        super.reset();
        marked = null;
        index = 0;
    }

    @EventHandler private void render(Render3DEvent event) {
        if (marked != null && mc.player != null && (mc.player.tickCount < next || PlacementLook.INSTANCE.busy()))
            preview.box(event, new AABB(marked), tint);
    }

    static List<BlockPos> plan(BlockPos center, boolean trap) {
        var cells = new ArrayList<BlockPos>();
        for (int height = 0; height <= (trap ? 1 : 0); height++) {
            for (var side : Direction.Plane.HORIZONTAL) cells.add(center.above(height).relative(side));
        }
        if (trap) {
            for (var side : Direction.Plane.HORIZONTAL) cells.add(center.above(2).relative(side));
            cells.add(center.above(2));
        }
        return cells;
    }

    private BlockHitResult support(BlockPos pos) {
        for (var dir : Direction.values()) {
            var base = pos.relative(dir);
            var state = mc.level.getBlockState(base);
            if (!state.isCollisionShapeFullBlock(mc.level, base) || BlockUtils.isClickable(state.getBlock())) continue;
            var point = Vec3.atCenterOf(pos).add(dir.getStepX() * .501, dir.getStepY() * .501, dir.getStepZ() * .501);
            var hit = trace(base, point);
            if (hit != null && hit.getDirection() == dir.getOpposite()) return hit;
        }
        return null;
    }

    protected void build(BlockPos center, boolean trap) {
        var cells = plan(center, trap);
        // Close distant sides first while we can still see the floor behind the target.
        if (trap) cells.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).thenComparingDouble(
            pos -> -mc.player.distanceToSqr(Vec3.atCenterOf(pos))));
        for (int n = 0; n < cells.size(); n++) {
            int candidate = (index + n) % cells.size();
            var pos = cells.get(candidate);
            if (!reachable(pos) || !mc.level.getBlockState(pos).canBeReplaced()
                || mc.player.getBoundingBox().intersects(new AABB(pos))) continue;
            var hit = support(pos);
            if (hit == null) continue;
            int slot = find(s -> s.getItem() instanceof BlockItem item && materials.get().contains(item.getBlock())
                && !(item.getBlock() instanceof FallingBlock) && !item.getBlock().defaultBlockState().hasBlockEntity()
                && item.getBlock().defaultBlockState().isCollisionShapeFullBlock(mc.level, pos)
                && BlockUtils.canPlaceBlock(pos, true, item.getBlock()));
            if (slot < 0) continue;
            if (!pos.equals(marked)) aimingSince = mc.player.tickCount;
            marked = pos;
            boolean accepted = place(slot, hit, delay.get(), turnSpeed.get());
            boolean waiting = next <= mc.player.tickCount && mc.player.tickCount - aimingSince < 20 + 180 / turnSpeed.get();
            index = waiting ? candidate : candidate + 1;
            tint = waiting ? WorldPreview.Tint.GOLD : accepted ? WorldPreview.Tint.MINT : WorldPreview.Tint.CORAL;
            return;
        }
        next = mc.player.tickCount + 4;
        marked = null;
    }
}
