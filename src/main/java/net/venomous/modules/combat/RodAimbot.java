package net.venomous.modules.combat;

import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.venomous.VenomousAddon;
import net.venomous.utils.AimMath;
import net.venomous.utils.EntityPredict;
import net.venomous.utils.PreRotate;
import net.venomous.utils.RotationGcd;

// aims the rod cast for you. the right click that would cast is intercepted, the rotation is
// spoofed server-side, and the cast itself fires in the movement packet's PRE phase once the
// server has actually seen the aim. a vanilla client interacts before it moves, and the reverse
// order is what rotation checks read. the camera is never touched
public class RodAimbot extends Module {
    private static final double HOOK_AIM_HEIGHT = 0.9;

    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();

    private final Setting<Double> fov = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("fov")
        .description("The whole cone, in degrees, inside which a target is considered. 360 aims at anything.")
        .defaultValue(180.0)
        .range(30.0, 360.0)
        .sliderMax(360.0)
        .build());

    private final Setting<Integer> predictedTicks = this.sgGeneral.add(new IntSetting.Builder()
        .name("predicted-ticks")
        .description("How many ticks of the target's current motion to aim ahead of. 0 aims at where they stand.")
        .defaultValue(5)
        .range(0, 20)
        .sliderMax(20)
        .build());

    private final Setting<Double> distance = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("distance")
        .description("How far away a target may be, in blocks.")
        .defaultValue(6.0)
        .range(3.0, 30.0)
        .sliderMax(30.0)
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

    //state
    // the target the staged cast is for; null whenever nothing is aimed
    private Player target;

    public RodAimbot() {
        super(VenomousAddon.CATEGORY, "rod-aimbot", "Aims your fishing rod cast at the closest valid player, leading their motion.");
    }

    @Override
    public void onActivate() {
        this.target = null;
    }

    @Override
    public void onDeactivate() {
        this.target = null;
        PreRotate.cancel(this);
    }

    // intercepts the right click that would cast. cancelled only when a target is actually
    // picked, otherwise the cast is the player's own, exactly as they made it. an already-cast
    // rod is left alone. the second click reels in, and reeling is aimed at where the hook is,
    // not where a target will be
    @EventHandler
    private void onMouseClick(MouseClickEvent event) {
        if (event.action != KeyAction.Press || event.button() != 1) return;
        if (this.mc.player == null || this.mc.level == null || this.mc.gui.screen() != null) return;
        if (!(this.mc.player.getMainHandItem().getItem() instanceof FishingRodItem)) return;
        if (this.mc.player.fishing != null) return;

        Player picked = this.findTarget();
        if (picked == null) return;

        this.target = picked;
        event.cancel();
        this.stageCast();
    }

    // a moving target moves the aim. staging once and waiting would cast at a position the target
    // has already left. a re-stage supersedes the previous entry on PreRotate, so only the newest
    // aim can ever fire
    @EventHandler
    private void onTick(Pre event) {
        if (this.target == null) return;

        if (this.mc.player == null || this.mc.level == null
            || this.mc.player.fishing != null
            || this.target.isRemoved() || this.target.isDeadOrDying()) {
            this.target = null;
            PreRotate.cancel(this);
            return;
        }

        this.stageCast();
    }

    //aim
    private void stageCast() {
        Player player = this.mc.player;
        double[] predicted = EntityPredict.predict(
            this.target.getX(), this.target.getY(), this.target.getZ(),
            this.target.getDeltaMovement().x, this.target.getDeltaMovement().y, this.target.getDeltaMovement().z,
            this.target.onGround(), this.predictedTicks.get());

        float yaw = AimMath.yawTo(predicted[0] - player.getX(), predicted[2] - player.getZ());
        float pitch = AimMath.pitchTo(player.getX(), player.getEyeY(), player.getZ(),
            predicted[0], predicted[1] + HOOK_AIM_HEIGHT, predicted[2]);

        // both axes are ours here, not the camera's, so both go on the grid
        double sens = this.mouseSensitivity();
        float wireYaw = RotationGcd.quantizeFrom(sens, Rotations.serverYaw,
            (float) (Rotations.serverYaw + AimMath.wrapDegrees(yaw - Rotations.serverYaw)));
        float wirePitch = RotationGcd.quantizeFrom(sens, Rotations.serverPitch, pitch);

        PreRotate.rotateThen(this, wireYaw, wirePitch, this::cast);
    }

    // the cast itself, from a landed rotation, ahead of the movement packet
    private void cast() {
        if (this.mc.player == null || this.mc.player.fishing != null) return;
        if (!(this.mc.player.getMainHandItem().getItem() instanceof FishingRodItem)) return;

        this.mc.gameMode.useItem(this.mc.player, InteractionHand.MAIN_HAND);
    }

    //targeting
    // closest player through every gate. alive, not you, not invisible unless asked, not a
    // teammate unless asked, inside the distance and inside the cone
    private Player findTarget() {
        double maxDistanceSq = this.distance.get() * this.distance.get();
        float cameraYaw = this.mc.player.getYRot();
        Player best = null;
        double bestDistanceSq = Double.MAX_VALUE;

        for (Player candidate : this.mc.level.players()) {
            if (candidate == this.mc.player || candidate.isRemoved() || candidate.isDeadOrDying()) continue;
            if (!this.aimInvis.get() && candidate.isInvisible()) continue;
            if (this.ignoreTeammates.get() && this.mc.player.isAlliedTo(candidate)) continue;

            double distanceSq = candidate.distanceToSqr(this.mc.player);
            if (distanceSq > maxDistanceSq) continue;

            float targetYaw = AimMath.yawTo(candidate.getX() - this.mc.player.getX(),
                candidate.getZ() - this.mc.player.getZ());
            if (!AimMath.withinFov(cameraYaw, targetYaw, this.fov.get())) continue;

            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = candidate;
            }
        }

        return best;
    }

    private double mouseSensitivity() {
        return this.mc.options == null ? 0.0D : this.mc.options.sensitivity().get();
    }

    @Override
    public String getInfoString() {
        return this.target != null ? this.target.getName().getString() : null;
    }
}
