package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomRegistry.*;
import static dev.zythis.coppermine.FoldRoomPlacement.*;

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
public final class RoomPlacementGameTests {
    private static final UUID SAVE = UUID.randomUUID(), OWNER = UUID.randomUUID(), OP = UUID.randomUUID();
    private static final GlobalPos HERE = GlobalPos.of(Level.OVERWORLD, new BlockPos(40, -60, 40));
    private static final GlobalPos ELSEWHERE = GlobalPos.of(Level.NETHER, HERE.pos());

    /** The observer survives discarding every working copy of the registry. */
    private static final class Trial {
        final RoomBindingStore disk = new RoomBindingStore();
        final Key key;
        final Entrance door;
        final Census census;
        final Block installed;
        final Receipt receipt;
        FoldRoomPlacement observed;

        Trial() {
            var book = new FoldRoomRegistry(SAVE, disk);
            var blank = UUID.randomUUID();
            disk.seed(OWNER, blank);
            if (!book.reserve(OWNER, OP, blank)) throw new AssertionError("reserve");
            key = book.issued(OWNER, OP).orElseThrow();
            door = book.prepare(OWNER, key, HERE).orElseThrow();
            census = new Census(key, 0, 1);
            installed = new Block(HERE, key, door.instance());
            receipt = new Receipt(OWNER, key, HERE, door.instance());
        }

        void apply(RoomBindingStore to) {
            if (observed == null) to.installations.clear();
            else to.installations.put(door.instance(), observed);
        }

        void confirm() {
            observed = new FoldRoomPlacement(census, installed, receipt);
            apply(disk);
        }

        void held(GameTestHelper h, RoomBindingStore stored) {
            var copy = stored.reopen();
            apply(copy);
            var book = new FoldRoomRegistry(SAVE, copy);
            h.assertTrue(!book.recover() && book.issued(OWNER, OP).isEmpty()
                    && !book.refund(OWNER, key) && book.prepare(OWNER, key, ELSEWHERE).isEmpty()
                    && !book.permits(HERE, door.instance(), door.binding(), OWNER, 0, true)
                    && !book.access(OWNER, key.room(), 0, UUID.randomUUID(), Optional.of(Role.VISITOR))
                    && copy.writes == 0 && copy.debits() == 1 && copy.credits() == 0,
                    "uncorroborated placement spent, paid, issued, admitted or wrote");
        }
    }

    @GameTest(template = "test_room", batch = "room_placement")
    public static void pendingPlacementNeedsThePlayerAndTheChunk(GameTestHelper h) {
        var trial = new Trial();
        trial.held(h, trial.disk);
        for (int carried = 0; carried <= 2; carried++) {
            for (int blocks = 0; blocks <= 2; blocks++) {
                if (carried == 0 && blocks == 1) continue;
                trial.observed = new FoldRoomPlacement(new Census(trial.key, carried, blocks), trial.installed, trial.receipt);
                trial.held(h, trial.disk);
            }
        }
        h.assertTrue(trial.disk.cells().isEmpty() && trial.disk.entrances().isEmpty(), "premature placement");
        trial.confirm();
        var reopened = trial.disk.reopen();
        h.assertTrue(new FoldRoomRegistry(SAVE, reopened).recover() && reopened.writes == 3
                && reopened.cells().size() == 1 && reopened.entrances().size() == 1, "expected one completed bind");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_placement")
    public static void neitherStampNorReceiptCanSubstituteForTheOther(GameTestHelper h) {
        var t = new Trial();
        t.observed = new FoldRoomPlacement(null, t.installed, t.receipt);
        t.held(h, t.disk);
        t.observed = new FoldRoomPlacement(t.census, null, t.receipt);
        t.held(h, t.disk);
        t.observed = new FoldRoomPlacement(t.census, t.installed, null);
        t.held(h, t.disk);
        var other = t.door.binding(); // a placed key cannot stand in for the spent item either
        var stale = new Key(SAVE, t.key.room(), 1, UUID.randomUUID());
        for (var token : new Key[]{other, stale, new Key(UUID.randomUUID(), t.key.room(), 1, t.key.token())}) {
            t.observed = new FoldRoomPlacement(new Census(token, 0, 1), t.installed, t.receipt);
            t.held(h, t.disk);
            t.observed = new FoldRoomPlacement(t.census, new Block(HERE, token, t.door.instance()), t.receipt);
            t.held(h, t.disk);
            t.observed = new FoldRoomPlacement(t.census, t.installed,
                    new Receipt(OWNER, token, HERE, t.door.instance()));
            t.held(h, t.disk);
        }
        t.observed = new FoldRoomPlacement(t.census, new Block(ELSEWHERE, t.key, t.door.instance()), t.receipt);
        t.held(h, t.disk);
        for (var invalid : new Receipt[]{
                new Receipt(UUID.randomUUID(), t.key, HERE, t.door.instance()),
                new Receipt(OWNER, t.key, ELSEWHERE, t.door.instance()),
                new Receipt(OWNER, t.key, HERE, UUID.randomUUID())}) {
            t.observed = new FoldRoomPlacement(t.census, t.installed, invalid);
            t.held(h, t.disk);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_placement")
    public static void identicalReplacementDoesNotInheritAccess(GameTestHelper h) {
        var t = new Trial();
        t.confirm();
        var book = new FoldRoomRegistry(SAVE, t.disk);
        h.assertTrue(book.recover() && book.permits(HERE, t.door.instance(), t.door.binding(), OWNER, 0, true),
                "completed installation unavailable");
        t.observed = new FoldRoomPlacement(t.census, new Block(HERE, t.key, UUID.randomUUID()), t.receipt);
        t.apply(t.disk);
        h.assertTrue(!book.permits(HERE, t.door.instance(), t.door.binding(), OWNER, 0, true),
                "cached lifetime authorized the replacement");
        t.held(h, t.disk);
        t.observed = new FoldRoomPlacement(new Census(t.key, 1, 1), t.installed, t.receipt);
        t.held(h, t.disk);
        t.observed = null;
        t.held(h, t.disk);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_placement")
    public static void lostPlacementAcknowledgmentNeedsFreshEvidence(GameTestHelper h) {
        // The BINDING intent is durable. Lose a response after each remaining replacement.
        for (int write = 1; write <= 3; write++) {
            var trial = new Trial();
            trial.confirm();
            var stored = trial.disk.reopen();
            stored.fail(write, RoomBindingStore.Fault.UNCERTAIN, true);
            h.assertTrue(!new FoldRoomRegistry(SAVE, stored).recover() && stored.writes == write,
                    "ignored an uncertain replacement");
            trial.observed = null;
            trial.apply(stored);
            trial.held(h, stored);
            trial.confirm();
            var reopened = stored.reopen();
            trial.apply(reopened);
            var current = new FoldRoomRegistry(SAVE, reopened);
            h.assertTrue(current.recover() && current.recover() && reopened.writes == 3 - write
                    && current.permits(HERE, trial.door.instance(), trial.door.binding(), OWNER, 0, true)
                    && reopened.debits() == 1 && reopened.credits() == 0
                    && reopened.cells().size() == 1 && reopened.entrances().size() == 1,
                    "reopen repeated or lost a write");
        }
        h.succeed();
    }
}
