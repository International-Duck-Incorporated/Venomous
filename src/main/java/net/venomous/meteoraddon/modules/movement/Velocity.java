package net.venomous.meteoraddon.modules.movement;

import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.VenomousAddon;

public final class Velocity extends Module {
    enum Mode { Reduce, Cancel, Packet }

    private final Setting<Mode> mode = settings.getDefaultGroup().add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Reduce scales the change. Cancel keeps current motion. Packet scales the entire incoming velocity.")
        .defaultValue(Mode.Reduce).build());
    private final Setting<Integer> horizontal = percent("horizontal", 50);
    private final Setting<Integer> vertical = percent("vertical", 100);
    private final Setting<Boolean> explosions = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("explosions").description("Also scale explosion impulses.").defaultValue(false).build());

    public Velocity() {
        super(VenomousAddon.CATEGORY, "venom-velocity", "Adjusts local player velocity updates, including non-combat pushes.");
    }

    private Setting<Integer> percent(String name, int value) {
        return settings.getDefaultGroup().add(new IntSetting.Builder()
            .name(name).description("Percentage of " + name + " motion to keep.")
            .defaultValue(value).range(0, 100).sliderRange(0, 100).visible(() -> mode.get() != Mode.Cancel).build());
    }

    private static Velocity active() {
        var modules = Modules.get();
        if (modules == null || !modules.isActive(Velocity.class)
            || modules.isActive(meteordevelopment.meteorclient.systems.modules.movement.Velocity.class)) return null;
        var player = Minecraft.getInstance().player;
        return player == null || !player.isAlive() || player.isPassenger() || player.isSpectator()
            ? null : modules.get(Velocity.class);
    }

    public static Vec3 motion(int id, Vec3 incoming) {
        var player = Minecraft.getInstance().player;
        if (player == null || id != player.getId()) return incoming;
        Velocity module = active();
        return module == null ? incoming : module.adjust(player.getDeltaMovement(), incoming);
    }

    public static Vec3 explosion(Vec3 impulse) {
        Velocity module = active();
        return module == null || !module.explosions.get() ? impulse : module.adjust(Vec3.ZERO, impulse);
    }

    private Vec3 adjust(Vec3 current, Vec3 incoming) {
        return scale(mode.get(), current, incoming, horizontal.get(), vertical.get());
    }

    static Vec3 scale(Mode mode, Vec3 current, Vec3 incoming, int horizontal, int vertical) {
        if (mode == Mode.Cancel) return current;
        if (horizontal == 100 && vertical == 100) return incoming;
        Vec3 base = mode == Mode.Packet ? Vec3.ZERO : current;
        return base.add(incoming.subtract(base).multiply(horizontal / 100.0, vertical / 100.0, horizontal / 100.0));
    }
}
