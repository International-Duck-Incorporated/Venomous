package net.venomous.meteoraddon.modules.inventory;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

public abstract class VanillaItems {
    private static boolean ready;

    @BeforeAll static synchronized void bootstrap() {
        if (ready) return;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // 26.3 binds item components and mining tags only when data is loaded.
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla))) {
            TagLoader.loadTagsForExistingRegistries(resources, registries).forEach(tags -> tags.apply());
        }
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
            .forEach(components -> components.apply());
        ready = true;
    }
}
