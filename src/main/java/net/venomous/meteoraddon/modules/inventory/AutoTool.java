package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.entity.player.StartBreakingBlockEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;

import java.util.function.IntFunction;

public final class AutoTool extends Module {
    private final Setting<Boolean> restore = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("switch-back").description("Restore the previous slot when you release attack unless you changed it.")
        .defaultValue(true).build());
    private final Setting<Integer> reserve = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("durability-reserve").description("Never select tools with this many uses or fewer remaining.")
        .defaultValue(2).range(0, 100).sliderRange(0, 20).build());
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Outline the block being mined. Gold means no suitable fast tool is selected.");
    private BlockPos mining;
    private int original = -1;
    private int selected = -1;

    public AutoTool() {
        super(VenomousAddon.CATEGORY, "venom-auto-tool", "Selects a fast hotbar tool that can harvest the block.");
    }

    private boolean ready() {
        return InventoryActions.ready(mc, meteordevelopment.meteorclient.systems.modules.player.AutoTool.class)
            && InvUtils.previousSlot == -1;
    }

    @EventHandler
    private void onBreak(StartBreakingBlockEvent event) {
        mining = null;
        if (event.isCancelled() || !ready() || !mc.options.keyAttack.isDown()) return;
        var state = mc.level.getBlockState(event.blockPos);
        if (!BlockUtils.canBreak(event.blockPos, state)) return;
        var inventory = mc.player.getInventory();
        int slot = inventory.getSelectedSlot();
        if (selected != -1 && slot != selected) clear();
        mining = event.blockPos.immutable();
        int next = bestSlot(state, inventory::getItem, slot, reserve.get());
        if (next == slot || !InvUtils.swap(next, false)) return;
        if (original == -1) original = slot;
        selected = next;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mining == null || !preview.visible() || !mc.options.keyAttack.isDown()
            || mc.gameMode == null || !mc.gameMode.isDestroying()
            || !(mc.hitResult instanceof BlockHitResult hit) || !mining.equals(hit.getBlockPos())) return;
        var state = mc.level.getBlockState(mining);
        Tint tint = speed(mc.player.getMainHandItem(), state, reserve.get()) > 1 ? Tint.MINT : Tint.GOLD;
        state.getShape(mc.level, mining).forAllBoxes((x1, y1, z1, x2, y2, z2) ->
            preview.box(event, new AABB(x1, y1, z1, x2, y2, z2).move(mining), tint));
    }

    public static int bestSlot(BlockState state, IntFunction<ItemStack> item, int current, int reserve) {
        int best = current;
        float speed = Math.max(1, speed(item.apply(current), state, reserve));
        for (int i = 0; i < Inventory.SELECTION_SIZE; i++) {
            float candidate = speed(item.apply(i), state, reserve);
            if (candidate > speed) {
                best = i;
                speed = candidate;
            }
        }
        return best;
    }

    private static float speed(ItemStack tool, BlockState state, int reserve) {
        if (tool.isEmpty() || (tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() <= reserve)
            || (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state))) return 0;
        return tool.getDestroySpeed(state);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.gameMode == null || !mc.gameMode.isDestroying() || !mc.options.keyAttack.isDown()) mining = null;
        if (selected == -1) return;
        if (mc.player == null || mc.player.getInventory().getSelectedSlot() != selected) clear();
        else if (!mc.options.keyAttack.isDown()) finish();
    }

    private void finish() {
        if (selected != -1 && restore.get() && ready() && mc.player.getInventory().getSelectedSlot() == selected) {
            InvUtils.swap(original, false);
        }
        clear();
    }

    @Override public void onDeactivate() { finish(); }

    @EventHandler private void onLeave(GameLeftEvent event) { clear(); }

    private void clear() {
        mining = null;
        original = selected = -1;
    }
}
