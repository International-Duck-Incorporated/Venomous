package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.venomous.meteoraddon.VenomousAddon;

public final class AntiBot extends Module {
    private final Setting<Boolean> roster = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("require-player-info").description("Ignore player entities missing from the server roster or using a mismatched name.")
        .defaultValue(true).build());
    private final Setting<Integer> age = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("minimum-age").description("Wait this many client ticks after a player appears.")
        .defaultValue(5).range(0, 100).sliderRange(0, 40).build());
    private final Setting<Boolean> creative = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("ignore-creative").description("Skip creative players.").defaultValue(true).build());

    public AntiBot() {
        super(VenomousAddon.CATEGORY, "anti-bot", "Filters likely NPC players out of Venomous target selection.");
    }

    static boolean accepts(Player player) {
        AntiBot filter = Modules.get().get(AntiBot.class);
        if (filter == null || !filter.isActive()) return true;
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(player.getUUID());
        return eligible(player.tickCount, filter.age.get(), filter.creative.get() && player.isCreative(),
            filter.roster.get(), player.getGameProfile().name(), info == null ? null : info.getProfile().name());
    }

    static boolean eligible(int age, int minimum, boolean excluded, boolean requireInfo, String name, String registered) {
        return !excluded && age >= minimum && (!requireInfo || name.equals(registered));
    }
}
