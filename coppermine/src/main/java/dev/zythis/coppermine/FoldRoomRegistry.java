package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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

    record Grant(UUID save, UUID operation, UUID blank, UUID owner, UUID room, int cell, UUID token) {}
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
            return new Key(grant.save(), grant.room(), 1, grant.token());
        }

        Room with(Phase next) {
            return new Room(grant, next, revision, guests, entrance, Optional.empty());
        }

        boolean pending() {
            return phase == Phase.REVISING || phase == Phase.RESERVING || phase == Phase.BINDING || phase == Phase.REFUNDING;
        }
    }

    /**
     * One serialized writer per save. Each call must durably replace ONE image or stop the caller.
     * The payment adapter commits the spend/credit with its receipt. Read snapshots include all
     * Foldstone receipts for this save, even when a player is offline. Missing data is not an empty
     * snapshot. Ordinary dirty flags and eventually saved chunks do not meet this contract.
     */
    interface Store {
        CompoundTag registry(); // null only for an absent file
        void registry(CompoundTag data);
        boolean available(UUID owner, UUID blank);
        Map<UUID, Debit> payments(); // by unique paid blank
        void debit(Grant grant);
        void refund(Grant grant);
        Map<Integer, Cell> cells();
        void allocate(Cell cell);
        void revise(Cell cell);
        Map<GlobalPos, Entrance> entrances();
        void place(Entrance entrance);
    }

    private final UUID save;
    private final Store store;

    FoldRoomRegistry(UUID save, Store store) {
        this.save = save;
        this.store = store;
    }

    /** Persist intent before spending. Operation IDs and paid blanks are both single-use. */
    boolean reserve(UUID owner, UUID operation, UUID blank) {
        var rooms = ready();
        if (rooms == null || rooms.size() >= LIMIT || !store.available(owner, blank)) return false;
        for (var room : rooms) {
            if (room.grant.operation.equals(operation) || room.grant.blank.equals(blank)) return false;
        }
        var grant = new Grant(save, operation, blank, owner, UUID.randomUUID(), rooms.size(), UUID.randomUUID());
        rooms.add(new Room(grant, Phase.RESERVING, 0, Map.of(), Optional.empty(), Optional.empty()));
        return commit(rooms);
    }

    Optional<Room> room(UUID id) {
        var rooms = ready();
        if (rooms == null) return Optional.empty();
        return rooms.stream().filter(r -> r.grant.room.equals(id) && r.phase != Phase.REFUNDED).findFirst();
    }

    Optional<Key> issued(UUID owner, UUID operation) {
        var rooms = ready();
        if (rooms == null) return Optional.empty();
        return rooms.stream().filter(r -> r.phase == Phase.ISSUED && r.grant.owner.equals(owner)
                && r.grant.operation.equals(operation)).map(Room::key).findFirst();
    }

    /** A durable BINDING intent retires the item token before creating either external record. */
    boolean bind(UUID owner, Key key, GlobalPos site) {
        var rooms = ready();
        var room = issuedRoom(rooms, owner, key);
        if (room == null || store.entrances().containsKey(site)
                || !BlockPos.of(site.pos().asLong()).equals(site.pos())) return false;
        var placed = new Key(save, key.room, key.generation + 1, UUID.randomUUID());
        var entrance = new Entrance(site, UUID.randomUUID(), placed);
        rooms.set(room.grant.cell, new Room(room.grant, Phase.BINDING, 0, Map.of(), Optional.of(entrance), Optional.empty()));
        return commit(rooms);
    }

    boolean refund(UUID owner, Key key) {
        var rooms = ready();
        var room = issuedRoom(rooms, owner, key);
        if (room == null) return false;
        rooms.set(room.grant.cell, room.with(Phase.REFUNDING));
        return commit(rooms);
    }

    private static Room issuedRoom(List<Room> rooms, UUID owner, Key key) {
        if (rooms == null) return null;
        for (var room : rooms) {
            if (room.phase == Phase.ISSUED && room.grant.owner.equals(owner) && room.key().equals(key)) return room;
        }
        return null;
    }

    /** Only the owner can update the access list. Empty role revokes access. */
    boolean access(UUID owner, UUID id, long revision, UUID guest, Optional<Role> role) {
        var rooms = ready();
        if (rooms == null || guest.equals(owner) || revision == Long.MAX_VALUE) return false;
        for (var room : rooms) {
            if (room.phase != Phase.ACTIVE || !room.grant.room.equals(id) || !room.grant.owner.equals(owner)
                    || room.revision != revision) continue;
            var guests = new HashMap<>(room.guests);
            if (role.isPresent()) guests.put(guest, role.get());
            else guests.remove(guest);
            if (guests.size() > MAX_GUESTS || guests.equals(room.guests)) return false;
            rooms.set(room.grant.cell, new Room(room.grant, Phase.REVISING, revision + 1,
                    guests, room.entrance, Optional.of(room.cell())));
            return commit(rooms);
        }
        return false;
    }

    // This checks only registry authority. Live checks of the actual block, claims and safety come later.
    boolean permits(Entrance actual, UUID actor, long revision, boolean edit) {
        var room = room(actual.binding.room).orElse(null);
        if (room == null || room.phase != Phase.ACTIVE || room.revision != revision
                || !room.entrance.orElseThrow().equals(actual)) return false;
        var role = room.guests.get(actor);
        return room.grant.owner.equals(actor) || role == Role.BUILDER || (!edit && role == Role.VISITOR);
    }

    private boolean commit(List<Room> rooms) {
        store.registry(FoldRoomData.write(save, rooms));
        return recover();
    }

    /** Recover only exact prefixes of the write order. Contradictions freeze the whole book unchanged. */
    boolean recover() {
        var rooms = checked();
        if (rooms == null) return false;
        for (var room : rooms) {
            if (!room.pending()) continue;
            var grant = room.grant;
            var payment = store.payments().get(grant.blank);
            Phase result;
            switch (room.phase) {
                case RESERVING -> {
                    if (payment == null) store.debit(grant);
                    result = Phase.ISSUED;
                }
                case REFUNDING -> {
                    if (!payment.refunded) store.refund(grant);
                    result = Phase.REFUNDED;
                }
                case BINDING -> {
                    var entrance = room.entrance.orElseThrow();
                    if (!store.cells().containsKey(grant.cell)) store.allocate(room.cell());
                    if (!store.entrances().containsKey(entrance.site)) store.place(entrance);
                    result = Phase.ACTIVE;
                }
                case REVISING -> {
                    if (!room.cell().equals(store.cells().get(grant.cell))) store.revise(room.cell());
                    result = Phase.ACTIVE;
                }
                default -> throw new IllegalStateException();
            }
            rooms.set(grant.cell, room.with(result));
            store.registry(FoldRoomData.write(save, rooms));
            break; // checked() admits at most one unfinished operation.
        }
        return true;
    }

    private List<Room> ready() {
        var rooms = checked();
        return rooms == null || rooms.stream().anyMatch(Room::pending) ? null : rooms;
    }

    /** Every receipt must have a matching intent, including when the registry itself is missing. */
    private List<Room> checked() {
        try {
            return validate();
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

    private List<Room> validate() {
        var rooms = FoldRoomData.read(save, store.registry());
        if (rooms == null) return null;
        var payments = store.payments();
        var cells = store.cells();
        var entrances = store.entrances();
        int paid = 0, allocated = 0, placed = 0, pending = 0;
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
                if (room.phase != Phase.RESERVING || !store.available(g.owner, g.blank)) return null;
            } else {
                if (!g.equals(debit.grant) || store.available(g.owner, g.blank)) return null;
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
        return paid == payments.size() && allocated == cells.size() && placed == entrances.size() ? rooms : null;
    }
}
