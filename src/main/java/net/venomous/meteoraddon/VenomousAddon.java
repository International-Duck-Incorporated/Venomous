package net.venomous.meteoraddon;

import com.mojang.logging.LogUtils;
import net.venomous.meteoraddon.modules.movement.Bridge;
import net.venomous.meteoraddon.modules.combat.Aimbot;
import net.venomous.meteoraddon.modules.combat.TriggerBot;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class VenomousAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Venomous");

    @Override
    public void onInitialize() {
        Modules.get().add(new Aimbot());
        Modules.get().add(new TriggerBot());
        Modules.get().add(new Bridge());
        LogUtils.getLogger().info("Registered Venomous Aimbot, TriggerBot and Bridge");
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "net.venomous.meteoraddon";
    }
}
