package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomRegistry.*;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Pure state tests. Restart from four NBT images and the independent issuance and placement indexes. */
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

    private static boolean bind(FoldRoomRegistry registry, UUID owner, Key key, GlobalPos site) {
        return registry.prepare(owner, key, site).isPresent() && registry.recover();
    }

    private static RoomBindingStore paid() {
        var disk = new RoomBindingStore();
        disk.simulatePlacement = true;
        disk.seed(OWNER, BLANK);
        if (!open(disk).reserve(OWNER, OP, BLANK)) throw new AssertionError("Could not reserve room");
        return disk.reopen();
    }

    private static Key key(RoomBindingStore disk) {
        return open(disk).issued(OWNER, OP).orElseThrow();
    }

    private static RoomBindingStore placed() {
        var disk = paid();
        if (!bind(open(disk), OWNER, key(disk), HERE)) throw new AssertionError("Could not bind door");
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
            Predicate<FoldRoomRegistry> action, Consumer<RoomBindingStore> verify) {
        for (int write = 1; write <= total; write++) {
            // A writer can return normally without proving persistence. Try both stable outcomes,
            // a lost write reported as durable and a partial reload after an acknowledged write.
            for (var mode : RoomBindingStore.Fault.values()) {
                if (mode == RoomBindingStore.Fault.CRASH) continue;
                boolean after = mode == RoomBindingStore.Fault.PARTIAL;
                lostBarrier(h, base, write, mode, after, action, verify);
                if (mode == RoomBindingStore.Fault.UNCERTAIN) lostBarrier(h, base, write, mode, true, action, verify);
            }
            for (boolean after : new boolean[]{false, true}) {
                var disk = base.reopen();
                interrupt(disk, write, after, () -> action.test(open(disk)));
                int committed = after ? write : write - 1;
                var recovered = twice(h, disk);
                if (committed == 0) {
                    // No intent made it to disk. Only an explicit retry may start the operation.
                    h.assertTrue(same(base, recovered), "Recovery invented an intent");
                    h.assertTrue(action.test(open(recovered)), "Retry failed");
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

    private static void lostBarrier(GameTestHelper h, RoomBindingStore base, int write,
            RoomBindingStore.Fault mode, boolean after, Predicate<FoldRoomRegistry> action,
            Consumer<RoomBindingStore> verify) {
        var disk = base.reopen();
        var another = open(disk);
        disk.fail(write, mode, after);
        h.assertFalse(action.test(open(disk)), "Published success without confirmation at " + write);
        disk.missing = null; // Restoring visibility alone cannot clear an ambiguous write.
        h.assertTrue(!another.recover() && !action.test(another) && open(disk).issued(OWNER, OP).isEmpty()
                && disk.writes == write, "Crossed an uncertain barrier through a second facade");
        var stable = twice(h, disk);
        if (write == 1 && !after) {
            h.assertTrue(same(base, stable), "Invented an uncommitted intent");
        } else {
            verify.accept(stable);
        }
    }

    private static boolean same(RoomBindingStore a, RoomBindingStore b) {
        return Objects.equals(a.registry, b.registry) && Objects.equals(a.payments, b.payments)
                && Objects.equals(a.cells, b.cells) && Objects.equals(a.entrances, b.entrances)
                && a.issuedBlanks.equals(b.issuedBlanks) && a.installations.equals(b.installations);
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingChargeAndCreditSurviveEveryWrite(GameTestHelper h) {
        var base = new RoomBindingStore();
        base.seed(OWNER, BLANK);
        var other = UUID.randomUUID();
        base.seed(GUEST, other);
        faults(h, base, 3, r -> r.reserve(OWNER, OP, BLANK), disk -> {
            var registry = open(disk);
            var issued = key(disk);
            var grant = disk.payments().get(BLANK).grant();
            h.assertTrue(disk.debits() == 1 && disk.credits() == 0 && !disk.available(OWNER, BLANK)
                    && disk.available(GUEST, other) && grant.operation().equals(OP)
                    && grant.room().equals(issued.room()) && registry.room(issued.room()).orElseThrow().grant().equals(grant)
                    && disk.cells().isEmpty() && disk.entrances().isEmpty(), "Wrong debit or room");
            h.assertTrue(!registry.reserve(GUEST, OP, other) && disk.available(GUEST, other) && disk.writes == 0,
                    "Reused an operation with a fresh blank owned by another player");
            h.assertTrue(!registry.reserve(OWNER, OP, BLANK) && !registry.reserve(OWNER, UUID.randomUUID(), BLANK)
                    && !registry.reserve(OWNER, UUID.randomUUID(), other) && disk.writes == 0, "Replayed payment");
        });
        var torn = base.reopen();
        torn.loseOnDebit = other;
        h.assertTrue(!open(torn).reserve(OWNER, OP, BLANK) && torn.writes == 2 && !open(torn).recover()
                && open(torn).issued(OWNER, OP).isEmpty(), "Published despite a missing unrelated blank");

        var cold = torn.reopen();
        h.assertTrue(!open(cold).recover() && open(cold).issued(OWNER, OP).isEmpty() && cold.writes == 0,
                "Cold reopen forgot a missing offline owner's blank");
        cold.payments.putUUID(other.toString(), OWNER);
        h.assertTrue(!open(cold).recover() && cold.writes == 0, "Reassigned the missing blank");
        cold.payments.putUUID(other.toString(), GUEST);
        h.assertTrue(open(cold).recover() && open(cold).issued(OWNER, OP).isPresent() && cold.writes == 1
                && cold.debits() == 1 && cold.available(GUEST, other), "Failed recovery after restoring exact evidence");

        var paid = paid();
        var token = key(paid);
        faults(h, paid, 3, r -> r.refund(OWNER, token), disk -> {
            var registry = open(disk);
            h.assertTrue(disk.debits() == 1 && disk.credits() == 1 && disk.payments().get(BLANK).refunded()
                    && registry.issued(OWNER, OP).isEmpty() && registry.room(token.room()).isEmpty()
                    && disk.cells().isEmpty() && disk.entrances().isEmpty(), "Refund plus result");
            h.assertTrue(!bind(registry, OWNER, token, HERE) && !registry.refund(OWNER, token)
                    && !registry.reserve(OWNER, OP, BLANK) && disk.writes == 0, "Replayed credit");
        });
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingRetiresTheItemBeforePublishingAnEntrance(GameTestHelper h) {
        var base = paid();
        var token = key(base);
        var grant = base.payments().get(BLANK).grant();
        faults(h, base, 4, r -> bind(r, OWNER, token, HERE), disk -> {
            var registry = open(disk);
            var door = disk.entrances().get(HERE);
            h.assertTrue(disk.debits() == 1 && disk.credits() == 0 && disk.cells().size() == 1
                    && disk.cells().get(0).grant().equals(grant) && disk.entrances().size() == 1
                    && door.binding().room().equals(token.room()) && door.binding().generation() == token.generation() + 1
                    && !door.binding().token().equals(token.token())
                    && registry.permits(HERE, door.instance(), door.binding(), OWNER, 0, true), "Lost binding");
            h.assertTrue(!bind(registry, OWNER, token, THERE) && !registry.refund(OWNER, token)
                    && !registry.permits(THERE, door.instance(), door.binding(), OWNER, 0, true)
                    && !registry.permits(HERE, UUID.randomUUID(), door.binding(), OWNER, 0, true)
                    && !registry.permits(HERE, door.instance(), token, OWNER, 0, true)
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
        h.assertTrue(!second.reserve(OWNER, other, blank) && !bind(second, GUEST, token, HERE)
                && !second.refund(GUEST, token) && second.issued(GUEST, OP).isEmpty()
                && !bind(first, OWNER, new Key(SAVE, token.room(), 1, UUID.randomUUID()), HERE)
                && !bind(first, OWNER, new Key(UUID.randomUUID(), token.room(), 1, token.token()), HERE)
                && !bind(first, OWNER, token, GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 4096, 0)))
                && disk.writes == 0, "Wrong owner or lossy position accepted");
        h.assertTrue(second.reserve(GUEST, other, blank), "Second payment denied");
        var rival = second.issued(GUEST, other).orElseThrow();
        h.assertTrue(!rival.room().equals(token.room()) && bind(first, OWNER, token, HERE)
                && !bind(second, OWNER, token, THERE) && !bind(second, GUEST, rival, HERE)
                && bind(second, GUEST, rival, THERE), "Duplicate site or key accepted");
        var saved = twice(h, disk);
        var here = saved.entrances().get(HERE);
        var there = saved.entrances().get(THERE);
        h.assertTrue(saved.cells().size() == 2 && saved.debits() == 2 && saved.credits() == 0
                && saved.cells().get(0).grant().room().equals(token.room())
                && saved.cells().get(1).grant().room().equals(rival.room())
                && open(saved).permits(HERE, here.instance(), here.binding(), OWNER, 0, true)
                && open(saved).permits(THERE, there.instance(), there.binding(), GUEST, 0, true)
                && !open(saved).permits(HERE, here.instance(), here.binding(), GUEST, 0, false), "World or owner alias");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingRevocationSurvivesRestartAndRejectsRollback(GameTestHelper h) {
        var disk = placed();
        var door = disk.entrances().get(HERE);
        var id = door.binding().room();
        var registry = open(disk);
        h.assertTrue(registry.access(OWNER, id, 0, GUEST, Optional.of(Role.VISITOR))
                && registry.permits(HERE, door.instance(), door.binding(), GUEST, 1, false)
                && !registry.permits(HERE, door.instance(), door.binding(), GUEST, 1, true)
                && !registry.access(GUEST, id, 1, GUEST, Optional.of(Role.BUILDER))
                && registry.access(OWNER, id, 1, GUEST, Optional.of(Role.BUILDER))
                && registry.permits(HERE, door.instance(), door.binding(), GUEST, 2, true), "Invalid guest access");
        var prior = disk.reopen();
        faults(h, prior, 3, r -> r.access(OWNER, id, 2, GUEST, Optional.empty()), saved -> {
            var r = open(saved);
            h.assertTrue(!r.permits(HERE, door.instance(), door.binding(), GUEST, 2, true)
                    && !r.permits(HERE, door.instance(), door.binding(), GUEST, 3, false)
                    && r.permits(HERE, door.instance(), door.binding(), OWNER, 3, true)
                    && !r.access(OWNER, id, 2, GUEST, Optional.of(Role.BUILDER))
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
        h.assertFalse(open(oldBook).permits(HERE, door.instance(), door.binding(), GUEST, 2, true), "Registry rollback reinstated builder");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingPartialLoadsNeverBecomeEmptyReceipts(GameTestHelper h) {
        var paid = paid();
        var key = key(paid);
        var bound = placed();
        var door = bound.entrances().get(HERE);
        var id = door.binding().room();
        for (var source : RoomBindingStore.Source.values()) {
            var fresh = new RoomBindingStore();
            fresh.seed(OWNER, BLANK);
            fresh.missing = source;
            h.assertTrue(!open(fresh).reserve(OWNER, OP, BLANK) && fresh.writes == 0, "Assumed virgin save");
            var disk = bound.reopen();
            var registry = open(disk);
            h.assertTrue(registry.permits(HERE, door.instance(), door.binding(), OWNER, 0, true), "Bad fixture");
            disk.missing = source;
            h.assertTrue(registry.room(id).isEmpty() && !registry.recover()
                    && !registry.permits(HERE, door.instance(), door.binding(), OWNER, 0, true)
                    && !registry.access(OWNER, id, 0, GUEST, Optional.of(Role.BUILDER)) && disk.writes == 0,
                    "Retained cached access without " + source);
            disk.missing = null;
            h.assertTrue(registry.recover() && same(bound, disk), "Read-only stall mutated a receipt");

            var pending = paid.reopen();
            interrupt(pending, 2, true, () -> bind(open(pending), OWNER, key, HERE));
            var restart = pending.reopen();
            restart.missing = source;
            h.assertTrue(open(restart).issued(OWNER, OP).isEmpty() && !open(restart).recover()
                    && !open(restart).refund(OWNER, key) && restart.writes == 0, "Replayed incomplete bind");
            restart.missing = null;
            h.assertTrue(open(restart).recover() && restart.writes == 2 && twice(h, restart).cells().size() == 1,
                    "Could not resume from the existing cell");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingUncertainRevocationFencesOldAndNewReaders(GameTestHelper h) {
        var active = placed();
        var door = active.entrances().get(HERE);
        var key = door.binding();
        var instance = door.instance();
        h.assertTrue(open(active).access(OWNER, key.room(), 0, GUEST, Optional.of(Role.BUILDER)), "Grant denied");
        var reader = open(active);
        h.assertTrue(reader.permits(HERE, instance, key, GUEST, 1, true)
                && !reader.permits(THERE, instance, key, GUEST, 1, true)
                && !reader.permits(HERE, UUID.randomUUID(), key, GUEST, 1, true), "Door clone admitted");
        for (int write = 1; write <= 2; write++) {
            var disk = active.reopen();
            disk.fail(write, RoomBindingStore.Fault.UNCERTAIN, true);
            h.assertFalse(open(disk).access(OWNER, key.room(), 1, GUEST, Optional.empty()), "Early success");
            var retry = disk.reopen();
            var recovering = open(retry);
            h.assertTrue(!recovering.permits(HERE, instance, key, GUEST, 1, true)
                    && !recovering.permits(HERE, instance, key, OWNER, 2, true), "Pending ACL escaped");
            retry.fail(1, RoomBindingStore.Fault.UNCERTAIN, true);
            h.assertTrue(!recovering.recover() && retry.writes == 1 && !open(retry).recover()
                    && !open(retry).permits(HERE, instance, key, OWNER, 2, true), "Read through lost recovery ACK");
            var stable = open(twice(h, retry));
            h.assertTrue(!stable.permits(HERE, instance, key, GUEST, 1, true)
                    && !stable.permits(HERE, instance, key, GUEST, 2, false)
                    && stable.permits(HERE, instance, key, OWNER, 2, true), "Revocation lost");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "room_binding")
    public static void roomBindingNeverCombinesTwoOutcomesOfOneOperation(GameTestHelper h) {
        var original = paid();
        var key = key(original);
        var binding = original.reopen();
        interrupt(binding, 1, true, () -> bind(open(binding), OWNER, key, HERE));
        h.assertTrue(!open(binding).refund(OWNER, key) && !bind(open(binding), OWNER, key, THERE)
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
        h.assertTrue(bind(open(cancelled), OWNER, nextKey, HERE) && !bind(open(cancelled), OWNER, key, THERE)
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
        var door = disk.entrances().get(HERE);
        h.assertTrue(!foreign.recover() && !foreign.permits(HERE, door.instance(), door.binding(), OWNER, 0, true)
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
