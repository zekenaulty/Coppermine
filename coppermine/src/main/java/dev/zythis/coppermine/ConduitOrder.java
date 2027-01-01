package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Private traffic for one extracting rule. Never send goods to the client or into a settings copy. */
final class ConduitOrder {
    static final String KEY = "PrecisionTraffic";

    enum Status {
        IDLE("Ready"), FILTER("Set an Allow list for the recipe"), SIGNAL("Waiting for signal"),
        POWERED("Remove the signal to run"), PULSE("Waiting for a pulse"), PAUSED("Paused"),
        SHORT("Waiting for ingredients above reserve"), ROUTE("Check channel and receiver filter"),
        LOCKED("Reconnect the original receiver"), FULL("Make room at the receiver or check its cap"),
        COLLECTING("Collecting ingredients"), SENDING("Sending to the same receiver"), DONE("Order delivered");

        final String text;
        Status(String text) { this.text = text; }
    }

    // Only paid units exist in the pipe. Remaining includes those units and any still owed by the source.
    static final class Part {
        final ItemStack sample;
        int remaining, paid;

        Part(ItemStack sample, int remaining) {
            this.sample = sample.copyWithCount(1);
            this.remaining = remaining;
        }

        int needed() { return remaining - paid; }
    }

    final Deque<Part> parts = new ArrayDeque<>();
    ConduitObservation.Endpoint receiver;
    Status status = Status.IDLE;
    int slot;
    ItemStack last = ItemStack.EMPTY;
    boolean high, pending, moving;

    boolean busy() { return moving || !parts.isEmpty(); }

    int remaining() {
        int n = 0;
        for (var p : parts) n += p.remaining;
        return n;
    }

    boolean signal(boolean powered) {
        if (high == powered) return false;
        high = powered;
        if (high) pending = true;
        return true;
    }

    void release(ServerLevel level, BlockPos pos) {
        // An inventory callback may remove the pipe during a debit or insert. Settle that write first.
        if (moving) return;
        while (!parts.isEmpty()) {
            var part = parts.removeFirst();
            for (int n = part.paid; n > 0; n -= part.sample.getMaxStackSize())
                Block.popResource(level, pos, part.sample.copyWithCount(Math.min(n, part.sample.getMaxStackSize())));
        }
        receiver = null;
    }

    void write(CompoundTag port, HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (high) tag.putBoolean("High", true);
        if (pending) tag.putBoolean("Pending", true);
        if (slot != 0) tag.putInt("Slot", slot);
        if (!last.isEmpty()) tag.put("Last", last.save(registries));
        if (!parts.isEmpty() && receiver != null) {
            tag.putLong("Pipe", receiver.conduit().asLong());
            tag.putString("Arm", receiver.arm().getName());
            tag.putString("Face", receiver.target().getName());
            tag.putInt("Rule", receiver.rule());
            tag.putInt("Channel", receiver.channel());
            var list = new ListTag();
            for (var part : parts) {
                var entry = new CompoundTag();
                entry.put("Item", part.sample.save(registries));
                entry.putInt("Remaining", part.remaining);
                entry.putInt("Paid", part.paid);
                list.add(entry);
            }
            tag.put("Order", list);
        }
        if (!tag.isEmpty()) port.put(KEY, tag);
    }

    void read(CompoundTag port, HolderLookup.Provider registries) {
        var tag = port.getCompound(KEY);
        high = tag.getBoolean("High");
        pending = tag.getBoolean("Pending");
        slot = tag.getInt("Slot");
        last = ItemStack.parseOptional(registries, tag.getCompound("Last"));
        var entries = tag.getList("Order", Tag.TAG_COMPOUND);
        if (entries.isEmpty()) return;
        receiver = new ConduitObservation.Endpoint(BlockPos.of(tag.getLong("Pipe")),
                Direction.byName(tag.getString("Arm")), Direction.byName(tag.getString("Face")),
                tag.getInt("Rule"), tag.getInt("Channel"));
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            var part = new Part(ItemStack.parseOptional(registries, entry.getCompound("Item")), entry.getInt("Remaining"));
            part.paid = entry.getInt("Paid");
            parts.add(part);
        }
    }
}
