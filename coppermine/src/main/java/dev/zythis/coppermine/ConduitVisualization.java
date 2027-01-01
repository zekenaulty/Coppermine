package dev.zythis.coppermine;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * A saved display preference, propagated only when a network changes. Open conduit links share the latest
 * explicit preference, except across a reopened link whose halves looked different. Each half keeps its casing
 * there until a later explicit choice. Machines never bridge two conduit networks. Work is bounded per tick, not by a
 * silently truncated network size. Unloaded chunks reconcile on load rather than being forced open.
 */
@EventBusSubscriber(modid = "coppermine")
public final class ConduitVisualization {
    static final int WORK_PER_TICK = 256;
    private static final Map<ServerLevel, LinkedHashSet<BlockPos>> PENDING = new IdentityHashMap<>();

    private ConduitVisualization() { }

    /** Returns whether the request was applied; the selected mode is synchronized on the conduit itself. */
    public static boolean toggle(ServerPlayer player, BlockPos pos) {
        return toggle(player, pos, InteractionHand.MAIN_HAND);
    }

    static boolean toggle(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        var level = player.serverLevel();
        if (!player.isAlive() || player.isSpectator() || !player.canInteractWithBlock(pos, 4)
                || !level.hasChunkAt(pos) || !Copperline.canUse(player, pos, hand)
                || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)) return false;
        boolean transparent = !conduit.transparent();
        if (!set(level, pos, transparent)) return false;
        player.displayClientMessage(Component.literal((transparent ? "Clear" : "Copper")
                + " casing enabled for connected network"), true);
        return true;
    }

    /** Starts a new explicit preference. All loaded nodes are observed when loaded or imported. */
    static boolean set(ServerLevel level, BlockPos pos, boolean transparent) {
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)) return false;
        var order = Revisions.of(level);
        order.observe(conduit.displayRevision());
        long revision = order.next();
        if (revision == 0) return false; // An invalid imported counter must never wrap and become older.
        conduit.applyDisplay(revision, transparent);
        changed(level, pos);
        return true;
    }

    /** A newly loaded/imported segment can carry a revision newer than this level's saved counter. */
    static void loaded(ServerLevel level, CopperlineConduitEntity conduit) {
        Revisions.of(level).observe(conduit.displayRevision());
        changed(level, conduit.getBlockPos());
    }

    /** Queue a changed link and its loaded conduit neighbours. There is no idle network walk. */
    static void changed(ServerLevel level, BlockPos pos) {
        var pending = PENDING.computeIfAbsent(level, ignored -> new LinkedHashSet<>());
        if (level.hasChunkAt(pos)) pending.add(pos.immutable());
        for (var direction : Direction.values()) {
            var next = pos.relative(direction);
            if (level.hasChunkAt(next) && level.getBlockEntity(next) instanceof CopperlineConduitEntity) pending.add(next);
        }
    }

    /** Only pause traces touching pending segments. An unrelated factory can keep animating. */
    static boolean settled(ServerLevel level, BlockPos pos) {
        var pending = PENDING.get(level);
        return pending == null || !pending.contains(pos);
    }

    static boolean settled(ServerLevel level) {
        var pending = PENDING.get(level);
        return pending == null || pending.isEmpty();
    }

    static int pending(ServerLevel level) {
        var pending = PENDING.get(level);
        return pending == null ? 0 : pending.size();
    }

    static int process(ServerLevel level) {
        var pending = PENDING.get(level);
        if (pending == null || pending.isEmpty()) return 0;
        int work = 0;
        while (!pending.isEmpty() && work < WORK_PER_TICK) {
            work++;
            var iterator = pending.iterator();
            var pos = iterator.next();
            iterator.remove();
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)) continue;
            long revision = conduit.displayRevision();
            boolean transparent = conduit.transparent();
            // Equal imported revisions with contradictory flags resolve to opaque, independent of load order.
            for (var direction : Direction.values()) {
                var neighbour = neighbour(level, conduit, direction);
                if (neighbour != null && (neighbour.displayRevision() > revision
                        || neighbour.displayRevision() == revision && !neighbour.transparent())) {
                    revision = neighbour.displayRevision();
                    transparent = neighbour.transparent();
                }
            }
            Revisions.of(level).observe(revision);
            conduit.applyDisplay(revision, transparent);
            for (var direction : Direction.values()) {
                var neighbour = neighbour(level, conduit, direction);
                if (neighbour != null && (neighbour.displayRevision() != revision || neighbour.transparent() != transparent))
                    pending.add(neighbour.getBlockPos().immutable());
            }
        }
        if (pending.isEmpty()) PENDING.remove(level);
        return work;
    }

    /** Reopening a face must not repaint either half. Remember the halves' choices as settled on this link. */
    static void join(ServerLevel level, CopperlineConduitEntity conduit, CopperlineConduitEntity other, Direction side) {
        if (conduit.transparent() == other.transparent()) return;
        var order = Revisions.of(level);
        order.observe(conduit.displayRevision());
        order.observe(other.displayRevision());
        conduit.displaySeam(side, order.value);
        other.displaySeam(side.getOpposite(), order.value);
    }

    private static CopperlineConduitEntity neighbour(ServerLevel level, CopperlineConduitEntity conduit, Direction direction) {
        if (conduit.isSideClosed(direction)) return null;
        var next = conduit.getBlockPos().relative(direction);
        return level.hasChunkAt(next) && level.getBlockEntity(next) instanceof CopperlineConduitEntity neighbour
                && !neighbour.isSideClosed(direction.getOpposite())
                // Only a choice made after the halves were rejoined crosses the seam.
                // Both halves carry the same mark, so a replaced conduit takes the network's casing as usual.
                && (conduit.transparent() == neighbour.transparent()
                    || conduit.displaySeam(direction) != neighbour.displaySeam(direction.getOpposite())
                    || Math.max(conduit.displayRevision(), neighbour.displayRevision())
                    > Math.max(conduit.displaySeam(direction), neighbour.displaySeam(direction.getOpposite()))) ? neighbour : null;
    }

    @SubscribeEvent static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) process(level);
    }

    @SubscribeEvent static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) { PENDING.remove(level); ConduitTraffic.clear(level); }
    }

    @SubscribeEvent static void stopped(ServerStoppedEvent event) { PENDING.clear(); ConduitTraffic.clear(); }

    /** Only a counter is global; the preference and its revision are saved on every segment. */
    static final class Revisions extends SavedData {
        private long value;
        static Revisions of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Revisions::new, Revisions::load, null),
                    "coppermine_conduit_display");
        }
        void observe(long revision) { if (revision > value) { value = revision; setDirty(); } }
        long next() { if (value == Long.MAX_VALUE) return 0; setDirty(); return ++value; }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) { tag.putLong("Revision", value); return tag; }
        static Revisions load(CompoundTag tag, HolderLookup.Provider registries) {
            var revisions = new Revisions();
            revisions.value = Math.max(0, tag.getLong("Revision"));
            return revisions;
        }
    }
}
