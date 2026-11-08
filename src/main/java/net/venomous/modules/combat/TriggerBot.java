package net.venomous.modules.combat;

import java.util.Random;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.SwingMode;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.venomous.VenomousAddon;
import net.venomous.utils.CrosshairScanner;

// attacks whatever the crosshair sits on, at full charge, on a randomized delay between the two
// sliders. the ray dies on walls, so nothing gets swung at through blocks
public class TriggerBot extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
    private final SettingGroup sgTarget = this.settings.createGroup("Targeting");
    private final SettingGroup sgBehavior = this.settings.createGroup("Behavior");

    private final Setting<Double> radius = this.sgGeneral.add(new DoubleSetting.Builder()
        .name("radius")
        .description("How far the crosshair ray reaches, in blocks. Values above ~3.5 can flag Reach on Grim.")
        .defaultValue(3.0)
        .sliderMax(10.0)
        .build());

    private final Setting<TargetEntities> targetEntities = this.sgTarget.add(new EnumSetting.Builder<TargetEntities>()
        .name("target-entities")
        .description("Entity types that TriggerBot will target.")
        .defaultValue(TargetEntities.Players)
        .build());

    private final Setting<Boolean> targetFriends = this.sgTarget.add(new BoolSetting.Builder()
        .name("target-friends")
        .description("Target friends.")
        .defaultValue(false)
        .build());

    private final Setting<Boolean> ignoreNPCs = this.sgTarget.add(new BoolSetting.Builder()
        .name("ignore-npcs")
        .description("Attempt to ignore NPCs based on entity UUID. Only works on servers that give NPCs the nil UUID.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> ignoreDead = this.sgTarget.add(new BoolSetting.Builder()
        .name("ignore-dead")
        .description("Skip entities that are dead or dying.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> ignoreInvisible = this.sgTarget.add(new BoolSetting.Builder()
        .name("ignore-invisible")
        .description("Skip entities that are invisible.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> ignoreSleeping = this.sgTarget.add(new BoolSetting.Builder()
        .name("ignore-sleeping")
        .description("Skip players that are sleeping.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> triggerOnClick = this.sgBehavior.add(new BoolSetting.Builder()
        .name("trigger-on-click")
        .description("Only attack while the attack key is held down.")
        .defaultValue(false)
        .build());

    private final Setting<Integer> attackDelayMin = this.sgBehavior.add(new IntSetting.Builder()
        .name("attack-delay-min")
        .description("Minimum delay between attacks in milliseconds, counted from the moment the weapon comes up fully charged.")
        .defaultValue(50)
        .sliderMax(1000)
        .build());

    private final Setting<Integer> attackDelayMax = this.sgBehavior.add(new IntSetting.Builder()
        .name("attack-delay-max")
        .description("Maximum delay between attacks in milliseconds. A fixed delay is a fingerprint.")
        .defaultValue(150)
        .sliderMax(1000)
        .build());

    //state
    private final Random random = new Random();
    private long chargedAtMs;
    private long nextDelayMs;
    private Entity lastHit;

    public TriggerBot() {
        super(VenomousAddon.CATEGORY, "trigger-bot", "Attacks anything you are looking at.");
    }

    @Override
    public void onActivate() {
        this.chargedAtMs = 0L;
        this.nextDelayMs = this.randomDelay();
        this.lastHit = null;
    }

    @Override
    public void onDeactivate() {
        this.lastHit = null;
        this.chargedAtMs = 0L;
    }

    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null || this.mc.gameMode == null
            || this.mc.player.isDeadOrDying() || this.mc.player.isSpectator()) {
            this.lastHit = null;
            return;
        }

        if (this.triggerOnClick.get() && !this.mc.options.keyAttack.isDown()) {
            this.lastHit = null;
            // window restarts on the re-click, a rhythmic clicker gets no free first hit
            this.chargedAtMs = 0L;
            return;
        }

        long now = System.currentTimeMillis();

        // full charge only, slap damage ig
        if (this.mc.player.getAttackStrengthScale(1.0F) < 1.0F) {
            this.chargedAtMs = 0L;
            return;
        }

        // the delay sits on top of the charge, not inside it. counted from the tick the weapon
        // came up charged, otherwise the charge gate swallows the randomizer whole
        if (this.chargedAtMs == 0L) this.chargedAtMs = now;
        if (now - this.chargedAtMs < this.nextDelayMs) return;

        Entity ent = CrosshairScanner.raycastEntities(this.mc.player, this.mc.level, this.radius.get());
        if (ent == null) {
            this.lastHit = null;
            return;
        }

        if (!this.validTarget(ent)) {
            this.lastHit = null;
            return;
        }

        this.lastHit = ent;
        // vanilla 26.3 order straight from Minecraft.startAttack, gameMode.attack sends the
        // attack packet and resets the charge, then the arm swings and the punch packet follows
        this.mc.gameMode.attack(this.mc.player, ent);
        SwingMode.Both.attackSwing(InteractionHand.MAIN_HAND);
        this.chargedAtMs = 0L;
        this.nextDelayMs = this.randomDelay();
    }

    //targeting
    private boolean validTarget(Entity ent) {
        boolean typeOk = switch (this.targetEntities.get()) {
            case Players -> ent instanceof Player;
            case Living -> ent instanceof LivingEntity;
            case All -> ent.isPickable();
        };
        if (!typeOk) return false;

        if (ent instanceof Player player) {
            if (!this.targetFriends.get() && !Friends.get().shouldAttack(player)) return false;
            if (this.ignoreNPCs.get() && isNPC(player)) return false;
        }

        if (ent instanceof LivingEntity living) {
            if (this.ignoreDead.get() && !living.isAlive()) return false;
            if (this.ignoreInvisible.get() && living.isInvisible()) return false;
            if (this.ignoreSleeping.get() && living.isSleeping()) return false;
        } else if (this.targetEntities.get() != TargetEntities.All) {
            // non-living pickables (boats, minecarts) only pass under All
            return false;
        }

        return true;
    }

    // the nil uuid means npc on some servers. some
    private static boolean isNPC(Player player) {
        return player.getUUID().getMostSignificantBits() == 0 && player.getUUID().getLeastSignificantBits() == 0;
    }

    //misc
    private long randomDelay() {
        int min = this.attackDelayMin.get();
        int max = Math.max(this.attackDelayMax.get(), min);
        return min + (long) (this.random.nextDouble() * (max - min + 1));
    }

    @Override
    public String getInfoString() {
        return this.lastHit != null ? this.lastHit.getName().getString() : null;
    }

    public enum TargetEntities {
        Players,
        Living,
        All
    }
}
