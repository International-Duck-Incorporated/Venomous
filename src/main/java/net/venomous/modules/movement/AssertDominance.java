package net.venomous.modules.movement;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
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
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.venomous.VenomousAddon;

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
            .description("Orbit speed per tick.")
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

    private final Setting<Boolean> sendPackets = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("send-packets")
            .description("Send a position packet after each teleport.")
            .defaultValue(true)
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

    //state
    private double angle;
    private int ticks;

    public AssertDominance() {
        super(VenomousAddon.CATEGORY, "assert-dominance", "Circles the nearest player or mob: orbit, random teleports, or velocity physics.");
    }

    @Override
    public void onActivate() {
        this.ticks = 0;
        this.angle = 0.0;
    }

    @Override
    public void onDeactivate() {
        this.ticks = 0;
        this.angle = 0.0;
    }

    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null) return;

        Entity target = TargetUtils.get(this::isGoodTarget, this.priority.get());
        if (target == null) return;

        double radius = sanitize(this.radius.get(), 2.0, 0.0, 24.0);
        double speed = sanitize(this.speed.get(), 0.1, 0.0, 3.0);

        double x;
        double y;
        double z;

        switch (this.mode.get()) {
            case Orbit -> {
                this.angle += speed;
                x = target.getX() + Math.cos(this.angle) * radius;
                y = target.getY();
                z = target.getZ() + Math.sin(this.angle) * radius;
            }
            case Velocity -> {
                this.applyVelocity(target, radius, speed);
                return;
            }
            case Random -> {
                int delay = Math.max(1, this.randomDelay.get());
                if (++this.ticks < delay) return;
                this.ticks = 0;

                ThreadLocalRandom random = ThreadLocalRandom.current();
                double a = random.nextDouble(0.0, Math.PI * 2);
                double dist = randomDistance(random, radius);
                double yMax = sanitize(this.randomY.get(), 0.0, 0.0, 6.0);
                x = target.getX() + Math.cos(a) * dist;
                y = target.getY() + (yMax <= 0.0 ? 0.0 : random.nextDouble(-yMax, yMax));
                z = target.getZ() + Math.sin(a) * dist;
            }
            default -> {
                return;
            }
        }

        this.mc.player.setPos(x, y, z);
        if (this.sendPackets.get() && this.mc.getConnection() != null) {
            this.mc.getConnection().send(new Pos(x, y, z, this.mc.player.onGround(),
                this.mc.player.horizontalCollision));
        }
    }

    // the orbit through real physics: tangential speed, plus a radial correction that holds the
    // configured distance and a soft vertical pull towards the target's level
    private void applyVelocity(Entity target, double radius, double speed) {
        double dx = this.mc.player.getX() - target.getX();
        double dz = this.mc.player.getZ() - target.getZ();
        double dist = Math.hypot(dx, dz);

        // dead centre has no tangent; pick an arbitrary one so the orbit gets a direction
        if (dist < 1.0E-4) {
            dx = 1.0;
            dz = 0.0;
            dist = 1.0;
        }

        double ux = dx / dist;
        double uz = dz / dist;

        // tangent = perpendicular to the radial direction
        double vx = -uz * speed;
        double vz = ux * speed;

        double radialSpeed = Math.max(-0.5, Math.min(0.5, (radius - dist) * 0.4));
        vx += ux * radialSpeed;
        vz += uz * radialSpeed;

        double vy = Math.max(-0.3, Math.min(0.3, (target.getY() - this.mc.player.getY()) * 0.3));

        this.mc.player.setDeltaMovement(vx, vy, vz);
    }

    private boolean isGoodTarget(Entity entity) {
        if (entity == this.mc.player || !entity.isAlive()) return false;
        if (!this.entities.get().contains(entity.getType())) return false;

        double range = this.range.get();
        if (range > 0.0 && !PlayerUtils.isWithin(entity, range)) return false;

        if (entity instanceof Player player) {
            if (player.isSpectator()) return false;
            if (this.ignoreFriends.get() && !Friends.get().shouldAttack(player)) return false;
        } else if (this.ignoreNamed.get() && entity.hasCustomName()) {
            return false;
        }

        return true;
    }

    // never teleport right on top of the target: 0.75 floor on the ring
    private static double randomDistance(ThreadLocalRandom random, double radius) {
        double floor = 0.75;
        return radius <= floor ? Math.max(0.0, radius) : random.nextDouble(floor, radius);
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
