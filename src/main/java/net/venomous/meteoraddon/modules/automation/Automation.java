package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.inventory.InventoryActions;
import net.venomous.meteoraddon.modules.movement.Bridge;

import java.util.function.Predicate;

public abstract class Automation extends Module {
    private ClientLevel world;
    protected int next;

    protected Automation(String name, String description) {
        super(VenomousAddon.CATEGORY, name, description);
    }

    protected Setting<Integer> number(String name, String description, int value, int min, int max) {
        return settings.getDefaultGroup().add(new IntSetting.Builder().name(name).description(description)
            .defaultValue(value).range(min, max).sliderRange(min, max).build());
    }

    protected Setting<Boolean> flag(String name, String description, boolean value) {
        return settings.getDefaultGroup().add(new BoolSetting.Builder().name(name).description(description)
            .defaultValue(value).build());
    }

    protected void reset() { next = 0; }

    @Override public void onDeactivate() { reset(); world = null; }
    @EventHandler private void onLeave(GameLeftEvent event) { onDeactivate(); }

    protected boolean ready(String conflict) {
        return canRun(conflict) && mc.player.tickCount >= next;
    }

    protected boolean canRun(String conflict) {
        if (world != mc.level) {
            reset();
            world = mc.level;
        }
        var other = conflict == null ? null : Modules.get().get(conflict);
        return (other == null || !other.isActive()) && InventoryActions.ready(mc, Bridge.class)
            && !mc.options.keyAttack.isDown() && !mc.player.isPassenger()
            && InvUtils.previousSlot == -1;
    }

    protected int find(Predicate<ItemStack> matches) {
        var inv = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            int slot = (inv.getSelectedSlot() + i) % 9;
            var stack = inv.getItem(slot);
            if (!stack.isEmpty() && matches.test(stack) && !mc.player.getCooldowns().isOnCooldown(stack)) return slot;
        }
        return -1;
    }

    protected boolean place(int slot, BlockHitResult desired, int delay, int speed) {
        if (slot < 0) return false;
        var actual = PlacementLook.INSTANCE.face(mc, desired, speed);
        return actual != null && use(slot, actual, delay);
    }

    // One ordinary interaction, with no outstanding slot reservation on return.
    protected boolean use(int slot, BlockHitResult hit, int delay) {
        if (slot < 0 || slot >= 9 || mc.gameMode.isDestroying()) return false;
        var player = mc.player;
        boolean swap = slot != player.getInventory().getSelectedSlot();
        if (swap && !InvUtils.swap(slot, true)) return false;
        try {
            InventoryActions.markAction(mc);
            next = player.tickCount + delay;
            var hand = InteractionHand.MAIN_HAND;
            var animation = player.getMainHandItem().getInteractAnimation();
            var result = hit == null ? mc.gameMode.useItem(player, hand) : mc.gameMode.useItemOn(player, hand, hit);
            if (result instanceof net.minecraft.world.InteractionResult.Success success
                && success.swingSource() == net.minecraft.world.InteractionResult.SwingSource.PREDICTED) {
                player.swing(hand, animation, false);
            }
            return result.consumesAction();
        } finally {
            if (swap) InvUtils.swapBack();
        }
    }

    protected boolean reachable(BlockPos pos) {
        return mc.level.getWorldBorder().isWithinBounds(pos) && mc.level.mayInteract(mc.player, pos)
            && mc.player.isWithinBlockInteractionRange(pos, 0);
    }

    protected BlockHitResult trace(BlockPos pos, Vec3 point) {
        if (!reachable(pos) || mc.player.getEyePosition().distanceTo(point) > mc.player.blockInteractionRange()) return null;
        var hit = mc.level.clip(new ClipContext(mc.player.getEyePosition(), point,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && !hit.isInside() && hit.getBlockPos().equals(pos) ? hit : null;
    }
}
