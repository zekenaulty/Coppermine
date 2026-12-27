package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomLatch.Status.*;
import static dev.zythis.coppermine.FoldRoomRegistry.*;

import dev.zythis.coppermine.FoldRoomLatch.Inspection;
import dev.zythis.coppermine.FoldRoomLatch.Save;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RoomLatchGameTests {
    private static final UUID OWNER = UUID.randomUUID(), OTHER = UUID.randomUUID();
    private static final GlobalPos HERE = GlobalPos.of(Level.OVERWORLD, new BlockPos(40, -60, 40));

    /** Real dormant registry checks over the existing simulated store. No world or live ticket changes. */
    private static final class Trial {
        final RoomBindingStore disk = new RoomBindingStore();
        final FoldRoomRegistry book = new FoldRoomRegistry(UUID.randomUUID(), disk);
        final FoldRoomLatch latch = new FoldRoomLatch(200, this::now);
        final Entrance door;
        Entrance witness;
        UUID scope = UUID.randomUUID();
        long generation = 1;
        boolean allowed = true, visitor, arrival, sponsored, unavailable;
        boolean isolated = true, stopped = true, unloaded = true;

        Trial() {
            var blank = UUID.randomUUID();
            var op = UUID.randomUUID();
            disk.seed(OWNER, blank);
            if (!book.reserve(OWNER, op, blank)) throw new AssertionError("reserve");
            var key = book.issued(OWNER, op).orElseThrow();
            witness = door = book.prepare(OWNER, key, HERE).orElseThrow();
            disk.installations.put(door.instance(), new FoldRoomPlacement(
                    new FoldRoomPlacement.Census(key, 0, 1), new FoldRoomPlacement.Block(HERE, key, door.instance()),
                    new FoldRoomPlacement.Receipt(OWNER, key, HERE, door.instance())));
            if (!book.recover()) throw new AssertionError("activate simulated installation");
        }

        Inspection now() {
            if (unavailable) return null;
            var room = book.room(door.binding().room()).orElseThrow();
            return new Inspection(room, witness, scope, generation, allowed, visitor, arrival, sponsored,
                    isolated, stopped, unloaded);
        }

        UUID saved(GameTestHelper h) {
            h.assertTrue(latch.begin(OWNER, 10) == SAVING, "Missing save request");
            var id = latch.attempt();
            latch.saved(latch.requested(), Barrier.DURABLE);
            h.assertTrue(latch.poll(id, 11) == CONFIRM, "Missing confirmation step");
            return id;
        }

        void intact(GameTestHelper h) {
            h.assertTrue(disk.debits() == 1 && disk.credits() == 0 && disk.installations.size() == 1
                    && book.permits(HERE, door.instance(), door.binding(), OWNER, now().room().revision(), true),
                    "Latch changed the live registry evidence");
        }
    }

    @GameTest(template = "test_room", batch = "room_latch")
    public static void latchRequiresEveryShutdownObservationAndOwnerConfirmation(GameTestHelper h) {
        var t = new Trial();
        var l = t.latch;
        t.stopped = t.unloaded = t.isolated = false;
        h.assertTrue(l.begin(OWNER, 2) == STOPPING && l.requested() == null, "Early save");
        var id = l.attempt();
        t.stopped = true;
        t.generation++;
        h.assertTrue(l.poll(id, 4) == STOPPING, "Accepted stopped work alone");
        t.unloaded = true;
        h.assertTrue(l.poll(id, 8) == STOPPING, "Forgot isolation");
        t.isolated = true;
        t.unloaded = false;
        h.assertTrue(l.poll(id, 10) == STOPPING, "Forgot actual unload");
        t.unloaded = true;
        h.assertTrue(l.poll(id, 12) == SAVING, "No flush requested");
        var save = l.requested();
        l.saved(new Save(id, t.door, t.scope, t.generation - 1), Barrier.DURABLE);
        h.assertTrue(l.confirm(OWNER, id, 13) == SAVING, "Accepted an older snapshot");
        l.saved(save, Barrier.DURABLE);
        l.saved(save, Barrier.DURABLE);
        h.assertTrue(l.poll(id, 14) == CONFIRM && l.confirm(OTHER, id, 14) == DENIED,
                "Save or another player bypassed confirmation");
        h.assertTrue(l.confirm(OWNER, id, 15) == WOULD_MOVE && l.attempt() == null
                && l.confirm(OWNER, id, 15) == STALE, "Handoff was replayable");
        t.intact(h);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_latch")
    public static void latchRetiresCancelledReceiptsEvenDuringRetry(GameTestHelper h) {
        var t = new Trial();
        var l = t.latch;
        h.assertTrue(l.begin(OWNER, 2) == SAVING, "First save");
        var old = l.requested();
        h.assertTrue(l.cancel(OTHER, old.attempt()) == DENIED && l.cancel(OWNER, old.attempt()) == CANCELLED,
                "Cancellation actor");
        l.saved(old, Barrier.DURABLE);
        h.assertTrue(l.confirm(OWNER, old.attempt(), 4) == STALE && l.begin(OWNER, 5) == SAVING,
                "Previous save crossed cancellation");
        var fresh = l.requested();
        l.saved(old, Barrier.DURABLE);
        l.saved(old, Barrier.UNCERTAIN);
        h.assertTrue(!fresh.attempt().equals(old.attempt()) && l.cancel(OWNER, old.attempt()) == STALE
                && l.confirm(OWNER, fresh.attempt(), 6) == SAVING, "Old action changed retry");
        var reopened = new FoldRoomLatch(200, t::now);
        h.assertTrue(reopened.begin(OWNER, 0) == SAVING, "New session");
        reopened.saved(fresh, Barrier.DURABLE);
        h.assertTrue(reopened.confirm(OWNER, reopened.attempt(), 1) == SAVING, "Restart accepted old save");
        t.intact(h);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_latch")
    public static void latchTimeoutWinsOverSaveAndRepeatedUse(GameTestHelper h) {
        var t = new Trial();
        var l = t.latch;
        h.assertTrue(l.begin(OWNER, 10) == SAVING, "First save");
        var old = l.requested();
        h.assertTrue(l.begin(OWNER, 209) == SAVING && old.equals(l.requested()), "Restarted wait");
        l.saved(old, Barrier.DURABLE);
        h.assertTrue(l.confirm(OWNER, old.attempt(), 210) == TIMEOUT, "Moved on deadline");
        l.saved(old, Barrier.DURABLE);
        t.unloaded = false;
        h.assertTrue(l.begin(OWNER, 211) == STOPPING && l.poll(l.attempt(), 710) == TIMEOUT
                && l.attempt() == null, "Used elapsed time as unload proof");
        t.intact(h);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_latch")
    public static void latchPreservesVisitorsArrivalsAndOtherSponsors(GameTestHelper h) {
        for (int condition = 0; condition < 3; condition++) {
            var t = new Trial();
            var id = t.saved(h);
            t.visitor = condition == 0;
            t.arrival = condition == 1;
            t.sponsored = condition == 2;
            var expected = t.sponsored ? SPONSORED : VISITOR;
            h.assertTrue(t.latch.confirm(OWNER, id, 12) == expected
                    && t.latch.begin(OWNER, 13) == expected, "Evicted a legitimate source");
            t.visitor = t.arrival = t.sponsored = false;
            h.assertTrue(t.latch.confirm(OWNER, id, 14) == STALE, "Moved after exit");
            t.intact(h);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_latch")
    public static void latchRechecksPlacementClaimAndOwnerAtHandoff(GameTestHelper h) {
        var t = new Trial();
        var id = t.saved(h);
        h.assertTrue(t.book.access(OWNER, t.door.binding().room(), t.now().room().revision(), OTHER,
                Optional.of(Role.BUILDER)), "Grant builder");
        h.assertTrue(t.latch.confirm(OWNER, id, 12) == CHANGED
                && t.latch.begin(OTHER, 13) == DENIED, "Stale access or builder moved entrance");
        id = t.saved(h);
        t.allowed = false;
        h.assertTrue(t.latch.confirm(OWNER, id, 12) == DENIED, "Claim changed");
        t.allowed = true;
        id = t.saved(h);
        t.witness = new Entrance(HERE, UUID.randomUUID(), t.door.binding());
        h.assertTrue(t.latch.confirm(OWNER, id, 12) == CHANGED, "Same-site substitution");
        t.witness = t.door;
        id = t.saved(h);
        t.unavailable = true;
        h.assertTrue(t.latch.confirm(OWNER, id, 12) == CHANGED, "Missing installation evidence");
        t.unavailable = false;
        h.assertTrue(t.latch.confirm(OWNER, id, 13) == STALE, "Restored evidence revived a prompt");
        t.intact(h);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_latch")
    public static void latchRejectsReloadedOrUncertainSaves(GameTestHelper h) {
        for (int condition = 0; condition < 5; condition++) {
            var t = new Trial();
            var id = t.saved(h);
            switch (condition) {
                case 0 -> t.generation++;
                case 1 -> t.scope = UUID.randomUUID();
                case 2 -> t.isolated = false;
                case 3 -> t.stopped = false;
                case 4 -> t.unloaded = false;
            }
            h.assertTrue(t.latch.confirm(OWNER, id, 12) == CHANGED, "Stale shutdown evidence");
            t.intact(h);
        }
        var t = new Trial();
        h.assertTrue(t.latch.begin(OWNER, 1) == SAVING, "First save");
        var save = t.latch.requested();
        t.latch.saved(save, Barrier.UNCERTAIN);
        t.latch.saved(save, Barrier.DURABLE);
        h.assertTrue(t.latch.confirm(OWNER, save.attempt(), 2) == STALE
                && t.latch.begin(OWNER, 3) == UNCERTAIN, "Uncertain acknowledgment reopened latch");
        t.intact(h);
        h.succeed();
    }
}
