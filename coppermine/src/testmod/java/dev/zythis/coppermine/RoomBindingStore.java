package dev.zythis.coppermine;

import dev.zythis.coppermine.FoldRoomRegistry.Barrier;
import dev.zythis.coppermine.FoldRoomRegistry.Cell;
import dev.zythis.coppermine.FoldRoomRegistry.Debit;
import dev.zythis.coppermine.FoldRoomRegistry.Entrance;
import dev.zythis.coppermine.FoldRoomRegistry.Grant;
import dev.zythis.coppermine.FoldRoomRegistry.Malformed;
import dev.zythis.coppermine.FoldRoomRegistry.Snapshot;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;

/** Four independent simulated saves. A crash can interrupt either side of any one image replacement. */
final class RoomBindingStore extends FoldRoomRegistry.Store {
    static final class Crash extends RuntimeException {}

    CompoundTag registry;
    CompoundTag payments = new CompoundTag();
    CompoundTag cells = new CompoundTag();
    CompoundTag entrances = new CompoundTag();
    int writes;
    enum Fault { CRASH, UNCERTAIN, FALSE_ACK, PARTIAL }
    enum Source { REGISTRY, PAYMENTS, CELLS, ENTRANCES, ISSUANCE, INSTALLATIONS }
    Source missing;
    UUID loseOnDebit;
    final Map<UUID, UUID> issuedBlanks = new HashMap<>();
    // Placement tests supply their own persisted world evidence. Original transaction tests
    // use an idealized successful installation at the intent boundary, including on lost responses.
    final Map<UUID, FoldRoomPlacement> installations = new HashMap<>();
    boolean simulatePlacement;
    private Fault mode;
    private int fault;
    private boolean after;

    RoomBindingStore reopen() {
        var next = new RoomBindingStore();
        next.registry = registry();
        next.simulatePlacement = simulatePlacement;
        next.issuedBlanks.putAll(issuedBlanks);
        next.installations.putAll(installations);
        next.payments = payments == null ? null : payments.copy();
        next.cells = cells == null ? null : cells.copy();
        next.entrances = entrances == null ? null : entrances.copy();
        return next;
    }

    void interrupt(int writeIndex, boolean after) {
        fail(writeIndex, Fault.CRASH, after);
    }

    void fail(int writeIndex, Fault mode, boolean after) {
        this.mode = mode;
        if (writeIndex < 1) throw new IllegalArgumentException("Writes start at 1");
        fault = writeIndex;
        this.after = after;
    }

    private Barrier replace(Runnable write) {
        if (++writes != fault) {
            write.run();
            return Barrier.DURABLE;
        }
        if (after) write.run();
        return switch (mode) {
            case CRASH -> throw new Crash();
            case UNCERTAIN -> Barrier.UNCERTAIN;
            case FALSE_ACK -> Barrier.DURABLE; // Dropped write despite claimed success
            case PARTIAL -> {
                missing = Source.ENTRANCES;
                yield Barrier.DURABLE;
            }
        };
    }

    @Override Optional<Snapshot> load() {
        if (missing != null) return Optional.empty();
        var blanks = new HashMap<UUID, UUID>();
        var paid = payments();
        for (String id : payments.getAllKeys()) {
            if (payments.hasUUID(id)) blanks.put(UUID.fromString(id), payments.getUUID(id));
        }
        return Optional.of(new Snapshot(Optional.ofNullable(registry), blanks, paid, cells(), entrances(),
                issuedBlanks, installations));
    }

    CompoundTag registry() { return registry == null ? null : registry.copy(); }
    @Override Barrier registry(CompoundTag data) {
        return replace(() -> {
            registry = data.copy();
            if (!simulatePlacement) return;
            for (var room : FoldRoomData.read(data.getUUID("Save"), data)) {
                if (room.phase() != FoldRoomRegistry.Phase.BINDING) continue;
                var key = room.key();
                var door = room.entrance().orElseThrow();
                var copy = new FoldRoomPlacement.Census(key, 0, 1);
                var block = new FoldRoomPlacement.Block(door.site(), key, door.instance());
                var placement = new FoldRoomPlacement.Receipt(room.grant().owner(), key, door.site(), door.instance());
                installations.put(door.instance(), new FoldRoomPlacement(copy, block, placement));
            }
        });
    }

    // Only pure decoders run here. Interrupted writes must always escape to the test.
    private static <T> T decode(Supplier<T> parser) {
        try {
            return parser.get();
        } catch (RuntimeException invalid) {
            throw new Malformed();
        }
    }

    // A blank starts as an owner UUID. Its receipt permanently retires the serial, even after a credit.
    void seed(UUID owner, UUID blank) {
        if (payments.contains(blank.toString()) || issuedBlanks.putIfAbsent(blank, owner) != null)
            throw new IllegalStateException("Duplicate blank");
        payments.putUUID(blank.toString(), owner);
    }

    int debits() { return payments.getInt("Debits"); }
    int credits() { return payments.getInt("Credits"); }

    boolean available(UUID owner, UUID blank) {
        String id = blank.toString();
        return payments.hasUUID(id) && owner.equals(payments.getUUID(id));
    }

    Map<UUID, Debit> payments() {
        if (payments == null) throw new Malformed();
        var result = new HashMap<UUID, Debit>();
        var canonical = new CompoundTag();
        int refunds = 0;
        for (String id : payments.getAllKeys()) {
            if (id.equals("Debits") || id.equals("Credits")) continue;
            if (payments.hasUUID(id)) {
                canonical.putUUID(decode(() -> UUID.fromString(id)).toString(), payments.getUUID(id));
                continue;
            }
            var tag = payments.getCompound(id);
            var grant = decode(() -> FoldRoomData.grant(tag.getCompound("Grant")));
            boolean refunded = tag.getBoolean("Refunded");
            if (refunded) refunds++;
            result.put(grant.blank(), new Debit(grant, refunded));
            canonical.put(grant.blank().toString(), receipt(grant, refunded));
        }
        if (!result.isEmpty()) canonical.putInt("Debits", result.size());
        if (refunds > 0) canonical.putInt("Credits", refunds);
        if (!canonical.equals(payments)) throw new Malformed();
        return result;
    }

    private static CompoundTag receipt(Grant grant, boolean refunded) {
        var tag = new CompoundTag();
        tag.put("Grant", FoldRoomData.grant(grant));
        if (refunded) tag.putBoolean("Refunded", true);
        return tag;
    }

    // Recovery must check the receipts. Never hide a second attempt by accepting duplicate writes.
    @Override Barrier debit(Grant grant) {
        if (!available(grant.owner(), grant.blank())) throw new IllegalStateException("Blank already spent or unavailable");
        var next = payments.copy();
        next.put(grant.blank().toString(), receipt(grant, false));
        next.putInt("Debits", debits() + 1);
        if (loseOnDebit != null) next.remove(loseOnDebit.toString());
        return replace(() -> payments = next);
    }

    @Override Barrier refund(Grant grant) {
        var debit = payments().get(grant.blank());
        if (debit == null || !grant.equals(debit.grant())) throw new IllegalStateException("Unpaid refund");
        if (debit.refunded()) throw new IllegalStateException("Duplicate refund");
        var next = payments.copy();
        next.put(grant.blank().toString(), receipt(grant, true));
        next.putInt("Credits", credits() + 1);
        return replace(() -> payments = next);
    }

    Map<Integer, Cell> cells() {
        if (cells == null) throw new Malformed();
        var result = new HashMap<Integer, Cell>();
        for (String id : cells.getAllKeys()) {
            var tag = cells.getCompound(id);
            var cell = decode(() -> FoldRoomData.cell(tag));
            int index = cell.grant().cell();
            if (!id.equals(Integer.toString(index)) || !FoldRoomData.cell(cell).equals(tag)) throw new Malformed();
            result.put(index, cell);
        }
        return result;
    }

    @Override Barrier allocate(Cell cell) {
        if (cell.revision() != 0 || !cell.guests().isEmpty() || cells().containsKey(cell.grant().cell()))
            throw new IllegalStateException("Invalid or occupied initial cell");
        return writeCell(cell);
    }

    @Override Barrier revise(Cell cell) {
        var previous = cells().get(cell.grant().cell());
        if (previous == null || !previous.grant().equals(cell.grant()) || cell.revision() <= 0
                || previous.revision() != cell.revision() - 1) throw new IllegalStateException("Stale cell revision");
        return writeCell(cell);
    }

    private Barrier writeCell(Cell cell) {
        var next = cells.copy();
        next.put(Integer.toString(cell.grant().cell()), FoldRoomData.cell(cell));
        return replace(() -> cells = next);
    }

    Map<GlobalPos, Entrance> entrances() {
        if (entrances == null) throw new Malformed();
        var result = new HashMap<GlobalPos, Entrance>();
        for (String id : entrances.getAllKeys()) {
            var tag = entrances.getCompound(id);
            var door = decode(() -> FoldRoomData.entrance(tag));
            if (!id.equals(door.instance().toString()) || !FoldRoomData.entrance(door).equals(tag)
                    || result.put(door.site(), door) != null) throw new Malformed();
        }
        return result;
    }

    @Override Barrier place(Entrance entrance) {
        String id = entrance.instance().toString();
        if (entrances().containsKey(entrance.site()) || entrances.contains(id))
            throw new IllegalStateException("Entrance conflict");
        var next = entrances.copy();
        next.put(id, FoldRoomData.entrance(entrance));
        return replace(() -> entrances = next);
    }
}
