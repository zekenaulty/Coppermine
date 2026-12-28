package dev.zythis.coppermine;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Dormant server-thread receiver for one explicitly authorized route. Never publish the
 * receiver or an offer as a public capability. An unsided insertion cannot identify its writer.
 * The caller retains the input until commit returns and must keep the actual remainder.
 */
final class FoldRoomInput {
    /** Server-side consent for this writer, entrance revision and particular receiving face. */
    record Route(UUID writer, UUID team, UUID source, FoldRoomRegistry.Entrance door, long revision,
                 GlobalPos inlet, Direction face, int slot) {
        Route {
            Objects.requireNonNull(writer);
            Objects.requireNonNull(team);
            Objects.requireNonNull(source);
            Objects.requireNonNull(door);
            Objects.requireNonNull(inlet);
            Objects.requireNonNull(face);
            if (revision < 0 || slot < 0) throw new IllegalArgumentException("Invalid revision or slot");
        }
    }

    /**
     * Observe again for every operation. Withhold if incomplete. Verify the current route
     * against the independent installation, actual endpoint and both claim policies. Member
     * refers to the writer's effective team. Open covers the entire path up to the exterior,
     * including pending pickup. Plan from the same reconciliation, never a saved plan.
     */
    record Inspection(Route current, UUID effectiveTeam, UUID claimTeam, boolean member,
                      boolean claimsAllow, boolean open, FoldRoomLoading.Plan plan, IItemHandler target) {}

    private final FoldRoomRegistry registry;
    private final Supplier<Inspection> inspect;
    private Object epoch = new Object();
    private Route active;
    private IItemHandler receiver;
    private boolean busy;

    FoldRoomInput(FoldRoomRegistry registry, Supplier<Inspection> inspect) {
        this.registry = Objects.requireNonNull(registry);
        this.inspect = Objects.requireNonNull(inspect);
    }

    /** Invalidate before any interruption of authority, ticking, consent, topology or custody,
     * even if reversed between observations. Discard the receiver and all offers on restart. */
    void invalidate() {
        epoch = new Object();
        active = null;
        receiver = null;
    }

    private IItemHandler resolve(Route route) {
        var now = inspect.get();
        if (now == null || !route.equals(now.current) || !now.member || !now.claimsAllow || !now.open
                || !route.team.equals(now.effectiveTeam) || !route.team.equals(now.claimTeam)
                || now.target == null || now.plan == null) return null;
        var door = route.door;
        var room = door.binding().room();
        // A visitor or another exterior can keep the workshop active without authorizing this route.
        if (!now.plan.producing().contains(room) || !route.source.equals(now.plan.roomSources().get(room))
                || !route.team.equals(now.plan.sourceTeams().get(route.source))
                || route.slot >= now.target.getSlots()
                || !registry.permits(door.site(), door.instance(), door.binding(), route.writer, route.revision, true))
            return null;
        return now.target;
    }

    /** A simulation promises neither space nor permission. Never move stock on this path. */
    Optional<Offer> preview(Route route, ItemStack input) {
        if (busy || input.isEmpty()) return Optional.empty();
        busy = true;
        try {
            var start = epoch;
            var target = resolve(route);
            if (target == null || start != epoch) {
                invalidate();
                return Optional.empty();
            }
            if (receiver != target || !route.equals(active)) {
                invalidate();
                receiver = target;
                active = route;
                start = epoch;
            }
            var left = target.insertItem(route.slot, input.copy(), true);
            if (start != epoch || left.getCount() >= input.getCount()) return Optional.empty();
            return Optional.of(new Offer(route, start, target, input.copy()));
        } finally {
            busy = false;
        }
    }

    final class Offer {
        private final Route route;
        private final Object started;
        private final IItemHandler target;
        private final ItemStack expected;
        private boolean spent;

        private Offer(Route route, Object started, IItemHandler target, ItemStack expected) {
            this.route = route;
            this.started = started;
            this.target = target;
            this.expected = expected;
        }

        /** One attempt, including refusals. Only for a synchronous, trusted receiver whose
         * mutation cannot race an authority change. No rollback for an arbitrary mod handler. */
        ItemStack commit(ItemStack input) {
            if (spent) return input;
            spent = true;
            if (busy || started != epoch || !ItemStack.matches(expected, input)) return input;
            busy = true;
            try {
                if (resolve(route) != target || started != epoch) {
                    invalidate();
                    return input;
                }
                return target.insertItem(route.slot, input.copy(), false);
            } finally {
                busy = false;
            }
        }
    }
}
