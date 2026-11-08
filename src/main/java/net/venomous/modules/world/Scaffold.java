package net.venomous.modules.world;

import java.util.List;
import java.util.Random;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.venomous.VenomousAddon;
import net.venomous.utils.AimHold;
import net.venomous.utils.GrimRay;
import net.venomous.utils.MovementMath;
import net.venomous.utils.PreRotate;
import net.venomous.utils.RotationGcd;
import net.venomous.utils.ScaffoldAim;
import net.venomous.utils.ScaffoldCadence;
import net.venomous.utils.ScaffoldGates;
import net.venomous.utils.SneakRepress;
import net.venomous.utils.SneakTiming;

public class Scaffold extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgGrim = this.settings.createGroup("Grim");
    private final SettingGroup sgTower = this.settings.createGroup("Tower");

    private final Setting<Scaffold.Technique> technique = this.sgGeneral.add(
        new EnumSetting.Builder<Scaffold.Technique>()
            .name("technique")
            .description("Bridging style / anticheat profile.")
            .defaultValue(Scaffold.Technique.GrimScaffold)
            .build()
    );

    private final Setting<Boolean> autoSneak = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("auto-sneak")
            .description("Sneak at block edges (eagle).")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> sneakDelay = this.sgGeneral.add(
        new IntSetting.Builder()
            .name("sneak-delay")
            .description("How long to keep the crouch after the edge clears, in ms.")
            .defaultValue(SneakTiming.DEFAULT_SNEAK_DELAY_MS)
            .range(0, 1000)
            .sliderMax(500)
            .build()
    );

    private final Setting<List<Block>> blockWhitelist = this.sgGeneral.add(
        new BlockListSetting.Builder()
            .name("block-whitelist")
            .description("Only place these blocks. Empty means all.")
            .build()
    );

    private final Setting<List<Block>> blockBlacklist = this.sgGeneral.add(
        new BlockListSetting.Builder()
            .name("block-blacklist")
            .description("Never place these blocks. Beats the whitelist.")
            .build()
    );

    private final Setting<Boolean> pitchCheck = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("pitch-check")
            .description("Only place while looking down towards the bridge.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> pitchThreshold = this.sgGeneral.add(
        new IntSetting.Builder()
            .name("pitch-threshold")
            .description("Downward pitch needed before placing, degrees. 0 disables.")
            .defaultValue(0)
            .range(0, 90)
            .sliderMax(90)
            .build()
    );

    private final Setting<Boolean> sameY = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("same-y")
            .description("Hold the row level while airborne. Off follows the jump up and builds a staircase instead.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> swing = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("swing")
            .description("Swing hand when placing.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> autoBlockSwitch = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("auto-block-switch")
            .description("Switch to blocks automatically.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> rotate = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("rotate")
            .description("Spoof the pitch server-side so the placement ray reaches the block. The yaw stays yours.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> placeDelay = this.sgGeneral.add(
        new IntSetting.Builder()
            .name("place-delay")
            .description("Ticks between placements, enforced as wall clock. Floored at AntiCheat-Addition's "
                + (int) ScaffoldCadence.ACADDITION_MIN_STRAIGHT_DELAY_MS + "ms straight-bridge minimum.")
            .defaultValue(ScaffoldCadence.DEFAULT_PLACE_DELAY)
            .range(1, 10)
            .sliderMax(10)
            .build()
    );

    private final Setting<Boolean> grimUseScaffolding = this.sgGrim.add(
        new BoolSetting.Builder()
            .name("grim-use-scaffolding")
            .description("Prefer scaffolding blocks when available.")
            .defaultValue(false)
            .visible(() -> this.technique.get() == Scaffold.Technique.GrimScaffold)
            .build()
    );

    private final Setting<Boolean> tower = this.sgTower.add(
        new BoolSetting.Builder()
            .name("tower")
            .description("Tower up when looking up.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> towerDelay = this.sgTower.add(
        new IntSetting.Builder()
            .name("tower-delay")
            .description("Delay between tower jumps.")
            .defaultValue(3)
            .range(1, 10)
            .visible(this.tower::get)
            .build()
    );

    // the yaw is never spoofed: grim's movement prediction rotates its candidate directions by the
    // yaw in the packet and the client walks along its camera yaw, so the two must match or
    // Simulation flags (1mm) and teleports you back (10mm). pitch is the only axis the module spends
    private static final float AIM_SMOOTH_PITCH = 0.5F;

    // keeps the rotation from repeating exactly (grim AimDuplicateLook); sine not random so deltas
    // stay smooth. rides on the output only - smoothedPitch itself stays wobble-free
    private static final float PITCH_WOBBLE = 0.08F;
    private static final double WOBBLE_FREQ = 0.7D;

    // looking up past this means tower
    private static final float TOWER_PITCH = -75.0F;

    // rotation priority for placements; PreRotate hands Meteor the same number
    private static final int PLACE_PRIORITY = 10;

    // a failed placement retries soon: the cell can become placeable the moment the block arrives
    private static final long RETRY_DELAY_MS = 50L;

    // how long a staged aim keeps the server rotation refreshed: one jump plus its landing
    private static final long CAMERA_FOLLOW_MS = 1000L;

    // shared not-found result
    private static final FindItemResult NO_BLOCK = new FindItemResult(-1, 0);

    //state
    private int towerTicks = 0;
    private int scaffoldCount = 0;

    // wall clock, not ticks: 5 ticks is 250ms at 20fps and 1250ms at 4fps, longer than a jump.
    // a tick-counted cooldown once kept a player inside the window mid-jump and they fell off the bridge
    private long nextPlaceAtMs = 0L;

    // last placement that actually left the client; sneak and aim timing measure from here, 0 = none yet
    private long lastPlaceAtMs = 0L;

    private float smoothedPitch = Float.NaN;

    // clamped copy of smoothedPitch without wobble; follow-camera re-wobbles from here
    private float basePitch = Float.NaN;

    private boolean managedSneak = false;
    private long sneakHeldSinceMs = 0L;
    private boolean previousSneakDown = false;
    private int targetY = -1;

    // rotation the server held last tick; grim tests its candidates against it too
    private float lastServerYaw = 0.0F;
    private float lastServerPitch = 0.0F;

    // camera-follow memory: the pitch of the last staged aim, and when it was staged
    private float stagedPitch = 0.0F;
    private long stagedAtMs = 0L;
    private Scaffold.Technique lastTechnique = null;
    private final Random random = new Random();

    public Scaffold() {
        super(VenomousAddon.CATEGORY, "v-scaffold", "Scaffold & Bridge bypasses for Grim, NCP, and fast bridging.");
    }

    @Override
    public void onActivate() {
        this.towerTicks = 0;
        this.scaffoldCount = 0;
        this.nextPlaceAtMs = 0L;
        this.lastPlaceAtMs = 0L;
        this.stagedAtMs = 0L;
        this.managedSneak = false;
        this.previousSneakDown = false;
        this.lastTechnique = null;
        this.lastServerYaw = 0.0F;
        this.lastServerPitch = 0.0F;
        this.stagedPitch = 0.0F;
        this.smoothedPitch = Float.NaN;
        this.basePitch = Float.NaN;
        this.targetY = this.mc.player != null ? this.mc.player.blockPosition().getY() - 1 : -1;
    }

    @Override
    public void onDeactivate() {
        this.releaseManagedSneak();
        this.nextPlaceAtMs = 0L;
        this.lastPlaceAtMs = 0L;
        this.stagedAtMs = 0L;
        this.smoothedPitch = Float.NaN;
        this.basePitch = Float.NaN;
        this.lastTechnique = null;
        this.targetY = -1;
    }

    // per-technique cadence on top of place-delay; VapeBridge runs a bit faster
    private int techniqueDelay() {
        int base = Math.max(1, this.placeDelay.get());
        return switch (this.technique.get()) {
            case VapeBridge -> Math.max(1, base - 2);
            default -> base;
        };
    }

    //main tick
    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null) return;

        this.scaffoldCount++;

        Scaffold.Technique selected = this.technique.get();
        if (selected != this.lastTechnique) {
            this.releaseManagedSneak();
            this.nextPlaceAtMs = 0L;
            // new profile, new aim
            this.stagedAtMs = 0L;
            this.smoothedPitch = Float.NaN;
            this.basePitch = Float.NaN;
            this.lastTechnique = selected;
        }

        // hold the row level while airborne: following the jump key builds a column, the row stops
        // growing and you walk off the end of it. climbing a ledge still works, the level follows on landing
        if (this.targetY == -1 || this.mc.player.onGround() || !this.sameY.get()) {
            this.targetY = this.mc.player.blockPosition().getY() - 1;
        }

        if (selected == Scaffold.Technique.GrimScaffold) {
            this.tickGrim();
        } else {
            // the bridge modes used to snap yaw/pitch and place a cell ahead of the player; they
            // all run the standard underfoot path now
            this.tickStandardMode();
        }
    }

    private void tickStandardMode() {
        FindItemResult block = this.findBlock();
        if (!block.found()) {
            // no block this tick: don't leave the crouch latched or the server rotation stale
            this.releaseManagedSneak();
            this.followCamera();
            return;
        }

        if (this.tower.get() && this.mc.player.getXRot() < TOWER_PITCH) {
            // crouch must be off before jumping
            this.releaseManagedSneak();
            this.doTower(block);
            return;
        }

        BlockPos placePos = this.getPlacePos();
        if (placePos == null) {
            this.releaseManagedSneak();
            this.followCamera();
            return;
        }

        // sneak is strictly opt-in: forcing it put sneaking=true on every grim PacketOrderE/F flag
        this.updateManagedSneak(this.autoSneak.get() && this.isOverEdge());

        if (this.rotate.get()) {
            this.aimAndPlace(placePos, block);
        } else {
            this.place(placePos, block);
        }
    }

    // grim profile: same path, no tower
    private void tickGrim() {
        FindItemResult block = this.findBlock();
        BlockPos target = this.getPlacePos();
        if (target == null || !block.found()) {
            this.releaseManagedSneak();
            this.followCamera();
            return;
        }

        this.updateManagedSneak(this.autoSneak.get() && this.isOverEdge());

        if (!this.rotate.get()) {
            this.place(target, block);
        } else {
            this.aimAndPlace(target, block);
        }
    }

    private Vec3 movementDirection() {
        double forward = (this.mc.options.keyUp.isDown() ? 1 : 0) - (this.mc.options.keyDown.isDown() ? 1 : 0);
        double strafe = (this.mc.options.keyLeft.isDown() ? 1 : 0) - (this.mc.options.keyRight.isDown() ? 1 : 0);
        if (forward == 0.0 && strafe == 0.0) {
            return Vec3.ZERO;
        }

        double[] vel = MovementMath.velocity(this.mc.player.getYRot(), forward, strafe, 1.0);
        return new Vec3(vel[0], 0.0, vel[1]);
    }

    //aim
    // aims at pos without moving the camera; the placement defers to the movement packet's PRE
    // phase and only goes out once the server rotation actually reaches the block
    private void aimAndPlace(BlockPos pos, FindItemResult block) {
        // a free cell with no support face is not a target: clicking it is grim's AirLiquidPlace
        Direction side = BlockUtils.getPlaceSide(pos);
        if (side == null || !BlockUtils.canPlace(pos)) {
            this.followCamera();
            return;
        }

        // the block the placement clicks; grim's RotationPlace ray-traces against this one. the
        // side is fetched once and passed on: a second getPlaceSide could resolve a different face
        BlockPos support = pos.relative(side);

        float[] face = this.aimRotation(pos, side);

        this.lastServerYaw = Rotations.serverYaw;
        this.lastServerPitch = Rotations.serverPitch;

        // snap the pitch step onto the mouse grid measured from what the server already holds:
        // checks validate the delta between rotations, and smoothing + wobble land between grid lines
        this.stagedPitch = RotationGcd.quantizeFrom(
            this.mouseSensitivity(), Rotations.serverPitch, face[1]);

        this.stagedAtMs = nowMs();

        // wait on the pitch only: the yaw is the player's own and moves with the mouse, and the
        // action is discarded after 5 ticks
        PreRotate.rotateThenOnPitch(this, face[0], this.stagedPitch, () -> {
            if (this.rayReachesSupport(support)) {
                this.place(pos, block);
            }
        });
    }

    // the rotation the server is told: the camera's own yaw + a pitch aimed at the face centre.
    // side comes validated from aimAndPlace
    private float[] aimRotation(BlockPos pos, Direction side) {
        Vec3 eyes = this.mc.player.getEyePosition();

        double[] normal = { side.getStepX(), side.getStepY(), side.getStepZ() };
        double[] point = ScaffoldAim.aimPoint(pos.getX(), pos.getY(), pos.getZ(), normal, 0.5);
        float pitch = ScaffoldAim.pitchToPoint(eyes.x, eyes.y, eyes.z, point[0], point[1], point[2]);

        // NaN test, not ==: NaN is never equal to itself. while a hold is active the chase rests
        // (see AimHold); a staged placement turns the hold off because then the pitch has to work
        if (Float.isNaN(this.smoothedPitch)) {
            this.smoothedPitch = pitch;
        } else if (!this.holdsPitch()) {
            this.smoothedPitch += (pitch - this.smoothedPitch) * AIM_SMOOTH_PITCH;
        }

        this.basePitch = clamp(this.smoothedPitch, -90.0F, 90.0F);

        // wobble rides on the output only, never back into the ema
        float out = clamp(this.basePitch + PITCH_WOBBLE * (float) Math.sin(this.scaffoldCount * WOBBLE_FREQ),
            -90.0F, 90.0F);

        // the yaw is the player's own, exactly as the camera has it
        return new float[] {this.mc.player.getYRot(), out};
    }

    // the same question grim's RotationPlace asks, at the moment it asks it. an angle tolerance
    // can't replace it: the face is nearly underfoot, the ray is steep, and 2 degrees of pitch
    // error moves the hit half a block
    private boolean rayReachesSupport(BlockPos support) {
        if (this.mc.player == null) return false;

        Vec3 eye = this.mc.player.getEyePosition();

        return GrimRay.rotationPlaceWouldPass(eye.x, eye.z, this.mc.player.getY(),
            Rotations.serverYaw, Rotations.serverPitch, this.lastServerYaw, this.lastServerPitch,
            support.getX(), support.getY(), support.getZ(),
            support.getX() + 1.0D, support.getY() + 1.0D, support.getZ() + 1.0D);
    }

    // on a tick with nothing to aim at, re-stage the rotation on the camera's live yaw. meteor
    // re-sends the last staged rotation for up to rotationHoldTicks (4) when no fresh one arrives,
    // against a walk the mouse already moved on: grim Simulation flags, 119 of that shape in one log
    private void followCamera() {
        if (!this.rotate.get()) return;
        if (!PreRotate.hasPending(this) && nowMs() - this.stagedAtMs > CAMERA_FOLLOW_MS) return;

        // one wobble on the clean base pitch: stagedPitch already carries the aim's wobble,
        // adding it there again would double the amplitude
        float base = Float.isNaN(this.basePitch) ? this.stagedPitch : this.basePitch;
        float pitch = clamp(base + PITCH_WOBBLE * (float) Math.sin(this.scaffoldCount * WOBBLE_FREQ),
            -90.0F, 90.0F);

        // onto the mouse grid so the held rotation steps legally and never repeats exactly
        pitch = RotationGcd.quantizeFrom(this.mouseSensitivity(), Rotations.serverPitch, pitch);

        PreRotate.followCameraYaw(this.mc.player.getYRot(), pitch);
    }

    //placement
    // only the cell underfoot. a sideways candidate means clicking a side face the eye is not on
    // the outward side of: grim's PositionPlace ("placed against a hidden face"), 11 in one log
    private BlockPos getPlacePos() {
        BlockPos feet = this.mc.player.blockPosition();
        BlockPos below = new BlockPos(feet.getX(), this.blockY(), feet.getZ());
        return this.isSupported(below) ? below : null;
    }

    // canPlace alone is true for a free cell with nothing to place against; requiring a side means
    // the caller moves on instead of retrying a dead cell forever
    private boolean isSupported(BlockPos pos) {
        return ScaffoldAim.hasSupport(
            BlockUtils.canPlace(pos), BlockUtils.getPlaceSide(pos) != null);
    }

    private int blockY() {
        return this.targetY != -1 ? this.targetY : this.mc.player.blockPosition().getY() - 1;
    }

    private void doTower(FindItemResult block) {
        BlockPos below = this.mc.player.blockPosition().below();

        if (this.mc.level.getBlockState(below).isAir()) {
            if (!this.place(below, block)) {
                // don't advance the cadence on a failed placement, and don't jump over a cell
                // that never got filled
                this.towerTicks = 0;
                return;
            }
        }

        this.towerTicks++;
        if (this.mc.player.onGround() && this.towerTicks % this.towerDelay.get() == 0) {
            this.mc.player.jumpFromGround();
        }
    }

    // places without touching rotation. BlockUtils.place with rotate=true runs its callback on
    // POST, after the movement packet: "attacking/placing on POST" per AntiCheat-Addition.
    // rotate-and-place always goes through aimAndPlace, which defers to PRE
    private boolean place(BlockPos pos, FindItemResult block) {
        if (this.mc.player == null || this.mc.level == null || !block.found()) {
            return false;
        }

        long now = nowMs();
        if (now < this.nextPlaceAtMs) {
            return false;
        }

        int delay = this.techniqueDelay();
        double gap = ScaffoldCadence.delayMillis(delay, this.random.nextInt(ScaffoldCadence.CADENCE_JITTER_MS + 1));

        if (this.isSupported(pos)) {
            if (BlockUtils.place(pos, block, false, PLACE_PRIORITY, this.swing.get(), true)) {
                this.nextPlaceAtMs = now + (long) gap;
                // crouch and aim timing measure from the placement that left, not from the attempt
                this.lastPlaceAtMs = now;
                return true;
            }
        }

        this.nextPlaceAtMs = now + RETRY_DELAY_MS;
        return false;
    }

    private boolean isPlaceableBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
        return ScaffoldGates.blockAllowed(blockItem.getBlock(),
            this.blockWhitelist.get(), this.blockBlacklist.get());
    }

    private boolean pitchAllowsPlacing() {
        if (!this.pitchCheck.get() || this.mc.player == null) return true;
        return ScaffoldGates.pitchAllows(this.mc.player.getXRot(), this.pitchThreshold.get());
    }

    // keep the held slot when it already works. rescanning every tick swapped the slot right
    // before every place, and grim's PacketOrderE flags a HELD_ITEM_CHANGE inside a live action
    private FindItemResult findBlock() {
        if (!this.pitchAllowsPlacing()) {
            return NO_BLOCK;
        }

        ItemStack held = this.mc.player.getMainHandItem();
        if (this.isPlaceableBlock(held)) {
            return new FindItemResult(this.mc.player.getInventory().getSelectedSlot(),
                held.getCount());
        }

        if (!this.autoBlockSwitch.get()) {
            return NO_BLOCK;
        }

        if (this.technique.get() == Scaffold.Technique.GrimScaffold && this.grimUseScaffolding.get()
            && ScaffoldGates.blockAllowed(Blocks.SCAFFOLDING, this.blockWhitelist.get(), this.blockBlacklist.get())) {
            FindItemResult scaffold = InvUtils.findInHotbar(Items.SCAFFOLDING);
            if (scaffold.found()) {
                return scaffold;
            }
        }

        return InvUtils.findInHotbar(this::isPlaceableBlock);
    }

    //sneak
    private void pressManagedSneak() {
        if (!this.managedSneak) {
            this.previousSneakDown = this.mc.options.keyShift.isDown();
            this.sneakHeldSinceMs = nowMs();
        }

        this.managedSneak = true;
        this.mc.options.keyShift.setDown(true);
    }

    private void releaseManagedSneak() {
        if (this.managedSneak) {
            this.mc.options.keyShift.setDown(this.previousSneakDown);
        }

        this.managedSneak = false;
        this.previousSneakDown = false;
        this.sneakHeldSinceMs = 0L;
    }

    // crouch at the edge and keep holding for sneak-delay after it clears (see SneakTiming)
    private void updateManagedSneak(boolean atEdge) {
        // the crouch must not change on a tick where a placement goes out: the server cancels any
        // action inside the sneak-start window (grim PacketOrderF) and the desync cost 0.15 blocks in a live log
        if (PreRotate.hasPending(this)) return;

        boolean onGround = this.mc.player != null && this.mc.player.onGround();
        long heldFor = this.managedSneak && this.sneakHeldSinceMs > 0L
            ? Math.max(0L, nowMs() - this.sneakHeldSinceMs)
            : 0L;

        if (SneakTiming.shouldHold(atEdge, onGround, this.managedSneak, heldFor, this.sneakDelay.get())) {
            // only a fresh press waits out the repress delay; an already-down key is holding, not
            // pressing, and a release is never delayed
            if (this.managedSneak || SneakRepress.allowsPress(this.msSinceLastPlacement(),
                SneakRepress.DEFAULT_DELAY_MS)) {
                this.pressManagedSneak();
            }
        } else {
            this.releaseManagedSneak();
        }
    }

    // very large before the first placement so nothing downstream needs a special case
    private long msSinceLastPlacement() {
        if (this.lastPlaceAtMs == 0L) return Long.MAX_VALUE / 2L;
        return Math.max(0L, nowMs() - this.lastPlaceAtMs);
    }

    private boolean holdsPitch() {
        return AimHold.shouldHold(
            PreRotate.hasPending(this),
            this.msSinceLastPlacement(),
            this.mc.player.isSprinting(),
            !this.movementDirection().equals(Vec3.ZERO));
    }

    //misc
    // the same curve the client turns mouse counts through, 0..1
    private double mouseSensitivity() {
        return this.mc.options == null ? 0.0D : this.mc.options.sensitivity().get();
    }

    // wall clock; getGameTime() counts ticks, not ms
    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    private boolean isOverEdge() {
        return this.mc.level.getBlockState(this.mc.player.blockPosition().below()).isAir();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public String getInfoString() {
        return this.technique.get().name();
    }

    // names are serialized into configs, don't rename
    public enum Technique {
        GrimScaffold,
        AutoSneak,
        BridgeMacro,
        VapeBridge,
        NCPNormal,
        Normal;
    }
}
