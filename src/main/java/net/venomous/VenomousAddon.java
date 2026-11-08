package net.venomous;

import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.venomous.modules.combat.Aimbot;
import net.venomous.modules.combat.BowAimbot;
import net.venomous.modules.combat.MaceAura;
import net.venomous.modules.combat.MaceKill;
import net.venomous.modules.combat.RodAimbot;
import net.venomous.modules.combat.TriggerBot;
import net.venomous.modules.movement.AssertDominance;
import net.venomous.modules.world.Scaffold;
import org.slf4j.Logger;

public class VenomousAddon extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Venomous");

    @Override
    public void onInitialize() {
        LOG.info("Initializing Venomous");

        // Modules
        Modules.get().add(new Scaffold());
        Modules.get().add(new MaceKill());
        Modules.get().add(new MaceAura());
        Modules.get().add(new Aimbot());
        Modules.get().add(new BowAimbot());
        Modules.get().add(new RodAimbot());
        Modules.get().add(new TriggerBot());
        Modules.get().add(new AssertDominance());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "net.venomous";
    }

    // Venomous lives on GitLab and Meteor's GithubRepo record cannot describe a
    // non-GitHub host. null is Meteor's own "no repository" and is null-checked
    // before use; contact.sources in fabric.mod.json points at the real home.
    @Override
    public GithubRepo getRepo() {
        return null;
    }
}
