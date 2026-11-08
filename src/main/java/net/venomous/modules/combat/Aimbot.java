package net.venomous.modules.combat;

import java.util.Random;
import java.util.Set;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.entity.SortPriority;
import meteordevelopment.meteorclient.utils.entity.Target;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.VenomousAddon;
import net.venomous.utils.AimMath;
import net.venomous.utils.RotationGcd;

// moves the real camera towards a target in capped, grid-snapped steps. server sees what the
// player sees, silent aim is bow-aimbot's job
public class Aimbot extends Module {
    // drop compensation numbers. 3.0 is full charge, half charge idk
    private static final double ARROW_SPEED = 3.0;
    private static final double ARROW_GRAVITY = 0.05;

    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgWhen = this.settings.createGroup("When");
    private final SettingGroup sgHumanlike = this.settings.createGroup("Humanlike");
    private final SettingGroup sgAnticheat = this.settings.createGroup("Anticheat / GCD");

    private final Setting<Double> range = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("Aim range in blocks.")
        .defaultValue(20.0)
        .range(1.0, 50.0)
        .sliderMax(50.0)
        .build());

    private final Setting<Boolean> ignoreWalls = this.sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-walls")
        .description("Aim through walls.")
        .defaultValue(false)
        .build());

    private final Setting<Set<EntityType<?>>> targetEntities = this.sgGeneral.add(new EntityTypeListSetting.Builder()
        .name("target-entities")
        .description("Entities to aim at. Empty means all.")
        .build());

    private final Setting<Boolean> clickAim = this.sgWhen.add(new BoolSetting.Builder()
        .name("click-aim")
        .description("Only aim while the attack key is held.")
        .defaultValue(false)
        .build());

    private final Setting<Boolean> checkBlockBreak = this.sgWhen.add(new BoolSetting.Builder()
        .name("check-block-break")
        .description("Don't aim while mining a block.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> limitToItems = this.sgWhen.add(new BoolSetting.Builder()
        .name("limit-to-items")
        .description("Only aim while holding a bow, crossbow or trident.")
        .defaultValue(false)
        .build());

    private final Setting<Double> speed = this.sgHumanlike.add(new DoubleSetting.Builder()
        .name("speed")
        .description("Aim speed in degrees per tick.")
        .defaultValue(30.0)
        .range(1.0, 360.0)
        .sliderMax(360.0)
        .build());

    private final Setting<Boolean> predict = this.sgHumanlike.add(new BoolSetting.Builder()
        .name("predict")
        .description("Lead the target by its current motion and compensate arrow drop when holding a bow.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> jitter = this.sgHumanlike.add(new BoolSetting.Builder()
        .name("jitter")
        .description("Wobble the aim point a little every tick.")
        .defaultValue(false)
        .build());

    private final Setting<Target> aimTarget = this.sgHumanlike.add(new EnumSetting.Builder<Target>()
        .name("aim-target")
        .description("Which part of the entity to aim at.")
        .defaultValue(Target.Head)
        .build());

    private final Setting<Boolean> gcdFix = this.sgAnticheat.add(new BoolSetting.Builder()
        .name("gcd-fix")
        .description("Snap every aim step onto the mouse sensitivity grid.")
        .defaultValue(true)
        .build());

    //state
    private final Random random = new Random();
    private Entity target;

    public Aimbot() {
        super(VenomousAddon.CATEGORY, "aimbot", "Smooth, human-like aimbot with projectile prediction and GCD rotation bypass.");
    }

    @Override
    public void onActivate() {
        this.target = null;
    }

    @Override
    public void onDeactivate() {
        this.target = null;
    }

    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null) return;

        if (!this.mayAimNow()) {
            this.target = null;
            return;
        }

        this.target = TargetUtils.get(entity -> {
            if (!entity.isAlive() || entity == this.mc.player) return false;
            if (!PlayerUtils.isWithin(entity, this.range.get())) return false;
            if (!this.ignoreWalls.get() && !PlayerUtils.canSeeEntity(entity)) return false;

            Set<EntityType<?>> whitelist = this.targetEntities.get();
            if (!whitelist.isEmpty() && !whitelist.contains(entity.getType())) return false;

            return !(entity instanceof Player player) || Friends.get().shouldAttack(player);
        }, SortPriority.LowestDistance);

        if (this.target != null) {
            this.aim(this.target);
        }
    }

    //when
    // a human view only moves when the human decides to. tracking something you are not fighting
    // is a behaviour no mouse produces
    private boolean mayAimNow() {
        if (this.mc.options == null) return false;

        boolean attackDown = this.mc.options.keyAttack.isDown();
        if (this.clickAim.get() && !attackDown) return false;

        // attack held while looking at a block is mining, not fighting. creative doesn't break
        // anything so it doesn't count
        if (this.checkBlockBreak.get() && attackDown
            && this.mc.hitResult instanceof BlockHitResult
            && !this.mc.player.hasInfiniteMaterials()) {
            return false;
        }

        return !this.limitToItems.get() || this.holdingProjectile();
    }

    //aim
    private void aim(Entity target) {
        Vec3 point = this.aimPoint(target);
        double dx = point.x - this.mc.player.getX();
        double dy = point.y - this.mc.player.getEyeY();
        double dz = point.z - this.mc.player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));

        if (this.predict.get() && this.holdingProjectile()) {
            double angle = Math.atan2(dy + 0.5 * ARROW_GRAVITY * horizontal / ARROW_SPEED, horizontal);
            pitch = (float) Math.toDegrees(-angle);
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

    private Vec3 aimPoint(Entity target) {
        Vec3 pos = target.position();

        if (this.predict.get()) {
            // flight time at arrow speed, lead that far along the target's current motion
            double ticks = this.mc.player.distanceTo(target) / ARROW_SPEED;
            Vec3 motion = target.getDeltaMovement();
            pos = pos.add(motion.x * ticks, motion.y * ticks, motion.z * ticks);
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

    private double mouseSensitivity() {
        return this.mc.options == null ? 0.0D : this.mc.options.sensitivity().get();
    }

    @Override
    public String getInfoString() {
        return this.target != null ? this.target.getName().getString() : null;
    }
}
