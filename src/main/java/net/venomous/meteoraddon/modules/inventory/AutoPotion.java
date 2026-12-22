package net.venomous.meteoraddon.modules.inventory;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.venomous.meteoraddon.VenomousAddon;
import net.venomous.meteoraddon.render.WorldPreview;
import net.venomous.meteoraddon.render.WorldPreview.Tint;
import net.venomous.meteoraddon.modules.movement.Bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

public final class AutoPotion extends Module {
    private final Setting<Double> health = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("health-threshold").description("Heal at or below this percentage of maximum health, excluding absorption.")
        .defaultValue(60).range(5, 100).sliderRange(5, 100).build());
    private final Setting<Boolean> instant = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("instant-health").description("Prioritize Instant Health when hurt.").defaultValue(true).build());
    private final Setting<Boolean> regeneration = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("regeneration").description("Use Regeneration when hurt if Instant Health is unavailable.")
        .defaultValue(true).build());
    private final Setting<Boolean> fireResistance = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("fire-resistance").description("Use Fire Resistance while burning or in lava.").defaultValue(false).build());
    private final Setting<Boolean> strength = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("strength").description("Maintain Strength whenever the effect is missing.").defaultValue(false).build());
    private final Setting<Boolean> speed = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("speed").description("Maintain Speed whenever the effect is missing.").defaultValue(false).build());
    private final Setting<Boolean> offhand = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("offhand").description("Also use splash potions already held in the offhand.").defaultValue(true).build());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("delay").description("Minimum ticks between throws.").defaultValue(10).range(5, 80).sliderRange(5, 40).build());
    private final Setting<Integer> lookTicks = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("look-ticks").description("Ticks to look down before throwing and the same number to look back up.")
        .defaultValue(4).range(3, 10).sliderRange(3, 10).build());
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Mark your feet while lining up a splash potion.");
    private int cooldown;
    private PotionLook look;
    private LocalPlayer owner;

    public AutoPotion() {
        super(VenomousAddon.CATEGORY, "auto-potion", "Throws beneficial splash potions at your feet while grounded.");
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (look != null && !look.returning()) preview.target(event, owner, .17, Tint.MINT);
    }

    @Override public void onDeactivate() {
        if (look != null && owner == mc.player) owner.setXRot(look.release(owner.getXRot()));
        clearLook();
        cooldown = 0;
    }

    @EventHandler private void onLeave(GameLeftEvent event) {
        clearLook();
        cooldown = 0;
    }

    // AutoTotem acts first. A throw reserves the rest of the tick before armor and cleaning.
    @EventHandler(priority = 50)
    private void onTick(TickEvent.Pre event) {
        if (mc.isPaused()) return;
        if (cooldown > 0) cooldown--;
        if (interrupted() || cooldown > 0 || (look != null && look.returning())) return;

        // Re-evaluate the health, effects and actual stacks right up to the throw.
        int slot = availableSlot();
        if (slot == -1) {
            if (look != null) look.turnBack();
            return;
        }
        if (look == null) {
            owner = mc.player;
            look = new PotionLook(owner.getXRot(), lookTicks.get());
        }
        InventoryActions.markAction(mc);
        if (look.ready()) {
            look.turnBack();
            throwPotion(slot);
        }
    }

    // Apply pitch after vanilla snapshots the old angle so it interpolates between ticks.
    @EventHandler(priority = -100)
    private void onPost(TickEvent.Post event) {
        if (look == null || mc.isPaused() || interrupted()) return;
        owner.setXRot(look.advance());
        if (look.finished()) clearLook();
    }

    private boolean interrupted() {
        if (look == null) return false;
        if (owner == mc.player && mc.getCameraEntity() == owner && owner.isAlive() && look.owns(owner.getXRot())) return false;
        clearLook();
        cooldown = Math.max(cooldown, delay.get());
        return true;
    }

    private void clearLook() {
        look = null;
        owner = null;
    }

    private int availableSlot() {
        if (!InventoryActions.ready(mc, Bridge.class) || mc.gameMode.isDestroying()
            || mc.options.keyAttack.isDown() || InvUtils.previousSlot != -1) return -1;
        var player = mc.player;
        if (!player.onGround() || player.isPassenger() || player.getAbilities().flying || player.isSwimming()) return -1;

        var wanted = wantedEffects();
        if (wanted.isEmpty()) return -1;
        return findPotion(wanted, player.getInventory()::getItem, offhand.get(), player.getCooldowns());
    }

    private List<Holder<MobEffect>> wantedEffects() {
        var player = mc.player;
        var wanted = new ArrayList<Holder<MobEffect>>(5);
        if (needsHealing(player.getHealth(), player.getMaxHealth(), health.get())) {
            if (instant.get()) wanted.add(MobEffects.INSTANT_HEALTH);
            if (regeneration.get() && !player.hasEffect(MobEffects.REGENERATION)) wanted.add(MobEffects.REGENERATION);
        }
        if (fireResistance.get() && (player.isOnFire() || player.isInLava())
            && !player.hasEffect(MobEffects.FIRE_RESISTANCE)) wanted.add(MobEffects.FIRE_RESISTANCE);
        if (strength.get() && !player.hasEffect(MobEffects.STRENGTH)) wanted.add(MobEffects.STRENGTH);
        if (speed.get() && !player.hasEffect(MobEffects.SPEED)) wanted.add(MobEffects.SPEED);
        return wanted;
    }

    static boolean needsHealing(float hp, float max, double percent) {
        return hp > 0 && hp < max && hp * 100.0 <= max * percent;
    }

    static int findPotion(List<Holder<MobEffect>> wanted, IntFunction<ItemStack> item, boolean offhand, ItemCooldowns cooldowns) {
        int best = -1;
        int rank = wanted.size();
        for (int i = offhand ? -1 : 0; i < Inventory.SELECTION_SIZE; i++) {
            int slot = i == -1 ? Inventory.SLOT_OFFHAND : i;
            ItemStack stack = item.apply(slot);
            if (!stack.is(Items.SPLASH_POTION) || cooldowns.isOnCooldown(stack)) continue;
            int candidate = potionRank(stack, wanted);
            if (candidate < rank) {
                best = slot;
                rank = candidate;
                if (rank == 0) break;
            }
        }
        return best;
    }

    private static int potionRank(ItemStack stack, List<Holder<MobEffect>> wanted) {
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return wanted.size();
        int rank = wanted.size();
        for (var effect : contents.getAllEffects()) {
            // Even a top-priority match can have a harmful extra effect.
            if (!effect.getEffect().value().isBeneficial()) return wanted.size();
            int index = wanted.indexOf(effect.getEffect());
            if (index >= 0) rank = Math.min(rank, index);
        }
        return rank;
    }

    private void throwPotion(int slot) {
        var player = mc.player;
        var hand = slot == Inventory.SLOT_OFFHAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean swap = hand == InteractionHand.MAIN_HAND && slot != player.getInventory().getSelectedSlot();
        if (swap && !InvUtils.swap(slot, true)) return;
        try {
            InventoryActions.markAction(mc);
            var animation = player.getItemInHand(hand).getInteractAnimation();
            if (mc.gameMode.useItem(player, hand) instanceof InteractionResult.Success success) {
                cooldown = delay.get();
                if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) player.swing(hand, animation, false);
            }
        } finally {
            if (swap) InvUtils.swapBack();
        }
    }
}
