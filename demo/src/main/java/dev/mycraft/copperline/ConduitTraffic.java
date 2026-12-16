package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server budgets for cosmetic delivery samples. The normal transport never waits for these pictures. */
final class ConduitTraffic {
    static final int RANGE = 64, SOURCE_INTERVAL = 4, CAPTURES_PER_TICK = 24, CAPTURES_PER_SECOND = 96,
            EVENTS_PER_TICK = 8, EVENTS_PER_SECOND = 48, PLAYER_PER_SECOND = 24;
    private static final Map<ServerLevel, Budget> BUDGETS = new IdentityHashMap<>();

    private ConduitTraffic() { }

    /** Called before the existing route walk. Opaque networks allocate no appearance-only path metadata. */
    static boolean collect(ServerLevel level, BlockPos start) {
        if (level.players().isEmpty() || !transparent(level, start)
                || !ConduitVisualization.settled(level, start)) return false;
        // A visible point on any supported route must be within this conservative sphere of its start.
        // Distant chunk-loaded factories should not consume the nearby player's cosmetic budget.
        int broadRange = RANGE + ConduitRoutes.LIMIT;
        boolean nearby = false;
        for (var player : level.players()) {
            if (!player.hasDisconnected() && player.distanceToSqr(start.getX() + .5, start.getY() + .5, start.getZ() + .5)
                    <= broadRange * broadRange) { nearby = true; break; }
        }
        if (!nearby) return false;
        long now = level.getGameTime();
        var budget = budget(level, now);
        if (budget.capturesTick >= CAPTURES_PER_TICK || budget.capturesSecond >= CAPTURES_PER_SECOND
                || budget.eventsTick >= EVENTS_PER_TICK || budget.eventsSecond >= EVENTS_PER_SECOND
                || budget.sampleAfter.getOrDefault(start, Long.MIN_VALUE) > now) return false;
        budget.capturesTick++;
        budget.capturesSecond++;
        return true;
    }

    /** Called only for a positive committed amount. Empty or blocked faces must not starve another face. */
    static boolean moved(ServerLevel level, ConduitRoutes.Route route, Direction entry, Item item) {
        if (route == null || item == Items.AIR) return false;
        long now = level.getGameTime();
        var budget = budget(level, now);
        if (budget.eventsTick >= EVENTS_PER_TICK || budget.eventsSecond >= EVENTS_PER_SECOND
                || budget.sampleAfter.getOrDefault(route.start(), Long.MIN_VALUE) > now) return false;
        // Bound route reconstruction and recipient checks even for a multi-slot batch with no viewers.
        budget.sampleAfter.put(route.start().immutable(), now + SOURCE_INTERVAL);
        var path = route.blocks();
        if (path.isEmpty() || path.size() > ConduitTransitPayload.MAX_ROUTE) return false;
        // The visual packet encodes adjacent steps only. Never draw a trail across a wireless hop.
        for (int i = 1; i < path.size(); i++) if (path.get(i).distManhattan(path.get(i-1)) != 1) return false;
        for (var pos : path) {
            if (!ConduitVisualization.settled(level, pos) || !transparent(level, pos)) return false;
        }
        var viewers = new ArrayList<ServerPlayer>();
        for (var player : level.players()) {
            if (player.hasDisconnected() || budget.playerEvents.getOrDefault(player.getUUID(), 0) >= PLAYER_PER_SECOND) continue;
            for (var pos : path) {
                if (player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= RANGE * RANGE
                        && player.getChunkTrackingView().contains(pos.getX() >> 4, pos.getZ() >> 4)) {
                    viewers.add(player);
                    break;
                }
            }
        }
        if (viewers.isEmpty()) return false;
        var packet = new ConduitTransitPayload(level.dimension().location(), item, path, entry, route.exit());
        budget.eventsTick++;
        budget.eventsSecond++;
        for (var player : viewers) {
            budget.playerEvents.merge(player.getUUID(), 1, Integer::sum);
            PacketDistributor.sendToPlayer(player, packet);
        }
        return true;
    }

    private static boolean transparent(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof CopperlineConduitBlock && state.getValue(CopperlineConduitBlock.TRANSPARENT);
    }

    private static Budget budget(ServerLevel level, long now) {
        var budget = BUDGETS.computeIfAbsent(level, ignored -> new Budget());
        if (budget.tick != now) { budget.tick = now; budget.capturesTick = 0; budget.eventsTick = 0; }
        long second = Math.floorDiv(now, 20);
        if (budget.second != second) {
            budget.second = second;
            budget.capturesSecond = 0;
            budget.eventsSecond = 0;
            budget.playerEvents.clear();
            budget.sampleAfter.entrySet().removeIf(entry -> entry.getValue() <= now);
        }
        return budget;
    }

    static void clear(ServerLevel level) { BUDGETS.remove(level); }
    static void clear() { BUDGETS.clear(); }

    private static final class Budget {
        long tick = Long.MIN_VALUE, second = Long.MIN_VALUE;
        int capturesTick, capturesSecond, eventsTick, eventsSecond;
        final Map<BlockPos, Long> sampleAfter = new HashMap<>();
        final Map<UUID, Integer> playerEvents = new HashMap<>();
    }
}
