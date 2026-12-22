package net.venomous.meteoraddon.modules.movement;

import meteordevelopment.meteorclient.events.entity.player.ClipAtLedgeEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.automation.PlacementLook;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;

import java.util.List;

public final class Bridge extends Module {
    private final SettingGroup general = settings.getDefaultGroup();
    private final BridgePitch pitch = new BridgePitch();
    private final EdgeCrouch edge = new EdgeCrouch();
    private final BridgeRetry retry = new BridgeRetry();
    private final GodBridgeRun run = new GodBridgeRun();
    private final GodBridgeHeading heading = new GodBridgeHeading();
    private final Setting<BridgeMode> mode = general.add(new EnumSetting.Builder<BridgeMode>()
        .name("mode").description("Standard crouches at edges. GodBridge keeps walking speed with ledge protection.")
        .defaultValue(BridgeMode.Standard).onChanged(value -> resetBridge()).build());
    private final Setting<Boolean> autoPitch = general.add(new BoolSetting.Builder()
        .name("auto-pitch").description("Aim down at the exposed support face while backing up. Release back to rearm.")
        .defaultValue(true).build());
    private final Setting<Boolean> autoYaw = general.add(new BoolSetting.Builder()
        .name("auto-yaw").description("Hold back alone to align the view and strafe along the nearest straight bridge direction.")
        .defaultValue(true).visible(() -> mode.get() == BridgeMode.GodBridge).onChanged(value -> resetBridge()).build());
    private final Setting<Boolean> jumpRhythm = general.add(new BoolSetting.Builder()
        .name("jump-rhythm").description("Jump during aligned GodBridge runs with auto-pitch. Auto-yaw handles the strafe for you.")
        .defaultValue(true).visible(() -> mode.get() == BridgeMode.GodBridge).build());
    private final Setting<Integer> jumpEvery = general.add(new IntSetting.Builder()
        .name("jump-every").description("Confirmed blocks between jumps. The first run uses at most seven.")
        .defaultValue(8).range(6, 8).sliderRange(6, 8)
        .visible(() -> mode.get() == BridgeMode.GodBridge && jumpRhythm.get()).build());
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

    private final Setting<List<Block>> excluded = general.add(new BlockListSetting.Builder()
        .name("block-blacklist").description("Never use these blocks, even when selected in Blocks.").build());
    private final Setting<Integer> pitchThreshold = general.add(new IntSetting.Builder()
        .name("pitch-threshold").description("Minimum downward pitch for placement in degrees. Zero disables the check.")
        .defaultValue(0).range(0, 90).sliderRange(0, 90).build());
    private final Setting<Boolean> swing = general.add(new BoolSetting.Builder()
        .name("swing").description("Swing your hand after a successful placement.").defaultValue(true).build());

    private final SettingGroup timing = settings.createGroup("Timing and recovery");
    private final Setting<Integer> yawSpeed = timing.add(new IntSetting.Builder()
        .name("yaw-speed").description("Maximum horizontal turn in degrees per tick when aligning GodBridge.")
        .defaultValue(20).range(1, 60).sliderRange(1, 60)
        .visible(() -> mode.get() == BridgeMode.GodBridge && autoYaw.get()).build());
    private final Setting<BridgeProfile> profile = timing.add(new EnumSetting.Builder<BridgeProfile>()
        .name("profile").description("Careful slows backing and tilt. Balanced preserves normal speed. Fast turns down sooner.")
        .defaultValue(BridgeProfile.Balanced).build());
    private final Setting<Integer> speed = timing.add(new IntSetting.Builder()
        .name("backing-speed").description("Percentage of backward input while bridging.")
        .defaultValue(100).range(20, 100).sliderRange(20, 100).visible(() -> profile.get() == BridgeProfile.Custom).build());
    private final Setting<Integer> turn = timing.add(new IntSetting.Builder()
        .name("pitch-speed").description("Maximum vertical camera turn in degrees per tick.")
        .defaultValue(15).range(1, 90).sliderRange(1, 45).visible(() -> profile.get() == BridgeProfile.Custom && autoPitch.get()).build());
    private final Setting<Integer> retryDelay = timing.add(new IntSetting.Builder()
        .name("retry-delay").description("Ticks before retrying an open gap. Repeated failures increase the wait up to one second.")
        .defaultValue(2).range(1, 20).sliderRange(1, 10).build());
    private final Setting<Boolean> recovery = timing.add(new BoolSetting.Builder()
        .name("edge-recovery").description("Brake over an open gap after a failed placement. Only Standard adds crouch.")
        .defaultValue(true).build());
    private final Setting<Boolean> diagnostics = timing.add(new BoolSetting.Builder()
        .name("diagnostics").description("Show placement status in module info and report blocked placements in chat.")
        .defaultValue(false).build());
    private final WorldPreview preview = new WorldPreview(general, "Highlight the next gap in gold, blocked placements in red and confirmed blocks in mint.");
    private BlockPos marked;
    private Tint tint;
    private String status;
    private int reportAt;
    private boolean braking;
    private boolean prepared;

    public Bridge() {
        super(VenomousAddon.CATEGORY, "bridge", "Back up toward an edge to aim and place blocks. GodBridge can align your yaw and strafe.");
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
        marked = null;
        var player = mc.player;
        float yaw = heading.release(player == null ? Float.NaN : player.getYRot());
        if (player != null && yaw != player.getYRot()) player.setYRot(yaw);
        retry.reset();
        run.reset();
        prepared = false;
        braking = false;
        reportAt = 0;
        status = null;
        pitch.reset();
        edge.reset();
    }

    private boolean guardEnabled() {
        return (mode.get().guardLedge(autoCrouch.get()) || braking) && onFoot();
    }

    private boolean onFoot() {
        var player = mc.player;
        return isActive() && player != null && mc.level != null
            && player.isAlive() && player.onGround() && !player.isSpectator() && !player.isPassenger()
            && !player.getAbilities().flying && !player.isSwimming() && !player.isSleeping();
    }

    @EventHandler
    private void onLedge(ClipAtLedgeEvent event) {
        if (guardEnabled()) event.setClip(true);
    }

    public Input guardInput(Input input) {
        if (mode.get() == BridgeMode.GodBridge) {
            if (autoYaw.get() && canBridge()) {
                var player = mc.player;
                var frame = heading.apply(input, player.getYRot(), player.getX(), player.getZ(), onFoot(), yawSpeed.get());
                if (frame.yaw() != player.getYRot()) player.setYRot(frame.yaw());
                input = frame.keys();
            }
            if (!prepared || !onFoot() || !GodBridgeRun.linedUp(input, mc.player.getYRot())) return input;
            var floor = mc.player.blockPosition().below();
            if (input.jump() || (jumpRhythm.get() && run.due(floor, jumpEvery.get()) && canJump(floor))) {
                return run.jump(input, floor, mc.player.tickCount);
            }
            return input;
        }
        if (!guardEnabled() || input.jump()) {
            edge.reset();
            return input;
        }
        return edge.apply(input, braking || nearGap(), releaseDelay.get());
    }

    private boolean canJump(BlockPos floor) {
        var player = mc.player;
        if (braking || !autoPitch.get() || pitch.overridden() || delay.get() > 2 || pitchThreshold.get() > 75
            || !validSupport(floor) || !mc.level.noBlockCollision(player, player.getBoundingBox().expandTowards(0, 1.3, 0))) return false;
        // Leave enough blocks for the airborne crossing and landing before committing to a jump.
        if (!autoSwitch.get()) return usable(player.getMainHandItem(), floor) && player.getMainHandItem().getCount() >= 4;
        var supply = InvUtils.findInHotbar(stack -> usable(stack, floor));
        return supply.found() && supply.count() >= 4;
    }

    public float backingSpeed(Input input) {
        if (!input.backward() || input.forward() || input.jump() || !onFoot() || mc.gui.screen() != null) return 1;
        return braking || heading.turning() ? 0 : profile.get().speed(speed.get());
    }

    @Override
    public String getInfoString() {
        return diagnostics.get() ? status : null;
    }

    private void blocked(String reason) {
        var player = mc.player;
        if (!player.onGround() || !player.input.keyPresses.backward()
            || !mc.level.getBlockState(player.blockPosition().below()).canBeReplaced()) return;
        marked = player.blockPosition().below();
        tint = Tint.CORAL;
        status = reason;
        braking = recovery.get();
        if (diagnostics.get() && player.tickCount >= reportAt) {
            warning("Placement blocked: %s", reason);
            reportAt = player.tickCount + 40;
        }
    }

    private boolean nearGap() {
        var player = mc.player;
        return EdgeCrouch.nearGap(player.getBoundingBox(),
            box -> mc.level.getBlockCollisions(player, box).iterator().hasNext());
    }

    private boolean canBridge() {
        var player = mc.player;
        return player != null && mc.level != null && mc.gameMode != null && mc.gui.screen() == null
            && mc.gui.overlay() == null && !mc.isPaused() && mc.isWindowActive() && player.isAlive()
            && !player.isSpectator() && !player.isPassenger() && !player.isUsingItem() && !player.isSleeping()
            && !player.getAbilities().flying && !player.isSwimming() && !player.isFallFlying()
            && !mc.gameMode.isDestroying() && mc.getCameraEntity() == player
            && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (marked != null) preview.box(event, new AABB(marked), tint);
    }

    // During a jump the exposed face can move out of sight within one tick.
    // Aim from the new eye position before rendering, then check the crosshair next tick.
    @EventHandler
    private void aimInFlight(TickEvent.Post event) {
        if (mode.get() != BridgeMode.GodBridge || !autoPitch.get() || !canBridge()) return;
        var player = mc.player;
        if (player.onGround() || !player.input.keyPresses.backward() || !mc.options.keyDown.isDown()) return;
        var gap = run.floor(player.blockPosition(), false, player.tickCount);
        if (gap == null || !mc.level.getBlockState(gap).canBeReplaced()) return;
        var aim = BridgePitch.find(gap, player.getEyePosition(), player.getYRot(), player.blockInteractionRange(),
            this::validSupport);
        if (aim != null) player.setXRot(pitch.toward(player.getXRot(), aim.pitch(), profile.get().pitch(turn.get())));
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        var player = mc.player;
        marked = null;
        tint = Tint.GOLD;
        prepared = false;
        status = null;
        if (!canBridge()) {
            resetBridge();
            return;
        }

        var keys = player.input.keyPresses;
        boolean god = mode.get() == BridgeMode.GodBridge;
        boolean backing = keys.backward() && !keys.forward();
        // Keep the brake on through re-aim ticks even when crouching changes eye height.
        braking = braking && recovery.get() && backing && onFoot() && !keys.jump()
            && mc.level.getBlockState(player.blockPosition().below()).canBeReplaced();
        if ((god && (!backing || !mc.options.keyDown.isDown())) || (!god && (keys.jump() || !player.onGround()))) {
            resetBridge();
            return;
        }
        BlockPos gap = run.floor(player.blockPosition(), player.onGround(), player.tickCount);
        if (gap == null) {
            pitch.reset();
            return;
        }
        boolean airborne = !player.onGround();
        prepared = god && !airborne;

        var move = player.input.getMoveVector();
        var path = BridgePath.cells(player.getX(), player.getZ(), move.x, move.y, player.getYRot(), ahead.get());
        if (backing && preview.visible()) {
            marked = BridgePath.firstGap(path, gap.getY(), pos -> mc.level.getBlockState(pos).canBeReplaced());
        }

        var pending = retry.pending();
        if (pending != null) {
            if (mc.level.getBlockState(pending).isCollisionShapeFullBlock(mc.level, pending)) {
                if (god) run.confirmed(pending);
                marked = pending;
                tint = Tint.MINT;
                retry.resolved();
            } else if (!pending.closerThan(gap, 3)) retry.resolved();
            else if (pending.equals(gap)) blocked("Gap still open");
        }

        if (autoPitch.get() && backing && !airborne) {
            float current = player.getXRot();
            BridgePitch.Aim aim = mc.level.getBlockState(gap).canBeReplaced()
                ? BridgePitch.find(gap, player.getEyePosition(), player.getYRot(), player.blockInteractionRange(),
                    this::validSupport)
                : null;
            boolean aligned = aim != null && mc.hitResult instanceof BlockHitResult crosshair
                && aim.face().matches(crosshair);
            float next = current;
            float maxTurn = profile.get().pitch(turn.get());
            if (!aligned && aim != null) {
                next = pitch.toward(current, aim.pitch(), maxTurn);
            } else if (god && aim == null && validSupport(gap) && nearGap()) {
                var input = player.input.getMoveVector();
                float target = BridgeMode.approachPitch(player.getEyeY() - player.getY(),
                    player.getYRot(), input.x, input.y);
                next = pitch.toward(current, GodBridgeRun.linedUp(keys, player.getYRot()) ? 75.5f : target, maxTurn);
            }
            if (next != current) {
                player.setXRot(next);
                status = "Aiming";
                return;
            }
        } else if (!autoPitch.get() || !backing) {
            pitch.reset();
        }
        if (!ScaffoldGates.pitchAllows(player.getXRot(), pitchThreshold.get())) {
            blocked("Pitch threshold");
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit)) {
            blocked("No block in sight");
            return;
        }
        var face = new BridgeFace(hit.getBlockPos(), hit.getDirection());
        BlockPos pos = face.placement(hit, player.getEyePosition(), path, gap.getY());
        if (pos == null || !mc.level.getBlockState(pos).canBeReplaced()) {
            blocked("No exposed face on path");
            return;
        }
        marked = pos;
        tint = Tint.GOLD;
        if (!retry.ready(pos, player.tickCount)) {
            status = "Waiting to retry";
            return;
        }
        if (!validSupport(face.support()) || !player.isWithinBlockInteractionRange(face.support(), 0)) {
            blocked("Invalid or distant support");
            return;
        }

        var actual = PlacementLook.crosshair(mc, hit);
        if (actual == null) {
            blocked("Waiting for face");
            return;
        }
        InteractionHand hand = InteractionHand.MAIN_HAND;
        int slot = -1;
        if (!usable(player.getMainHandItem(), pos)) {
            if (!autoSwitch.get()) {
                blocked("No usable held block");
                return;
            }
            FindItemResult item = InvUtils.findInHotbar(stack -> usable(stack, pos));
            if (!item.found()) {
                blocked("No usable blocks");
                return;
            }
            if (item.isOffhand()) hand = InteractionHand.OFF_HAND;
            else if (item.isHotbar()) slot = item.slot();
            else return;
        }
        if (slot >= 0 && (InvUtils.previousSlot != -1 || !InvUtils.swap(slot, true))) {
            blocked("Hotbar busy");
            return;
        }
        try {
            var animation = player.getItemInHand(hand).getInteractAnimation();
            var result = mc.gameMode.useItemOn(player, hand, actual);
            if (swing.get() && result instanceof InteractionResult.Success success
                && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                player.swing(hand, animation, false);
            }
            retry.attempted(pos, player.tickCount, delay.get(), retryDelay.get());
            if (result instanceof InteractionResult.Success) status = "Placement attempted";
            else blocked("Placement rejected");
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
        if (block instanceof FallingBlock || !ScaffoldGates.blockAllowed(block, blocks.get(), excluded.get())) return false;
        var state = block.defaultBlockState();
        return !state.hasBlockEntity() && state.isSolidRender() && state.isCollisionShapeFullBlock(mc.level, pos);
    }
}
