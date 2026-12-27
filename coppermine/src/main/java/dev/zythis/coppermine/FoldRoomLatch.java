package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomRegistry.*;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Dormant, single server thread rehearsal for one installed entrance. Never moves a block,
 * changes the registry, grants access or issues an item. A real move needs a durable intent
 * and recovery protocol. An unload event or a save callback alone cannot authorize it.
 */
final class FoldRoomLatch {
    enum Status {
        STOPPING, SAVING, CONFIRM, WOULD_MOVE,
        VISITOR, SPONSORED, DENIED, CHANGED, TIMEOUT, CANCELLED, UNCERTAIN, STALE
    }

    /**
     * Fresh, complete observations for the whole affected subtree. Withhold the inspection if
     * coverage is unknown. Read the room from the verified registry and the installation from
     * its independent witness. Scope changes on membership/topology changes. Generation advances
     * on new work, reload, arrival or an isolation breach, including between two observations.
     * A visit counts even when another source wins the loading budget. Exits must stay available.
     */
    record Inspection(Room room, Entrance installed, UUID scope, long generation, boolean claimAllows,
                      boolean occupied, boolean arriving, boolean independentlySponsored,
                      boolean isolated, boolean stopped, boolean unloaded) {
        boolean quiet() {
            return isolated && stopped && unloaded;
        }

        Status refusal(UUID actor) {
            if (room == null || installed == null || scope == null || generation < 0
                    || room.phase() != Phase.ACTIVE || !installed.equals(room.entrance().orElse(null)))
                return Status.CHANGED;
            // Placement retired the original portable key. Match the installed generation.
            var key = installed.binding();
            if (key == null || !room.grant().room().equals(key.room()) || !room.grant().save().equals(key.save())
                    || key.generation() != room.key().generation() + 1) return Status.CHANGED;
            if (actor == null || !actor.equals(room.grant().owner()) || !claimAllows) return Status.DENIED;
            if (occupied || arriving) return Status.VISITOR;
            return independentlySponsored ? Status.SPONSORED : null;
        }
    }

    // A server-generated attempt is distinct from the door's permanent identity. Neither this
    // token nor a delayed callback can resume an attempt across a process restart.
    record Save(UUID attempt, Entrance entrance, UUID scope, long generation) {}

    private final int timeout;
    private final Supplier<Inspection> inspect;
    private UUID attempt;
    private Inspection initial;
    private long started, last, generation;
    private Save requested;
    private boolean durable;
    private boolean uncertain;

    FoldRoomLatch(int timeout, Supplier<Inspection> inspect) {
        if (timeout <= 0) throw new IllegalArgumentException("Positive waiting budget required");
        this.timeout = timeout;
        this.inspect = java.util.Objects.requireNonNull(inspect);
    }

    UUID attempt() { return attempt; }

    /** Idempotent save request. Flush and independently reread the exact generation once. */
    Save requested() { return requested; }

    Status begin(UUID actor, long tick) {
        if (uncertain) return Status.UNCERTAIN;
        if (attempt != null) {
            if (!owner(actor)) return Status.DENIED;
            return poll(attempt, tick); // a repeated request cannot extend the deadline
        }
        var now = inspect.get();
        if (tick < 0 || now == null) return Status.CHANGED;
        var refusal = now.refusal(actor);
        if (refusal != null) return refusal;
        initial = now;
        generation = now.generation;
        started = last = tick;
        attempt = UUID.randomUUID();
        return check(now);
    }

    Status poll(UUID id, long tick) {
        if (!current(id)) return Status.STALE;
        if (tick < last || tick - started >= timeout) return retire(Status.TIMEOUT);
        last = tick;
        return check(inspect.get());
    }

    private Status check(Inspection now) {
        if (now == null || !initial.room.equals(now.room) || !initial.scope.equals(now.scope)
                || !initial.installed.equals(now.installed)) return retire(Status.CHANGED);
        var refusal = now.refusal(initial.room.grant().owner());
        if (refusal != null) return retire(refusal);
        if (now.generation < generation
                || requested != null && (!now.quiet() || now.generation != requested.generation))
            return retire(Status.CHANGED);
        generation = now.generation;
        if (!now.quiet()) return Status.STOPPING;
        if (requested == null) requested = new Save(attempt, now.installed, now.scope, now.generation);
        return durable ? Status.CONFIRM : Status.SAVING;
    }

    /**
     * A receipt never performs the handoff or resets the deadline. The provider must drain older
     * writes, flush and verify the exact requested generation independently before reporting DURABLE.
     * Retiring a request can ignore a late notification. It cannot cancel underlying storage I/O.
     */
    void saved(Save receipt, Barrier result) {
        if (requested == null || !requested.equals(receipt)) return;
        if (result == Barrier.DURABLE) durable = true;
        else {
            uncertain = true; // require independent reconciliation before creating a fresh latch
            retire(Status.UNCERTAIN);
        }
    }

    Status cancel(UUID actor, UUID id) {
        if (!current(id)) return Status.STALE;
        return owner(actor) ? retire(Status.CANCELLED) : Status.DENIED;
    }

    /** Recheck at the owner's explicit confirmation. Return a one-shot observation, never a portable permit. */
    Status confirm(UUID actor, UUID id, long tick) {
        if (!current(id)) return Status.STALE;
        if (!owner(actor)) return Status.DENIED;
        var checked = poll(id, tick);
        return checked == Status.CONFIRM ? retire(Status.WOULD_MOVE) : checked;
    }

    private boolean owner(UUID actor) {
        return initial.room.grant().owner().equals(actor);
    }

    private boolean current(UUID id) {
        return attempt != null && attempt.equals(id);
    }

    private Status retire(Status status) {
        attempt = null;
        initial = null;
        requested = null;
        durable = false;
        return status;
    }
}
