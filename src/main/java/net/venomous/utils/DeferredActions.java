package net.venomous.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

// pending deferred actions, keyed by the caller that requested them. no minecraft types.
// a caller that re-requests every tick supersedes its own earlier entries: a backlog would all
// fire in the same tick once the rotation finally lands
public final class DeferredActions<A> {
    // re-checked right before the action runs; false discards it
    @FunctionalInterface
    public interface Guard {
        boolean shouldStillRun();
    }

    public static final class Pending<A> {
        private final Object owner;
        private final Guard guard;
        private final float yaw;
        private final float pitch;
        private final A action;
        // false when the yaw is the player's own: waiting for it measures the mouse, not the rotation
        private final boolean yawMatters;
        private int age;

        Pending(Object owner, Guard guard, float yaw, float pitch, A action, boolean yawMatters) {
            this.owner = owner;
            this.guard = guard;
            this.yaw = yaw;
            this.pitch = pitch;
            this.action = action;
            this.yawMatters = yawMatters;
        }

        public boolean yawMatters() {
            return this.yawMatters;
        }

        public float yaw() {
            return this.yaw;
        }

        public float pitch() {
            return this.pitch;
        }

        public A action() {
            return this.action;
        }

        public Guard guard() {
            return this.guard;
        }
    }

    private final List<Pending<A>> pending = new ArrayList<>();

    // replace=true drops this caller's earlier entries first
    public synchronized void add(Object owner, Guard guard, float yaw, float pitch, A action,
                                 boolean replace, boolean yawMatters) {
        if (replace) {
            this.pending.removeIf(entry -> entry.owner == owner);
        }

        this.pending.add(new Pending<>(owner, guard, yaw, pitch, action, yawMatters));
    }

    public synchronized boolean isEmpty() {
        return this.pending.isEmpty();
    }

    public synchronized boolean has(Object owner) {
        for (Pending<A> entry : this.pending) {
            if (entry.owner == owner) return true;
        }

        return false;
    }

    public synchronized void clear() {
        this.pending.clear();
    }

    // drops one caller's entries and leaves everyone else's alone. a module consuming its own
    // staged action must not take another module's pending one with it
    public synchronized void remove(Object owner) {
        this.pending.removeIf(entry -> entry.owner == owner);
    }

    // removes and returns every entry whose aim has landed, in queue order; entries that never
    // land age out after maxAge drains
    public synchronized List<Pending<A>> drain(Predicate<Pending<A>> isReady, int maxAge) {
        if (this.pending.isEmpty()) {
            return List.of();
        }

        List<Pending<A>> ready = null;

        for (int i = this.pending.size() - 1; i >= 0; i--) {
            Pending<A> entry = this.pending.get(i);

            if (isReady.test(entry)) {
                if (ready == null) {
                    ready = new ArrayList<>(2);
                }

                ready.add(entry);
                this.pending.remove(i);
            } else if (++entry.age > maxAge) {
                this.pending.remove(i);
            }
        }

        return ready == null ? List.of() : reversed(ready);
    }

    // the loop walks back to front so entries can be removed while iterating; callers get queue order
    private static <A> List<Pending<A>> reversed(List<Pending<A>> ready) {
        Collections.reverse(ready);
        return ready;
    }
}
