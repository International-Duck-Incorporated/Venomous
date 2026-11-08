package net.venomous.utils;

import java.util.List;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.entity.player.SendMovementPacketsEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;

// rotate, then act before the movement packet.
// meteor's Rotations.rotate runs its callback on SendMovementPacketsEvent.Post, so the interaction
// reaches the server after that tick's movement packet - "attacking/placing on POST" per
// AntiCheat-Addition. this keeps meteor's rotation handling but defers the action to Pre of a
// following tick, once the server has actually seen the rotation.
// passing the module as owner ties the action to its lifetime: switched off = dropped
public final class PreRotate {
    // how close the server rotation must be, degrees, before the action fires
    private static final float TOLERANCE = 1.5F;

    // ticks a queued action may wait for its rotation before being discarded
    private static final int MAX_AGE = 5;

    private static final DeferredActions<Runnable> PENDING = new DeferredActions<>();
    private static boolean initialised = false;

    private PreRotate() {
    }

    // subscribes the dispatcher to meteor's event bus; idempotent
    public static void init() {
        if (!initialised && MeteorClient.EVENT_BUS != null) {
            MeteorClient.EVENT_BUS.subscribe(PreRotate.class);
            initialised = true;
        }
    }

    // both axes are the caller's own here, the action waits for yaw and pitch to land
    public static void rotateThen(Module owner, double yaw, double pitch, Runnable action) {
        queue(owner, owner::isActive, yaw, pitch, 10, action, true, true);
    }

    // for a caller whose yaw is the player's own: that yaw moves with the mouse, so waiting for it
    // would only fire while the player happens to hold still, and the action dies after 5 ticks.
    // whether the rotation the server holds is good enough is the caller's own question - the
    // scaffold asks it of the ray it traces
    public static void rotateThenOnPitch(Module owner, double yaw, double pitch, Runnable action) {
        queue(owner, owner::isActive, yaw, pitch, 10, action, true, false);
    }

    private static void queue(Object owner, DeferredActions.Guard guard, double yaw, double pitch, int priority,
                               Runnable action, boolean replace, boolean yawMatters) {
        if (action == null) {
            Rotations.rotate(yaw, pitch, priority, null);
            return;
        }

        init();

        // no callback to Rotations.rotate: running one would put us back on POST
        Rotations.rotate(yaw, pitch, priority, null);

        PENDING.add(owner, guard, (float) yaw, (float) pitch, action, replace, yawMatters);
    }

    public static void cancelAll() {
        PENDING.clear();
    }

    public static void cancel(Module owner) {
        PENDING.remove(owner);
    }

    // a caller that must not share a tick with its own queued action (placement + sneak input)
    // asks this at the start of the tick
    public static boolean hasPending(Module owner) {
        return PENDING.has(owner);
    }

    // re-stages the rotation on the live camera yaw. when no fresh rotation arrives meteor re-sends
    // the last staged one for up to rotationHoldTicks (default 4) by overwriting the packet
    // rotation: the walk in that packet ran on the live camera yaw, so every degree the mouse moved
    // since staging is unpredicted movement to grim's Simulation. doesn't touch the queue and
    // doesn't move the view - the staged yaw was already the camera's own
    public static void followCameraYaw(double cameraYaw, double pitch) {
        // priority 10 matches rotateThenOnPitch so a refresh can't outrank the caller's own staging
        Rotations.rotate(cameraYaw, pitch, 10, null);
    }

    // highest priority: the interaction is written before anything else sends movement this tick
    @EventHandler(priority = EventPriority.HIGHEST)
    private static void onSendMovementPacketsPre(SendMovementPacketsEvent.Pre event) {
        if (PENDING.isEmpty()) {
            return;
        }

        List<DeferredActions.Pending<Runnable>> ready = PENDING.drain(PreRotate::isServerReady, MAX_AGE);

        // run outside the lock: actions may queue more rotations. the guard is checked last - a
        // queued action may have been invalidated while waiting
        for (DeferredActions.Pending<Runnable> pending : ready) {
            if (pending.guard() != null && !pending.guard().shouldStillRun()) continue;
            pending.action().run();
        }
    }

    // never let actions survive a disconnect or world change
    @EventHandler
    private static void onTick(TickEvent.Pre event) {
        if (MeteorClient.mc.player == null || MeteorClient.mc.level == null) {
            cancelAll();
        }
    }

    private static boolean isServerReady(DeferredActions.Pending<Runnable> pending) {
        return RotationReadiness.isReady(
            Rotations.serverYaw, Rotations.serverPitch,
            pending.yaw(), pending.pitch(),
            pending.yawMatters(), TOLERANCE);
    }
}
