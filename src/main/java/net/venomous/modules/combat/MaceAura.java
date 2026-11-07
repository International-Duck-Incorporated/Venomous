package net.venomous.modules.combat;

import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MaceItem;
import net.venomous.VenomousAddon;

// basic mace aura: nearest target in range, attack every delay ticks. nofall is built in - a
// ground-spoof packet while dropping, so smash combat doesn't cost you health (trick from the old
// no-fall-plus module, Packet mode)
public class MaceAura extends Module {
    //settings
    private final SettingGroup sgGeneral = this.settings.getDefaultGroup();

    private final Setting<Double> range = this.sgGeneral.add(
        new DoubleSetting.Builder()
            .name("range")
            .description("Attack range in blocks.")
            .defaultValue(4.5)
            .range(1.0, 6.0)
            .sliderMax(6.0)
            .build()
    );

    private final Setting<Boolean> onlyMace = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("only-mace")
            .description("Only attack while holding a mace.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> delay = this.sgGeneral.add(
        new IntSetting.Builder()
            .name("delay")
            .description("Ticks between attacks.")
            .defaultValue(10)
            .range(1, 20)
            .sliderMax(20)
            .build()
    );

    private final Setting<Boolean> noFall = this.sgGeneral.add(
        new BoolSetting.Builder()
            .name("no-fall")
            .description("Spoof the ground while falling so the drop deals no damage.")
            .defaultValue(true)
            .build()
    );

    // no-fall-plus's default trigger; a normal jump stays under it
    private static final float NOFALL_TRIGGER = 2.5F;

    //state
    private int ticksSinceAttack = 0;

    public MaceAura() {
        super(VenomousAddon.CATEGORY, "mace-aura", "Basic mace aura with built-in nofall.");
    }

    @Override
    public void onActivate() {
        this.ticksSinceAttack = 0;
    }

    @EventHandler
    private void onTick(Pre event) {
        if (this.mc.player == null || this.mc.level == null || this.mc.getConnection() == null) return;

        // nofall runs before the mace gate: the drop protection is wanted whatever the hand holds
        if (this.noFall.get() && this.mc.player.fallDistance >= NOFALL_TRIGGER) {
            this.mc.getConnection().send(new ServerboundMovePlayerPacket.StatusOnly(true,
                this.mc.player.horizontalCollision));
            this.mc.player.fallDistance = 0.0F;
        }

        if (this.onlyMace.get() && !(this.mc.player.getMainHandItem().getItem() instanceof MaceItem)) return;

        this.ticksSinceAttack++;
        if (this.ticksSinceAttack < this.delay.get()) return;
        this.ticksSinceAttack = 0;

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        double maxRangeSq = this.range.get() * this.range.get();

        for (LivingEntity e : this.mc.level.getEntitiesOfClass(LivingEntity.class,
            this.mc.player.getBoundingBox().inflate(this.range.get()))) {
            if (e == this.mc.player || e.isRemoved() || e.isDeadOrDying()) continue;

            double dSq = e.distanceToSqr(this.mc.player);
            if (dSq < bestDistSq && dSq <= maxRangeSq) {
                bestDistSq = dSq;
                best = e;
            }
        }

        if (best != null && this.mc.gameMode != null) {
            this.mc.gameMode.attack(this.mc.player, best);
        }
    }
}
