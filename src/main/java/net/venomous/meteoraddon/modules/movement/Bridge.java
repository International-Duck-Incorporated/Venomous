package net.venomous.meteoraddon.modules.movement;

import meteordevelopment.meteorclient.events.entity.player.ClipAtLedgeEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.venomous.meteoraddon.VenomousAddon;

import java.util.List;

public final class Bridge extends Module {
    private final SettingGroup general = settings.getDefaultGroup();
    private final BridgePitch pitch = new BridgePitch();
    private final EdgeCrouch edge = new EdgeCrouch();
    private final Setting<BridgeMode> mode = general.add(new EnumSetting.Builder<BridgeMode>()
        .name("mode").description("Standard crouches at edges. GodBridge keeps walking speed with ledge protection.")
        .defaultValue(BridgeMode.Standard).onChanged(value -> resetBridge()).build());
    private final Setting<Boolean> autoPitch = general.add(new BoolSetting.Builder()
        .name("auto-pitch").description("Aim down at the exposed support face while backing up. Release back to rearm.")
        .defaultValue(true).build());
    private final Setting<Boolean> autoCrouch = general.add(new BoolSetting.Builder()
        .name("auto-crouch").description("Crouch at gaps and stay at the edge until the floor is supported.")
        .defaultValue(true).visible(() -> mode.get() == BridgeMode.Standard).build());
    private final Setting<Integer> releaseDelay = general.add(new IntSetting.Builder()
        .name("release-delay").description("Extra ticks to crouch after regaining support.")
        .defaultValue(2).range(0, 10).sliderRange(0, 10).visible(() -> mode.get() == BridgeMode.Standard && autoCrouch.get()).build());
    private final Setting<Double> ahead = general.add(new DoubleSetting.Builder()
        .name("look-ahead").description("Blocks to check along your movement direction. Zero checks only underfoot.")
        .defaultValue(0.8).range(0, 1).sliderRange(0, 1).build());
    private final Setting<Integer> delay = general.add(new IntSetting.Builder()
        .name("delay").description("Ticks to skip after each placement attempt.")
        .defaultValue(0).range(0, 20).sliderRange(0, 10).build());
    private final Setting<Boolean> autoSwitch = general.add(new BoolSetting.Builder()
        .name("auto-switch").description("Find blocks in your hotbar or offhand. Otherwise use the main hand only.")
        .defaultValue(true).build());
    private final Setting<List<Block>> blocks = general.add(new BlockListSetting.Builder()
        .name("blocks").description("Restrict building materials. Empty allows any solid, non-falling full block without a block entity.")
        .build());

    private int cooldown;
    private BlockPos lastAttempt;
    private int retryAfter;

    public Bridge() {
        super(VenomousAddon.CATEGORY, "bridge", "Back up toward an edge to aim down and place blocks while keeping your heading.");
    }

    @Override
    public void onDeactivate() {
        resetBridge();
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        resetBridge();
    }

    private void resetBridge() {
        cooldown = 0;
        lastAttempt = null;
        pitch.reset();
        edge.reset();
    }

    private boolean guardEnabled() {
        var player = mc.player;
        return isActive() && mode.get().guardLedge(autoCrouch.get()) && player != null && mc.level != null
            && player.isAlive() && player.onGround() && !player.isSpectator() && !player.isPassenger()
            && !player.getAbilities().flying && !player.isSwimming() && !player.isSleeping();
    }

    @EventHandler
    private void onLedge(ClipAtLedgeEvent event) {
        if (guardEnabled()) event.setClip(true);
    }

    public Input guardInput(Input input) {
        if (mode.get() == BridgeMode.GodBridge || !guardEnabled() || input.jump()) {
            edge.reset();
            return input;
        }
        return edge.apply(input, nearGap(), releaseDelay.get());
    }

    private boolean nearGap() {
        var player = mc.player;
        return EdgeCrouch.nearGap(player.getBoundingBox(),
            box -> mc.level.getBlockCollisions(player, box).iterator().hasNext());
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null
            || mc.gui.overlay() != null || mc.isPaused() || !mc.isWindowActive() || !player.isAlive()
            || player.isSpectator() || player.isPassenger() || player.isUsingItem() || player.isSleeping()
            || mc.gameMode.isDestroying() || mc.getCameraEntity() != player
            || mc.options.keyUse.isDown() || mc.options.keyAttack.isDown()) {
            pitch.reset();
            return;
        }

        var keys = player.input.keyPresses;
        boolean god = mode.get() == BridgeMode.GodBridge;
        boolean backing = keys.backward() && !keys.forward();
        if (keys.jump() || !player.onGround() || player.getAbilities().flying || player.isSwimming() || player.isFallFlying()) {
            pitch.reset();
            return;
        }
        if (god && !backing) {
            pitch.reset();
            return;
        }

        if (autoPitch.get() && backing) {
            float current = player.getXRot();
            BlockPos gap = player.blockPosition().below();
            BridgePitch.Aim aim = mc.level.getBlockState(gap).canBeReplaced()
                ? BridgePitch.find(gap, player.getEyePosition(), player.getYRot(), player.blockInteractionRange(),
                    this::validSupport)
                : null;
            boolean aligned = aim != null && mc.hitResult instanceof BlockHitResult crosshair
                && aim.face().matches(crosshair);
            float next = current;
            if (god && !aligned && (aim != null || (validSupport(gap) && nearGap()))) {
                var input = player.input.getMoveVector();
                float target = BridgeMode.approachPitch(player.getEyeY() - player.getY(),
                    player.getYRot(), input.x, input.y);
                next = pitch.toward(current, target);
            } else if (!god && !aligned && aim != null) {
                next = pitch.update(current, aim);
            }
            if (next != current) {
                player.setXRot(next);
                return; // Wait for a fresh crosshair hit after the view changes.
            }
        } else {
            pitch.reset();
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (!(mc.hitResult instanceof BlockHitResult hit)) return;
        var move = player.input.getMoveVector();
        var path = BridgePath.cells(player.getX(), player.getZ(), move.x, move.y, player.getYRot(), ahead.get());
        var face = new BridgeFace(hit.getBlockPos(), hit.getDirection());
        BlockPos pos = face.placement(hit, player.getEyePosition(), path, player.blockPosition().getY() - 1);
        if (pos == null || !mc.level.getBlockState(pos).canBeReplaced()) return;
        if (pos.equals(lastAttempt) && player.tickCount < retryAfter) return;
        if (!validSupport(face.support())) return;
        if (!player.isWithinBlockInteractionRange(face.support(), 0)) return;

        InteractionHand hand = InteractionHand.MAIN_HAND;
        int slot = -1;
        if (!usable(player.getMainHandItem(), pos)) {
            if (!autoSwitch.get()) return;
            FindItemResult item = InvUtils.findInHotbar(stack -> usable(stack, pos));
            if (!item.found()) return;
            if (item.isOffhand()) hand = InteractionHand.OFF_HAND;
            else if (item.isHotbar()) slot = item.slot();
            else return;
        }
        if (slot >= 0 && !InvUtils.swap(slot, true)) return;
        try {
            var animation = player.getItemInHand(hand).getInteractAnimation();
            var result = mc.gameMode.useItemOn(player, hand, hit);
            if (result instanceof InteractionResult.Success success
                && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                player.swing(hand, animation, false);
            }
            lastAttempt = pos;
            retryAfter = player.tickCount + 5;
            cooldown = delay.get();
        } finally {
            if (slot >= 0) InvUtils.swapBack();
        }
    }

    private boolean validSupport(BlockPos pos) {
        var state = mc.level.getBlockState(pos);
        return state.isCollisionShapeFullBlock(mc.level, pos) && !BlockUtils.isClickable(state.getBlock());
    }

    private boolean usable(ItemStack stack, BlockPos pos) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        Block block = item.getBlock();
        if (block instanceof FallingBlock || (!blocks.get().isEmpty() && !blocks.get().contains(block))) return false;
        var state = block.defaultBlockState();
        return !state.hasBlockEntity() && state.isSolidRender() && state.isCollisionShapeFullBlock(mc.level, pos);
    }
}
