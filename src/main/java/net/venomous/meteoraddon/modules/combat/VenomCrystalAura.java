package net.venomous.meteoraddon.modules.combat;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.movement.Bridge;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class VenomCrystalAura extends Module {
    private final Setting<Keybind> actionKey = settings.getDefaultGroup().add(new KeybindSetting.Builder()
        .name("action-key").description("Hold to place and break crystals near hostile mobs in a private solo world.")
        .defaultValue(Keybind.fromKey(InputConstants.KEY_V)).build());
    private final Setting<Double> minimum = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("min-damage").description("Minimum estimated damage to the nearest hostile mob in HP.")
        .defaultValue(6).range(1, 85).sliderRange(1, 30).build());
    private final Setting<Double> maximum = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("max-self-damage").description("Block actions that could cost more than this many HP.")
        .defaultValue(6).range(0, 40).sliderRange(0, 20).build());
    private final Setting<Double> reserve = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("reserve-health").description("Minimum HP left after the blast, including absorption. Lethal blasts always stop.")
        .defaultValue(6).range(0, 40).sliderRange(0, 20).build());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("action-delay").description("Minimum ticks between actions.")
        .defaultValue(6).range(2, 40).sliderRange(2, 20).build());

    private ClientLevel world;
    private CompletableFuture<CrystalArena.Result> pending;
    private volatile CrystalPreview.Site requested;
    private CrystalPreview.Site displayed;
    private CrystalPreview preview;
    private String stats;
    private AABB highlight;
    private Color outline;
    private Color fill;
    private int cooldown;

    public VenomCrystalAura() {
        super(VenomousAddon.CATEGORY, "venom-crystal-aura", "Preview crystal damage and hold a key to practice against mobs in solo worlds.");
    }

    @Override public void onDeactivate() { reset(); }
    @EventHandler private void onLeave(GameLeftEvent event) { reset(); }

    private void reset() {
        cancelSample();
        world = null;
        cooldown = 0;
    }

    private void cancelSample() {
        requested = null;
        displayed = null;
        if (pending != null) pending.cancel(false);
        pending = null;
        preview = null;
        stats = null;
    }

    private boolean solo() {
        var server = mc.getSingleplayerServer();
        return mc.isLocalServer() && server != null && !server.isPublished();
    }

    private boolean available() {
        return solo() && CombatTargets.canAct(mc) && !mc.gui.hud.isHidden() && !mc.player.isPassenger()
            && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()
            && !Modules.get().isActive(Bridge.class)
            && !Modules.get().isActive(meteordevelopment.meteorclient.systems.modules.combat.CrystalAura.class);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (world != mc.level) {
            reset();
            world = mc.level;
        }
        if (cooldown > 0 && !mc.isPaused()) cooldown--;
        if (!available()) {
            cancelSample();
            return;
        }
        boolean held = actionKey.get().isPressed();
        if (!held) requested = null;

        // Keep at most one sample in flight. Never wait for the server on the render thread.
        if (pending != null) {
            if (!pending.isDone()) return;
            try {
                var result = pending.join();
                if (!Objects.equals(preview, result.preview())) {
                    preview = result.preview();
                    if (preview != null) {
                        stats = preview.readout();
                        // Keep the depth-tested highlight just above the block surface.
                        highlight = new AABB(preview.site().base()).inflate(0.003);
                        outline = new Color(accent());
                        fill = new Color((accent() & 0xffffff) | 0x36000000);
                    }
                }
                if (result.attempted()) cooldown = delay.get();
            } catch (CompletionException failure) {
                LogUtils.getLogger().error("Crystal practice failed", failure.getCause());
                error("Crystal practice stopped. See the game log.");
                toggle();
                return;
            }
        }

        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        var dimension = world.dimension();
        var limits = new CrystalPreview.Limits(minimum.get(), maximum.get(), reserve.get());
        // The player must have seen this exact site and action as ready on the previous frame.
        var confirmed = held && cooldown == 0 && preview != null && preview.canAct(displayed)
            ? preview.site() : null;
        displayed = null;
        requested = confirmed;
        pending = server.submit(() -> CrystalArena.sample(server, id, dimension, limits, confirmed,
            () -> requested == confirmed));
    }

    @Override public String getInfoString() {
        if (!solo()) return "Solo only";
        return preview == null ? "Idle" : preview.status().label;
    }

    private boolean visible() {
        return preview != null && world == mc.level && available();
    }

    private int accent() {
        if (preview.status().warning()) return 0xffff6464;
        return preview.status() == CrystalPreview.Status.READY ? 0xff67e8bb : 0xffffcf70;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!visible()) return;
        event.depthRenderer.box(highlight, fill, outline, ShapeMode.Both, 0);
    }

    @EventHandler
    private void onHud(Render2DEvent event) {
        if (!visible()) return;
        var status = preview.status();
        String action = preview.site().breaking() ? "Break" : "Place";
        String headline = status.label;
        if (status.warning()) headline = "BLOCKED  /  " + status.label;
        else if (status == CrystalPreview.Status.READY) {
            String control = actionKey.get().isPressed() ? "Active" : "Hold " + actionKey.get();
            if (cooldown > 0) control = "Wait " + cooldown + (cooldown == 1 ? " tick" : " ticks");
            headline = action + "  /  " + control;
        }
        int width = Math.max(mc.font.width(headline), mc.font.width(stats)) + 18;
        int left = (event.graphics.guiWidth() - width) / 2;
        int top = event.graphics.guiHeight() / 2 + 20;
        int color = accent();
        event.graphics.fill(left, top, left + width, top + 29, 0xdc101720);
        event.graphics.fill(left, top, left + 2, top + 29, color);
        event.graphics.text(mc.font, headline, left + 9, top + 5, color, false);
        event.graphics.text(mc.font, stats, left + 9, top + 16, 0xfff0f3f6, false);
        displayed = status == CrystalPreview.Status.READY ? preview.site() : null;
    }
}
