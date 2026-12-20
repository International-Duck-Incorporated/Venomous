package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Items;
import net.venomous.meteoraddon.VenomousAddon;

import java.util.function.IntPredicate;

public final class AutoTotem extends Module {
    private final Setting<Double> health = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("health").description("Equip at or below this health including absorption, in half-hearts.")
        .defaultValue(10).range(0, 40).sliderRange(0, 20).build());
    private final Setting<Double> fall = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("fall-distance").description("Equip after falling this many blocks. Zero disables it.")
        .defaultValue(8).range(0, 64).sliderRange(0, 25).build());
    private final Setting<Boolean> hazards = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("hazards").description("Equip in lava, while burning, or when drowning.")
        .defaultValue(true).build());

    public AutoTotem() {
        super(VenomousAddon.CATEGORY, "venom-auto-totem", "Swaps a totem into the offhand in danger. Leaves it equipped.");
    }

    @EventHandler(priority = 100)
    private void onTick(TickEvent.Pre event) {
        if (!InventoryActions.ready(mc, meteordevelopment.meteorclient.systems.modules.combat.AutoTotem.class)) return;
        var player = mc.player;
        if (player.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING) return;
        boolean danger = hazards.get() && (player.isInLava() || player.isOnFire()
            || (player.isUnderWater() && player.getAirSupply() <= 0));
        if (!needed(player.getHealth() + player.getAbsorptionAmount(), health.get(), player.fallDistance, fall.get(), danger)) return;

        int slot = findTotem(index -> player.inventoryMenu.getSlot(index).getItem().getItem() == Items.TOTEM_OF_UNDYING);
        if (slot != -1) InventoryActions.click(mc, slot, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);
    }

    static boolean needed(double hp, double threshold, double distance, double fall, boolean danger) {
        return hp <= threshold || (fall > 0 && distance >= fall) || danger;
    }

    static int findTotem(IntPredicate containsTotem) {
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
            if (containsTotem.test(i)) return i;
        }
        return -1;
    }
}
