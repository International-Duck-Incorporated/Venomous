package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixin.MinecraftAccessor;
import meteordevelopment.meteorclient.mixininterface.IVec3;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.automation.PlacementLook;
import net.venomous.meteoraddon.modules.inventory.InventoryActions;
import net.venomous.meteoraddon.modules.movement.AssertDominance;
import net.venomous.meteoraddon.modules.movement.Bridge;
import net.venomous.meteoraddon.render.WorldPreview;

import static net.venomous.meteoraddon.modules.combat.SpearPlan.Action;
import static net.venomous.meteoraddon.modules.combat.SpearPlan.Mode;

public final class SpearKill extends Module {
    private final SettingGroup general = settings.getDefaultGroup();
    private final Setting<Mode> mode = general.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Auto jabs within reach and charges across clear ground from farther away.")
        .defaultValue(Mode.Auto).build());
    private final CombatTargets targets = new CombatTargets(general);
    private final Setting<Double> range = general.add(new DoubleSetting.Builder()
        .name("range").description("Maximum distance to acquire a target.").defaultValue(8).range(3, 12).sliderRange(3, 12).build());
    private final Setting<Double> fov = general.add(new DoubleSetting.Builder()
        .name("fov").description("Full angle of the search cone.").defaultValue(70).range(5, 180).sliderRange(5, 180).build());
    private final Setting<Integer> turnSpeed = PlacementLook.speed(general, 12);
    private final Setting<Double> speed = general.add(new DoubleSetting.Builder()
        .name("charge-speed").description("Maximum horizontal blocks per tick during an automatic charge.")
        .defaultValue(.85).range(.4, 1.5).sliderRange(.4, 1.5).visible(() -> mode.get() != Mode.Jab).build());
    private final WorldPreview preview = new WorldPreview(general, "Gold for aiming, blue for charging, mint for a strike.");
    private LivingEntity target;
    private LocalPlayer owner;
    private int slot, next, strikeUntil;
    private Vec3 step = Vec3.ZERO;
    private Vec3 lastStep = Vec3.ZERO;

    public SpearKill() {
        super(VenomousAddon.CATEGORY, "spear-kill", "Aim and jab with a held spear or charge a distant target across level ground.");
    }

    @Override public void onDeactivate() {
        release();
        target = null;
        next = strikeUntil = 0;
    }

    @EventHandler private void leave(GameLeftEvent event) { onDeactivate(); }

    @EventHandler private void render(Render3DEvent event) {
        if (target == null || mc.player == null) return;
        var tint = mc.player.tickCount < strikeUntil ? WorldPreview.Tint.MINT
            : owner != null ? WorldPreview.Tint.ICE : WorldPreview.Tint.GOLD;
        preview.target(event, target, .2, tint);
    }

    private void release() {
        step = Vec3.ZERO;
        if (owner == null) return;
        // The movement vector acquires ground friction after our step. Leave knockback and manual input alone.
        if (owner == mc.player && lastStep != Vec3.ZERO && owner.onGround() && owner.hurtTime == 0
            && owner.input.getMoveVector().lengthSquared() == 0) {
            var velocity = owner.getDeltaMovement();
            if (SpearPlan.residual(velocity, lastStep)) owner.setDeltaMovement(0, velocity.y, 0);
        }
        lastStep = Vec3.ZERO;
        boolean manual = Input.isPressed(mc.options.keyUse);
        mc.options.keyUse.setDown(manual);
        if (!manual && mc.player == owner && mc.gameMode != null && owner.isUsingItem()
            && owner.getUsedItemHand() == InteractionHand.MAIN_HAND && owner.getUseItem().is(ItemTags.SPEARS)) {
            mc.gameMode.releaseUsingItem(owner);
        }
        next = owner.tickCount + 8;
        owner = null;
    }

    private boolean valid(LivingEntity other) {
        var p = mc.player;
        if (other == null || other == p || other.level() != mc.level || !targets.accepts(p, other)) return false;
        Vec3 delta = other.getBoundingBox().getCenter().subtract(p.getEyePosition());
        return delta.lengthSqr() <= range.get() * range.get()
            && p.getLookAngle().dot(delta.normalize()) >= AimMath.minimumDot(fov.get());
    }

    private Action action(LivingEntity other) {
        var p = mc.player;
        var spear = p.getMainHandItem();
        var reach = p.getAttackRangeWith(spear);
        var box = other.getBoundingBox();
        return SpearPlan.choose(mode.get(), p.isWithinAttackRange(spear, box, 0),
            p.getEyePosition().distanceTo(box.getCenter()), reach.effectiveMinRange(p), reach.effectiveMaxRange(p), range.get());
    }

    private LivingEntity choose() {
        if (valid(target) && action(target) != Action.Wait) return target;
        var p = mc.player;
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (var other : mc.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range.get()))) {
            double distance = p.distanceToSqr(other);
            if (distance < nearest && valid(other) && action(other) != Action.Wait) {
                best = other;
                nearest = distance;
            }
        }
        return best;
    }

    // Spears can pierce several entities. Check the entire line, including behind the chosen target.
    private boolean clearLine(double distance) {
        var p = mc.player;
        var eye = p.getEyePosition();
        var end = eye.add(p.getLookAngle().scale(distance));
        if (target.getBoundingBox().clip(eye, end).isEmpty()) return false;
        return mc.level.getEntities(p, new AABB(eye, end).inflate(.5), e -> e != target
            && PiercingWeapon.canHitEntity(p, e) && e.getBoundingBox().inflate(.3).clip(eye, end).isPresent()
            && (!(e instanceof LivingEntity living) || !targets.accepts(p, living))).isEmpty();
    }

    private boolean chargeAllowed() {
        var p = mc.player;
        var keys = p.input.keyPresses;
        return p.onGround() && !p.isInLiquid() && !p.getAbilities().flying && !p.isFallFlying() && p.hurtTime == 0
            && !keys.forward() && !keys.backward() && !keys.left() && !keys.right() && !keys.jump() && !keys.shift()
            && Math.abs(p.getY() - target.getY()) < .25;
    }

    private boolean clearPath(Vec3 travel) {
        var p = mc.player;
        var body = p.getBoundingBox();
        int samples = (int) Math.ceil(travel.length() * 4);
        for (int i = 1; i <= samples; i++) {
            var box = body.move(travel.scale((double) i / samples));
            if (!mc.level.getWorldBorder().isWithinBounds(box) || !mc.level.noCollision(p, box)
                || mc.level.containsAnyLiquid(box)) return false;
            for (var floor : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - .05, box.minZ),
                    BlockPos.containing(box.maxX, box.minY - .05, box.maxZ))) {
                var state = mc.level.getBlockState(floor);
                if (!state.isCollisionShapeFullBlock(mc.level, floor) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.SLIME_BLOCK) || mc.level.getBlockState(floor.above()).is(Blocks.FIRE)) return false;
            }
        }
        return true;
    }

    private void charge() {
        var p = mc.player;
        var spear = p.getMainHandItem();
        var weapon = spear.get(DataComponents.KINETIC_WEAPON);
        var reach = p.getAttackRangeWith(spear);
        double stop = (reach.effectiveMinRange(p) + reach.effectiveMaxRange(p)) / 2;
        Vec3 delta = target.position().subtract(p.position());
        Vec3 travel = SpearPlan.advance(delta, range.get(), stop);
        if (weapon == null || target.hurtTime > 0 || !chargeAllowed() || travel == Vec3.ZERO
            || !clearLine(travel.length() + reach.effectiveMaxRange(p) + speed.get()) || !clearPath(travel)) {
            if (owner != null && target.hurtTime > 0) strikeUntil = p.tickCount + 5;
            release();
            return;
        }
        if (owner == null) {
            mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            if (p.isUsingItem() && p.getUseItem().is(ItemTags.SPEARS)) {
                owner = p;
                slot = p.getInventory().getSelectedSlot();
                mc.options.keyUse.setDown(true);
            }
            return;
        }
        int elapsed = p.getTicksUsingItem();
        if (elapsed > weapon.computeDamageUseDuration()) release();
        else if (SpearPlan.active(weapon, elapsed)) step = SpearPlan.advance(delta, speed.get(), stop);
    }

    @EventHandler private void move(PlayerMoveEvent event) {
        if (owner == null || owner != mc.player || step == Vec3.ZERO || event.type != MoverType.SELF
            || event.movement == Vec3.ZERO || !owner.isUsingItem() || !chargeAllowed()) return;
        ((IVec3) (Object) event.movement).meteor$setXZ(step.x, step.z);
        lastStep = step;
        step = Vec3.ZERO;
    }

    @EventHandler(priority = 5)
    private void tick(TickEvent.Pre event) {
        step = Vec3.ZERO;
        var p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null || mc.gui.overlay() != null
            || mc.isPaused() || !mc.isWindowActive() || p != mc.getCameraEntity() || !p.isAlive() || p.isSpectator()
            || p.isSleeping() || p.isPassenger() || mc.gameMode.isDestroying() || mc.options.keyAttack.isDown()
            || !p.getMainHandItem().is(ItemTags.SPEARS) || p.getMainHandItem().nextDamageWillBreak()
            || Modules.get().isActive(Bridge.class) || Modules.get().isActive(AssertDominance.class)) {
            onDeactivate();
            return;
        }
        if (owner != null) {
            if (owner != p || p.getInventory().getSelectedSlot() != slot || !p.isUsingItem() || !mc.options.keyUse.isDown()
                || Input.isPressed(mc.options.keyUse) || mode.get() == Mode.Jab || !valid(target)) {
                release();
                target = null;
            } else charge();
            return;
        }
        if (p.isUsingItem() || mc.options.keyUse.isDown() || !InventoryActions.available(mc)
            || p.getCooldowns().isOnCooldown(p.getMainHandItem()) || p.tickCount < next) return;
        target = choose();
        if (target == null) return;
        Action attack = action(target);
        if (attack == Action.Charge && !chargeAllowed()) return;
        var aim = target.getBoundingBox().getCenter();
        if (!PlacementLook.INSTANCE.aimAt(mc, aim, turnSpeed.get())) return;
        if (attack == Action.Charge) {
            charge();
            return;
        }
        var spear = p.getMainHandItem();
        var reach = p.getAttackRangeWith(spear);
        if (p.cannotAttackWithItem(spear, 0) || p.getAttackStrengthScale(0) < 1 || target.hurtTime > 0
            || !clearLine(reach.effectiveMaxRange(p))) return;
        var hits = ProjectileUtil.getHitEntitiesAlong(p, reach, e -> PiercingWeapon.canHitEntity(p, e), ClipContext.Block.COLLIDER);
        if (hits.right().stream().flatMap(java.util.Collection::stream).noneMatch(hit -> hit.getEntity() == target)) return;
        ((MinecraftAccessor) mc).meteor$leftClick();
        strikeUntil = p.tickCount + 5;
        next = p.tickCount + 2;
    }
}
