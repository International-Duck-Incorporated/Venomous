package net.venomous.modules.combat;

import java.util.Set;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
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
import meteordevelopment.meteorclient.utils.player.SwingMode;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.VenomousAddon;
import net.venomous.utils.CombatContext;
import net.venomous.utils.CombatContext.TargetPriority;
import net.venomous.utils.FakeFallPackets;
import net.venomous.utils.SafeLanding;
import net.venomous.utils.SlamTrajectory;

// mace smash damage scales with fall distance, so the module manufactures one: slam launches you
// above the target and drops you on it, fakefall spoofs the fall with two position packets instead
public class MaceKill extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.createGroup("General");
    private final SettingGroup sgTarget = this.settings.createGroup("Targeting");
    private final SettingGroup sgVelocity = this.settings.createGroup("Velocity");
    private final SettingGroup sgSafety = this.settings.createGroup("Safety");

    private final Setting<MaceKill.Mode> mode = this.sgGeneral.add(
        new EnumSetting.Builder<MaceKill.Mode>()
            .name("mode")
            .description("Slam launches you above the target, FakeFall spoofs the fall with packets.")
            .defaultValue(MaceKill.Mode.Slam)
            .build()
    );

    private final Setting<Integer> fakeFallHeight = this.sgGeneral.add(
        new IntSetting.Builder()
            .name("fake-fall-height")
            .description("Fall height to spoof, in blocks.")
            .defaultValue(22)
            .range(1, 170)
            .sliderMax(170)
            .visible(() -> this.mode.get() == MaceKill.Mode.FakeFall)
            .build()
    );

    private final Setting<Boolean> fakeFallOnlyOnGround = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("fake-fall-only-on-ground")
            .description("Only spoof while on the ground.")
            .defaultValue(true)
            .visible(() -> this.mode.get() == MaceKill.Mode.FakeFall)
            .build()
    );

    private final Setting<Boolean> swingHand = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("swing-hand")
            .description("Swing with the attack.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> chatFlush = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("chat-feedback")
            .description("Print the smash distance in chat.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Double> maxRange = this.sgTarget.add(
        new DoubleSetting.Builder()
            .name("max-range")
            .description("Target range in blocks.")
            .defaultValue(256.0)
            .min(0.0)
            .sliderMax(512.0)
            .build()
    );

    private final Setting<MaceKill.TargetListMode> targetListMode = this.sgTarget.add(
        new EnumSetting.Builder<MaceKill.TargetListMode>()
            .name("target-list-mode")
            .description("Whitelist = only these, blacklist = never these.")
            .defaultValue(MaceKill.TargetListMode.Blacklist)
            .build()
    );

    private final Setting<Set<EntityType<?>>> targetEntities = this.sgTarget.add(
        new EntityTypeListSetting.Builder()
            .name("target-entities")
            .description("The entity types the list mode applies to.")
            .onlyAttackable()
            .build()
    );

    private final Setting<Boolean> ignoreFriends = this.sgTarget.add(
        new BoolSetting.Builder()
            .name("ignore-friends")
            .description("Don't attack friends.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> stopOnTarget = this.sgTarget.add(
        new BoolSetting.Builder()
            .name("stop-on-target")
            .description("Kill velocity when you reach the target.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Double> stopDistance = this.sgTarget.add(
        new DoubleSetting.Builder()
            .name("stop-distance")
            .description("Hitbox inflation for the attack check.")
            .defaultValue(2.0)
            .min(0.0)
            .sliderMax(10.0)
            .visible(this.stopOnTarget::get)
            .build()
    );

    private final Setting<Double> aboveHeight = this.sgVelocity.add(
        new DoubleSetting.Builder()
            .name("above-height")
            .description("Blocks above the target to launch to.")
            .defaultValue(22.0)
            .min(5.0)
            .sliderMax(100.0)
            .build()
    );

    private final Setting<Double> velocitySpeed = this.sgVelocity.add(
        new DoubleSetting.Builder()
            .name("velocity-speed")
            .description("Multiplier on all velocity.")
            .defaultValue(1.0)
            .min(0.25)
            .sliderMax(5.0)
            .build()
    );

    private final Setting<Double> upwardSpeed = this.sgVelocity.add(
        new DoubleSetting.Builder()
            .name("upward-speed")
            .description("Base upward velocity during launch.")
            .defaultValue(2.5)
            .min(0.5)
            .sliderMax(10.0)
            .build()
    );

    private final Setting<Double> downwardSpeed = this.sgVelocity.add(
        new DoubleSetting.Builder()
            .name("downward-speed")
            .description("Base downward velocity during the slam.")
            .defaultValue(5.0)
            .min(1.0)
            .sliderMax(15.0)
            .build()
    );

    private final Setting<Double> nearTargetThreshold = this.sgVelocity.add(
        new DoubleSetting.Builder()
            .name("near-threshold")
            .description("Distance to the above-point at which the slam starts.")
            .defaultValue(3.0)
            .min(1.0)
            .sliderMax(15.0)
            .build()
    );

    private final Setting<Boolean> useOffset = this.sgSafety.add(
        new BoolSetting.Builder()
            .name("safe-offset")
            .description("Nudge off the landing spot after the hit so the fall doesn't get booked as damage.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Double> offsetHorizontal = this.sgSafety.add(
        new DoubleSetting.Builder()
            .name("horizontal-offset")
            .description("Horizontal nudge.")
            .defaultValue(0.05)
            .min(0.0)
            .sliderMax(0.99)
            .visible(this.useOffset::get)
            .build()
    );

    private final Setting<Double> offsetY = this.sgSafety.add(
        new DoubleSetting.Builder()
            .name("y-offset")
            .description("Vertical nudge.")
            .defaultValue(0.01)
            .min(0.0)
            .sliderMax(0.99)
            .visible(this.useOffset::get)
            .build()
    );

    //state
    private Phase phase = Phase.IDLE;
    private LivingEntity killTarget;
    private Vec3 aboveTargetPos;
    private boolean hasAttacked;
    private int attackCooldown;
    private Vec3 previousPos;
    private int phaseTicks;

    public MaceKill() {
        super(VenomousAddon.CATEGORY, "mace-kill", "Launches you above the target and slams down with the mace, or spoofs the fall with packets.");
    }

    @Override
    public void onActivate() {
        this.resetState();
    }

    @Override
    public void onDeactivate() {
        this.resetState();
    }

    private void resetState() {
        if (this.phase != Phase.IDLE && this.mc.player != null) {
            this.mc.player.setDeltaMovement(Vec3.ZERO);
            this.mc.player.setSprinting(false);
        }

        this.phase = Phase.IDLE;
        this.killTarget = null;
        this.aboveTargetPos = null;
        this.hasAttacked = false;
        this.attackCooldown = 0;
        this.previousPos = null;
        this.phaseTicks = 0;
    }

    private boolean isHoldingMace() {
        return this.mc.player != null && this.mc.player.getMainHandItem().getItem() == Items.MACE;
    }

    //fakefall
    @EventHandler
    private void onAttackEntity(AttackEntityEvent event) {
        if (this.mode.get() != Mode.FakeFall) return;
        if (this.mc.player == null || this.mc.level == null || this.mc.player.connection == null) return;
        if (!this.isHoldingMace()) return;
        if (this.fakeFallOnlyOnGround.get() && !this.mc.player.onGround()) return;

        int height = this.determineFakeFallHeight();
        if (height <= 0) return;

        FakeFallPackets.sendFakeFall(this.mc.player, height);
    }

    // biggest spoof height that isn't inside blocks
    private int determineFakeFallHeight() {
        AABB box = this.mc.player.getBoundingBox();
        for (int i = this.fakeFallHeight.get(); i >= 1; i--) {
            if (this.mc.level.noBlockCollision(this.mc.player, box.move(0.0, i, 0.0))) {
                return i;
            }
        }

        return 0;
    }

    //slam
    @EventHandler
    private void onTick(Pre event) {
        if (this.mode.get() != Mode.Slam) {
            if (this.phase != Phase.IDLE) this.resetState();
            return;
        }

        if (this.mc.player == null || this.mc.level == null || this.mc.player.isPassenger()) return;

        if (!this.isHoldingMace()) {
            this.resetState();
            return;
        }

        if (this.attackCooldown > 0) {
            this.attackCooldown--;
            return;
        }

        switch (this.phase) {
            case IDLE -> this.tickIdle();
            case LAUNCHING_UP -> this.tickLaunching();
            case SLAMMING_DOWN -> this.tickSlamming();
        }
    }

    private void tickIdle() {
        this.killTarget = this.findTarget();
        if (this.killTarget == null) return;

        Vec3 targetCenter = this.killTarget.getBoundingBox().getCenter();
        this.aboveTargetPos = SlamTrajectory.clampAboveTarget(targetCenter, this.aboveHeight.get(), this.mc.level);

        // clampAboveTarget already caps at the world ceiling; don't launch when the clamped point
        // leaves less than 5 blocks of climb (the old check compared against the ceiling again and
        // could never fire)
        if (this.aboveTargetPos.y >= this.mc.level.getMaxY() - 1
            && this.aboveTargetPos.y - this.mc.player.getY() < 5.0) {
            this.killTarget = null;
            this.aboveTargetPos = null;
            return;
        }

        this.hasAttacked = false;
        this.previousPos = this.mc.player.position();
        this.phaseTicks = 0;
        this.phase = Phase.LAUNCHING_UP;
    }

    private void tickLaunching() {
        if (this.targetLost()) {
            this.resetState();
            return;
        }

        this.phaseTicks++;
        this.aboveTargetPos = SlamTrajectory.clampAboveTarget(
            this.killTarget.getBoundingBox().getCenter(), this.aboveHeight.get(), this.mc.level);

        double distToAbove = this.mc.player.position().distanceTo(this.aboveTargetPos);
        double verticalRemaining = this.aboveTargetPos.y - this.mc.player.getY();
        if (verticalRemaining <= 0.75 || distToAbove <= this.nearTargetThreshold.get()
            || this.phaseTicks >= SlamTrajectory.getMaxLaunchTicks(this.aboveHeight.get(), this.upwardSpeed.get())) {
            this.startSlam();
            this.applySlamVelocity();
            return;
        }

        this.rotateToTarget(this.killTarget);
        this.applyLaunchVelocity();
    }

    private void tickSlamming() {
        if (this.targetLost()) {
            this.resetState();
            return;
        }

        this.phaseTicks++;
        this.rotateToTarget(this.killTarget);
        this.applySlamVelocity();

        if (!this.hasAttacked && this.shouldAttack(this.killTarget)) {
            this.finishAttack(this.killTarget);
            return;
        }

        // give up: drifted too far, fell past the target or ran out of ticks
        double distToTarget = this.mc.player.position().distanceTo(this.killTarget.getBoundingBox().getCenter());
        if (distToTarget > this.maxRange.get() * 1.5
            || this.mc.player.getY() < this.killTarget.getBoundingBox().minY - 8.0
            || this.phaseTicks >= SlamTrajectory.getMaxSlamTicks(this.aboveHeight.get(), this.downwardSpeed.get())) {
            this.resetState();
        }
    }

    private boolean targetLost() {
        return this.killTarget == null || !this.killTarget.isAlive() || !this.isValidTarget(this.killTarget);
    }

    // keep the crosshair on the target between ticks; writes the camera directly, the view is not
    // yours mid-slam
    @EventHandler
    private void onRender(Render3DEvent event) {
        if (this.mc.player == null || this.mc.level == null) return;

        if (this.isHoldingMace() && this.killTarget != null && this.killTarget.isAlive()) {
            this.rotateToTarget(this.killTarget);
        }
    }

    private void startSlam() {
        this.phase = Phase.SLAMMING_DOWN;
        this.phaseTicks = 0;
        // sprint for the smash
        this.mc.player.setSprinting(true);
    }

    private void applyLaunchVelocity() {
        if (this.aboveTargetPos == null) return;

        Vec3 delta = this.aboveTargetPos.subtract(this.mc.player.position());
        Vec3 velocity = SlamTrajectory.computeLaunchVelocity(delta, this.velocitySpeed.get(), this.upwardSpeed.get());
        this.mc.player.setSprinting(false);
        this.mc.player.setDeltaMovement(velocity);
    }

    private void applySlamVelocity() {
        Vec3 delta = this.killTarget.getBoundingBox().getCenter().subtract(this.mc.player.position());
        Vec3 velocity = SlamTrajectory.computeSlamVelocity(delta, this.velocitySpeed.get(), this.downwardSpeed.get());
        this.mc.player.setSprinting(true);
        this.mc.player.setDeltaMovement(velocity);
    }

    // attack window: inside the inflated hitbox, or close horizontally and in the vertical band
    private boolean shouldAttack(LivingEntity target) {
        AABB targetBox = target.getBoundingBox();
        AABB playerBox = this.mc.player.getBoundingBox().inflate(this.stopDistance.get());
        if (playerBox.intersects(targetBox)) return true;

        Vec3 playerPos = this.mc.player.position();
        Vec3 targetCenter = targetBox.getCenter();
        double horizontalDistance = Math.hypot(playerPos.x - targetCenter.x, playerPos.z - targetCenter.z);
        double allowedHorizontal = Math.max(1.25, this.stopDistance.get());
        double allowedVertical = Math.max(1.0, this.stopDistance.get());
        return horizontalDistance <= allowedHorizontal
            && playerPos.y <= targetBox.maxY + allowedVertical
            && playerPos.y >= targetBox.minY - 4.0;
    }

    private void finishAttack(LivingEntity target) {
        this.executeAttack(target);
        this.hasAttacked = true;

        // client-side nudge so the landing doesn't get booked as fall damage
        if (this.useOffset.get()) {
            Vec3 base = this.previousPos != null ? this.previousPos : this.mc.player.position();
            Vec3 safe = SafeLanding.applySafeOffset(base, this.offsetHorizontal.get(), this.offsetY.get(),
                this.mc.player, this.mc.level);
            this.mc.player.setPos(safe.x, safe.y, safe.z);
        }

        if (this.stopOnTarget.get()) {
            this.mc.player.setDeltaMovement(Vec3.ZERO);
            this.mc.player.setSprinting(false);
        }

        if (this.chatFlush.get()) {
            double dist = this.previousPos != null
                ? this.previousPos.distanceTo(this.mc.player.position())
                : this.aboveHeight.get();
            this.info("Smashed " + target.getName().getString() + " - " + String.format("%.1f", dist) + " blocks");
        }

        this.attackCooldown = 5;
        this.phase = Phase.IDLE;
        this.killTarget = null;
        this.aboveTargetPos = null;
        this.phaseTicks = 0;
    }

    private void executeAttack(LivingEntity target) {
        if (this.mc.player == null || this.mc.player.connection == null) return;

        // 26.3 split the swing in two: arm animation plus ServerboundPunchPacket. meteor's Both
        // mode sends the pair, which is what swing(hand) used to do in one call
        if (this.swingHand.get()) {
            SwingMode.Both.attackSwing(InteractionHand.MAIN_HAND);
        }

        this.mc.player.connection.send(new ServerboundAttackPacket(target.getId()));
    }

    //targeting
    // crosshair first, then the nearest valid target in range with line of sight
    private LivingEntity findTarget() {
        if (this.mc.player == null || this.mc.level == null) return null;

        if (this.mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity le
            && this.isValidTarget(le)) {
            return le;
        }

        double maxDist = this.maxRange.get();
        Vec3 eyePos = this.mc.player.getEyePosition();
        return CombatContext.findBestEntity(this.mc.level.entitiesForRendering(), this.mc.player, maxDist, e -> {
            if (e == this.mc.player || !(e instanceof LivingEntity le) || !le.isAlive()) return false;
            if (!this.isValidTarget(e)) return false;
            if (eyePos.distanceToSqr(e.getBoundingBox().getCenter()) > maxDist * maxDist) return false;
            return this.canSeeTarget(e);
        }, TargetPriority.NEAREST)
            .filter(e -> e instanceof LivingEntity)
            .map(e -> (LivingEntity) e)
            .orElse(null);
    }

    // los: nothing solid between eye and target centre, 0.5 slack for the target's own box
    private boolean canSeeTarget(Entity target) {
        if (this.mc.player == null || this.mc.level == null) return false;

        Vec3 eyePos = this.mc.player.getEyePosition();
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        BlockHitResult result = this.mc.level.clip(new ClipContext(eyePos, targetCenter,
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.mc.player));
        return result.getType() == HitResult.Type.MISS
            || eyePos.distanceTo(result.getLocation()) >= eyePos.distanceTo(targetCenter) - 0.5;
    }

    private boolean isValidTarget(Entity entity) {
        if (entity == null || entity == this.mc.player) return false;
        if (entity instanceof Player player && this.ignoreFriends.get() && Friends.get().isFriend(player)) {
            return false;
        }

        // an empty whitelist doesn't lock you out, same as the scaffold gates
        boolean inList = this.targetEntities.get().contains(entity.getType());
        return this.targetListMode.get() != TargetListMode.Whitelist
            ? !inList
            : inList || this.targetEntities.get().isEmpty();
    }

    //aim
    // writes the camera directly. aims at a point on the target's box that shifts with the height
    // difference: centre when level, towards the near edge when above or below
    private void rotateToTarget(Entity target) {
        if (this.mc.player == null || target == null) return;

        Vec3 playerPos = this.mc.player.getEyePosition();
        AABB box = target.getBoundingBox();
        double targetCenterY = box.getCenter().y;
        double heightDiff = targetCenterY - playerPos.y;
        double boxHeight = box.maxY - box.minY;

        double targetY;
        if (Math.abs(heightDiff) < 1.0) {
            targetY = targetCenterY;
        } else if (heightDiff > 0.0) {
            double offset = Math.min(heightDiff / 5.0, 0.4);
            targetY = targetCenterY - boxHeight * offset;
        } else {
            double offset = Math.min(-heightDiff / 5.0, 0.4);
            targetY = targetCenterY + boxHeight * offset;
        }

        Vec3 toTarget = new Vec3(box.getCenter().x, targetY, box.getCenter().z)
            .subtract(playerPos).normalize();
        this.mc.player.setYRot((float) Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z)));
        this.mc.player.setXRot((float) (-Math.toDegrees(Math.asin(toTarget.y))));
    }

    // names are serialized into configs, don't rename
    public enum Mode {
        Slam,
        FakeFall
    }

    public enum TargetListMode {
        Whitelist,
        Blacklist
    }

    private enum Phase {
        IDLE,
        LAUNCHING_UP,
        SLAMMING_DOWN
    }
}
