package net.venomous.meteoraddon.modules.movement;

import java.util.Random;
import java.util.Set;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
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
import meteordevelopment.meteorclient.utils.entity.SortPriority;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;

// circles the target: orbit teleports you around it every tick, random hops you to points near it,
// velocity does the same orbit through real movement physics instead of teleporting
public class AssertDominance extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgTargeting = this.settings.createGroup("Targeting");

    private final Setting<AssertDominance.Mode> mode = this.sgGeneral.add(
        new EnumSetting.Builder<AssertDominance.Mode>()
            .name("mode")
            .description("Orbit circles smoothly, Random teleports around, Velocity orbits through movement physics.")
            .defaultValue(AssertDominance.Mode.Orbit)
            .build()
    );

    private final Setting<Double> radius = this.sgGeneral.add(
        new DoubleSetting.Builder()
            .name("radius")
            .description("Distance from the target, in blocks.")
            .defaultValue(2.0)
            .range(0.5, 24.0)
            .sliderMax(16.0)
            .build()
    );

    private final Setting<Double> speed = this.sgGeneral.add(
        new DoubleSetting.Builder()
            .name("speed")
            .description("Orbit speed per tick. Orbit reads it as radians, Velocity as blocks of tangential movement, and sprinting is about 0.28 blocks a tick.")
            .defaultValue(0.1)
            .range(0.01, 3.0)
            .sliderMax(2.0)
            .visible(() -> this.mode.get() == AssertDominance.Mode.Orbit || this.mode.get() == AssertDominance.Mode.Velocity)
            .build()
    );

    private final Setting<Integer> randomDelay = this.sgGeneral.add(
        new IntSetting.Builder()
            .name("random-delay")
            .description("Ticks between random teleports.")
            .defaultValue(5)
            .range(1, 40)
            .sliderMax(20)
            .visible(() -> this.mode.get() == AssertDominance.Mode.Random)
            .build()
    );

    private final Setting<Double> randomY = this.sgGeneral.add(
        new DoubleSetting.Builder()
            .name("random-y")
            .description("Max vertical random offset per teleport. 0 keeps you level with the target.")
            .defaultValue(0.0)
            .range(0.0, 6.0)
            .sliderMax(3.0)
            .visible(() -> this.mode.get() == AssertDominance.Mode.Random)
            .build()
    );

    private final Setting<Set<EntityType<?>>> entities = this.sgTargeting.add(
        new EntityTypeListSetting.Builder()
            .name("entities")
            .description("Entities to assert dominance over.")
            .defaultValue(EntityTypes.PLAYER)
            .build()
    );

    private final Setting<Double> range = this.sgTargeting.add(
        new DoubleSetting.Builder()
            .name("range")
            .description("Only target entities within this many blocks. 0 = unlimited.")
            .defaultValue(0.0)
            .min(0.0)
            .sliderMax(64.0)
            .build()
    );

    private final Setting<SortPriority> priority = this.sgTargeting.add(
        new EnumSetting.Builder<SortPriority>()
            .name("priority")
            .description("How the target is picked when several match.")
            .defaultValue(SortPriority.LowestDistance)
            .build()
    );

    private final Setting<Boolean> ignoreFriends = this.sgTargeting.add(
        new BoolSetting.Builder()
            .name("ignore-friends")
            .description("Never target friends.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> ignoreNamed = this.sgTargeting.add(
        new BoolSetting.Builder()
            .name("ignore-named")
            .description("Skip mobs with a name tag, so your own pets stay unharassed.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> requireLos = this.sgTargeting.add(
        new BoolSetting.Builder()
            .name("require-los")
            .description("Only teleport towards targets you can see. Off orbits through walls, which positional checks dislike.")
            .defaultValue(true)
            .visible(() -> this.mode.get() != AssertDominance.Mode.Velocity)
            .build()
    );

    //state
    private final Random random = new Random();
    private final OrbitTracker<Entity> tracker = new OrbitTracker<>();
    private final WorldPreview preview = new WorldPreview(sgGeneral, "Draw a dashed ring at the configured orbit radius.");

    @EventHandler
    private void onRender(Render3DEvent event) {
        preview.orbit(event, tracker.current(), radius.get(), Tint.ICE);
    }

    public AssertDominance() {
        super(VenomousAddon.CATEGORY, "assert-dominance", "Circles the nearest player or mob: orbit, random teleports, or velocity physics.");
    }

    @Override
    public void onActivate() {
        tracker.reset();
    }

    @Override
    public void onDeactivate() {
        tracker.reset();
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        tracker.reset();
    }

    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null || this.mc.gui.screen() != null
            || !this.mc.isWindowActive() || this.mc.isPaused() || !this.mc.player.isAlive()
            || this.mc.player.isSpectator() || this.mc.player.isPassenger()) {
            tracker.reset();
            return;
        }

        Entity target = TargetUtils.get(this::isGoodTarget, this.priority.get());
        if (target == null) {
            tracker.reset();
            return;
        }
        tracker.track(target, mode.get(), mc.player.getX() - target.getX(), mc.player.getZ() - target.getZ());

        double radius = sanitize(this.radius.get(), 2.0, 0.0, 24.0);
        double speed = sanitize(this.speed.get(), 0.1, 0.0, 3.0);

        double x;
        double y;
        double z;

        switch (this.mode.get()) {
            case Orbit -> {
                double angle = tracker.advance(speed);
                x = target.getX() + Math.cos(angle) * radius;
                y = target.getY();
                z = target.getZ() + Math.sin(angle) * radius;
            }
            case Velocity -> {
                this.applyVelocity(target, radius, speed);
                return;
            }
            case Random -> {
                int delay = Math.max(1, this.randomDelay.get());
                if (!tracker.ready(delay)) return;

                double a = this.random.nextDouble(0.0, Math.PI * 2);
                double dist = OrbitMath.randomDistance(this.random, radius);
                double yMax = sanitize(this.randomY.get(), 0.0, 0.0, 6.0);
                x = target.getX() + Math.cos(a) * dist;
                y = target.getY() + (yMax <= 0.0 ? 0.0 : this.random.nextDouble(-yMax, yMax));
                z = target.getZ() + Math.sin(a) * dist;
            }
            default -> {
                return;
            }
        }

        // unsafe spots just get skipped, the orbit tries the next point next tick
        if (!this.isSafeDestination(x, y, z)) return;

        // no packet here, vanilla's own position sync fires next tick because setPos moved us past its threshold and a manual send would double it
        this.mc.player.setPos(x, y, z);
        this.mc.player.setDeltaMovement(Vec3.ZERO);
        this.mc.player.resetFallDistance();
    }

    // the orbit through real physics: tangential speed, plus a radial correction that holds the
    // configured distance and a soft vertical pull towards the target's level
    private void applyVelocity(Entity target, double radius, double speed) {
        Vec3 offset = this.mc.player.position().subtract(target.position());
        this.mc.player.setSprinting(false);
        this.mc.player.setDeltaMovement(OrbitMath.velocity(offset, radius, speed));
        this.mc.player.resetFallDistance();
    }

    // teleport destinations get checked before use, orbiting into a wall or a lava pool is on nobody's bucket list
    private boolean isSafeDestination(double x, double y, double z) {
        AABB box = this.mc.player.getBoundingBox()
            .move(x - this.mc.player.getX(), y - this.mc.player.getY(), z - this.mc.player.getZ());
        if (!this.mc.level.noBlockCollision(this.mc.player, box)) return false;

        // noBlockCollision ignores fluids, so the lava check is separate
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (this.mc.level.getFluidState(pos).is(FluidTags.LAVA)) return false;
        }

        return true;
    }

    private boolean isGoodTarget(Entity entity) {
        if (entity == this.mc.player || !entity.isAlive()) return false;
        if (!this.entities.get().contains(entity.getType())) return false;

        double range = this.range.get();
        if (range > 0.0 && !PlayerUtils.isWithin(entity, range)) return false;

        // velocity moves through the world so walls stop it honestly, only the teleport modes need sight
        if (this.requireLos.get() && this.mode.get() != AssertDominance.Mode.Velocity && !PlayerUtils.canSeeEntity(entity)) return false;

        if (entity instanceof Player player) {
            if (player.isSpectator()) return false;
            if (this.ignoreFriends.get() && !Friends.get().shouldAttack(player)) return false;
        } else if (this.ignoreNamed.get() && entity.hasCustomName()) {
            return false;
        }

        return true;
    }

    // nan guard for corrupted configs; the settings clamp themselves otherwise
    private static double sanitize(double value, double fallback, double min, double max) {
        if (!Double.isFinite(value)) return fallback;
        if (value < min) return min;
        return value > max ? max : value;
    }

    @Override
    public String getInfoString() {
        return this.mode.get().name();
    }

    // names are serialized into configs, don't rename
    public enum Mode {
        Orbit,
        Random,
        Velocity;
    }
}
