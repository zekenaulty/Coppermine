package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;

/**
 * Dormant, single server thread protocol. No world registration, chunk access or live payment adapter.
 * Every transition reads the durable images again. Never use a cached Room as authority.
 */
final class FoldRoomRegistry {
    // Prototype bounds. A cancelled reservation keeps its slot so neither cells nor receipts are recycled.
    static final int LIMIT = 1024;
    static final int MAX_GUESTS = 32;
    enum Phase { RESERVING, ISSUED, BINDING, ACTIVE, REVISING, REFUNDING, REFUNDED }
    enum Role { VISITOR, BUILDER }

    static final class Malformed extends RuntimeException {}

    record Grant(UUID save, UUID operation, UUID blank, UUID owner, UUID room, int cell, UUID token) {
        Key issued() {
            return new Key(save, room, 1, token);
        }
    }
    record Debit(Grant grant, boolean refunded) {}
    record Key(UUID save, UUID room, int generation, UUID token) {}
    record Entrance(GlobalPos site, UUID instance, Key binding) {}
    record Cell(Grant grant, long revision, Map<UUID, Role> guests) {
        Cell {
            guests = Map.copyOf(guests);
        }
    }
    record Room(Grant grant, Phase phase, long revision, Map<UUID, Role> guests, Optional<Entrance> entrance,
                Optional<Cell> previous) {
        Room {
            guests = Map.copyOf(guests);
        }

        Cell cell() {
            return new Cell(grant, revision, guests);
        }

        Key key() {
            return grant.issued();
        }

        Room with(Phase next) {
            return new Room(grant, next, revision, guests, entrance, Optional.empty());
        }

        boolean pending() {
            return phase == Phase.REVISING || phase == Phase.RESERVING || phase == Phase.BINDING || phase == Phase.REFUNDING;
        }
    }

    enum Barrier { DURABLE, UNCERTAIN }

    // A present snapshot with no registry means a confirmed virgin save. An unavailable index,
    // even an apparently empty one, must withhold the entire snapshot.
    record Snapshot(Optional<CompoundTag> registry, Map<UUID, UUID> blanks, Map<UUID, Debit> payments,
                    Map<Integer, Cell> cells, Map<GlobalPos, Entrance> entrances,
                    Map<UUID, UUID> issuedBlanks, Map<UUID, FoldRoomPlacement> installations) {
        Snapshot {
            registry = registry.map(CompoundTag::copy);
            blanks = Map.copyOf(blanks);
            payments = Map.copyOf(payments);
            cells = Map.copyOf(cells);
            entrances = Map.copyOf(entrances);
            issuedBlanks = Map.copyOf(issuedBlanks);
            installations = Map.copyOf(installations);
        }

        // Reconcile even unspent blanks after losing the in-memory before-image. The issuance
        // roster is independent of the payment book and includes credited, retired serials.
        boolean accounted() {
            if (issuedBlanks.size() != blanks.size() + payments.size()) return false;
            for (var entry : blanks.entrySet()) {
                if (!entry.getValue().equals(issuedBlanks.get(entry.getKey()))) return false;
            }
            for (var entry : payments.entrySet()) {
                if (blanks.containsKey(entry.getKey())
                        || !entry.getValue().grant.owner.equals(issuedBlanks.get(entry.getKey()))) return false;
            }
            return true;
        }

        boolean witnessed(Grant grant, Entrance door) {
            var installation = installations.get(door.instance);
            return installation != null && installation.confirms(grant, door);
        }

        boolean available(UUID owner, UUID blank) {
            return owner.equals(blanks.get(blank));
        }

        // Validation accounts for every paid blank. A debit may remove only that serial
        // from the unspent set. Other writes must leave even unrelated owners' blanks intact.
        boolean preservesBlanks(Snapshot before) {
            if (!issuedBlanks.equals(before.issuedBlanks)) return false;
            if (payments.size() == before.payments.size()) return blanks.equals(before.blanks);
            var remaining = new HashMap<>(before.blanks);
            remaining.keySet().removeAll(payments.keySet());
            return blanks.equals(remaining);
        }

        boolean sameReceipts(Snapshot other) {
            return blanks.equals(other.blanks) && payments.equals(other.payments)
                    && cells.equals(other.cells) && entrances.equals(other.entrances);
        }
    }

    /**
     * One serialized writer and one Store per open save. Read all four durable images together,
     * including offline receipts. Attach independent blank issuance and installation indexes.
     * Never derive these from the payments, registry or copied block metadata. Withhold the read
     * when evidence is missing or stale. Each write replaces ONE image atomically. Payment includes the
     * debit or credit and its receipt. DURABLE means stable across restart, never just queued or
     * marked dirty. After uncertainty, drain outstanding writes and reopen from stable storage.
     */
    abstract static class Store {
        private boolean fenced;

        abstract Optional<Snapshot> load();
        abstract Barrier registry(CompoundTag data);
        abstract Barrier debit(Grant grant);
        abstract Barrier refund(Grant grant);
        abstract Barrier allocate(Cell cell);
        abstract Barrier revise(Cell cell);
        abstract Barrier place(Entrance entrance);
    }

    // The list is a private working copy. The snapshot stays fixed until the next write barrier.
    private record View(List<Room> rooms, Snapshot snapshot) {}

    private final UUID save;
    private final Store store;

    FoldRoomRegistry(UUID save, Store store) {
        this.save = save;
        this.store = store;
    }

    /** Persist intent before spending. Operation IDs and paid blanks are both single-use. */
    boolean reserve(UUID owner, UUID operation, UUID blank) {
        var view = ready();
        if (view == null) return false;
        var rooms = view.rooms;
        if (rooms.size() >= LIMIT || !view.snapshot.available(owner, blank)) return false;
        for (var room : rooms) {
            if (room.grant.operation.equals(operation) || room.grant.blank.equals(blank)) return false;
        }
        var grant = new Grant(save, operation, blank, owner, UUID.randomUUID(), rooms.size(), UUID.randomUUID());
        rooms.add(new Room(grant, Phase.RESERVING, 0, Map.of(), Optional.empty(), Optional.empty()));
        return commit(view);
    }

    Optional<Room> room(UUID id) {
        var view = ready();
        if (view == null) return Optional.empty();
        return view.rooms.stream().filter(r -> r.grant.room.equals(id) && r.phase != Phase.REFUNDED).findFirst();
    }

    Optional<Key> issued(UUID owner, UUID operation) {
        var view = ready();
        if (view == null) return Optional.empty();
        return view.rooms.stream().filter(r -> r.phase == Phase.ISSUED && r.grant.owner.equals(owner)
                && r.grant.operation.equals(operation)).map(Room::key).findFirst();
    }

    /**
     * Retire the item key before native placement. Record the actual successful installation under
     * this intent's instance independently of the carrier. Only recover() can finish the binding.
     */
    Optional<Entrance> prepare(UUID owner, Key key, GlobalPos site) {
        var view = ready();
        if (view == null) return Optional.empty();
        var rooms = view.rooms;
        var room = issuedRoom(rooms, owner, key);
        if (room == null || view.snapshot.entrances.containsKey(site)
                || !BlockPos.of(site.pos().asLong()).equals(site.pos())) return Optional.empty();
        var placed = new Key(save, key.room, key.generation + 1, UUID.randomUUID());
        var entrance = new Entrance(site, UUID.randomUUID(), placed);
        rooms.set(room.grant.cell, new Room(room.grant, Phase.BINDING, 0, Map.of(), Optional.of(entrance), Optional.empty()));
        return publish(view) == null ? Optional.empty() : Optional.of(entrance);
    }

    boolean refund(UUID owner, Key key) {
        var view = ready();
        if (view == null) return false;
        var rooms = view.rooms;
        var room = issuedRoom(rooms, owner, key);
        if (room == null) return false;
        rooms.set(room.grant.cell, room.with(Phase.REFUNDING));
        return commit(view);
    }

    private static Room issuedRoom(List<Room> rooms, UUID owner, Key key) {
        for (var room : rooms) {
            if (room.phase == Phase.ISSUED && room.grant.owner.equals(owner) && room.key().equals(key)) return room;
        }
        return null;
    }

    /** Only the owner can update the access list. Empty role revokes access. */
    boolean access(UUID owner, UUID id, long revision, UUID guest, Optional<Role> role) {
        var view = ready();
        if (view == null) return false;
        var rooms = view.rooms;
        if (guest.equals(owner) || revision == Long.MAX_VALUE) return false;
        for (var room : rooms) {
            if (room.phase != Phase.ACTIVE || !room.grant.room.equals(id) || !room.grant.owner.equals(owner)
                    || room.revision != revision) continue;
            var guests = new HashMap<>(room.guests);
            if (role.isPresent()) guests.put(guest, role.get());
            else guests.remove(guest);
            if (guests.size() > MAX_GUESTS || guests.equals(room.guests)) return false;
            rooms.set(room.grant.cell, new Room(room.grant, Phase.REVISING, revision + 1,
                    guests, room.entrance, Optional.of(room.cell())));
            return commit(view);
        }
        return false;
    }

    // Site and instance must come from an independent placement observation, never the copied key.
    // A live caller would still have to check claims, physical block identity and destination safety.
    boolean permits(GlobalPos site, UUID instance, Key key, UUID actor, long revision, boolean edit) {
        var room = room(key.room).orElse(null);
        if (room == null || room.phase != Phase.ACTIVE || room.revision != revision
                || !room.entrance.orElseThrow().equals(new Entrance(site, instance, key))) return false;
        var role = room.guests.get(actor);
        return room.grant.owner.equals(actor) || role == Role.BUILDER || (!edit && role == Role.VISITOR);
    }

    // Fence the shared handle before calling out. A throw, uncertain ACK or invalid readback
    // leaves every facade closed. Never retry against a possibly dirty in-memory image.
    private View write(View expected, Supplier<Barrier> replace, Predicate<Snapshot> received) {
        store.fenced = true;
        if (replace.get() != Barrier.DURABLE) return null;
        var next = read();
        if (next == null || !next.rooms.equals(expected.rooms)
                || !next.snapshot.preservesBlanks(expected.snapshot) || !received.test(next.snapshot)) return null;
        store.fenced = false;
        return next;
    }

    private View publish(View view) {
        return write(view, () -> store.registry(FoldRoomData.write(save, view.rooms)), view.snapshot::sameReceipts);
    }

    private boolean commit(View view) {
        return finish(publish(view));
    }

    /** Recover only exact prefixes of the write order. Contradictions freeze the whole book unchanged. */
    boolean recover() {
        return !store.fenced && finish(read());
    }

    private boolean finish(View view) {
        if (view == null) return false;
        for (var room : view.rooms) {
            if (!room.pending()) continue;
            var grant = room.grant;
            var payment = view.snapshot.payments.get(grant.blank);
            Phase result;
            switch (room.phase) {
                case RESERVING -> {
                    if (payment == null) view = write(view, () -> store.debit(grant),
                            s -> new Debit(grant, false).equals(s.payments.get(grant.blank)));
                    result = Phase.ISSUED;
                }
                case REFUNDING -> {
                    if (!payment.refunded) view = write(view, () -> store.refund(grant),
                            s -> new Debit(grant, true).equals(s.payments.get(grant.blank)));
                    result = Phase.REFUNDED;
                }
                case BINDING -> {
                    var door = room.entrance.orElseThrow();
                    // A cancelled event, unloaded chunk or lagging player save cannot authorize
                    // reconstruction. Keep the durable intent and all stock intact for reconciliation.
                    if (!view.snapshot.witnessed(grant, door)) return false;
                    if (!view.snapshot.cells.containsKey(grant.cell)) {
                        view = write(view, () -> store.allocate(room.cell()),
                                s -> room.cell().equals(s.cells.get(grant.cell)) && !s.entrances.containsKey(door.site));
                        if (view == null) return false;
                    }
                    if (!view.snapshot.entrances.containsKey(door.site)) {
                        view = write(view, () -> store.place(door), s -> door.equals(s.entrances.get(door.site)));
                    }
                    result = Phase.ACTIVE;
                }
                case REVISING -> {
                    if (!room.cell().equals(view.snapshot.cells.get(grant.cell))) {
                        view = write(view, () -> store.revise(room.cell()), s -> room.cell().equals(s.cells.get(grant.cell)));
                    }
                    result = Phase.ACTIVE;
                }
                default -> throw new IllegalStateException();
            }
            if (view == null) return false;
            view.rooms.set(grant.cell, room.with(result));
            return publish(view) != null; // validate() admits at most one unfinished operation.
        }
        return true;
    }

    private View ready() {
        if (store.fenced) return null;
        var view = read();
        return view == null || view.rooms.stream().anyMatch(Room::pending) ? null : view;
    }

    /** Every receipt must have a matching intent, including when the registry itself is missing. */
    private View read() {
        try {
            return store.load().map(this::validate).orElse(null);
        } catch (Malformed invalidEvidence) {
            return null;
        }
    }

    // Recovery may publish only a change that access() could have requested.
    private static boolean singleGuestChange(Map<UUID, Role> before, Map<UUID, Role> after) {
        var ids = new HashSet<>(before.keySet());
        ids.addAll(after.keySet());
        return ids.stream().filter(id -> before.get(id) != after.get(id)).count() == 1;
    }

    private View validate(Snapshot snapshot) {
        if (!snapshot.accounted()) return null;
        var rooms = FoldRoomData.read(save, snapshot.registry.orElse(null));
        if (rooms == null) return null;
        var payments = snapshot.payments;
        var cells = snapshot.cells;
        var entrances = snapshot.entrances;
        int paid = 0, allocated = 0, placed = 0, pending = 0, witnessed = 0;
        var ids = new HashSet<UUID>();
        var operations = new HashSet<UUID>();
        var blanks = new HashSet<UUID>();
        var tokens = new HashSet<UUID>();
        var instances = new HashSet<UUID>();
        var sites = new HashSet<GlobalPos>();
        for (int index = 0; index < rooms.size(); index++) {
            var room = rooms.get(index);
            var g = room.grant;
            if (!g.save.equals(save) || g.cell != index || !ids.add(g.room) || !operations.add(g.operation)
                    || !blanks.add(g.blank) || !tokens.add(g.token)) return null;
            if (room.pending() && ++pending > 1) return null;
            if (room.phase == Phase.RESERVING && index != rooms.size() - 1) return null;
            boolean revising = room.phase == Phase.REVISING;
            if (room.revision < 0 || room.guests.containsKey(g.owner) || room.guests.size() > room.revision
                    || (!revising && room.phase != Phase.ACTIVE && room.revision != 0)) return null;
            if (revising != room.previous.isPresent()) return null;
            if (revising) {
                var old = room.previous.get();
                if (!old.grant.equals(g) || old.revision != room.revision - 1 || old.guests.size() > old.revision
                        || old.guests.containsKey(g.owner) || !singleGuestChange(old.guests, room.guests)) return null;
            }

            var debit = payments.get(g.blank);
            if (debit == null) {
                if (room.phase != Phase.RESERVING || !snapshot.available(g.owner, g.blank)) return null;
            } else {
                if (!g.equals(debit.grant) || snapshot.blanks.containsKey(g.blank)) return null;
                if (room.phase != Phase.REFUNDING && debit.refunded != (room.phase == Phase.REFUNDED)) return null;
                paid++;
            }

            boolean binding = room.phase == Phase.BINDING;
            if (room.entrance.isPresent() != (binding || revising || room.phase == Phase.ACTIVE)) return null;
            if (room.entrance.isEmpty()) continue;
            var door = room.entrance.get();
            var key = door.binding;
            if (!key.save.equals(save) || !key.room.equals(g.room) || key.generation != 2 || !tokens.add(key.token)
                    || !sites.add(door.site) || !instances.add(door.instance)) return null;
            var cell = cells.get(g.cell);
            var placedDoor = entrances.get(door.site);
            // A prepared intent may still be waiting for the native event. An allocated cell
            // must retain the original, independently observed installation on every readback.
            if (snapshot.installations.containsKey(door.instance)) {
                if (!snapshot.witnessed(g, door)) return null;
                witnessed++;
            } else if (cell != null) return null;
            if (cell == null) {
                if (!binding || placedDoor != null) return null;
                continue;
            }
            if (!cell.equals(room.cell()) && !cell.equals(room.previous.orElse(null))) return null;
            allocated++;
            if (placedDoor == null) {
                if (!binding) return null;
                continue;
            }
            if (!placedDoor.equals(door)) return null;
            placed++;
        }
        return paid == payments.size() && allocated == cells.size() && placed == entrances.size()
                && witnessed == snapshot.installations.size()
                ? new View(rooms, snapshot) : null;
    }
}
