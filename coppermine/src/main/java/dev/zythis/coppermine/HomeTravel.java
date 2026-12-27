package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Wait for an established home off the command or gate interaction tick. Founding has its own checks. */
@EventBusSubscriber(modid = "coppermine")
final class HomeTravel {
    private HomeTravel() {}
    // Radius two gives the arrival chunk entity-ticking status and prepares its immediate neighbors.
    // A FULL center alone can still leave the first player tick waiting for surrounding terrain.
    static final int RADIUS = 2;
    private static final TicketType<UUID> ARRIVAL = TicketType.create("coppermine_home_arrival",
        UUID::compareTo, RandomTeleport.TIMEOUT + 20);
    private static final Map<MinecraftServer, Map<UUID, Trip>> pending = new HashMap<>();
    // Gate packets can be followed by a cancellation before the deferred task gets to run.
    private static final Map<ServerPlayer, GateUse> clicks = new IdentityHashMap<>();

    enum State { WAIT, READY, CANCELLED, FAILED }

    record GateUse(ServerPlayer player, ServerLevel from, BlockPos pos, HubContent.GateBlock gate,
                   Optional<UUID> owner, HubContent.Homestead address) implements Runnable {
        boolean valid(ServerPlayer online, Optional<UUID> current, HubContent.Registry homes) {
            if (online != player || !player.isAlive() || player.isRemoved() || player.isSpectator()
                    || player.serverLevel() != from || !player.canInteractWithBlock(pos, 1)
                    || !from.hasChunkAt(pos) || !from.getBlockState(pos).is(gate)) return false;
            return gate.home == null || owner.equals(current) && Objects.equals(address,
                HubContent.lookup(homes, gate.home, player.getUUID(), current).address());
        }

        @Override public void run() {
            if (clicks.get(player) != this) return;
            clicks.remove(player);
            var online = player.server.getPlayerList().getPlayer(player.getUUID());
            if (online != player || !player.connection.isAcceptingMessages()) return;
            if (!valid(online, HubContent.currentOwner(player), HubContent.Registry.of(player.server))) {
                tell(player, "cancelled");
            } else if (gate.home == null) {
                HubContent.goToHub(player);
            } else {
                request(player, gate.home, true);
            }
        }
    }

    static void useGate(ServerPlayer player, BlockPos pos, HubContent.GateBlock gate) {
        var trips = pending.get(player.server);
        var trip = trips == null ? null : trips.get(player.getUUID());
        if (clicks.containsKey(player) || (trip != null && trip.player == player)) {
            tell(player, "loading");
            return;
        }
        // The vanilla interaction trigger reads the clicked position in the player's current
        // world after useWithoutItem returns. tell queues even on the server thread.
        var owner = HubContent.currentOwner(player);
        var address = gate.home == null ? null : HubContent.lookup(HubContent.Registry.of(player.server),
            gate.home, player.getUUID(), owner).address();
        var use = new GateUse(player, player.serverLevel(), pos.immutable(), gate, owner, address);
        clicks.put(player, use);
        player.server.tell(new TickTask(player.server.getTickCount(), use));
    }

    record Trip(ServerPlayer player, ServerLevel from, Vec3 start, Optional<UUID> owner,
                HubContent.Homestead address, int started, ServerLevel destination, UUID ticket) {
        void acquire() {
            destination.getChunkSource().addRegionTicket(ARRIVAL, new ChunkPos(address.pos()), RADIUS, ticket);
        }

        void release() {
            destination.getChunkSource().removeRegionTicket(ARRIVAL, new ChunkPos(address.pos()), RADIUS, ticket);
        }

        State state(ServerPlayer online, int now, boolean loaded) {
            if (online != player || !player.isAlive() || player.isRemoved() || player.serverLevel() != from
                    || player.position().distanceToSqr(start) > 16) return State.CANCELLED;
            if (now - started >= RandomTeleport.TIMEOUT) return State.FAILED;
            return loaded ? State.READY : State.WAIT;
        }

        boolean stillOwns(Optional<UUID> current, HubContent.Registry registry) {
            return owner.equals(current) && address.equals(
                HubContent.lookup(registry, address.home(), player.getUUID(), current).address());
        }

        void settle(Map<UUID, Trip> queue, State state, java.util.function.Consumer<State> outcome) {
            if (state == State.WAIT || !queue.remove(player.getUUID(), this)) return;
            try {
                outcome.accept(state);
            } finally {
                // A successful trip needs the ticket through the final landing and safety checks.
                release();
            }
        }
    }

    private static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.coppermine.home_gate.travel." + key), false);
    }

    static boolean request(ServerPlayer player, HubContent.Home kind, boolean mayFound) {
        var server = player.server;
        var queue = pending.computeIfAbsent(server, ignored -> new HashMap<>());
        var previous = queue.get(player.getUUID());
        if (clicks.containsKey(player) || (previous != null && previous.player == player)) {
            tell(player, "loading");
            return false;
        }
        if (previous != null) queue.remove(player.getUUID()).release();
        var level = server.getLevel(kind.dimension);
        var owner = HubContent.currentOwner(player);
        var home = HubContent.lookup(HubContent.Registry.of(server), kind, player.getUUID(), owner).address();
        if (level == null || home == null) return HubContent.goHome(player, kind, mayFound);
        if (loaded(level, home)) return HubContent.goHome(player, kind, false);
        // Even getChunkFuture waits synchronously when called on the 1.21.1 server thread.
        var trip = new Trip(player, player.serverLevel(), player.position(), owner, home,
            server.getTickCount(), level, UUID.randomUUID());
        trip.acquire();
        queue.put(player.getUUID(), trip);
        tell(player, "loading");
        return true;
    }

    static boolean loaded(ServerLevel level, HubContent.Homestead home) {
        var pos = home.pos();
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null
            && level.areEntitiesLoaded(ChunkPos.asLong(pos)) && level.isPositionEntityTicking(pos);
    }

    static boolean cancel(ServerPlayer player) {
        var queue = pending.get(player.server);
        var trip = queue == null ? null : queue.get(player.getUUID());
        boolean removed = trip != null && trip.player == player && queue.remove(player.getUUID(), trip);
        if (removed) trip.release();
        if (clicks.remove(player) != null) removed = true;
        tell(player, removed ? "cancelled" : "none");
        return removed;
    }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var queue = pending.get(server);
        if (queue == null || queue.isEmpty()) return;
        for (var trip : List.copyOf(queue.values())) {
            var player = trip.player;
            var online = server.getPlayerList().getPlayer(player.getUUID());
            var state = online == player && player.connection.isAcceptingMessages()
                ? trip.state(online, server.getTickCount(), loaded(trip.destination, trip.address)) : State.CANCELLED;
            var kind = trip.address.home();
            if (state != State.CANCELLED && (server.getLevel(kind.dimension) != trip.destination
                    || !trip.stillOwns(HubContent.currentOwner(player), HubContent.Registry.of(server)))) {
                state = State.CANCELLED;
            }
            trip.settle(queue, state, result -> {
                if (online != player || !player.connection.isAcceptingMessages()) return;
                if (result == State.CANCELLED) {
                    tell(player, "cancelled");
                } else if (result == State.FAILED) {
                    tell(player, "failed");
                } else {
                    HubContent.goHome(player, kind, false);
                }
            });
        }
    }

    @SubscribeEvent static void stop(ServerStoppingEvent event) {
        clicks.keySet().removeIf(player -> player.server == event.getServer());
        var queue = pending.remove(event.getServer());
        if (queue != null) queue.values().forEach(Trip::release);
    }
}
