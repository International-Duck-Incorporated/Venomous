package net.venomous.modules.combat;

import java.util.Set;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.venomous.VenomousAddon;
import net.venomous.utils.AimMath;
import net.venomous.utils.EntityPredict;
import net.venomous.utils.PreRotate;
import net.venomous.utils.RotationGcd;

// spoofs the server-side rotation while a bow is drawn or a crossbow sits charged, so the shot
// leaves towards the target while the camera stays the player's own. vanilla fires the actual
// shot, this only aims it
public class BowAimbot extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgTarget = this.settings.createGroup("Targeting");
    private final SettingGroup sgRotation = this.settings.createGroup("Rotation");

    private final Setting<Double> fov = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("fov")
        .description("The whole cone, in degrees, inside which a target is considered. 360 aims at anything.")
        .defaultValue(180.0)
        .range(30.0, 360.0)
        .sliderMax(360.0)
        .build());

    private final Setting<Double> distance = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("distance")
        .description("How far away a target may be, in blocks.")
        .defaultValue(6.0)
        .range(3.0, 30.0)
        .sliderMax(30.0)
        .build());

    private final Setting<Integer> predictedTicks = this.sgGeneral.add(new IntSetting.Builder()
        .name("predicted-ticks")
        .description("How many ticks of the target's current motion to aim ahead of. 0 aims at where they stand.")
        .defaultValue(5)
        .range(0, 20)
        .sliderMax(20)
        .build());

    private final Setting<Boolean> aimInvis = this.sgGeneral.add(new BoolSetting.Builder()
        .name("aim-invis")
        .description("Also aim at invisible players.")
        .defaultValue(false)
        .build());

    private final Setting<Boolean> ignoreTeammates = this.sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-teammates")
        .description("Never aim at players on your own team, judged by vanilla's ally check.")
        .defaultValue(false)
        .build());

    private final Setting<Set<EntityType<?>>> targetEntities = this.sgTarget.add(new EntityTypeListSetting.Builder()
        .name("target-entities")
        .description("Entities to aim at.")
        .defaultValue(EntityTypes.PLAYER)
        .build());

    private final Setting<BodyPart> bodyPart = this.sgTarget.add(new EnumSetting.Builder<BodyPart>()
        .name("body-part")
        .description("The part of the target's body to aim at.")
        .defaultValue(BodyPart.Chest)
        .build());

    private final Setting<TargetPriority> targetPriority = this.sgTarget.add(new EnumSetting.Builder<TargetPriority>()
        .name("target-priority")
        .description("How to pick which target to aim at.")
        .defaultValue(TargetPriority.Closest)
        .build());

    private final Setting<Boolean> fakeRotation = this.sgRotation.add(new BoolSetting.Builder()
        .name("fake-rotation")
        .description("Snap the spoofed rotation onto the mouse grid. Off sends angles no mouse makes.")
        .defaultValue(true)
        .build());

    //state
    private LivingEntity target;

    public BowAimbot() {
        super(VenomousAddon.CATEGORY, "bow-aimbot", "Aims your bow/crossbow shot at the closest valid entity, leading their motion.");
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
        if (this.mc.player == null || this.mc.level == null || this.mc.gui.screen() != null) {
            this.target = null;
            return;
        }

        ItemStack stack = this.mc.player.getMainHandItem();
        Item item = stack.getItem();

        // bow counts while pulling, crossbow sits charged. two different gates
        boolean drawing = item instanceof BowItem
            && (this.mc.options.keyUse.isDown() || this.mc.player.isUsingItem());
        boolean charged = item instanceof CrossbowItem && CrossbowItem.isCharged(stack);

        if (!drawing && !charged) {
            this.target = null;
            return;
        }

        LivingEntity picked = this.findTarget();
        if (picked == null) {
            this.target = null;
            // let go of the spoof. meteor re-sends the last staged rotation for a few ticks, and a
            // yaw no mouse produced next to real movement is a simulation flag
            PreRotate.followCameraYaw(this.mc.player.getYRot(), this.mc.player.getXRot());
            return;
        }

        this.target = picked;
        this.stage();
    }

    //aim
    private void stage() {
        double[] predicted = EntityPredict.predict(
            this.target.getX(), this.target.getY(), this.target.getZ(),
            this.target.getDeltaMovement().x, this.target.getDeltaMovement().y, this.target.getDeltaMovement().z,
            this.target.onGround(), this.predictedTicks.get());

        double aimY = switch (this.bodyPart.get()) {
            case Eyes -> predicted[1] + this.target.getEyeHeight() - 0.1;
            case Head -> predicted[1] + this.target.getBbHeight() - 0.1;
            case Chest -> predicted[1] + this.target.getBbHeight() * 0.5;
            case Feet -> predicted[1];
        };

        float yaw = AimMath.yawTo(predicted[0] - this.mc.player.getX(), predicted[2] - this.mc.player.getZ());
        float pitch = AimMath.pitchTo(this.mc.player.getX(), this.mc.player.getEyeY(), this.mc.player.getZ(),
            predicted[0], aimY, predicted[2]);

        if (this.fakeRotation.get()) {
            // wrapped first, the short way round is what a real turn does. quantizeFrom promotes
            // a step that rounds to zero into one whole grid step
            double sens = this.mouseSensitivity();
            float wrappedYaw = (float) (Rotations.serverYaw + AimMath.wrapDegrees(yaw - Rotations.serverYaw));
            yaw = RotationGcd.quantizeFrom(sens, Rotations.serverYaw, wrappedYaw);
            pitch = RotationGcd.quantizeFrom(sens, Rotations.serverPitch, pitch);
        }

        Rotations.rotate(yaw, pitch, 10, null);
    }

    //targeting
    private LivingEntity findTarget() {
        double maxDistanceSq = this.distance.get() * this.distance.get();
        float cameraYaw = this.mc.player.getYRot();
        LivingEntity best = null;

        for (LivingEntity candidate : this.mc.level.getEntitiesOfClass(LivingEntity.class,
            this.mc.player.getBoundingBox().inflate(this.distance.get()))) {
            if (candidate == this.mc.player || candidate.isRemoved() || candidate.isDeadOrDying()) continue;
            if (!this.targetEntities.get().contains(candidate.getType())) continue;
            if (!this.aimInvis.get() && candidate.isInvisible()) continue;
            if (this.ignoreTeammates.get() && candidate instanceof Player player && this.mc.player.isAlliedTo(player)) continue;
            if (candidate.distanceToSqr(this.mc.player) > maxDistanceSq) continue;

            float targetYaw = AimMath.yawTo(candidate.getX() - this.mc.player.getX(),
                candidate.getZ() - this.mc.player.getZ());
            if (!AimMath.withinFov(cameraYaw, targetYaw, this.fov.get())) continue;

            if (best == null || this.better(candidate, best)) {
                best = candidate;
            }
        }

        return best;
    }

    private boolean better(LivingEntity candidate, LivingEntity best) {
        return switch (this.targetPriority.get()) {
            case LowestHealth -> candidate.getHealth() < best.getHealth();
            case HighestHealth -> candidate.getHealth() > best.getHealth();
            case Closest -> candidate.distanceToSqr(this.mc.player) < best.distanceToSqr(this.mc.player);
        };
    }

    private double mouseSensitivity() {
        return this.mc.options == null ? 0.0D : this.mc.options.sensitivity().get();
    }

    @Override
    public String getInfoString() {
        return this.target != null ? this.target.getName().getString() : null;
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
