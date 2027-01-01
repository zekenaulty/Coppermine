package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** A short diagnostic only. Registration and upgrades never require a production run. */
final class WorkshopShipment {
    private WorkshopShipment() {}
    static final String JOB = "ProbeJob";

    static String selection(ServerLevel level, WorkshopLot lot, WorkshopPlan plan) {
        for (var job : plan.routes().jobs().installed(level, lot, plan.stage())) {
            var line = new WorkshopConnections(level, lot, job.targets(), Map.of(), new CompoundTag());
            if (!line.fault.isEmpty()) continue;
            if (line.nodes.stream().allMatch(node -> node.ready() ||
                    node.state().equals("pending") && node.target().faces().stream()
                        .noneMatch(face -> face.settings().insert || face.settings().extract))
                    && new WorkshopOrder(level, lot, plan.routes(), job).change.isEmpty()) return job.key();
        }
        if (plan.stage() == 3) return "";
        // A hand-fed II can probe the installed Basin by selecting its recipe before arming.
        if (level.getBlockEntity(lot.local(-1, 1, 2)) instanceof BasinBlockEntity basin) {
            var filter = basin.getFilter().getFilter();
            if (filter.is(Items.NETHERRACK)) return "netherrack";
            if (filter.is(Items.COBBLED_DEEPSLATE)) return "deepslate";
        }
        return "copper_sheet";
    }

    static Item sample(String key) {
        return switch (key) {
            case "deepslate" -> Items.COBBLED_DEEPSLATE;
            case "netherrack" -> Items.NETHERRACK;
            case "golden_sheet" -> AllItems.GOLDEN_SHEET.get();
            case "iron_sheet" -> AllItems.IRON_SHEET.get();
            case "brass_sheet" -> AllItems.BRASS_SHEET.get();
            case "copper_sheet", "conduit" -> AllItems.COPPER_SHEET.get();
            default -> Items.AIR;
        };
    }

    private record Probe(ConduitObservation.Window feed, ConduitObservation.Window goods) {}
    private static final Map<UUID, Probe> ACTIVE = new HashMap<>();

    static void start(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, CompoundTag ticket) {
        String key = ticket.getString(JOB);
        var selected = plan.routes().jobs().installed(level, lot, plan.stage()).stream()
            .filter(job -> job.key().equals(key)).findFirst();
        if (selected.isEmpty()) return;
        var line = new WorkshopConnections(level, lot, selected.get().targets(), Map.of(), new CompoundTag());
        if (!line.fault.isEmpty()) return;
        ACTIVE.values().removeIf(probe -> {
            var read = probe.goods.read(level);
            return read != null && read.complete();
        });
        if (ACTIVE.size() >= 8) return;
        var input = line.sinks.stream().filter(e -> selected.get().work().contains(e.conduit().relative(e.arm()))).findFirst();
        var output = line.sinks.stream().filter(e -> !selected.get().work().contains(e.conduit().relative(e.arm()))).findFirst();
        if (input.isEmpty() || output.isEmpty()) return;
        var feed = watch(line, input.get());
        var goods = watch(line, output.get());
        if (feed != null && goods != null) ACTIVE.put(ticket.getUUID(WorkshopTrial.KEY), new Probe(feed, goods));
        else {
            if (feed != null) feed.close();
            if (goods != null) goods.close();
        }
    }

    private static ConduitObservation.Window watch(WorkshopConnections line, ConduitObservation.Endpoint sink) {
        return ConduitObservation.watch(line.level, sink,
            line.sources.stream().filter(e -> e.channel() == sink.channel()).toList(), 200);
    }

    private static int delivered(ServerLevel level, ConduitObservation.Window window) {
        var read = window.read(level);
        return read == null ? 0 : read.sources().stream().mapToInt(ConduitObservation.Flow::accepted).sum();
    }

    static String remaining(ServerLevel level, UUID id, String key) {
        var probe = ACTIVE.get(id);
        if (probe == null) return "Restart the shipment probe.";
        int need = switch (key) {
            case "deepslate" -> 3;
            case "netherrack", "conduit" -> 4;
            default -> 1;
        };
        if (delivered(level, probe.feed) < need) return "Waiting for a complete charge.";
        return delivered(level, probe.goods) == 0 ? "Waiting for the selected delivery." : "";
    }

    static void stop(UUID id) {
        var probe = ACTIVE.remove(id);
        if (probe != null) {
            probe.feed.close();
            probe.goods.close();
        }
    }
}
