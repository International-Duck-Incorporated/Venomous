package net.venomous.meteoraddon.modules.combat;

import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.modules.automation.PlacementLook;
import net.venomous.meteoraddon.modules.inventory.InventoryActions;
import net.venomous.meteoraddon.modules.movement.Bridge;

public final class VenomCrystalAura extends Module {
    private final Setting<Integer> turnSpeed = PlacementLook.speed(settings.getDefaultGroup(), 20);
    private final Setting<Keybind> actionKey = settings.getDefaultGroup().add(new KeybindSetting.Builder()
        .name("action-key").description("Hold to place and break crystals near valid targets.")
        .defaultValue(Keybind.fromKey(InputConstants.KEY_V)).build());
    private final Setting<Boolean> autoSwitch = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("auto-switch").description("Temporarily select an End Crystal from your hotbar to place.")
        .defaultValue(true).build());
    private final Setting<Double> minimum = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("min-damage").description("Minimum estimated damage to the nearest target in HP.")
        .defaultValue(6).range(1, 85).sliderRange(1, 30).build());
    private final Setting<Double> maximum = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("max-self-damage").description("Block actions that could cost more than this many HP.")
        .defaultValue(6).range(0, 40).sliderRange(0, 20).build());
    private final Setting<Double> reserve = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("reserve-health").description("Minimum HP left after the blast, including absorption.")
        .defaultValue(6).range(0, 40).sliderRange(0, 20).build());
    private final Setting<Boolean> totemOverride = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("totem-override").description("Ignore self-damage, reserve and lethal limits while holding a totem in either hand. Can consume the totem.")
        .defaultValue(true).build());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("action-delay").description("Minimum ticks between actions.")
        .defaultValue(6).range(2, 40).sliderRange(2, 20).build());

    private ClientLevel world;
    private CrystalPreview displayed;
    private CrystalPreview preview;
    private String stats;
    private AABB highlight;
    private Color outline;
    private Color fill;
    private int cooldown;

    public VenomCrystalAura() {
        super(VenomousAddon.CATEGORY, "venom-crystal-aura", "Preview crystal damage and hold a key to place or break crystals near players and hostile mobs.");
    }

    @Override public void onDeactivate() { reset(); }
    @EventHandler private void onLeave(GameLeftEvent event) { reset(); }

    private void reset() {
        clearPreview();
        world = null;
        cooldown = 0;
    }

    private void clearPreview() {
        preview = null;
        stats = null;
        highlight = null;
        displayed = null;
    }

    private boolean available() {
        return CombatTargets.canAct(mc) && !mc.gui.hud.isHidden() && !mc.player.isPassenger()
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
            clearPreview();
            return;
        }

        boolean held = actionKey.get().isPressed();
        boolean protectedByTotem = totemOverride.get() && mc.player.isHolding(Items.TOTEM_OF_UNDYING);
        var limits = new CrystalPreview.Limits(minimum.get(), maximum.get(), reserve.get(), protectedByTotem);
        var choice = CrystalArena.choose(mc.player, limits, autoSwitch.get());
        if (choice == null) {
            clearPreview();
            return;
        }

        preview = choice.preview();
        stats = preview.readout();
        // Keep the depth-tested highlight just above the block surface.
        highlight = new AABB(preview.site().base()).inflate(0.003);
        outline = new Color(accent());
        fill = new Color((accent() & 0xffffff) | 0x36000000);

        // The player must have seen this exact site and action as ready on the previous frame.
        boolean confirmed = held && cooldown == 0 && preview.canAct(displayed);
        displayed = null;
        if (!confirmed || !InventoryActions.available(mc)) return;
        if (choice.hit() != null) {
            var actual = PlacementLook.INSTANCE.face(mc, choice.hit(), turnSpeed.get());
            if (actual == null) return;
            choice = new CrystalArena.Choice(preview, actual, null, choice.supply());
        }
        if (CrystalArena.act(mc.player, choice)) {
            InventoryActions.markAction(mc);
            cooldown = delay.get();
        }
    }

    @Override public String getInfoString() {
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
        else if (status.actionable()) {
            String control = actionKey.get().isPressed() ? "Active" : "Hold " + actionKey.get();
            if (cooldown > 0) control = "Wait " + cooldown + (cooldown == 1 ? " tick" : " ticks");
            headline = action + "  /  " + control;
            if (status == CrystalPreview.Status.TOTEM) headline += "  /  " + status.label;
        }
        int width = Math.max(mc.font.width(headline), mc.font.width(stats)) + 18;
        int left = (event.graphics.guiWidth() - width) / 2;
        int top = event.graphics.guiHeight() / 2 + 20;
        int color = accent();
        event.graphics.fill(left, top, left + width, top + 29, 0xdc101720);
        event.graphics.fill(left, top, left + 2, top + 29, color);
        event.graphics.text(mc.font, headline, left + 9, top + 5, color, false);
        event.graphics.text(mc.font, stats, left + 9, top + 16, 0xfff0f3f6, false);
        displayed = status.actionable() ? preview : null;
    }
}
