package net.venomous;

import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.venomous.commands.CommandExample;
import net.venomous.hud.HudExample;
import net.venomous.modules.ModuleExample;
import org.slf4j.Logger;

public class VenomousAddon extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Venomous");
    public static final HudGroup HUD_GROUP = new HudGroup("Venomous");

    @Override
    public void onInitialize() {
        LOG.info("Initializing Venomous");

        // Modules
        Modules.get().add(new ModuleExample());

        // Commands
        Commands.add(new CommandExample());

        // HUD
        Hud.get().register(HudExample.INFO);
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
