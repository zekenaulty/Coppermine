package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** One reconciliation of a trusted snapshot. No tickets, world reads or retained loading authority. */
final class FoldRoomLoading {
    enum Binding { PLACED, IN_TRANSIT, INVALID }
    enum Stop { SOURCE, BINDING, NOT_CHILD, NOT_TICKING, QUOTA, OVERLAP, WORK }

    // One canonical ID per exterior chunk (including dimension) or independent physical visit.
    // Empty team means a visit. Revocation/disconnect invalidates the source even during unload delay.
    record Root(UUID source, Optional<UUID> team, boolean authorized, boolean ticking, List<UUID> doors) {
        Root {
            doors = List.copyOf(doors);
        }
    }

    // Include ALL exterior reservations, even those with no doors. Policy includes offline eligibility.
    record Allowance(int limit, Set<UUID> exterior, boolean policyAllows) {
        Allowance {
            exterior = Set.copyOf(exterior);
        }
    }

    // PLACED requires a current, independently validated binding. Parent comes from containment,
    // never from the link being followed. Chunk keys are in the one shared writable dimension.
    record Interior(Binding binding, Optional<UUID> parent, boolean ticking, Set<Long> chunks, List<UUID> doors) {
        Interior {
            Objects.requireNonNull(parent);
            chunks = Set.copyOf(chunks);
            doors = List.copyOf(doors);
        }
    }

    record Plan(Map<UUID, UUID> roomSources, Set<Long> chunks, Set<UUID> producing,
                Map<UUID, Integer> inheritedByTeam, int visitChunks, Set<Stop> stops) {}

    private record Request(UUID room, Optional<UUID> parent) {}

    /**
     * Stable root and door order decides sponsorship. Recompute on any evidence change, including
     * restart. A previously requested or still-resident chunk is never an independent source.
     * Work counts sources, links (including duplicates) and inspected chunk keys across all roots.
     */
    static Plan plan(List<Root> roots, Map<UUID, Allowance> teams, Map<UUID, Interior> rooms,
                     int visitLimit, int work) {
        var sources = new HashMap<UUID, UUID>();
        var charges = new HashMap<UUID, Integer>();
        var chunks = new HashSet<Long>();
        var producing = new HashSet<UUID>();
        var stops = EnumSet.noneOf(Stop.class);
        int visits = 0;
        for (var root : roots) {
            if (work <= 0) {
                stops.add(Stop.WORK);
                break;
            }
            work--;
            var team = root.team.orElse(null);
            var allowance = team == null ? null : teams.get(team);
            if (!root.authorized || !root.ticking || (team != null && (allowance == null
                    || !allowance.policyAllows || !allowance.exterior.contains(root.source)))) {
                stops.add(Stop.SOURCE);
                continue;
            }
            var queue = new ArrayDeque<Request>();
            if (root.doors.size() > work) {
                stops.add(Stop.WORK);
                continue;
            }
            work -= root.doors.size();
            for (var door : root.doors) queue.add(new Request(door, Optional.empty()));
            while (!queue.isEmpty()) {
                var request = queue.remove();
                var id = request.room;
                var room = rooms.get(id);
                if (room == null || room.binding != Binding.PLACED || room.chunks.isEmpty()) {
                    stops.add(Stop.BINDING);
                    continue;
                }
                // Reject back-edges and shortcuts even when the target already has a sponsor.
                if (!request.parent.equals(room.parent)) {
                    stops.add(Stop.NOT_CHILD);
                    continue;
                }
                if (sources.containsKey(id)) continue;
                int cost = room.chunks.size();
                long remaining = team == null ? (long) visitLimit - visits
                        : (long) allowance.limit - allowance.exterior.size() - charges.getOrDefault(team, 0);
                if (cost > remaining) {
                    stops.add(Stop.QUOTA);
                    continue;
                }
                if (cost > work) {
                    stops.add(Stop.WORK);
                    continue;
                }
                work -= cost;
                // Cells are disjoint. Conflicting identities cannot share a production chunk.
                if (room.chunks.stream().anyMatch(chunks::contains)) {
                    stops.add(Stop.OVERLAP);
                    continue;
                }
                sources.put(id, root.source);
                chunks.addAll(room.chunks);
                if (team == null) visits += cost;
                else charges.merge(team, cost, Integer::sum);

                // Reserve the whole room first. Wait for observed ticking before forwarding.
                if (!room.ticking) {
                    stops.add(Stop.NOT_TICKING);
                    continue;
                }
                producing.add(id);
                if (room.doors.size() > work) {
                    stops.add(Stop.WORK);
                    continue;
                }
                work -= room.doors.size();
                for (var door : room.doors) queue.add(new Request(door, Optional.of(id)));
            }
        }
        return new Plan(Map.copyOf(sources), Set.copyOf(chunks), Set.copyOf(producing),
                Map.copyOf(charges), visits, Set.copyOf(stops));
    }
}
