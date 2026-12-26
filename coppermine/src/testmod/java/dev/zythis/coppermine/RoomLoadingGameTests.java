package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomLoading.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Simulation only. No chunk tickets, production machines or world mutations. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RoomLoadingGameTests {
    private static final UUID TEAM = id(1), SITE = id(2), PLAYER = id(3), A = id(4), B = id(5);
    private static final Root FORCE = new Exterior(SITE, Optional.of(TEAM), true, true, List.of(A));
    private static final Root VISIT = new Visit(PLAYER, A, true, true);
    private static final Map<UUID, Interior> PAIR = Map.of(
            A, new Interior(Binding.PLACED, Optional.empty(), true, Set.of(1L), List.of(B, B)),
            B, new Interior(Binding.PLACED, Optional.of(A), true, Set.of(2L), List.of(A)));

    private static UUID id(int i) {
        return new UUID(0, i);
    }

    private static Map<UUID, Allowance> quota(int limit) {
        return Map.of(TEAM, new Allowance(limit, Set.of(SITE), true));
    }

    @GameTest(template = "test_room", batch = "room_loading")
    public static void roomLoadingFanOut(GameTestHelper h) {
        var rooms = new HashMap<UUID, Interior>();
        var doors = new ArrayList<UUID>();
        for (int i = 0; i < 16; i++) {
            var children = new ArrayList<UUID>();
            for (int j = 0; j < 16; j++) {
                int child = 100 + i * 16 + j;
                children.add(id(child));
                rooms.put(id(child), new Interior(Binding.PLACED, Optional.of(id(10 + i)), true,
                        Set.of((long) child), List.of()));
            }
            doors.add(id(10 + i));
            rooms.put(id(10 + i), new Interior(Binding.PLACED, Optional.empty(), true, Set.of(10L + i), children));
        }
        var roots = List.of(new Exterior(SITE, Optional.of(TEAM), true, true, doors));
        var one = plan(roots, quota(1), rooms, 0, 600);
        h.assertTrue(one.chunks().isEmpty() && one.producing().isEmpty() && one.inheritedByTeam().isEmpty()
                && one.stops().equals(Set.of(Stop.QUOTA)), "One exterior reservation sustained descendants");
        var full = plan(roots, quota(273), rooms, 0, 600);
        h.assertTrue(full.chunks().size() == 272 && full.producing().size() == 272
                && full.inheritedByTeam().equals(Map.of(TEAM, 272)) && full.stops().isEmpty(),
                "Positive control did not reach all 16 + 256 interiors");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_loading")
    public static void roomLoadingReconcile(GameTestHelper h) {
        var both = plan(List.of(FORCE, VISIT), quota(3), PAIR, 2, 32);
        h.assertTrue(both.inheritedByTeam().equals(Map.of(TEAM, 2)) && both.visitChunks() == 0
                && both.stops().equals(Set.of(Stop.NOT_CHILD)), "Duplicate charge or accepted back-edge");
        var visit = plan(List.of(VISIT), Map.of(), PAIR, 2, 32);
        h.assertTrue(visit.roomSources().equals(Map.of(A, PLAYER, B, PLAYER)) && visit.visitChunks() == 2
                && visit.inheritedByTeam().isEmpty(), "Surviving visit failed to take over");
        var released = plan(List.of(), quota(3), PAIR, 2, 32);
        var offline = plan(List.of(FORCE), Map.of(TEAM, new Allowance(3, Set.of(SITE), false)), PAIR, 2, 32);
        var revoked = plan(List.of(FORCE), Map.of(TEAM, new Allowance(3, Set.of(), true)), PAIR, 2, 32);
        for (var stopped : List.of(released, offline, revoked)) {
            h.assertTrue(stopped.chunks().isEmpty() && stopped.producing().isEmpty(), "Stale source kept loop alive");
        }
        var reduced = plan(List.of(FORCE), quota(2), PAIR, 2, 32);
        h.assertTrue(reduced.producing().equals(Set.of(A)), "Quota reduction did not suspend child");
        var restored = plan(List.of(FORCE), quota(3), PAIR, 2, 32);
        h.assertTrue(restored.equals(both), "Fresh plan failed to restore original sponsorship");

        // Each simulated production tick moves one unit from input to output. Inventory survives replans.
        var inputs = new HashMap<>(Map.of(A, 8, B, 8));
        var outputs = new HashMap<UUID, Integer>();
        for (var tick : List.of(both, visit, released, offline, revoked, reduced, restored)) {
            for (var room : tick.producing()) {
                inputs.merge(room, -1, Integer::sum);
                outputs.merge(room, 1, Integer::sum);
            }
        }
        h.assertTrue(outputs.equals(Map.of(A, 4, B, 3)) && inputs.equals(Map.of(A, 4, B, 5)),
                "Duplicate or missing simulated production, or inventory mismatch");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_loading")
    public static void roomLoadingNestedVisitDoesNotWakeItsParent(GameTestHelper h) {
        var inside = new Visit(PLAYER, B, true, true);
        var together = plan(List.of(FORCE, inside), quota(3), PAIR, 1, 32);
        h.assertTrue(together.visitChunks() == 0 && together.producing().equals(Set.of(A, B)), "Duplicate visit");
        var rooms = new HashMap<>(PAIR);
        rooms.put(A, new Interior(Binding.PLACED, Optional.empty(), false, Set.of(1L), List.of(B)));
        var alone = plan(List.of(inside), Map.of(), rooms, 1, 32);
        h.assertTrue(alone.roomSources().equals(Map.of(B, PLAYER)) && alone.visitChunks() == 1
                && alone.chunks().equals(Set.of(2L)) && alone.producing().equals(Set.of(B))
                && alone.stops().equals(Set.of(Stop.NOT_CHILD)), "Visit lost B or woke A through a back-edge");
        var shortcut = new Exterior(SITE, Optional.of(TEAM), true, true, List.of(B));
        h.assertTrue(plan(List.of(shortcut), quota(3), rooms, 1, 32).chunks().isEmpty()
                && plan(List.of(inside), Map.of(), rooms, 0, 32).chunks().isEmpty()
                && plan(List.of(), Map.of(), rooms, 1, 32).chunks().isEmpty(), "Invalid source sustained B");
        rooms.put(A, new Interior(Binding.PLACED, Optional.of(B), true, Set.of(1L), List.of(B)));
        var cycle = plan(List.of(inside), Map.of(), rooms, 2, 32);
        h.assertTrue(cycle.chunks().isEmpty() && cycle.stops().contains(Stop.BINDING), "Cyclic containment ran");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_loading")
    public static void roomLoadingSharesTheLimitAcrossRoots(GameTestHelper h) {
        var other = id(6);
        var c = id(7);
        var rooms = new HashMap<>(PAIR);
        // C cannot sponsor B, which belongs to A, even though both parents are at the same depth.
        rooms.put(c, new Interior(Binding.PLACED, Optional.empty(), true, Set.of(3L), List.of(B)));
        var second = new Exterior(other, Optional.of(TEAM), true, true, List.of(c));
        var budget = Map.of(TEAM, new Allowance(4, Set.of(SITE, other), true));
        var limited = plan(List.of(second, FORCE), budget, rooms, 0, 32);
        h.assertTrue(limited.producing().equals(Set.of(c, A)) && limited.inheritedByTeam().get(TEAM) == 2
                && limited.stops().equals(Set.of(Stop.NOT_CHILD, Stop.QUOTA)), "Borrowed quota or wrong parent");
        var survivor = plan(List.of(FORCE), quota(3), rooms, 0, 32);
        h.assertTrue(survivor.roomSources().equals(Map.of(A, SITE, B, SITE)), "Did not reassign sponsorship");
        rooms.put(c, new Interior(Binding.PLACED, Optional.empty(), true, Set.of(1L), List.of()));
        var overlap = plan(List.of(FORCE, second), Map.of(TEAM, new Allowance(5, Set.of(SITE, other), true)),
                rooms, 0, 32);
        h.assertTrue(overlap.stops().contains(Stop.OVERLAP) && overlap.producing().equals(Set.of(A, B))
                && overlap.chunks().size() == 2, "Overlapping chunk admitted twice");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_loading")
    public static void roomLoadingGates(GameTestHelper h) {
        var rooms = new HashMap<>(PAIR);
        for (var binding : List.of(Binding.INVALID, Binding.IN_TRANSIT)) {
            rooms.put(A, new Interior(binding, Optional.empty(), true, Set.of(1L), List.of(B)));
            h.assertTrue(plan(List.of(FORCE), quota(3), rooms, 0, 32).chunks().isEmpty(), "Unplaced room ran");
        }
        rooms.put(A, new Interior(Binding.PLACED, Optional.empty(), false, Set.of(1L), List.of(B)));
        var waiting = plan(List.of(FORCE), quota(3), rooms, 0, 32);
        h.assertTrue(waiting.chunks().equals(Set.of(1L)) && waiting.producing().isEmpty(),
                "Resident parent produced or forwarded");
        var resident = new Exterior(SITE, Optional.of(TEAM), true, false, List.of(A));
        var disconnected = new Visit(PLAYER, A, false, true);
        h.assertTrue(plan(List.of(resident, disconnected), quota(3), PAIR, 2, 32).chunks().isEmpty(),
                "Residence or disconnected visitor acted as a source");
        rooms.put(A, new Interior(Binding.PLACED, Optional.empty(), true, Set.of(1L, 3L), List.of(B)));
        var used = Map.of(TEAM, new Allowance(3, Set.of(SITE, id(99)), true));
        h.assertTrue(plan(List.of(FORCE, VISIT), used, rooms, 1, 32).chunks().isEmpty(),
                "Split a room across budgets or ignored unrelated exterior usage");
        h.assertTrue(plan(List.of(VISIT), Map.of(), PAIR, 1, 32).producing().equals(Set.of(A)),
                "Visit exceeded its fan-out bound");
        h.assertTrue(plan(List.of(FORCE), quota(3), PAIR, 0, 3).stops().equals(Set.of(Stop.WORK)),
                "Ignored traversal bound");
        h.succeed();
    }
}
