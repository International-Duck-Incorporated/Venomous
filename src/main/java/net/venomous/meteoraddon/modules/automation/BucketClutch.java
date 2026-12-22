package net.venomous.meteoraddon.modules.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.EnumSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.render.WorldPreview;

public final class BucketClutch extends Automation {
    private final Setting<Integer> turnSpeed = PlacementLook.speed(settings.getDefaultGroup(), 36);
    enum Material { Water, Hay, WaterOrHay }

    private final Setting<Material> material = settings.getDefaultGroup().add(new EnumSetting.Builder<Material>()
        .name("material").description("Hay reduces fall damage but cannot guarantee survival.")
        .defaultValue(Material.WaterOrHay).build());
    private final Setting<Integer> distance = number("fall-distance", "Minimum predicted drop in blocks.", 5, 4, 30);
    private final WorldPreview preview = new WorldPreview(settings.getDefaultGroup(), "Mark the selected landing block.");
    private BlockPos landing;

    public BucketClutch() {
        super("venom-bucket-clutch", "Place water or hay under a dangerous fall.");
    }

    static boolean water(Material mode, boolean evaporates, boolean supplied) {
        return mode != Material.Hay && !evaporates && supplied;
    }

    @Override protected void reset() {
        super.reset();
        landing = null;
    }

    @EventHandler(priority = 120)
    private void tick(TickEvent.Pre event) {
        landing = null;
        if (!ready(null) || mc.gameMode.isDestroying()) return;
        var p = mc.player;
        var v = p.getDeltaMovement();
        if (p.onGround() || v.y >= -.25 || p.isInLiquid() || p.getAbilities().flying || p.isFallFlying()) return;
        // Start looking down before the ground is in interaction range.
        var point = p.position();
        for (int tick = 0; tick < 14; tick++) {
            double previousY = point.y;
            point = point.add(v);
            var base = BlockPos.containing(point);
            while (base.getY() + 1 < previousY && !mc.level.getBlockState(base.above()).isAir()) base = base.above();
            var state = mc.level.getBlockState(base);
            if (!state.getFluidState().isEmpty()) return;
            if (state.isCollisionShapeFullBlock(mc.level, base)) {
                if (state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HAY_BLOCK)
                    || !mc.level.isEmptyBlock(base.above())
                    || p.fallDistance + p.getY() - (base.getY() + 1) < distance.get()) return;
                var aim = Vec3.atCenterOf(base).add(0, .499, 0);
                int bucket = find(s -> s.is(Items.WATER_BUCKET));
                boolean pour = water(material.get(), mc.level.environmentAttributes().getValue(
                    EnvironmentAttributes.WATER_EVAPORATES, base.above()), bucket >= 0);
                int slot = pour ? bucket : material.get() == Material.Water ? -1 : find(s -> s.is(Items.HAY_BLOCK));
                if (slot < 0) return;
                landing = base.above();
                var hit = PlacementLook.INSTANCE.face(mc, new BlockHitResult(aim, Direction.UP, base, false), turnSpeed.get());
                if (hit == null || !reachable(base) || !reachable(landing)) return;
                if (pour) use(bucket, null, 2);
                else if (!p.getBoundingBox().intersects(new AABB(landing))) use(slot, hit, 2);
                return;
            }
            v = v.add(0, -.08, 0).multiply(.91, .98, .91);
        }
    }

    @EventHandler private void render(Render3DEvent event) {
        if (landing != null) preview.box(event, new AABB(landing), WorldPreview.Tint.ICE);
    }
}
