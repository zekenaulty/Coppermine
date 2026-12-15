package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Unrotated, editable copies of the actual Underworks courts on the east side of the Drafting Hall. */
final class DungeonShowcase {
    static final String GROUP = "dungeons";
    static final ResourceLocation POOL = Copperline.id("expedition/v1/underworks_courts");
    static final int X = 208;
    private static final int FIRST_Z = ProvingGroundSite.HALL_Z - 14;
    private static final int PITCH = 64;
    private DungeonShowcase() {}

    static List<ProvingGroundSite.Entry> entries(ServerLevel level) {
        var pool = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).getOrThrow(
            net.minecraft.resources.ResourceKey.create(Registries.TEMPLATE_POOL, POOL));
        return ProvingGroundSite.templatesOf(pool).stream().sorted(Comparator.comparing(ResourceLocation::toString))
            .map(id -> new ProvingGroundSite.Entry(id, GROUP, List.of(POOL), ProvingGroundSite.title(id))).toList();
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
            long rooms = state.plots().stream().filter(ProvingGroundSite.Plot::dungeon).count();
            ProvingGround.announce(level, "The dungeon wing has " + rooms + " marked editing plots.", "/copperline qa dungeons");
        }));
        return true;
    }

    static List<ProvingGroundSite.Task> installTasks(ServerLevel level, ProvingGroundSite.State state, BlockPos first, boolean rebuild) {
        int floor = first.getY();
        var entries = entries(level);
        adoptPriorPlots(state, entries);
        var occupied = new ArrayList<>(state.plots());
        var tasks = new ArrayList<ProvingGroundSite.Task>();
        for (var entry : entries) {
            var old = state.plot(entry.template()).orElse(null);
            if (old != null && !rebuild) continue;
            var template = level.getStructureManager().get(entry.template());
            if (template.isEmpty()) continue;
            var size = template.get().getSize();
            ProvingGroundSite.Plot next;
            if (old == null) {
                int z = first.getZ();
                while (true) {
                    next = new ProvingGroundSite.Plot(entry, new BlockPos(first.getX(), floor, z), size, 0, true);
                    var space = next.cell(floor).inflatedBy(8);
                    if (occupied.stream().noneMatch(p -> p.cell(floor).intersects(space))) break;
                    z += PITCH;
                }
            } else {
                next = new ProvingGroundSite.Plot(entry, old.origin(), size, old.offset(), old.westFront());
            }
            var plot = next;
            occupied.add(plot);
            var cleared = old == null ? plot.cell(floor) : BoundingBox.encapsulatingBoxes(List.of(old.cell(floor), plot.cell(floor))).orElseThrow();
            tasks.add(new ProvingGroundSite.Task(ProvingGroundSite.chunks(cleared), () -> {
                if (!cleared.equals(plot.cell(floor))) ProvingGroundSite.wipe(level, cleared, floor);
                ProvingGroundSite.placePlot(level, plot, floor);
                state.replace(plot);
            }));
        }
        return tasks;
    }

    static void adoptPriorPlots(ProvingGroundSite.State state, List<ProvingGroundSite.Entry> entries) {
        for (var entry : entries) state.plot(entry.template()).filter(p -> !p.dungeon()).ifPresent(old ->
            state.replace(new ProvingGroundSite.Plot(entry, old.origin(), old.size(), old.offset(), old.westFront())));
    }
}
