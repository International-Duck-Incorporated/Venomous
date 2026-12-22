package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.inventory.AutoTool;
import net.venomous.meteoraddon.modules.inventory.InventoryActions;
import net.venomous.meteoraddon.render.WorldPreview;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class AutoMine extends Automation {
    private final Setting<Integer> turnSpeed = PlacementLook.speed(settings.getDefaultGroup(), 20);
    private final Setting<List<Block>> blocks = settings.getDefaultGroup().add(new BlockListSetting.Builder()
        .name("blocks").description("Mine visible listed blocks. Empty selects just the crosshair block when starting.").build());
    private final Setting<Boolean> vein = flag("vein", "Follow connected blocks of the initial type.", false);
    private final Setting<Integer> limit = number("limit", "Maximum blocks per activation.", 16, 1, 64);
    private final Setting<Integer> reserve = number("reserve", "Minimum tool durability to keep.", 4, 1, 50);
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Mark the active block.");
    private final Set<BlockPos> frontier = new LinkedHashSet<>();
    private BlockPos target;
    private Block kind;
    private LocalPlayer owner;
    private int original, selected, count, started;

    public AutoMine() {
        super("venom-auto-mine", "Mine a selected block, a connected vein or a bounded list of visible blocks.");
    }

    @Override protected void reset() {
        super.reset();
        if (owner != null && owner == mc.player && mc.gameMode != null) {
            if (!mc.options.keyAttack.isDown() && mc.gameMode.isDestroying()) mc.gameMode.stopDestroyBlock();
            if (owner.getInventory().getSelectedSlot() == selected) InvUtils.swap(original, false);
        }
        owner = null;
        target = null;
        kind = null;
        count = 0;
        frontier.clear();
    }

    static boolean supportsPlayer(BlockPos pos, AABB body) {
        return new AABB(pos).intersects(body.expandTowards(0, -.12, 0));
    }

    private boolean eligible(BlockPos pos) {
        var state = mc.level.getBlockState(pos);
        return !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && !supportsPlayer(pos, mc.player.getBoundingBox()) && BlockUtils.canBreak(pos, state)
            && trace(pos, Vec3.atCenterOf(pos)) != null;
    }

    private BlockPos choose() {
        if (kind != null && vein.get()) {
            for (var pos : frontier) if (mc.level.getBlockState(pos).is(kind) && eligible(pos)) return pos;
            return null;
        }
        if (blocks.get().isEmpty()) {
            return count == 0 && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && eligible(hit.getBlockPos()) ? hit.getBlockPos().immutable() : null;
        }
        var center = mc.player.blockPosition();
        BlockPos best = null;
        double distance = Double.MAX_VALUE;
        for (var pos : BlockPos.betweenClosed(center.offset(-5, -4, -5), center.offset(5, 5, 5))) {
            if (!blocks.get().contains(mc.level.getBlockState(pos).getBlock())) continue;
            double d = mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
            if (d < distance && eligible(pos)) {
                best = pos.immutable();
                distance = d;
            }
        }
        return best;
    }

    @EventHandler(priority = -5)
    private void tick(TickEvent.Pre event) {
        if (!ready("nuker") || !mc.player.onGround()) {
            if (owner != null) toggle();
            return;
        }
        var p = mc.player;
        var inv = p.getInventory();
        if (owner != null && (owner != p || inv.getSelectedSlot() != selected)) {
            toggle();
            return;
        }
        if (target != null && mc.level.isEmptyBlock(target)) {
            if (vein.get()) for (var side : Direction.values()) frontier.add(target.relative(side));
            target = null;
            count++;
        }
        if (target == null) {
            if (count >= limit.get() || (target = choose()) == null) {
                toggle();
                return;
            }
            frontier.remove(target);
            kind = mc.level.getBlockState(target).getBlock();
            started = p.tickCount;
        }
        var state = mc.level.getBlockState(target);
        if (!state.is(kind) || !eligible(target) || p.tickCount - started > 240) {
            toggle();
            return;
        }
        var face = trace(target, Vec3.atCenterOf(target));
        if (face == null || PlacementLook.INSTANCE.face(mc, face, turnSpeed.get()) == null) return;
        int slot = AutoTool.bestSlot(state, inv::getItem, inv.getSelectedSlot(), reserve.get());
        var tool = inv.getItem(slot);
        if ((tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() <= reserve.get())
            || (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state))) {
            toggle();
            return;
        }
        if (owner == null) {
            owner = p;
            original = inv.getSelectedSlot();
        }
        selected = slot;
        InventoryActions.markAction(mc);
        if (!InvUtils.swap(slot, false) || !BlockUtils.breakBlock(target, true)) toggle();
    }

    @EventHandler private void render(Render3DEvent event) {
        if (target != null) preview.box(event, new AABB(target), WorldPreview.Tint.MINT);
    }
}
