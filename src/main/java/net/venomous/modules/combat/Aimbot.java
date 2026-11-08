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
    // arrows drag 0.99 per tick, so the flight takes about 5% longer than the no-drag math says
    private static final double DRAG_FACTOR = 1.05;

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
        .description("Aim speed in degrees per tick. Flicks peak around 40, tracking sustains far less.")
        .defaultValue(12.0)
        .range(2.0, 60.0)
        .sliderMax(60.0)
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
        if (this.mc.player == null || this.mc.level == null || this.mc.player.isDeadOrDying()) {
            this.target = null;
            return;
        }

        if (!this.mayAimNow()) {
            this.target = null;
            return;
        }

        // cheap gates first, the raycast only runs on what survived them
        this.target = TargetUtils.get(entity -> {
            if (!entity.isAlive() || entity == this.mc.player) return false;

            Set<EntityType<?>> whitelist = this.targetEntities.get();
            if (!whitelist.isEmpty() && !whitelist.contains(entity.getType())) return false;
            if (entity instanceof Player player && !Friends.get().shouldAttack(player)) return false;
            if (!PlayerUtils.isWithin(entity, this.range.get())) return false;

            return this.ignoreWalls.get() || PlayerUtils.canSeeEntity(entity);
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

        // attack held while a break is in progress is mining, not fighting. isDestroying is the
        // real signal, it works in every gamemode
        if (this.checkBlockBreak.get() && attackDown
            && this.mc.hitResult instanceof BlockHitResult
            && this.mc.gameMode != null && this.mc.gameMode.isDestroying()) {
            return false;
        }

        return !this.limitToItems.get() || this.holdingProjectile();
    }

    //aim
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

    // full charge numbers, half charge idk. the trident pair is a guess, measure it if it matters
    private ProjectileProfile projectileProfile() {
        Item item = this.mc.player.getMainHandItem().getItem();
        if (item == Items.CROSSBOW) return new ProjectileProfile(3.15, 0.05);
        if (item == Items.TRIDENT) return new ProjectileProfile(2.5, 0.02);
        return new ProjectileProfile(3.0, 0.05);
    }

    private double mouseSensitivity() {
        return this.mc.options == null ? 0.0D : this.mc.options.sensitivity().get();
    }

    @Override
    public String getInfoString() {
        return this.target != null ? this.target.getName().getString() : null;
    }
}
