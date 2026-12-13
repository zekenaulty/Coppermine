package dev.mycraft.copperline;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Timestamped descriptions of visible blocks. Equipment, inventories and networks never enter this cache. */
final class WorkshopSurvey {
    static final long LIFETIME = 3 * 60 * 60 * 20L;
    static final int STATION_LIMIT = 128;
    static final int GOLEM_LIMIT = 64;
    private UUID receiver;
    private final LinkedHashMap<Address, Observation> observations = new LinkedHashMap<>();

    enum Kind { BLOCK, TRAIL, WAYPOINT }
    record Address(ResourceLocation dimension, BlockPos position, Kind kind) {}
    record Observation(Address address, ResourceLocation block, long seen, String label) {}

    static long now(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }

    static Observation glimpse(ServerLevel level, BlockPos pos, BlockState state) {
        return new Observation(new Address(level.dimension().location(), pos.immutable(), Kind.BLOCK),
                BuiltInRegistries.BLOCK.getKey(state.getBlock()), now(level), "");
    }

    static Observation landmark(ServerLevel level, BlockPos pos, Kind kind, String name) {
        return new Observation(new Address(level.dimension().location(), pos.immutable(), kind),
                null, now(level), Copperline.shortText(name, 32));
    }

    UUID receiver() { return receiver; }

    UUID pair() {
        if (receiver == null) receiver = UUID.randomUUID();
        return receiver;
    }

    void clear() {
        receiver = null;
        observations.clear();
    }

    boolean put(Observation entry, int limit, long now) {
        if (entry.seen() > now || now - entry.seen() >= LIFETIME) return false;
        var old = observations.get(entry.address());
        if (old != null && old.seen() > entry.seen()) return false;
        if (entry.equals(old)) return false;
        var kind = entry.address().kind();
        int kindLimit = switch (kind) {
            case TRAIL -> limit / 8;
            case WAYPOINT -> limit / 8;
            case BLOCK -> limit * 3 / 4;
        };
        if (old == null && observations.keySet().stream().filter(address -> address.kind() == kind).count() >= kindLimit) {
            var oldest = observations.values().stream().filter(other -> other.address().kind() == kind)
                    .min(Comparator.comparingLong(Observation::seen)).orElseThrow();
            if (oldest.seen() > entry.seen()) return false;
            observations.remove(oldest.address());
        }
        observations.put(entry.address(), entry);
        return true;
    }

    List<Observation> entries(long now) {
        return observations.values().stream()
                .filter(entry -> entry.seen() <= now && now - entry.seen() < LIFETIME)
                .sorted(Comparator.comparingLong(Observation::seen).reversed()).toList();
    }

    void discard(Address address) { observations.remove(address); }
    void prune(long now) {
        observations.values().removeIf(entry -> entry.seen() > now || now - entry.seen() >= LIFETIME);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        if (receiver != null) tag.putUUID("Receiver", receiver);
        var entries = new ListTag();
        for (var entry : observations.values()) {
            var value = new CompoundTag();
            value.putString("World", entry.address().dimension().toString());
            value.putLong("Pos", entry.address().position().asLong());
            value.putString("Kind", entry.address().kind().name());
            if (entry.block() != null) value.putString("Block", entry.block().toString());
            if (!entry.label().isEmpty()) value.putString("Label", entry.label());
            value.putLong("Seen", entry.seen());
            entries.add(value);
        }
        if (!entries.isEmpty()) tag.put("Observations", entries);
        return tag;
    }

    void load(CompoundTag tag, int limit) {
        clear();
        if (tag.hasUUID("Receiver")) receiver = tag.getUUID("Receiver");
        var entries = tag.getList("Observations", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(limit, entries.size()); i++) {
            var value = entries.getCompound(i);
            var world = ResourceLocation.tryParse(value.getString("World"));
            long seen = value.getLong("Seen");
            Kind kind;
            try { kind = Kind.valueOf(value.getString("Kind")); }
            catch (IllegalArgumentException ignored) { continue; }
            var block = kind == Kind.BLOCK && value.contains("Block", Tag.TAG_STRING)
                    ? ResourceLocation.tryParse(value.getString("Block")) : null;
            if (world == null || kind == Kind.BLOCK && block == null || seen < 0 || !value.contains("Pos", Tag.TAG_LONG)) continue;
            var address = new Address(world, BlockPos.of(value.getLong("Pos")), kind);
            put(new Observation(address, block, seen, Copperline.shortText(value.getString("Label"), 32)), limit, seen);
        }
    }
}
