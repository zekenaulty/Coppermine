package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomLoading.*;

import dev.zythis.coppermine.FoldRoomInput.Inspection;
import dev.zythis.coppermine.FoldRoomInput.Route;
import dev.zythis.coppermine.FoldRoomRegistry.Entrance;
import dev.zythis.coppermine.FoldRoomRegistry.Role;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** One simulated installation, real registry reads and component-bearing stacks. No live grants. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RoomTransferGameTests {
    private static final UUID OWNER = id(1), WRITER = id(2), TEAM = id(3), PARTY = id(4), SITE = id(5);
    private static final GlobalPos HERE = GlobalPos.of(Level.OVERWORLD, new BlockPos(40, -60, 40));
    private static final GlobalPos INLET = GlobalPos.of(Level.OVERWORLD, new BlockPos(41, -60, 40));

    private static UUID id(int n) { return new UUID(0, n); }

    private static ItemStack stock(int n) {
        var stack = new ItemStack(Items.COPPER_INGOT, n);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Line 1"));
        return stack;
    }

    private static final class Trial {
        final RoomBindingStore disk = new RoomBindingStore();
        final FoldRoomRegistry book = new FoldRoomRegistry(id(6), disk);
        final FoldRoomInput input = new FoldRoomInput(book, this::observe);
        final Entrance door;
        final UUID room;
        Route route;
        ItemStackHandler target = new ItemStackHandler(1);
        UUID effective = TEAM, claim = TEAM;
        int limit = 2;
        boolean member = true, permitted = true, open = true, known = true, ticking = true;
        Binding binding = Binding.PLACED;
        Root root;

        Trial() {
            disk.simulatePlacement = true;
            disk.seed(OWNER, id(7));
            if (!book.reserve(OWNER, id(8), id(7))) throw new AssertionError("reserve");
            var key = book.issued(OWNER, id(8)).orElseThrow();
            door = book.prepare(OWNER, key, HERE).orElseThrow();
            if (!book.recover()) throw new AssertionError("bind");
            room = key.room();
            if (!book.access(OWNER, room, 0, WRITER, Optional.of(Role.BUILDER))) throw new AssertionError("role");
            route = new Route(WRITER, TEAM, SITE, door, 1, INLET, Direction.NORTH, 0);
            root = new Exterior(SITE, Optional.of(TEAM), true, true, List.of(room));
        }

        Inspection observe() {
            if (!known) return null;
            var inside = new Interior(binding, Optional.empty(), ticking, Set.of(1L), List.of());
            var plan = plan(List.of(root), Map.of(TEAM, new Allowance(limit, Set.of(SITE), true)),
                    Map.of(room, inside), 1, 16);
            return new Inspection(route, effective, claim, member, permitted, open, plan, target);
        }

        FoldRoomInput.Offer offer() {
            return input.preview(route, stock(4)).orElseThrow();
        }

        void reject(GameTestHelper h, FoldRoomInput.Offer offer) {
            var supplied = stock(4);
            var left = offer.commit(supplied);
            h.assertTrue(ItemStack.matches(left, stock(4)) && ItemStack.matches(supplied, stock(4))
                    && target.getStackInSlot(0).isEmpty(), "refusal changed the source or receiver");
        }
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferChangingTeam(GameTestHelper h) {
        var t = new Trial();
        var stale = t.offer();
        t.effective = PARTY; // the old team can still report membership
        t.reject(h, stale);
        t.effective = TEAM;
        t.reject(h, stale);
        var returned = t.offer();
        t.input.invalidate(); // leave and rejoin between preview and execution, same IDs again
        t.reject(h, returned);
        var good = t.offer();
        h.assertTrue(good.commit(stock(4)).isEmpty() && ItemStack.matches(good.commit(stock(4)), stock(4))
                && ItemStack.matches(t.target.getStackInSlot(0), stock(4)), "fresh transfer or replay");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferFreshConsent(GameTestHelper h) {
        var t = new Trial();
        var stale = t.offer();
        h.assertTrue(t.book.access(OWNER, t.room, 1, WRITER, Optional.of(Role.VISITOR)), "revoke edit");
        t.reject(h, stale);
        t.route = new Route(WRITER, TEAM, SITE, t.door, 2, INLET, Direction.NORTH, 0);
        h.assertTrue(t.book.permits(HERE, t.door.instance(), t.door.binding(), WRITER, 2, false)
                && t.input.preview(t.route, stock(4)).isEmpty(), "visitor became a writer");
        h.assertTrue(t.book.access(OWNER, t.room, 2, WRITER, Optional.of(Role.BUILDER)), "restore edit");
        h.assertTrue(t.input.preview(t.route, stock(4)).isEmpty(), "previous consent carried forward");
        t.route = new Route(WRITER, TEAM, SITE, t.door, 3, INLET, Direction.NORTH, 0);
        var partial = t.offer();
        t.disk.missing = RoomBindingStore.Source.INSTALLATIONS;
        t.reject(h, partial);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferStoppedOrUnverified(GameTestHelper h) {
        for (int i = 0; i < 10; i++) {
            var t = new Trial();
            var old = t.offer();
            switch (i) {
                case 0 -> t.known = false;
                case 1 -> t.member = false;
                case 2 -> t.permitted = false;
                case 3 -> t.open = false; // pickup of this door or an ancestor
                case 4 -> t.limit = 1;
                case 5 -> t.binding = Binding.IN_TRANSIT;
                case 6 -> t.ticking = false;
                case 7 -> t.claim = PARTY;
                case 8 -> t.root = new Visit(id(9), t.room, true, true);
                case 9 -> t.root = new Exterior(SITE, Optional.empty(), true, true, List.of(t.room));
            }
            t.reject(h, old);
            h.assertTrue(t.input.preview(t.route, stock(4)).isEmpty(), "unsafe preview " + i);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferInterruptedPreview(GameTestHelper h) {
        var t = new Trial();
        var pending = t.offer();
        t.known = false;
        h.assertTrue(t.input.preview(t.route, stock(4)).isEmpty(), "unverified input");
        t.known = true;
        t.reject(h, pending);
        var original = t.target;
        var prior = t.offer();
        t.target = new ItemStackHandler(1);
        t.offer();
        t.target = original;
        t.reject(h, prior);
        h.assertTrue(t.offer().commit(stock(4)).isEmpty(), "fresh input after interruption");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferReentrantReceiver(GameTestHelper h) {
        var t = new Trial();
        class Notifying extends ItemStackHandler {
            FoldRoomInput.Offer second;
            ItemStack returned;

            @Override protected void onContentsChanged(int slot) {
                returned = second.commit(stock(4));
            }
        }
        var handler = new Notifying();
        t.target = handler;
        var first = t.offer();
        handler.second = t.offer();
        h.assertTrue(first.commit(stock(4)).isEmpty() && ItemStack.matches(handler.returned, stock(4))
                && ItemStack.matches(handler.second.commit(stock(4)), stock(4))
                && ItemStack.matches(handler.getStackInSlot(0), stock(4)), "nested callback issued a retry");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferReplacementAndReroute(GameTestHelper h) {
        var t = new Trial();
        var stale = t.offer();
        var prior = t.target;
        t.target = new ItemStackHandler(1);
        t.reject(h, stale);
        h.assertTrue(prior.getStackInSlot(0).isEmpty(), "old handler changed");
        var redirected = t.offer();
        t.route = new Route(WRITER, TEAM, SITE, t.door, 1, INLET, Direction.SOUTH, 0);
        t.reject(h, redirected);
        var clone = new Entrance(HERE, id(10), t.door.binding());
        t.route = new Route(WRITER, TEAM, SITE, clone, 1, INLET, Direction.SOUTH, 0);
        h.assertTrue(t.input.preview(t.route, stock(4)).isEmpty(), "copied door accepted stock");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferComponentsAndSpace(GameTestHelper h) {
        var t = new Trial();
        var swapped = t.offer();
        var plain = new ItemStack(Items.COPPER_INGOT, 4);
        h.assertTrue(ItemStack.matches(swapped.commit(plain), plain)
                && ItemStack.matches(t.offer().commit(stock(3)), stock(3)), "substituted item or count");
        var partial = t.offer();
        h.assertTrue(t.target.getStackInSlot(0).isEmpty(), "preview inserted stock");
        t.target.setStackInSlot(0, stock(62));
        h.assertTrue(ItemStack.matches(partial.commit(stock(4)), stock(2))
                && ItemStack.matches(t.target.getStackInSlot(0), stock(64)), "lost partial remainder");
        h.assertTrue(t.input.preview(t.route, stock(4)).isEmpty(), "preview into a full receiver");
        t.target.setStackInSlot(0, ItemStack.EMPTY);
        var full = t.offer();
        t.target.setStackInSlot(0, stock(64));
        h.assertTrue(ItemStack.matches(full.commit(stock(4)), stock(4))
                && ItemStack.matches(t.target.getStackInSlot(0), stock(64)), "space disappeared after preview");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_transfer")
    public static void roomTransferConflictingOwners(GameTestHelper h) {
        var a = id(10);
        var b = id(11);
        var left = new Exterior(SITE, Optional.of(TEAM), true, true, List.of(a, b));
        var right = new Exterior(SITE, Optional.of(PARTY), true, true, List.of(b, a));
        var room = new Interior(Binding.PLACED, Optional.empty(), true, Set.of(1L), List.of());
        var rooms = Map.of(a, room, b, new Interior(Binding.PLACED, Optional.empty(), true, Set.of(2L), List.of()));
        var allowance = new Allowance(2, Set.of(SITE), true);
        var conflict = Map.of(TEAM, allowance, PARTY, allowance);
        for (var roots : List.of(List.of(left, right), List.of(right, left), List.of(left))) {
            var denied = plan(roots, conflict, rooms, 1, 32);
            h.assertTrue(denied.producing().isEmpty() && denied.chunks().isEmpty()
                    && denied.inheritedByTeam().isEmpty() && denied.sourceTeams().isEmpty()
                    && denied.stops().equals(Set.of(Stop.SOURCE)), "ambiguous exterior charged");
        }
        var valid = Map.of(TEAM, allowance);
        var duplicate = plan(List.of(left, left), valid, rooms, 1, 32);
        h.assertTrue(duplicate.chunks().isEmpty(), "duplicate canonical origin");
        var shortRead = plan(List.of(left), conflict, rooms, 1, 4);
        h.assertTrue(shortRead.chunks().isEmpty() && shortRead.stops().equals(Set.of(Stop.WORK)), "partial census");
        var visit = plan(List.of(left, right, new Visit(WRITER, b, true, true)), conflict, rooms, 1, 32);
        h.assertTrue(visit.producing().equals(Set.of(b)) && visit.sourceTeams().isEmpty()
                && visit.visitChunks() == 1, "independent visit lost");
        var fresh = plan(List.of(left), valid, rooms, 1, 32);
        h.assertTrue(fresh.producing().equals(Set.of(a)) && fresh.sourceTeams().equals(Map.of(SITE, TEAM))
                && fresh.inheritedByTeam().equals(Map.of(TEAM, 1)), "settled claim not charged once");
        h.succeed();
    }
}
