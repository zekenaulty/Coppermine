package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.ProjectTableEntity.PortMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import java.util.EnumMap;
import java.util.function.IntPredicate;
import java.util.function.UnaryOperator;

/**
 * Direct item exchange between a placed station's faces and the blocks beside them (#159), with no conduit between.
 * A face's role still decides what it offers passively to hoppers, pipes and conduits. <b>To block</b> pushes what
 * that role gives out into the neighbour, and <b>From block</b> pulls into the drawer through the same face, so both
 * meet exactly the rules a hopper or conduit would meet there. Every move goes through the conduit's commit step.
 * Neighbours come from sided capability caches; transfers run on a schedule and slow down while nothing moves.
 */
final class StationItemTransfer {
    static final int TO_BLOCK = 1, FROM_BLOCK = 2, BOTH = TO_BLOCK | FROM_BLOCK;
    /** A hopper's cadence with a conduit's basic batch. An idle station looks again every two seconds. */
    static final int INTERVAL = 8, IDLE_INTERVAL = 40, BATCH = 8;
    private static final String[] KEYS = {"off", "to_block", "from_block", "both"};
    private static final Direction[] SIDES = Direction.values();
    private final ProjectTableEntity table;
    private final EnumMap<Face, Integer> flows = new EnumMap<>(Face.class);
    @SuppressWarnings("unchecked")
    private final BlockCapabilityCache<IItemHandler, Direction>[] neighbours = new BlockCapabilityCache[SIDES.length];
    private ServerLevel cachedFor;
    private long next;
    private int moving;

    StationItemTransfer(ProjectTableEntity table) { this.table = table; }

    static boolean sends(PortMode m) { return m == PortMode.STORAGE || m == PortMode.CRAFTED_OUTPUT || m == PortMode.PRODUCTS; }
    static boolean receives(PortMode m) { return m == PortMode.STORAGE || m == PortMode.INPUT; }
    /** An Input face only takes in, the output roles only give out, Storage does both and Off does neither. */
    static int allowed(PortMode m) { return (sends(m) ? TO_BLOCK : 0) | (receives(m) ? FROM_BLOCK : 0); }

    int flow(Face f) { return flows.getOrDefault(f, 0); }
    boolean empty() { return flows.isEmpty(); }
    /** Faces that moved something in their latest turn, one bit per {@link Face}. */
    int moving() { return moving; }

    boolean set(Face f, int flow) {
        if (f == null || flow < 0 || flow > BOTH || (flow & ~allowed(table.sideMode(f))) != 0 || flow(f) == flow) return false;
        if (flow == 0) flows.remove(f); else flows.put(f, flow);
        moving &= ~(1 << f.ordinal());
        next = 0;
        return true;
    }
    /** A face given a new role keeps only the directions that role supports. */
    boolean fit(Face f) {
        int kept = flow(f) & allowed(table.sideMode(f));
        if (kept == flow(f)) return false;
        if (kept == 0) flows.remove(f); else flows.put(f, kept);
        moving &= ~(1 << f.ordinal());
        return true;
    }
    boolean clear() {
        if (flows.isEmpty()) return false;
        flows.clear(); moving = 0;
        return true;
    }
    int packed() {
        int bits = 0;
        for (var e : flows.entrySet()) bits |= e.getValue() << 2 * e.getKey().ordinal();
        return bits;
    }
    static int unpack(int bits, Face f) { return bits >> 2 * f.ordinal() & BOTH; }

    void save(CompoundTag tag) {
        if (flows.isEmpty()) return;
        var t = new CompoundTag();
        flows.forEach((f, v) -> t.putString(f.key(), KEYS[v]));
        tag.put("TableItemTransfer", t);
    }
    /** Read after the face roles. A save from before #159 has no transfers, so every face stays passive. */
    void load(CompoundTag tag) {
        flows.clear(); moving = 0; next = 0;
        var t = tag.getCompound("TableItemTransfer");
        for (var f : Face.values())
            for (int v = 1; v <= BOTH; v++) if (KEYS[v].equals(t.getString(f.key()))) { flows.put(f, v); break; }
        for (var f : Face.values()) fit(f);
    }

    /** Runs every server tick and returns at once unless a face is set and its turn has come. */
    void tick(ServerLevel l) {
        if (flows.isEmpty() || table.portable() || table.isRemoved()) return;
        long now = l.getGameTime();
        if (now < next) return;
        // The station's pause holds its own transfers, as redstone pauses a conduit's extraction by default. Unbound,
        // it reads block redstone; bound to a channel endpoint, it reads that (#162).
        if (table.signals.paused()) { moving = 0; next = now + IDLE_INTERVAL; return; }
        var front = table.front();
        int moved = 0;
        for (var face : Face.values()) {
            int flow = flow(face) & allowed(table.sideMode(face));
            if (flow == 0) continue;
            var side = face.toWorld(front);
            var neighbour = neighbour(l, side);
            if (neighbour == null) continue;
            int count = 0;
            if ((flow & TO_BLOCK) != 0) count += push(l, side, neighbour);
            if ((flow & FROM_BLOCK) != 0) count += pull(l, side, neighbour, flow == BOTH);
            if (count > 0) moved |= 1 << face.ordinal();
        }
        moving = moved;
        next = now + (moved != 0 ? INTERVAL : IDLE_INTERVAL);
    }

    /** The neighbour's item handler for the face that touches this station, or null. Never loads a chunk. */
    IItemHandler neighbour(ServerLevel l, Direction side) {
        var at = table.getBlockPos().relative(side);
        if (!l.isLoaded(at)) return null;
        if (cachedFor != l) { java.util.Arrays.fill(neighbours, null); cachedFor = l; }
        var cache = neighbours[side.ordinal()];
        if (cache == null || !cache.pos().equals(at))
            cache = neighbours[side.ordinal()] = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, l, at, side.getOpposite());
        return cache.getCapability();
    }
    /** One bit per world direction whose neighbour exchanges items with this side. For open Item sides views. */
    int inventories(ServerLevel l) {
        int bits = 0;
        for (var d : SIDES) if (neighbour(l, d) != null) bits |= 1 << d.ordinal();
        return bits;
    }

    /** Gives what the face's role hands out, leaving drawer reserves in place. A late refusal returns to the drawer. */
    private int push(ServerLevel l, Direction side, IItemHandler neighbour) {
        return move(l, table.itemPort(side, true), neighbour, rest -> table.depositDrawer(-1, rest, false), slot -> true);
    }
    private int pull(ServerLevel l, Direction side, IItemHandler neighbour, boolean both) {
        return move(l, neighbour, table.itemPort(side, false), rest -> ItemHandlerHelper.insertItemStacked(neighbour, rest, false),
                slot -> !both || handsOutOnly(neighbour, slot));
    }
    /**
     * On a face that also sends, take back only what the neighbour would not accept again: a furnace's result or its
     * spent bucket, never the fuel or ore just delivered. The two directions therefore never trade the same items.
     */
    static boolean handsOutOnly(IItemHandler h, int slot) {
        var held = h.getStackInSlot(slot);
        if (held.isEmpty()) return false;
        if (!h.isItemValid(slot, held)) return true;
        int room = Math.min(h.getSlotLimit(slot), held.getMaxStackSize());
        return held.getCount() < room && h.insertItem(slot, held.copyWithCount(1), true).getCount() == 1;
    }
    private int move(ServerLevel l, IItemHandler from, IItemHandler to, UnaryOperator<ItemStack> giveBack, IntPredicate slots) {
        BlockPos pos = table.getBlockPos();
        int budget = BATCH;
        for (int slot = 0; slot < from.getSlots() && budget > 0; slot++) {
            if (!slots.test(slot)) continue;
            var offered = from.extractItem(slot, budget, true);
            if (offered.isEmpty()) continue;
            int accepted = offered.getCount() - ItemHandlerHelper.insertItemStacked(to, offered, true).getCount();
            if (accepted <= 0) continue;
            int moved = ConduitTransfer.commit(l, pos, from, slot, accepted, to, giveBack);
            if (moved > 0) budget -= moved;
        }
        if (budget < BATCH) table.setChanged();
        return BATCH - budget;
    }
}
