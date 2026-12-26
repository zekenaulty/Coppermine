package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomRegistry.*;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Pure state tests. The four independently durable NBT images are the only state a restart keeps. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RoomBindingGameTests {
    private static final UUID SAVE = UUID.randomUUID(), OWNER = UUID.randomUUID(), GUEST = UUID.randomUUID();
    private static final UUID OP = UUID.randomUUID(), BLANK = UUID.randomUUID();
    private static final GlobalPos HERE = GlobalPos.of(Level.OVERWORLD, new BlockPos(-35, 64, 95));
    private static final GlobalPos THERE = GlobalPos.of(Level.NETHER, HERE.pos());

    private static FoldRoomRegistry open(RoomBindingStore disk) {
        return new FoldRoomRegistry(SAVE, disk);
    }

    private static RoomBindingStore paid() {
        var disk = new RoomBindingStore();
        disk.seed(OWNER, BLANK);
        if (!open(disk).reserve(OWNER, OP, BLANK)) throw new AssertionError("Could not reserve room");
        return disk.reopen();
    }

    private static Key key(RoomBindingStore disk) {
        return open(disk).issued(OWNER, OP).orElseThrow();
    }

    private static RoomBindingStore placed() {
        var disk = paid();
        if (!open(disk).bind(OWNER, key(disk), HERE)) throw new AssertionError("Could not bind door");
        return disk.reopen();
    }

    private static void interrupt(RoomBindingStore disk, int write, boolean after, Runnable action) {
        disk.interrupt(write, after);
        try {
            action.run();
            throw new AssertionError("Did not reach write " + write + ", after=" + after);
        } catch (RoomBindingStore.Crash expected) {
            // Drop the server object. Only the NBT images go into the next boot.
        }
    }

    private static RoomBindingStore twice(GameTestHelper h, RoomBindingStore disk) {
        var first = disk.reopen();
        h.assertTrue(open(first).recover(), "Rejected a valid interrupted write");
        var second = first.reopen();
        h.assertTrue(open(second).recover() && second.writes == 0, "Restart repeated a committed write");
        return second;
    }

    /** Also interrupt each remaining write during recovery, on both sides of the durable replace. */
    private static void faults(GameTestHelper h, RoomBindingStore base, int total,
            Consumer<FoldRoomRegistry> action, Consumer<RoomBindingStore> verify) {
        for (int write = 1; write <= total; write++) {
            for (boolean after : new boolean[]{false, true}) {
                var disk = base.reopen();
                interrupt(disk, write, after, () -> action.accept(open(disk)));
                int committed = after ? write : write - 1;
                var recovered = twice(h, disk);
                if (committed == 0) {
                    // No intent made it to disk. Only an explicit retry may start the operation.
                    h.assertTrue(same(base, recovered), "Recovery invented an intent");
                    action.accept(open(recovered));
                    h.assertTrue(recovered.writes == total, "Unexpected number of durable writes");
                    recovered = twice(h, recovered);
                }
                verify.accept(recovered);
                if (committed == 0 || committed == total) continue;
                var pending = disk.reopen();
                h.assertTrue(open(pending).issued(OWNER, OP).isEmpty()
                        && !open(pending).reserve(OWNER, OP, BLANK) && pending.writes == 0, "Pending intent escaped");
                for (int retry = 1; retry <= total - committed; retry++) {
                    for (boolean late : new boolean[]{false, true}) {
                        var restart = disk.reopen();
                        interrupt(restart, retry, late, () -> open(restart).recover());
                        verify.accept(twice(h, restart));
                    }
                }
            }
        }
    }

    private static boolean same(RoomBindingStore a, RoomBindingStore b) {
        return Objects.equals(a.registry, b.registry) && Objects.equals(a.payments, b.payments)
                && Objects.equals(a.cells, b.cells) && Objects.equals(a.entrances, b.entrances);
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingChargeAndCreditSurviveEveryWrite(GameTestHelper h) {
        var base = new RoomBindingStore();
        base.seed(OWNER, BLANK);
        var other = UUID.randomUUID();
        base.seed(OWNER, other);
        faults(h, base, 3, r -> r.reserve(OWNER, OP, BLANK), disk -> {
            var registry = open(disk);
            var issued = key(disk);
            var grant = disk.payments().get(BLANK).grant();
            h.assertTrue(disk.debits() == 1 && disk.credits() == 0 && !disk.available(OWNER, BLANK)
                    && disk.available(OWNER, other) && grant.operation().equals(OP)
                    && grant.room().equals(issued.room()) && registry.room(issued.room()).orElseThrow().grant().equals(grant)
                    && disk.cells().isEmpty() && disk.entrances().isEmpty(), "Wrong debit or room");
            h.assertTrue(!registry.reserve(OWNER, OP, BLANK) && !registry.reserve(OWNER, OP, other)
                    && !registry.reserve(OWNER, UUID.randomUUID(), BLANK) && disk.writes == 0, "Replayed payment");
        });
        var paid = paid();
        var token = key(paid);
        faults(h, paid, 3, r -> r.refund(OWNER, token), disk -> {
            var registry = open(disk);
            h.assertTrue(disk.debits() == 1 && disk.credits() == 1 && disk.payments().get(BLANK).refunded()
                    && registry.issued(OWNER, OP).isEmpty() && registry.room(token.room()).isEmpty()
                    && disk.cells().isEmpty() && disk.entrances().isEmpty(), "Refund plus result");
            h.assertTrue(!registry.bind(OWNER, token, HERE) && !registry.refund(OWNER, token)
                    && !registry.reserve(OWNER, OP, BLANK) && disk.writes == 0, "Replayed credit");
        });
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingRetiresTheItemBeforePublishingAnEntrance(GameTestHelper h) {
        var base = paid();
        var token = key(base);
        var grant = base.payments().get(BLANK).grant();
        faults(h, base, 4, r -> r.bind(OWNER, token, HERE), disk -> {
            var registry = open(disk);
            var door = disk.entrances().get(HERE);
            h.assertTrue(disk.debits() == 1 && disk.credits() == 0 && disk.cells().size() == 1
                    && disk.cells().get(0).grant().equals(grant) && disk.entrances().size() == 1
                    && door.binding().room().equals(token.room()) && door.binding().generation() == token.generation() + 1
                    && !door.binding().token().equals(token.token()) && registry.permits(door, OWNER, 0, true), "Lost binding");
            h.assertTrue(!registry.bind(OWNER, token, THERE) && !registry.refund(OWNER, token)
                    && !registry.permits(new Entrance(THERE, door.instance(), door.binding()), OWNER, 0, true)
                    && !registry.permits(new Entrance(HERE, UUID.randomUUID(), door.binding()), OWNER, 0, true)
                    && !registry.permits(new Entrance(HERE, door.instance(), token), OWNER, 0, true)
                    && registry.issued(OWNER, OP).isEmpty() && disk.writes == 0, "Copied or stale entrance won");
        });
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingRacesUseOneSiteAndOneOwner(GameTestHelper h) {
        var disk = paid();
        var token = key(disk);
        var other = UUID.randomUUID();
        var blank = UUID.randomUUID();
        disk.seed(GUEST, blank);
        var first = open(disk);
        var second = open(disk);
        h.assertTrue(!second.reserve(OWNER, other, blank) && !second.bind(GUEST, token, HERE)
                && !second.refund(GUEST, token) && second.issued(GUEST, OP).isEmpty()
                && !first.bind(OWNER, new Key(SAVE, token.room(), 1, UUID.randomUUID()), HERE)
                && !first.bind(OWNER, new Key(UUID.randomUUID(), token.room(), 1, token.token()), HERE)
                && !first.bind(OWNER, token, GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 4096, 0)))
                && disk.writes == 0, "Wrong owner or lossy position accepted");
        h.assertTrue(second.reserve(GUEST, other, blank), "Second payment denied");
        var rival = second.issued(GUEST, other).orElseThrow();
        h.assertTrue(!rival.room().equals(token.room()) && first.bind(OWNER, token, HERE)
                && !second.bind(OWNER, token, THERE) && !second.bind(GUEST, rival, HERE)
                && second.bind(GUEST, rival, THERE), "Duplicate site or key accepted");
        var saved = twice(h, disk);
        h.assertTrue(saved.cells().size() == 2 && saved.debits() == 2 && saved.credits() == 0
                && saved.cells().get(0).grant().room().equals(token.room())
                && saved.cells().get(1).grant().room().equals(rival.room())
                && open(saved).permits(saved.entrances().get(HERE), OWNER, 0, true)
                && open(saved).permits(saved.entrances().get(THERE), GUEST, 0, true)
                && !open(saved).permits(saved.entrances().get(HERE), GUEST, 0, false), "World or owner alias");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingRevocationSurvivesRestartAndRejectsRollback(GameTestHelper h) {
        var disk = placed();
        var door = disk.entrances().get(HERE);
        var id = door.binding().room();
        var registry = open(disk);
        h.assertTrue(registry.access(OWNER, id, 0, GUEST, Optional.of(Role.VISITOR))
                && registry.permits(door, GUEST, 1, false) && !registry.permits(door, GUEST, 1, true)
                && !registry.access(GUEST, id, 1, GUEST, Optional.of(Role.BUILDER))
                && registry.access(OWNER, id, 1, GUEST, Optional.of(Role.BUILDER))
                && registry.permits(door, GUEST, 2, true), "Invalid guest access");
        var prior = disk.reopen();
        faults(h, prior, 3, r -> r.access(OWNER, id, 2, GUEST, Optional.empty()), saved -> {
            var r = open(saved);
            h.assertTrue(!r.permits(door, GUEST, 2, true) && !r.permits(door, GUEST, 3, false)
                    && r.permits(door, OWNER, 3, true) && !r.access(OWNER, id, 2, GUEST, Optional.of(Role.BUILDER))
                    && saved.writes == 0, "Revoked access or stale edit succeeded");
        });
        var damaged = prior.reopen();
        interrupt(damaged, 1, true, () -> open(damaged).access(OWNER, id, 2, GUEST, Optional.empty()));
        damaged.registry.getList("Rooms", Tag.TAG_COMPOUND).getCompound(0).getCompound("Guests")
                .putString(UUID.randomUUID().toString(), Role.BUILDER.name());
        frozen(h, damaged); // A single revocation cannot also add a different builder.
        registry.access(OWNER, id, 2, GUEST, Optional.empty());
        var oldBook = disk.reopen();
        oldBook.registry = prior.registry;
        var oldCell = disk.reopen();
        oldCell.cells = prior.cells;
        frozen(h, oldBook);
        frozen(h, oldCell);
        h.assertFalse(open(oldBook).permits(door, GUEST, 2, true), "Registry rollback reinstated builder");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingNeverCombinesTwoOutcomesOfOneOperation(GameTestHelper h) {
        var original = paid();
        var key = key(original);
        var binding = original.reopen();
        interrupt(binding, 1, true, () -> open(binding).bind(OWNER, key, HERE));
        h.assertTrue(!open(binding).refund(OWNER, key) && !open(binding).bind(OWNER, key, THERE)
                && binding.writes == 1, "A competing request displaced an unfinished bind");
        var active = twice(h, binding);
        var cancelled = original.reopen();
        h.assertTrue(open(cancelled).refund(OWNER, key), "Could not create alternative refund history");

        var paidAndRefunded = active.reopen();
        paidAndRefunded.payments = cancelled.payments;
        frozen(h, paidAndRefunded);
        var outOfOrder = binding.reopen();
        outOfOrder.entrances = active.entrances;
        frozen(h, outOfOrder);
        var staleKey = active.reopen();
        staleKey.registry = original.registry;
        frozen(h, staleKey);
        var wrongBranch = binding.reopen();
        wrongBranch.payments = cancelled.payments;
        frozen(h, wrongBranch);

        var next = UUID.randomUUID();
        var op = UUID.randomUUID();
        cancelled.seed(OWNER, next);
        h.assertTrue(open(cancelled).reserve(OWNER, op, next), "A refund blocked a new payment");
        var nextKey = open(cancelled).issued(OWNER, op).orElseThrow();
        h.assertTrue(open(cancelled).bind(OWNER, nextKey, HERE) && !open(cancelled).bind(OWNER, key, THERE)
                && !nextKey.room().equals(key.room()) && cancelled.debits() == 2 && cancelled.credits() == 1
                && cancelled.cells().size() == 1 && cancelled.cells().containsKey(1), "Reused a retired cell or key");
        h.succeed();
    }

    private static void frozen(GameTestHelper h, RoomBindingStore disk) {
        var before = disk.reopen();
        for (int i = 0; i < 2; i++) {
            disk = disk.reopen();
            var registry = open(disk);
            h.assertTrue(!registry.recover() && registry.issued(OWNER, OP).isEmpty()
                    && !registry.reserve(OWNER, OP, BLANK) && disk.writes == 0 && same(disk, before),
                    "Inconsistent evidence accepted or mutated");
        }
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingFreezesContradictoryImagesAndLeavesLegacySavesAlone(GameTestHelper h) {
        var legacy = new RoomBindingStore();
        var clean = twice(h, legacy);
        h.assertTrue(same(legacy, clean) && clean.registry == null, "Created a registry on a legacy save");
        var disk = placed();
        var foreign = new FoldRoomRegistry(UUID.randomUUID(), disk);
        h.assertTrue(!foreign.recover() && !foreign.permits(disk.entrances().get(HERE), OWNER, 0, true)
                && disk.writes == 0, "Foreign save accepted");
        var other = placed();
        for (Consumer<RoomBindingStore> damage : java.util.List.<Consumer<RoomBindingStore>>of(
                d -> d.registry = null,
                d -> d.payments = null,
                d -> d.cells = null,
                d -> d.entrances = null,
                d -> d.registry.putInt("Version", 2),
                d -> d.registry.getList("Rooms", Tag.TAG_COMPOUND).getCompound(0).remove("Operation"),
                d -> d.registry.getList("Rooms", Tag.TAG_COMPOUND).add(
                        d.registry.getList("Rooms", Tag.TAG_COMPOUND).getCompound(0).copy()),
                d -> d.cells.getCompound("0").remove("Cell"),
                d -> d.cells.put("00", d.cells.getCompound("0").copy()),
                d -> d.payments.putInt("Credits", 1),
                d -> d.payments = other.payments,
                d -> d.entrances = other.entrances,
                d -> d.cells = other.cells,
                d -> d.cells.remove("0"),
                d -> d.entrances.remove(disk.entrances().get(HERE).instance().toString()))) {
            var broken = disk.reopen();
            damage.accept(broken);
            frozen(h, broken);
        }
        h.succeed();
    }
}
