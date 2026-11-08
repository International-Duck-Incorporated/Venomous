package net.venomous.modules.combat;

import java.util.List;
import java.util.Random;
import java.util.Set;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.entity.SortPriority;
import meteordevelopment.meteorclient.utils.entity.Target;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.VenomousAddon;
import net.venomous.utils.AimMath;
import net.venomous.utils.EntityPredict;
import net.venomous.utils.PreRotate;
import net.venomous.utils.RotationGcd;

// three aims in one module. camera moves the real camera towards a target in capped, grid-snapped
// steps, so the server sees what the player sees. bow spoofs the server rotation while a bow
// draws or a crossbow sits charged, vanilla fires the actual shot and the camera stays the
// player's own. rod intercepts the cast click, stages the rotation server-side and fires the cast
// in the movement packet's PRE phase, because a vanilla client interacts before it moves and the
// reverse order is what rotation checks read. silent aim used to be whole modules, now it is two
// enum constants
public class Aimbot extends Module {
    // arrows drag 0.99 per tick, so the flight takes about 5% longer than the no-drag math says
    private static final double DRAG_FACTOR = 1.05;

    // where along a player the hook should land, roughly the chest
    private static final double HOOK_AIM_HEIGHT = 0.9;

    // hook flight numbers, read out of the FishingHook bytecode. launch is 0.6 a tick, the air
    // branch applies gravity alone with no drag, and getDefaultGravity returns 0.03
    private static final double HOOK_SPEED = 0.6;
    private static final double HOOK_GRAVITY = 0.03;

    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgWhen = this.settings.createGroup("When");
    private final SettingGroup sgHumanlike = this.settings.createGroup("Humanlike");
    private final SettingGroup sgTargeting = this.settings.createGroup("Targeting");
    private final SettingGroup sgAnticheat = this.settings.createGroup("Anticheat / GCD");

    private final Setting<Mode> mode = this.sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Camera moves the real view, Bow and Rod spoof the server rotation and leave the camera alone.")
        .defaultValue(Mode.Camera)
        .build());

    private final Setting<Double> range = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("Aim range in blocks.")
        .defaultValue(20.0)
        .range(1.0, 50.0)
        .sliderMax(50.0)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Boolean> ignoreWalls = this.sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-walls")
        .description("Aim through walls.")
        .defaultValue(false)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Set<EntityType<?>>> targetEntities = this.sgGeneral.add(new EntityTypeListSetting.Builder()
        .name("target-entities")
        .description("Entities to aim at. Empty means all. Rod only ever considers players.")
        .visible(() -> this.mode.get() != Mode.Rod)
        .build());

    private final Setting<Double> fov = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("fov")
        .description("The whole cone, in degrees, inside which a target is considered. 360 aims at anything.")
        .defaultValue(180.0)
        .range(30.0, 360.0)
        .sliderMax(360.0)
        .visible(() -> this.mode.get() != Mode.Camera)
        .build());

    private final Setting<Double> distance = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("distance")
        .description("How far away a target may be, in blocks.")
        .defaultValue(6.0)
        .range(3.0, 30.0)
        .sliderMax(30.0)
        .visible(() -> this.mode.get() != Mode.Camera)
        .build());

    private final Setting<Integer> predictedTicks = this.sgGeneral.add(new IntSetting.Builder()
        .name("predicted-ticks")
        .description("How many ticks of the target's motion to aim ahead of. 0 computes the flight time from the projectile instead.")
        .defaultValue(0)
        .range(0, 20)
        .sliderMax(20)
        .visible(() -> this.mode.get() != Mode.Camera)
        .build());

    private final Setting<Boolean> aimInvis = this.sgGeneral.add(new BoolSetting.Builder()
        .name("aim-invis")
        .description("Also aim at invisible players.")
        .defaultValue(false)
        .visible(() -> this.mode.get() != Mode.Camera)
        .build());

    private final Setting<Boolean> ignoreServerTeammates = this.sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-server-teammates")
        .description("Never aim at players on your own scoreboard team, judged by vanilla's ally check. The friends list is separate and always respected.")
        .defaultValue(false)
        .visible(() -> this.mode.get() != Mode.Camera)
        .build());

    private final Setting<Boolean> clickAim = this.sgWhen.add(new BoolSetting.Builder()
        .name("click-aim")
        .description("Only aim while the attack key is held.")
        .defaultValue(false)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Boolean> checkBlockBreak = this.sgWhen.add(new BoolSetting.Builder()
        .name("check-block-break")
        .description("Don't aim while mining a block.")
        .defaultValue(true)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Boolean> limitToItems = this.sgWhen.add(new BoolSetting.Builder()
        .name("limit-to-items")
        .description("Only aim while holding a bow, crossbow or trident.")
        .defaultValue(false)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Double> speed = this.sgHumanlike.add(new DoubleSetting.Builder()
        .name("speed")
        .description("Aim speed in degrees per tick. Flicks peak around 40, tracking sustains far less.")
        .defaultValue(12.0)
        .range(2.0, 60.0)
        .sliderMax(60.0)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Boolean> predict = this.sgHumanlike.add(new BoolSetting.Builder()
        .name("predict")
        .description("Lead the target by its current motion and compensate arrow drop when holding a bow.")
        .defaultValue(true)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Boolean> jitter = this.sgHumanlike.add(new BoolSetting.Builder()
        .name("jitter")
        .description("Wobble the aim point a little every tick.")
        .defaultValue(false)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Target> aimTarget = this.sgHumanlike.add(new EnumSetting.Builder<Target>()
        .name("aim-target")
        .description("Which part of the entity to aim at.")
        .defaultValue(Target.Head)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<BodyPart> bodyPart = this.sgTargeting.add(new EnumSetting.Builder<BodyPart>()
        .name("body-part")
        .description("The part of the target's body to aim at.")
        .defaultValue(BodyPart.Chest)
        .visible(() -> this.mode.get() == Mode.Bow)
        .build());

    private final Setting<TargetPriority> targetPriority = this.sgTargeting.add(new EnumSetting.Builder<TargetPriority>()
        .name("target-priority")
        .description("How to pick which target to aim at.")
        .defaultValue(TargetPriority.Closest)
        .visible(() -> this.mode.get() == Mode.Bow)
        .build());

    private final Setting<Boolean> gcdFix = this.sgAnticheat.add(new BoolSetting.Builder()
        .name("gcd-fix")
        .description("Snap every aim step onto the mouse sensitivity grid.")
        .defaultValue(true)
        .visible(() -> this.mode.get() == Mode.Camera)
        .build());

    private final Setting<Boolean> fakeRotation = this.sgAnticheat.add(new BoolSetting.Builder()
        .name("fake-rotation")
        .description("Snap the spoofed rotation onto the mouse grid. Off sends angles no mouse makes.")
        .defaultValue(true)
        .visible(() -> this.mode.get() == Mode.Bow)
        .build());

    //state
    private final Random random = new Random();
    private Mode lastMode;

    // each mode keeps its own target, so a mode switch can never hand one path another's entity
    private Entity cameraTarget;
    private LivingEntity bowTarget;
    private Player rodTarget;

    public Aimbot() {
        super(VenomousAddon.CATEGORY, "aimbot", "Smooth, human-like aiming in three modes: camera moves the real view, bow and rod spoof the server rotation.");
    }

    @Override
    public void onActivate() {
        this.lastMode = this.mode.get();
        this.cameraTarget = null;
        this.bowTarget = null;
        this.rodTarget = null;
    }

    @Override
    public void onDeactivate() {
        this.cameraTarget = null;
        this.bowTarget = null;
        this.rodTarget = null;
        PreRotate.cancel(this);
    }

    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null) return;

        // a mode switch mid-stage must not let the old mode's queued cast or spoof outlive it
        if (this.lastMode != this.mode.get()) {
            this.lastMode = this.mode.get();
            this.cameraTarget = null;
            this.bowTarget = null;
            this.rodTarget = null;
            PreRotate.cancel(this);
        }

        switch (this.mode.get()) {
            case Camera -> this.tickCamera();
            case Bow -> this.tickBow();
            case Rod -> this.tickRod();
        }
    }

    //camera
    private void tickCamera() {
        if (this.mc.player.isDeadOrDying()) {
            this.cameraTarget = null;
            return;
        }

        if (!this.mayAimNow()) {
            this.cameraTarget = null;
            return;
        }

        // cheap gates first, the raycast only runs on what survived them
        this.cameraTarget = TargetUtils.get(entity -> {
            if (!entity.isAlive() || entity == this.mc.player) return false;

            Set<EntityType<?>> whitelist = this.targetEntities.get();
            if (!whitelist.isEmpty() && !whitelist.contains(entity.getType())) return false;
            if (entity instanceof Player player && !Friends.get().shouldAttack(player)) return false;
            if (!PlayerUtils.isWithin(entity, this.range.get())) return false;

            return this.ignoreWalls.get() || PlayerUtils.canSeeEntity(entity);
        }, SortPriority.LowestDistance);

        if (this.cameraTarget != null) {
            this.aim(this.cameraTarget);
        }
    }

    // a human view only moves when the human decides to. tracking something you are not fighting
    // is a behaviour no mouse produces
    private boolean mayAimNow() {
        if (this.mc.options == null) return false;

        boolean attackDown = this.mc.options.keyAttack.isDown();
        if (this.clickAim.get() && !attackDown) return false;

        // attack held while a break is in progress is mining, not fighting. isDestroying is the
        // real signal, it works in every gamemode
        if (this.checkBlockBreak.get() && attackDown
            && this.mc.hitResult instanceof BlockHitResult
            && this.mc.gameMode != null && this.mc.gameMode.isDestroying()) {
            return false;
        }

        return !this.limitToItems.get() || this.holdingProjectile();
    }

    private void aim(Entity target) {
        Vec3 eye = this.mc.player.getEyePosition();

        // one flight-time clock for the lead and the drop both, horizontal distance drives it
        ProjectileProfile profile = this.projectileProfile();
        double flight = 0.0;
        if (this.predict.get()) {
            double toTarget = Math.hypot(target.getX() - eye.x, target.getZ() - eye.z);
            flight = toTarget / profile.speed() * DRAG_FACTOR;
        }

        Vec3 point = this.aimPoint(target, flight);
        double dx = point.x - eye.x;
        double dy = point.y - eye.y;
        double dz = point.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));

        if (flight > 0.0 && this.holdingProjectile()) {
            // drop is quadratic in flight time, the old linear term undershot ~6x at 20 blocks
            double drop = 0.5 * profile.gravity() * flight * flight;
            pitch = (float) Math.toDegrees(-Math.atan2(dy + drop, horizontal));
        }

        if (this.jitter.get()) {
            yaw += (float) (this.random.nextGaussian() * 0.15);
            pitch += (float) (this.random.nextGaussian() * 0.10);
        }

        this.mc.player.setYRot(this.step(this.mc.player.getYRot(), yaw));
        this.mc.player.setXRot(this.step(this.mc.player.getXRot(), pitch));
    }

    // one capped step from current towards want, on the mouse grid when gcd-fix is on
    private float step(float current, float want) {
        float diff = (float) AimMath.wrapDegrees(want - current);
        float max = (float) (this.speed.get() + this.random.nextDouble() * 0.5);
        if (Math.abs(diff) > max) {
            diff = Math.signum(diff) * max;
        }

        if (!this.gcdFix.get()) {
            return current + diff;
        }

        return RotationGcd.quantizeFrom(this.mouseSensitivity(), current, current + diff);
    }

    private Vec3 aimPoint(Entity target, double flight) {
        Vec3 pos = target.position();

        if (flight > 0.0) {
            // lead by relative motion, the arrow inherits the player's velocity at launch, so a
            // matched sprint needs no lead at all
            Vec3 motion = target.getDeltaMovement().subtract(this.mc.player.getDeltaMovement());
            pos = pos.add(motion.x * flight, motion.y * flight, motion.z * flight);
        }

        double height = switch (this.aimTarget.get()) {
            case Body -> target.getEyeHeight() / 2.0;
            case Feet -> 0.1;
            case Head -> target.getEyeHeight();
        };

        return pos.add(0.0, height, 0.0);
    }

    private boolean holdingProjectile() {
        Item item = this.mc.player.getMainHandItem().getItem();
        return item == Items.BOW || item == Items.CROSSBOW || item == Items.TRIDENT;
    }

    private record ProjectileProfile(double speed, double gravity) {
    }

    // full charge numbers, the trident pair is a guess, measure it if it matters. the bow scales
    // with the draw because vanilla launches at power * 3.0 and refuses to loose below 0.1
    private ProjectileProfile projectileProfile() {
        Item item = this.mc.player.getMainHandItem().getItem();
        if (item == Items.CROSSBOW) return new ProjectileProfile(3.15, 0.05);
        if (item == Items.TRIDENT) return new ProjectileProfile(2.5, 0.02);
        if (item == Items.BOW) {
            // charge only means something mid-draw, before that assume the full shot the aim is for
            float charge = this.mc.player.isUsingItem()
                ? Math.max(BowItem.getPowerForTime(this.mc.player.getTicksUsingItem()), 0.1F)
                : 1.0F;
            return new ProjectileProfile(3.0 * charge, 0.05);
        }

        return new ProjectileProfile(3.0, 0.05);
    }

    //bow
    private void tickBow() {
        // a rotation stream from a dead player is badpackets-shaped, let go of the spoof instead
        if (this.mc.player.isDeadOrDying()) {
            this.bowTarget = null;
            PreRotate.followCameraYaw(this.mc.player.getYRot(), this.mc.player.getXRot());
            return;
        }

        if (this.mc.gui.screen() != null) {
            this.bowTarget = null;
            return;
        }

        ItemStack stack = this.mc.player.getMainHandItem();
        Item item = stack.getItem();

        // bow counts while pulling, crossbow sits charged. two different gates
        boolean drawing = item instanceof BowItem
            && (this.mc.options.keyUse.isDown() || this.mc.player.isUsingItem());
        boolean charged = item instanceof CrossbowItem && CrossbowItem.isCharged(stack);

        if (!drawing && !charged) {
            this.bowTarget = null;
            return;
        }

        LivingEntity picked = this.findConeTarget(false);
        if (picked == null) {
            this.bowTarget = null;
            // let go of the spoof. meteor re-sends the last staged rotation for a few ticks, and a
            // yaw no mouse produced next to real movement is a simulation flag
            PreRotate.followCameraYaw(this.mc.player.getYRot(), this.mc.player.getXRot());
            return;
        }

        this.bowTarget = picked;
        this.stageBow();
    }

    private void stageBow() {
        // one flight clock again, horizontal distance over the charge-aware arrow speed
        ProjectileProfile profile = this.projectileProfile();
        double horizontal = Math.hypot(this.bowTarget.getX() - this.mc.player.getX(),
            this.bowTarget.getZ() - this.mc.player.getZ());
        double flight = horizontal / profile.speed() * DRAG_FACTOR;

        double[] predicted = EntityPredict.predict(
            this.bowTarget.getX(), this.bowTarget.getY(), this.bowTarget.getZ(),
            this.bowTarget.getDeltaMovement().x, this.bowTarget.getDeltaMovement().y, this.bowTarget.getDeltaMovement().z,
            this.bowTarget.onGround(), this.leadTicks(flight));

        double aimY = switch (this.bodyPart.get()) {
            case Eyes -> predicted[1] + this.bowTarget.getEyeHeight() - 0.1;
            case Head -> predicted[1] + this.bowTarget.getBbHeight() - 0.1;
            case Chest -> predicted[1] + this.bowTarget.getBbHeight() * 0.5;
            case Feet -> predicted[1];
        };

        // the arrow falls while it flies, aim that much above the point or every shot lands low
        double drop = 0.5 * profile.gravity() * flight * flight;

        float yaw = AimMath.yawTo(predicted[0] - this.mc.player.getX(), predicted[2] - this.mc.player.getZ());
        float pitch = AimMath.pitchTo(this.mc.player.getX(), this.mc.player.getEyeY(), this.mc.player.getZ(),
            predicted[0], aimY + drop, predicted[2]);

        if (this.fakeRotation.get()) {
            // wrapped first, the short way round is what a real turn does. quantizeFrom promotes
            // a step that rounds to zero into one whole grid step
            yaw = this.snapYaw(yaw);
            pitch = this.snapPitch(pitch);
        }

        Rotations.rotate(yaw, pitch, 10, null);
    }

    //rod
    // intercepts the right click that would cast. cancelled only when a target is actually
    // picked, otherwise the cast is the player's own, exactly as they made it. an already-cast
    // rod is left alone. the second click reels in, and reeling is aimed at where the hook is,
    // not where a target will be
    @EventHandler
    private void onMouseClick(MouseClickEvent event) {
        if (this.mode.get() != Mode.Rod) return;
        if (event.action != KeyAction.Press || event.button() != 1) return;
        if (this.mc.player == null || this.mc.level == null || this.mc.gui.screen() != null) return;
        if (this.mc.player.isDeadOrDying() || this.mc.player.isSpectator()) return;
        if (!(this.mc.player.getMainHandItem().getItem() instanceof FishingRodItem)) return;
        if (this.mc.player.fishing != null) return;

        Player picked = (Player) this.findConeTarget(true);
        if (picked == null) return;

        this.rodTarget = picked;
        event.cancel();
        this.stageCast();
    }

    // a moving target moves the aim. staging once and waiting would cast at a position the target
    // has already left. a re-stage supersedes the previous entry on PreRotate, so only the newest
    // aim can ever fire
    private void tickRod() {
        if (this.mc.player.isDeadOrDying()) {
            this.rodTarget = null;
            PreRotate.cancel(this);
            return;
        }

        if (this.rodTarget == null) return;

        if (this.mc.player.fishing != null
            || this.rodTarget.isRemoved() || this.rodTarget.isDeadOrDying()) {
            this.rodTarget = null;
            PreRotate.cancel(this);
            return;
        }

        this.stageCast();
    }

    private void stageCast() {
        Player player = this.mc.player;
        double horizontal = Math.hypot(this.rodTarget.getX() - player.getX(),
            this.rodTarget.getZ() - player.getZ());
        double flight = horizontal / HOOK_SPEED;

        double[] predicted = EntityPredict.predict(
            this.rodTarget.getX(), this.rodTarget.getY(), this.rodTarget.getZ(),
            this.rodTarget.getDeltaMovement().x, this.rodTarget.getDeltaMovement().y, this.rodTarget.getDeltaMovement().z,
            this.rodTarget.onGround(), this.leadTicks(flight));

        // the hook arcs like everything else, at six blocks out the drop is already over a block
        double drop = 0.5 * HOOK_GRAVITY * flight * flight;

        float yaw = AimMath.yawTo(predicted[0] - player.getX(), predicted[2] - player.getZ());
        float pitch = AimMath.pitchTo(player.getX(), player.getEyeY(), player.getZ(),
            predicted[0], predicted[1] + HOOK_AIM_HEIGHT + drop, predicted[2]);

        // both axes are ours here, not the camera's, so both go on the grid
        PreRotate.rotateThen(this, this.snapYaw(yaw), this.snapPitch(pitch), this::cast);
    }

    // the cast itself, from a landed rotation, ahead of the movement packet
    private void cast() {
        // the click that stages this and the tick that fires it are not the same tick
        if (this.mc.gui.screen() != null) return;
        if (this.mc.player == null || this.mc.player.fishing != null) return;
        if (!(this.mc.player.getMainHandItem().getItem() instanceof FishingRodItem)) return;

        this.mc.gameMode.useItem(this.mc.player, InteractionHand.MAIN_HAND);
    }

    //cone scan
    // bow and rod pick from the same cone. alive, not you, not invisible unless asked, not a
    // teammate unless asked, inside the distance and inside the cone. rod narrows it to players
    // and always takes the closest, bow runs the whitelist and the priority setting
    private LivingEntity findConeTarget(boolean playersOnly) {
        double maxDistanceSq = this.distance.get() * this.distance.get();
        float cameraYaw = this.mc.player.getYRot();
        LivingEntity best = null;

        List<? extends LivingEntity> candidates = playersOnly
            ? this.mc.level.players()
            : this.mc.level.getEntitiesOfClass(LivingEntity.class,
                this.mc.player.getBoundingBox().inflate(this.distance.get()));

        for (LivingEntity candidate : candidates) {
            if (candidate == this.mc.player || candidate.isRemoved() || candidate.isDeadOrDying()) continue;
            if (!playersOnly) {
                Set<EntityType<?>> whitelist = this.targetEntities.get();
                if (!whitelist.isEmpty() && !whitelist.contains(candidate.getType())) continue;
            }
            if (!this.aimInvis.get() && candidate.isInvisible()) continue;

            // friends are never targets, same as the camera path. the team check is the server's, a different list
            if (candidate instanceof Player player) {
                if (!Friends.get().shouldAttack(player)) continue;
                if (this.ignoreServerTeammates.get() && this.mc.player.isAlliedTo(player)) continue;
            }

            double distanceSq = candidate.distanceToSqr(this.mc.player);
            if (distanceSq > maxDistanceSq) continue;

            float targetYaw = AimMath.yawTo(candidate.getX() - this.mc.player.getX(),
                candidate.getZ() - this.mc.player.getZ());
            if (!AimMath.withinFov(cameraYaw, targetYaw, this.fov.get())) continue;

            if (best == null || this.better(candidate, best, playersOnly)) {
                best = candidate;
            }
        }

        return best;
    }

    private boolean better(LivingEntity candidate, LivingEntity best, boolean playersOnly) {
        if (playersOnly) {
            return candidate.distanceToSqr(this.mc.player) < best.distanceToSqr(this.mc.player);
        }

        return switch (this.targetPriority.get()) {
            case LowestHealth -> candidate.getHealth() < best.getHealth();
            case HighestHealth -> candidate.getHealth() > best.getHealth();
            case Closest -> candidate.distanceToSqr(this.mc.player) < best.distanceToSqr(this.mc.player);
        };
    }

    // the slider wins when it is set, otherwise the projectile's own flight time decides
    private int leadTicks(double flight) {
        int override = this.predictedTicks.get();
        return override > 0 ? override : (int) Math.round(flight);
    }

    //grid
    private float snapYaw(float yaw) {
        // wrapped first, the short way round is what a real turn does
        float wrapped = (float) (Rotations.serverYaw + AimMath.wrapDegrees(yaw - Rotations.serverYaw));
        return RotationGcd.quantizeFrom(this.mouseSensitivity(), Rotations.serverYaw, wrapped);
    }

    private float snapPitch(float pitch) {
        return RotationGcd.quantizeFrom(this.mouseSensitivity(), Rotations.serverPitch, pitch);
    }

    private double mouseSensitivity() {
        return this.mc.options == null ? 0.0D : this.mc.options.sensitivity().get();
    }

    @Override
    public String getInfoString() {
        Entity shown = switch (this.mode.get()) {
            case Camera -> this.cameraTarget;
            case Bow -> this.bowTarget;
            case Rod -> this.rodTarget;
        };

        return shown != null ? shown.getName().getString() : null;
    }

    // names are serialized into configs, don't rename
    public enum Mode {
        Camera,
        Bow,
        Rod
    }

    public enum BodyPart {
        Eyes,
        Head,
        Chest,
        Feet
    }

    public enum TargetPriority {
        Closest,
        LowestHealth,
        HighestHealth
    }
}
