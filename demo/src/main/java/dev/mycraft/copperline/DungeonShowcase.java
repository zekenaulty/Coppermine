package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/** Unrotated, editable copies of the actual Underworks courts on the east side of the Drafting Hall. */
final class DungeonShowcase {
    static final String GROUP = "dungeons";
    static final ResourceLocation POOL = Copperline.id("expedition/v1/underworks_courts");
    static final int X = 208;
    private static final int FIRST_Z = ProvingGroundSite.HALL_Z - 14;
    private static final int PITCH = 64;
    private static final int SITES_PER_ROOM = 4;
    private DungeonShowcase() {}

    static List<ProvingGroundSite.Entry> entries(ServerLevel level) {
        var pool = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).getOrThrow(
            net.minecraft.resources.ResourceKey.create(Registries.TEMPLATE_POOL, POOL));
        var entries = new ArrayList<ProvingGroundSite.Entry>();
        ProvingGroundSite.templatesOf(pool).stream().sorted(Comparator.comparing(ResourceLocation::toString))
            .forEach(id -> entries.add(new ProvingGroundSite.Entry(id, GROUP, List.of(POOL), ProvingGroundSite.title(id))));
        entries.addAll(DungeonDrafts.entries(level));
        return List.copyOf(entries);
    }

    /** Build only the requested library plot. Its ordinal keeps its site stable as the library grows. */
    static boolean queueLibraryRoom(ServerLevel level, ResourceLocation id) {
        if (ProvingGroundSite.busy(GROUP)) return false;
        var library = DungeonLibrary.entries(level);
        var state = ProvingGroundSite.State.of(level);
        for (int index = 0; index < library.size(); index++) {
            var entry = library.get(index);
            if (!entry.template().equals(id)) continue;
            var template = level.getStructureManager().get(id);
            if (template.isEmpty()) return false;
            var tasks = new ArrayList<ProvingGroundSite.Task>();
            var site = new BlockPos(X + PITCH, ProvingGroundSite.floor(level), FIRST_Z + index * PITCH);
            trySite(level, state, tasks, entry, template.get().getSize(), site, 0, 1);
            ProvingGroundSite.queue(new ProvingGroundSite.Job(GROUP, level, tasks, () -> {
                boolean ready = state.plot(id).isPresent();
                ProvingGround.announce(level, ready ? entry.title() + " is ready. Click to visit."
                    : "The library plot is occupied. Clear its site near " + site.toShortString() + " and try again.",
                    ready ? "/coppermine qa goto " + id : "/coppermine qa library");
            }));
            return true;
        }
        return false;
    }

    /** Saved room entries are installation receipts. An interrupted first visit resumes at the next missing room. */
    static void ensure(ServerLevel level) {
        if (!ProvingGroundSite.busy(GROUP)) queue(level, false);
    }

    static boolean queue(ServerLevel level, boolean rebuild) {
        if (ProvingGroundSite.busy(GROUP)) return false;
        var state = ProvingGroundSite.State.of(level);
        int floor = ProvingGroundSite.floor(level);
        var tasks = installTasks(level, state, new BlockPos(X, floor, FIRST_Z), rebuild);
        if (tasks.isEmpty()) return false;
        ProvingGroundSite.queue(new ProvingGroundSite.Job(GROUP, level, tasks, () -> {
            var missing = entries(level).stream().filter(entry -> state.plot(entry.template()).isEmpty()).map(ProvingGroundSite.Entry::title).toList();
            long rooms = state.plots().stream().filter(ProvingGroundSite.Plot::dungeon).count();
            String detail = missing.isEmpty() ? "" : " No clear site was available for " + String.join(", ", missing)
                + ". Free a site along the east aisle and visit again.";
            ProvingGround.announce(level, "The dungeon wing has " + rooms + " marked editing plots." + detail, "/coppermine qa dungeons");
        }));
        return true;
    }

    static List<ProvingGroundSite.Task> installTasks(ServerLevel level, ProvingGroundSite.State state, BlockPos first, boolean rebuild) {
        int floor = first.getY();
        var entries = entries(level);
        adoptPriorPlots(state, entries);
        var tasks = new ArrayList<ProvingGroundSite.Task>();
        for (int index = 0; index < entries.size(); index++) {
            var entry = entries.get(index);
            var old = state.plot(entry.template()).orElse(null);
            // A broad wing rebuild must never discard a human's in-progress candidate.
            if (old != null && (!rebuild || DungeonDrafts.isDraft(entry.template()))) continue;
            var template = level.getStructureManager().get(entry.template());
            if (template.isEmpty()) continue;
            var size = template.get().getSize();
            if (old == null) {
                trySite(level, state, tasks, entry, size, first.south(index * PITCH), entries.size() * PITCH, SITES_PER_ROOM);
                continue;
            }
            var plot = new ProvingGroundSite.Plot(entry, old.origin(), size, old.offset(), old.westFront());
            var cleared = BoundingBox.encapsulatingBoxes(List.of(old.cell(floor), plot.cell(floor))).orElseThrow();
            tasks.add(new ProvingGroundSite.Task(ProvingGroundSite.chunks(cleared), () -> {
                if (!cleared.equals(plot.cell(floor))) ProvingGroundSite.wipe(level, cleared, floor);
                if (ProvingGroundSite.tryPlacePlot(level, plot, floor)) state.replace(plot);
            }));
        }
        return tasks;
    }

    /** Check only one loaded, unclaimed site at a time. An occupied site schedules the next candidate for this room. */
    private static void trySite(ServerLevel level, ProvingGroundSite.State state, List<ProvingGroundSite.Task> tasks,
                                ProvingGroundSite.Entry entry, Vec3i size, BlockPos origin, int stride, int attempts) {
        int floor = origin.getY();
        var plot = new ProvingGroundSite.Plot(entry, origin, size, 0, true);
        var cell = plot.cell(floor);
        var chunks = ProvingGroundSite.chunks(cell);
        tasks.add(new ProvingGroundSite.Task(chunks, () -> {
            if (state.plot(entry.template()).isPresent()) return;
            var margin = cell.inflatedBy(8);
            boolean reserved = state.plots.stream().anyMatch(existing -> margin.intersects(existing.cell(floor)));
            // The general build queue can time out waiting for entity sections. An uninspected cell stays untouched.
            if (!reserved && chunks.stream().allMatch(chunk -> level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null
                && level.areEntitiesLoaded(chunk.toLong())) && pristine(level, cell, floor)) {
                if (ProvingGroundSite.tryPlacePlot(level, plot, floor)) state.replace(plot);
            } else if (attempts > 1) {
                trySite(level, state, tasks, entry, size, origin.south(stride), stride, attempts - 1);
            }
        }));
    }

    private static boolean pristine(ServerLevel level, BoundingBox cell, int floor) {
        if (!level.getEntities((Entity)null, AABB.of(cell), entity -> true).isEmpty()) return false;
        var at = new BlockPos.MutableBlockPos();
        for (int y = Math.max(cell.minY(), level.getMinBuildHeight() + 1); y <= Math.min(cell.maxY(), level.getMaxBuildHeight() - 1); y++) {
            var original = ProvingGroundSite.baseline(level, floor, y);
            for (int x = cell.minX(); x <= cell.maxX(); x++) for (int z = cell.minZ(); z <= cell.maxZ(); z++)
                if (level.getBlockState(at.set(x, y, z)) != original) return false;
        }
        return true;
    }

    static void adoptPriorPlots(ProvingGroundSite.State state, List<ProvingGroundSite.Entry> entries) {
        for (var entry : entries) state.plot(entry.template()).filter(p -> !p.dungeon()).ifPresent(old ->
            state.replace(new ProvingGroundSite.Plot(entry, old.origin(), old.size(), old.offset(), old.westFront())));
    }
}
