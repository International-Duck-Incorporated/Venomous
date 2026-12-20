package net.venomous.meteoraddon;

import com.mojang.logging.LogUtils;
import net.venomous.meteoraddon.modules.movement.Bridge;
import net.venomous.meteoraddon.modules.movement.Velocity;
import net.venomous.meteoraddon.modules.movement.TargetStrafe;
import net.venomous.meteoraddon.modules.movement.AssertDominance;
import net.venomous.meteoraddon.modules.combat.Aimbot;
import net.venomous.meteoraddon.modules.combat.AntiBot;
import net.venomous.meteoraddon.modules.combat.MaceKill;
import net.venomous.meteoraddon.modules.combat.TriggerBot;
import net.venomous.meteoraddon.modules.combat.VenomCrystalAura;
import net.venomous.meteoraddon.modules.inventory.AutoTotem;
import net.venomous.meteoraddon.modules.inventory.AutoArmor;
import net.venomous.meteoraddon.modules.inventory.AutoPotion;
import net.venomous.meteoraddon.modules.inventory.AutoTool;
import net.venomous.meteoraddon.modules.inventory.InventoryCleaner;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class VenomousAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Venomous");

    @Override
    public void onInitialize() {
        Modules.get().add(new AntiBot());
        Modules.get().add(new AutoTotem());
        Modules.get().add(new AutoPotion());
        Modules.get().add(new AutoArmor());
        Modules.get().add(new AutoTool());
        Modules.get().add(new InventoryCleaner());
        Modules.get().add(new Aimbot());
        Modules.get().add(new TriggerBot());
        Modules.get().add(new VenomCrystalAura());
        Modules.get().add(new Bridge());
        Modules.get().add(new Velocity());
        Modules.get().add(new TargetStrafe());
        Modules.get().add(new MaceKill());
        Modules.get().add(new AssertDominance());
        LogUtils.getLogger().info("Registered Venomous modules");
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
