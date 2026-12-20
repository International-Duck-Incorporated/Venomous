package net.venomous.meteoraddon.modules.combat;

import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Set;

final class CombatTargets {
    private final Setting<Set<EntityType<?>>> types;

    CombatTargets(SettingGroup group) {
        types = group.add(new EntityTypeListSetting.Builder()
            .name("targets").description("Living entity types to target.")
            .defaultValue(EntityTypes.PLAYER).build());
    }

    static boolean canAct(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.gameMode != null
            && mc.gui.screen() == null && mc.gui.overlay() == null && mc.isWindowActive() && !mc.isPaused()
            && mc.getCameraEntity() == mc.player && mc.player.isAlive()
            && !mc.player.isSpectator() && !mc.player.isSleeping()
            && !mc.player.isUsingItem() && !mc.gameMode.isDestroying();
    }

    boolean accepts(Player self, LivingEntity target) {
        return target != self && target.level() == self.level() && types.get().contains(target.getType())
            && target.isAlive() && !target.isRemoved() && !target.isSpectator()
            && target.isPickable() && target.isAttackable() && !target.isInvisible()
            && !target.isSleeping() && !self.isAlliedTo(target)
            && (!(target instanceof Player player) || Friends.get().shouldAttack(player))
            && self.hasLineOfSight(target);
    }
}
