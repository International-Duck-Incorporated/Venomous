package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;

public final class InventoryActions {
    private static int lastAction = Integer.MIN_VALUE;

    private InventoryActions() {}

    public static boolean ready(Minecraft mc, Class<? extends Module> conflicting) {
        var player = mc.player;
        return player != null && mc.level != null && mc.gameMode != null && player.isAlive()
            && !player.isSpectator() && !player.isCreative() && !player.isSleeping()
            && !player.isUsingItem() && !mc.options.keyUse.isDown()
            && mc.getCameraEntity() == player && mc.isWindowActive() && !mc.isPaused()
            && safeMenu(mc.gui.screen() != null || mc.gui.overlay() != null,
                player.containerMenu == player.inventoryMenu, player.inventoryMenu.getCarried().isEmpty())
            && available(mc) && !Modules.get().isActive(conflicting);
    }

    public static boolean available(Minecraft mc) {
        return mc.player != null && mc.player.tickCount != lastAction;
    }

    static boolean safeMenu(boolean screen, boolean ownInventory, boolean emptyCursor) {
        return !screen && ownInventory && emptyCursor;
    }

    public static void markAction(Minecraft mc) {
        lastAction = mc.player.tickCount;
    }

    // Only the player's inventory menu is allowed. All operations use menu indices, never raw inventory indices.
    static void click(Minecraft mc, int slot, int button, ContainerInput input) {
        var player = mc.player;
        markAction(mc);
        mc.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, slot, button, input, player);
    }
}
