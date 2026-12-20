package net.venomous.meteoraddon.render;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class WorldPreview {
    public enum Tint {
        MINT(0x67e8bb), GOLD(0xffcf70), CORAL(0xff6464), ICE(0x86caff);

        final Color edge, fill, glow, clear;

        Tint(int rgb) {
            edge = new Color(0xff000000 | rgb);
            fill = new Color(0x36000000 | rgb);
            glow = new Color(0x98000000 | rgb);
            clear = new Color(rgb);
        }
    }

    private static final int SEGMENTS = 64;
    private static final double[] X = new double[SEGMENTS + 1], Z = new double[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = (i % SEGMENTS) * (2 * Math.PI / SEGMENTS);
            X[i] = Math.cos(angle);
            Z[i] = Math.sin(angle);
        }
    }

    private final Setting<Boolean> enabled;

    public WorldPreview(SettingGroup group, String description) {
        enabled = group.add(new BoolSetting.Builder().name("world-preview")
            .description(description).defaultValue(true).build());
    }

    public boolean visible() {
        var mc = Minecraft.getInstance();
        return enabled.get() && mc.player != null && mc.level != null && mc.player.isAlive()
            && !mc.gui.hud.isHidden() && mc.gui.screen() == null && mc.gui.overlay() == null;
    }

    public void target(Render3DEvent event, Entity target, double padding, Tint tint) {
        if (target != null) ring(event, target, target.getBbWidth() * .5 + padding, tint, false);
    }

    public void orbit(Render3DEvent event, Entity target, double radius, Tint tint) {
        ring(event, target, radius, tint, true);
    }

    private void ring(Render3DEvent event, Entity target, double radius, Tint tint, boolean dashed) {
        if (target == null || !visible() || target.level() != Minecraft.getInstance().level
            || !target.isAlive() || target.isRemoved() || target.isInvisible() || target.isSpectator()
            || !Double.isFinite(radius) || radius <= 0) return;

        // Follow the same interpolated feet as the entity model. Depth testing hides segments behind terrain.
        Vec3 center = target.getPosition(event.tickDelta);
        double y = center.y + .025;
        double top = y + (dashed ? .065 : .14);
        double inner = radius - (dashed ? .016 : .03);
        var renderer = event.depthRenderer;
        for (int i = 0; i < SEGMENTS; i++) {
            if (dashed && (i & 3) == 3) continue;
            double x0 = center.x + radius * X[i], z0 = center.z + radius * Z[i];
            double x1 = center.x + radius * X[i + 1], z1 = center.z + radius * Z[i + 1];
            renderer.gradientQuadVertical(x0, y, z0, x1, top, z1, tint.clear, tint.glow);
            renderer.quad(x0, y, z0, x1, y, z1,
                center.x + inner * X[i + 1], y, center.z + inner * Z[i + 1],
                center.x + inner * X[i], y, center.z + inner * Z[i], tint.glow);
            renderer.line(x0, y, z0, x1, y, z1, tint.edge);
        }
    }

    public void box(Render3DEvent event, AABB bounds, Tint tint) {
        if (visible()) event.depthRenderer.box(bounds.inflate(.008), tint.fill, tint.edge, ShapeMode.Both, 0);
    }
}
