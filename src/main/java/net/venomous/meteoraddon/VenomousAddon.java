package net.venomous.meteoraddon;

import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.MeteorClient;
import net.venomous.meteoraddon.modules.automation.PlacementLook;
import net.venomous.meteoraddon.modules.inventory.AutoEat;
import net.venomous.meteoraddon.modules.automation.AutoMine;
import net.venomous.meteoraddon.modules.automation.AutoSurround;
import net.venomous.meteoraddon.modules.automation.AutoTrap;
import net.venomous.meteoraddon.modules.automation.PearlEscape;
import net.venomous.meteoraddon.modules.automation.BucketClutch;
import net.venomous.meteoraddon.modules.inventory.AutoRefill;
import net.venomous.meteoraddon.modules.automation.AutoFish;
import net.venomous.meteoraddon.modules.automation.AutoFarm;
import net.venomous.meteoraddon.modules.movement.Bridge;
import net.venomous.meteoraddon.modules.movement.Velocity;
import net.venomous.meteoraddon.modules.movement.TargetStrafe;
import net.venomous.meteoraddon.modules.movement.AssertDominance;
import net.venomous.meteoraddon.modules.combat.Aimbot;
import net.venomous.meteoraddon.modules.combat.AntiBot;
import net.venomous.meteoraddon.modules.combat.MaceKill;
import net.venomous.meteoraddon.modules.combat.SpearKill;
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
        MeteorClient.EVENT_BUS.subscribe(PlacementLook.INSTANCE);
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
        Modules.get().add(new SpearKill());
        Modules.get().add(new AssertDominance());
        Modules.get().add(new AutoEat());
        Modules.get().add(new AutoMine());
        Modules.get().add(new AutoSurround());
        Modules.get().add(new AutoTrap());
        Modules.get().add(new PearlEscape());
        Modules.get().add(new BucketClutch());
        Modules.get().add(new AutoRefill());
        Modules.get().add(new AutoFish());
        Modules.get().add(new AutoFarm());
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
