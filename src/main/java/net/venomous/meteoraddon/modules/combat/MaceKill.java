package net.venomous.meteoraddon.modules.combat;

import java.util.Set;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.mixin.ServerboundMovePlayerPacketAccessor;
import meteordevelopment.meteorclient.mixininterface.IServerboundMovePlayerPacket;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.movement.Flight;
import meteordevelopment.meteorclient.utils.player.SwingMode;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;

// mace smash damage scales with fall distance, so the module manufactures one. slam launches you
// above the target and drops you on it, fakefall spoofs the fall with two position packets
// instead, aura skips the theatre and hits the nearest thing on a delay.
// no mode is invisible by design. slam writes velocity no input produces, fakefall sends positions
// through the world, aura's ground spoof is a status packet no real fall earned. on grim the
// mechanism itself is the flag. the safety logic here protects the player (no launch-point yanks,
// no packet flood, no fall damage on disable), not the profile
public class MaceKill extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgTarget = this.settings.createGroup("Targeting");
    private final SettingGroup sgVelocity = this.settings.createGroup("Velocity");
    private final SettingGroup sgSafety = this.settings.createGroup("Safety");
    private final SettingGroup sgAura = this.settings.createGroup("Aura");

    private final Setting<MaceKill.Mode> mode = this.sgGeneral.add(
        new EnumSetting.Builder<MaceKill.Mode>()
            .name("mode")
            .description("Slam launches you above the target, FakeFall spoofs the fall, Aura attacks on a delay, Burst tries three rising fake falls.")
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
            .defaultValue(64.0)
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

    private final Setting<Double> auraRange = this.sgAura.add(
        new DoubleSetting.Builder()
            .name("range")
            .description("Attack range in blocks.")
            .defaultValue(4.5)
            .range(1.0, 6.0)
            .sliderMax(6.0)
            .visible(() -> this.mode.get() == MaceKill.Mode.Aura)
            .build()
    );

    private final Setting<Boolean> onlyMace = this.sgAura.add(
        new BoolSetting.Builder()
            .name("only-mace")
            .description("Only attack while holding a mace.")
            .defaultValue(true)
            .visible(() -> this.mode.get() == MaceKill.Mode.Aura)
            .build()
    );

    private final Setting<Integer> delay = this.sgAura.add(
        new IntSetting.Builder()
            .name("delay")
            .description("Ticks between attacks. Short delays can produce partially charged hits.")
            .defaultValue(10)
            .range(1, 20)
            .sliderMax(20)
            .visible(() -> this.mode.get() == MaceKill.Mode.Aura)
            .build()
    );

    private final Setting<Boolean> noFall = this.sgAura.add(
        new BoolSetting.Builder()
            .name("no-fall")
            .description("Spoof outgoing ground state while falling. May reduce mace smash damage and flag anticheat.")
            .defaultValue(true)
            .visible(() -> this.mode.get() == MaceKill.Mode.Aura)
            .build()
    );

    // rate limit on the fake-fall packet pair: under fast clicking or an aura this would flood
    private static final long FAKE_FALL_COOLDOWN_MS = 250L;

    //state
    private final WorldPreview preview = new WorldPreview(sgGeneral, "Mark the current mace target in coral.");
    private Entity lastStrike;
    private int strikeUntil;
    private Phase phase = Phase.IDLE;
    private Mode lastMode;
    private LivingEntity killTarget;
    private Vec3 aboveTargetPos;
    private boolean hasAttacked;
    private int attackCooldown;
    private int auraTicks;
    private double apexY;
    private int phaseTicks;
    private long lastFakeFallAtMs;
    private boolean rotatedThisTick;
    private LivingEntity burstTarget;
    private int burstStep;
    private int burstCooldown;

    public MaceKill() {
        super(VenomousAddon.CATEGORY, "mace-kill", "Launches you above the target and slams down with the mace, spoofs the fall with packets, or auras the nearest target with built-in nofall.");
    }

    @Override
    public void onActivate() {
        this.resetState();
    }

    @Override
    public void onDeactivate() {
        this.resetState();
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        this.resetState();
    }

    private void resetState() {
        lastStrike = null;
        if (this.phase != Phase.IDLE && this.mc.player != null) {
            this.mc.player.setDeltaMovement(Vec3.ZERO);
            this.mc.player.setSprinting(false);
            // deactivating mid-slam must not leave the fall booked
            this.mc.player.resetFallDistance();
        }

        this.phase = Phase.IDLE;
        this.killTarget = null;
        this.aboveTargetPos = null;
        this.hasAttacked = false;
        this.attackCooldown = 0;
        this.auraTicks = 0;
        this.apexY = 0.0;
        this.phaseTicks = 0;
        this.lastFakeFallAtMs = 0L;
        this.lastMode = this.mode.get();
        this.rotatedThisTick = false;
        this.burstTarget = null;
        this.burstStep = 0;
        this.burstCooldown = 0;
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
        // no spoof on attacks the module wouldn't target, and no flood under fast clicking
        if (!this.isValidTarget(event.entity)) return;

        long now = nowMs();
        if (now - this.lastFakeFallAtMs < FAKE_FALL_COOLDOWN_MS) return;

        int height = this.determineFakeFallHeight();
        if (height <= 0) return;

        FakeFallPackets.sendFakeFall(this.mc.player, height);
        markStrike(event.entity);
        this.lastFakeFallAtMs = now;
    }

    // biggest spoof height whose whole column is clear: a claimed fall through a block is exactly
    // what packet-path validation flags
    private int determineFakeFallHeight() {
        if (this.mc.player == null || this.mc.level == null) return 0;

        AABB box = this.mc.player.getBoundingBox();
        for (int i = this.fakeFallHeight.get(); i >= 1; i--) {
            if (this.isColumnClear(box, i)) return i;
        }

        return 0;
    }

    private boolean isColumnClear(AABB base, int height) {
        for (int dy = 1; dy <= height; dy++) {
            if (!this.mc.level.noBlockCollision(this.mc.player, base.move(0.0, dy, 0.0))) return false;
        }

        return true;
    }

    @EventHandler
    private void onTick(Pre event) {
        this.rotatedThisTick = false;
        if (this.mc.player == null || this.mc.level == null) return;
        if (mc.player.tickCount >= strikeUntil) lastStrike = null;

        if (this.mc.gui.screen() != null || this.mc.isPaused() || !this.mc.isWindowActive()) {
            this.resetState();
            return;
        }

        if (this.lastMode != this.mode.get()) {
            lastStrike = null;
            this.auraTicks = 0;
            this.lastFakeFallAtMs = 0L;
            this.lastMode = this.mode.get();
        }

        if (this.mode.get() != Mode.Slam && this.phase != Phase.IDLE) this.resetState();
        if (this.mode.get() != Mode.Burst) {
            this.burstTarget = null;
            this.burstStep = 0;
            this.burstCooldown = 0;
        }

        switch (this.mode.get()) {
            case Slam -> this.tickSlam();
            // fakefall does its work in onAttackEntity
            case FakeFall -> { }
            case Aura -> this.tickAura();
            case Burst -> this.tickBurst();
        }
    }

    // meteor nofall packet mode changes the outgoing movement instead of sending a late status
    @EventHandler
    private void onSendPacket(PacketEvent.Send event) {
        if (this.mode.get() != Mode.Aura || !this.noFall.get() || this.mc.player == null) return;
        if (this.mc.player.isDeadOrDying() || this.mc.player.isSpectator()
            || this.mc.player.getAbilities().instabuild) return;
        if (!(event.packet instanceof ServerboundMovePlayerPacket packet)) return;
        if (((IServerboundMovePlayerPacket) packet).meteor$getTag() == 1337) return;
        if (!Modules.get().isActive(Flight.class)) {
            if (this.mc.player.isFallFlying() || this.mc.player.getDeltaMovement().y > -0.5) return;
        }
        ((ServerboundMovePlayerPacketAccessor) packet).meteor$setOnGround(true);
    }

    //aura
    // the boring mode, nothing launches. nearest thing in range gets hit every delay ticks
    private void tickAura() {
        if (this.mc.player.connection == null || this.mc.player.isDeadOrDying() || this.mc.player.isSpectator()) return;

        if (this.mc.gui.screen() != null) return;
        if (this.onlyMace.get() && !this.isHoldingMace()) return;

        this.auraTicks++;
        if (this.auraTicks < this.delay.get()) return;
        this.auraTicks = 0;

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        double rangeSq = this.auraRange.get() * this.auraRange.get();

        for (LivingEntity e : this.mc.level.getEntitiesOfClass(LivingEntity.class,
            this.mc.player.getBoundingBox().inflate(this.auraRange.get()))) {
            if (e == this.mc.player || e.isRemoved() || e.isDeadOrDying()) continue;
            // the old aura hit friends and blacklisted types alike, this one does not
            if (!this.isValidTarget(e)) continue;

            double dSq = e.distanceToSqr(this.mc.player);
            if (dSq < bestDistSq && dSq <= rangeSq) {
                bestDistSq = dSq;
                best = e;
            }
        }

        if (best != null) {
            this.executeAttack(best);
        }
    }

    // experimental packet burst, server movement checks can reject the spoofed falls
    private void tickBurst() {
        if (this.mc.player.connection == null || this.mc.player.isDeadOrDying()
            || this.mc.player.isSpectator() || this.mc.player.isPassenger()
            || this.mc.gui.screen() != null || !this.isHoldingMace() || !this.mc.player.onGround()) {
            this.burstTarget = null;
            this.burstStep = 0;
            return;
        }

        if (this.burstCooldown > 0) {
            this.burstCooldown--;
            return;
        }

        if (this.burstTarget == null) {
            double range = 3.0;
            double bestDistance = range * range;
            for (LivingEntity candidate : this.mc.level.getEntitiesOfClass(LivingEntity.class,
                this.mc.player.getBoundingBox().inflate(range))) {
                if (!candidate.isAlive() || !this.isValidTarget(candidate) || !this.canSeeTarget(candidate)) continue;
                double distance = candidate.distanceToSqr(this.mc.player);
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    this.burstTarget = candidate;
                }
            }
            if (this.burstTarget == null) return;
        }

        if (!this.burstTarget.isAlive() || !this.isValidTarget(this.burstTarget)
            || this.burstTarget.distanceToSqr(this.mc.player) > 9.0 || !this.canSeeTarget(this.burstTarget)) {
            this.burstTarget = null;
            this.burstStep = 0;
            this.burstCooldown = 10;
            return;
        }

        int height = 3 + this.burstStep * 3;
        if (!this.isColumnClear(this.mc.player.getBoundingBox(), height)) {
            this.burstTarget = null;
            this.burstStep = 0;
            this.burstCooldown = 10;
            return;
        }

        FakeFallPackets.sendFakeFall(this.mc.player, height);
        this.executeAttack(this.burstTarget);
        this.burstStep++;
        if (this.burstStep == 3) {
            this.burstTarget = null;
            this.burstStep = 0;
            this.burstCooldown = 10;
        }
    }

    //slam
    private void tickSlam() {
        if (this.mc.player.isDeadOrDying() || this.mc.player.isSpectator()) {
            if (this.phase != Phase.IDLE) this.resetState();
            return;
        }

        // mounting mid-slam must not leave the velocity and phase stale
        if (this.mc.player.isPassenger()) {
            if (this.phase != Phase.IDLE) this.resetState();
            return;
        }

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
        this.apexY = this.mc.player.getY();
        this.phaseTicks = 0;
        this.phase = Phase.LAUNCHING_UP;
        this.rotateToTarget(this.killTarget);
        this.rotatedThisTick = true;
    }

    private void tickLaunching() {
        if (this.targetLost()) {
            this.resetState();
            return;
        }

        this.phaseTicks++;
        this.apexY = Math.max(this.apexY, this.mc.player.getY());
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
        this.rotatedThisTick = true;
        this.applyLaunchVelocity();
    }

    private void tickSlamming() {
        if (this.targetLost()) {
            this.resetState();
            return;
        }

        this.phaseTicks++;
        this.rotateToTarget(this.killTarget);
        this.rotatedThisTick = true;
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

    private void markStrike(Entity target) {
        lastStrike = target;
        strikeUntil = mc.player.tickCount + 6;
    }

    @EventHandler
    private void onPreview(Render3DEvent event) {
        Entity target = killTarget != null ? killTarget : burstTarget;
        if (target == null && mc.player != null && mc.player.tickCount < strikeUntil) target = lastStrike;
        preview.target(event, target, .40, Tint.CORAL);
    }

    // keeps the crosshair on the target between ticks, at most one write per tick: per-frame writes
    // to the exact same point at 144fps are an aim-pattern signature on weak-AC checks
    @EventHandler
    private void onRender(Render3DEvent event) {
        if (this.mode.get() != Mode.Slam) return;
        if (this.phase == Phase.IDLE) return;
        if (this.mc.player == null || this.mc.level == null) return;
        if (this.mc.player.isDeadOrDying() || this.mc.player.isSpectator()) return;
        if (!this.isHoldingMace() || this.killTarget == null || !this.killTarget.isAlive()) return;
        if (this.rotatedThisTick) return;

        this.rotateToTarget(this.killTarget);
        this.rotatedThisTick = true;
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

        // nudge off the landing spot so the fall doesn't get booked as damage. from the current
        // position - never from the launch point - and only ever a small move
        if (this.useOffset.get()) {
            Vec3 base = this.mc.player.position();
            Vec3 safe = SafeLanding.applySafeOffset(base, this.offsetHorizontal.get(), this.offsetY.get(),
                this.mc.player, this.mc.level);
            if (safe.distanceToSqr(base) <= 1.0) {
                this.mc.player.setPos(safe.x, safe.y, safe.z);
            }
        }

        if (this.stopOnTarget.get()) {
            this.mc.player.setDeltaMovement(Vec3.ZERO);
            this.mc.player.setSprinting(false);
        }

        // apex to hit, the actual smash height; launch-point displacement reads ~0 on a vertical slam
        if (this.chatFlush.get()) {
            double fall = this.apexY - this.mc.player.getY();
            this.info("Smashed " + target.getName().getString() + " - " + String.format("%.1f", fall) + " blocks fall");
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
        markStrike(target);
    }

    //targeting
    // crosshair first, then the nearest valid target in range with line of sight
    private LivingEntity findTarget() {
        if (this.mc.player == null || this.mc.level == null) return null;

        double range = this.maxRange.get();
        Vec3 eye = this.mc.player.getEyePosition();
        if (this.mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living
            && this.isValidTarget(living) && eye.distanceToSqr(hit.getLocation()) <= range * range) {
            return living;
        }

        LivingEntity best = null;
        double distance = range * range;
        for (LivingEntity candidate : this.mc.level.getEntitiesOfClass(LivingEntity.class,
                this.mc.player.getBoundingBox().inflate(range))) {
            double d = eye.distanceToSqr(candidate.getBoundingBox().getCenter());
            if (d <= distance && this.isValidTarget(candidate) && this.canSeeTarget(candidate)) {
                best = candidate;
                distance = d;
            }
        }
        return best;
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
        if (!(entity instanceof LivingEntity living) || this.mc.player == null
            || !CombatTargets.valid(this.mc.player, living, this.ignoreFriends.get())) return false;

        // an empty whitelist doesn't lock you out, same as the scaffold gates
        boolean inList = this.targetEntities.get().contains(entity.getType());
        return this.targetListMode.get() != TargetListMode.Whitelist
            ? !inList
            : inList || this.targetEntities.get().isEmpty();
    }

    //aim
    // writes the camera directly. continuous aim point: centre at level, drifting towards the near
    // edge as the height difference grows, capped at 0.4 of the box
    private void rotateToTarget(Entity target) {
        if (this.mc.player == null || target == null) return;

        Vec3 playerPos = this.mc.player.getEyePosition();
        AABB box = target.getBoundingBox();
        double heightDiff = box.getCenter().y - playerPos.y;
        double boxHeight = box.maxY - box.minY;

        double targetY = box.getCenter().y - Math.signum(heightDiff)
            * Math.min(Math.abs(heightDiff) / 5.0, 0.4) * boxHeight;

        Vec3 toTarget = new Vec3(box.getCenter().x, targetY, box.getCenter().z)
            .subtract(playerPos).normalize();

        // onto the mouse grid: exact atan2/asin angles are a fingerprint on weak-AC aim checks
        float yaw = RotationGcd.quantize(this.mouseSensitivity(),
            (float) Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z)));
        float pitch = RotationGcd.quantize(this.mouseSensitivity(),
            (float) (-Math.toDegrees(Math.asin(toTarget.y))));
        this.mc.player.setYRot(yaw);
        this.mc.player.setXRot(pitch);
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

    // names are serialized into configs, don't rename
    public enum Mode {
        Slam,
        FakeFall,
        Aura,
        Burst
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
