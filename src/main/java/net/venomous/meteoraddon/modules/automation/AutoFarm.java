package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.mixininterface.IVec3;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.movement.AssertDominance;
import net.venomous.meteoraddon.modules.movement.TargetStrafe;
import net.venomous.meteoraddon.render.WorldPreview;

import java.util.Comparator;

public final class AutoFarm extends Automation {
    private final Setting<Integer> turnSpeed = PlacementLook.speed(settings.getDefaultGroup(), 20);
    private final Setting<Integer> radius = number("radius", "Horizontal harvest radius.", 3, 1, 4);
    private final Setting<Boolean> collect = flag("collect", "Walk briefly toward nearby produce after harvesting on level, safe ground.", false);
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Mark the crop awaiting replanting.");
    private BlockPos plot;
    private Item seed;
    private int deadline, collectUntil;

    public AutoFarm() {
        super("venom-auto-farm", "Harvest mature crops and replant with hotbar seeds.");
    }

    @Override protected void reset() {
        super.reset();
        plot = null;
        collectUntil = 0;
    }

    static Item seed(BlockState state) {
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) return null;
        if (state.is(Blocks.WHEAT)) return Items.WHEAT_SEEDS;
        if (state.is(Blocks.CARROTS)) return Items.CARROT;
        if (state.is(Blocks.POTATOES)) return Items.POTATO;
        if (state.is(Blocks.BEETROOTS)) return Items.BEETROOT_SEEDS;
        return null;
    }

    @EventHandler(priority = -10)
    private void tick(TickEvent.Pre event) {
        if (!ready("farm") || !mc.player.onGround() || mc.gameMode.isDestroying()) return;
        int now = mc.player.tickCount;
        if (plot != null) {
            var state = mc.level.getBlockState(plot);
            if (now > deadline || !mc.level.getBlockState(plot.below()).is(Blocks.FARMLAND)
                || (!state.isAir() && seed(state) == null)) {
                plot = null;
                return;
            }
            if (!state.isAir()) return;
            var hit = trace(plot.below(), Vec3.atBottomCenterOf(plot).add(0, -.10, 0));
            if (hit != null && hit.getDirection() == Direction.UP && place(find(s -> s.is(seed)), hit, 4, turnSpeed.get())) {
                collectUntil = now + 35;
                plot = null;
            }
            return;
        }
        next = now + 4;
        int r = radius.get();
        var center = mc.player.blockPosition();
        for (var pos : BlockPos.betweenClosed(center.offset(-r, -1, -r), center.offset(r, 1, r))) {
            var cropSeed = seed(mc.level.getBlockState(pos));
            if (cropSeed == null || find(s -> s.is(cropSeed)) < 0 || !mc.level.getBlockState(pos.below()).is(Blocks.FARMLAND)) continue;
            var hit = trace(pos, Vec3.atCenterOf(pos));
            if (hit == null) continue;
            if (PlacementLook.INSTANCE.face(mc, hit, turnSpeed.get()) == null) {
                next = now;
                return;
            }
            if (BlockUtils.breakBlock(pos, true)) {
                plot = pos.immutable();
                seed = cropSeed;
                deadline = now + 40 + 180 / turnSpeed.get();
            }
            return;
        }
    }

    private boolean produce(ItemEntity item) {
        var s = item.getItem();
        return !item.hasPickUpDelay() && item.isAlive() && (s.is(Items.WHEAT) || s.is(Items.WHEAT_SEEDS)
            || s.is(Items.BEETROOT) || s.is(Items.BEETROOT_SEEDS) || s.is(Items.POTATO) || s.is(Items.CARROT));
    }

    @EventHandler private void move(PlayerMoveEvent event) {
        if (!collect.get() || plot != null || event.type != MoverType.SELF || event.movement == Vec3.ZERO
            || mc.player == null || mc.player.tickCount >= collectUntil || !canRun("farm") || mc.gameMode.isDestroying()) return;
        var p = mc.player;
        var keys = p.input.keyPresses;
        if (keys.forward() || keys.backward() || keys.left() || keys.right() || keys.jump() || keys.shift()
            || !p.onGround() || p.hurtTime > 0 || Modules.get().isActive(TargetStrafe.class)
            || Modules.get().isActive(AssertDominance.class)) {
            collectUntil = 0;
            return;
        }
        var nearest = mc.level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3, .25, 3), this::produce)
            .stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        if (nearest == null) return;
        var delta = nearest.position().subtract(p.position()).multiply(1, 0, 1);
        if (delta.lengthSqr() < .16) return;
        var step = delta.normalize().scale(.12);
        var body = p.getBoundingBox().move(step);
        if (!mc.level.noCollision(p, body) || !mc.level.getWorldBorder().isWithinBounds(body)) return;
        for (double x : new double[]{body.minX, body.maxX}) for (double z : new double[]{body.minZ, body.maxZ}) {
            var floor = mc.level.getBlockState(BlockPos.containing(x, body.minY - .1, z));
            if (!floor.is(Blocks.FARMLAND) && !floor.is(Blocks.DIRT) && !floor.is(Blocks.GRASS_BLOCK)) return;
        }
        ((IVec3) (Object) event.movement).meteor$setXZ(step.x, step.z);
    }

    @EventHandler private void render(Render3DEvent event) {
        if (plot != null) preview.box(event, new AABB(plot), WorldPreview.Tint.GOLD);
    }
}
