package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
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
            if (!line.nodes.stream().allMatch(node -> node.ready() ||
                    node.state().equals("pending") && node.target().faces().stream()
                        .noneMatch(face -> face.settings().insert || face.settings().extract))) continue;
            var order = new WorkshopOrder(level, lot, plan.routes(), job);
            if (plan.family() == VillageBlueprint.SAWMILL && !order.fault.isEmpty()) continue;
            if (order.change.isEmpty()) return job.key();
        }
        if (plan.stage() == 3 || plan.family() == VillageBlueprint.SAWMILL) return "";
        if (plan.family() == VillageBlueprint.WASH_HOUSE) {
            for (int depth : new int[]{1, 3}) {
                if (!(level.getBlockEntity(lot.local(1, 1, depth)) instanceof CopperlineConduitEntity pipe)) return "";
                for (var face : net.minecraft.core.Direction.values()) {
                    var port = pipe.port(ConduitDomain.ITEM, face);
                    if (port.insert || port.extract || pipe.hasAdditionalRoutes(ConduitDomain.ITEM, face)) return "";
                }
            }
            return "hand_wash";
        }
        // A hand-fed II can probe the installed Basin by selecting its recipe before arming.
        if (plan.family() == VillageBlueprint.MIX_HOUSE) {
            if (!(level.getBlockEntity(lot.local(1, 1, 2)) instanceof BasinBlockEntity basin)) return "";
            // A broken or partly configured automatic line cannot claim hand-fed credit.
            for (int depth : new int[]{1, 3}) {
                if (!(level.getBlockEntity(lot.local(1, 1, depth)) instanceof CopperlineConduitEntity pipe)) return "";
                for (var arm : java.util.List.of(lot.forward(), lot.forward().getOpposite())) {
                    var port = pipe.port(ConduitDomain.ITEM, arm);
                    if (port.insert || port.extract || pipe.hasAdditionalRoutes(ConduitDomain.ITEM, arm)) return "";
                }
            }
            var filter = basin.getFilter().getFilter();
            if (filter.isEmpty()) return "hand_mix";
            if (filter.is(Items.DIRT)) return "hand_dirt";
            return filter.is(AllItems.BRASS_INGOT.get()) ? "hand_brass" : "";
        }
        if (level.getBlockEntity(lot.local(-1, 1, 2)) instanceof BasinBlockEntity basin) {
            var filter = basin.getFilter().getFilter();
            if (filter.is(Items.NETHERRACK)) return "netherrack";
            if (filter.is(Items.COBBLED_DEEPSLATE)) return "deepslate";
        }
        return "copper_sheet";
    }

    static Item sample(String key) {
        return switch (key) {
            case "hand_wash" -> WashHouseJobs.item("washed_iron_grain");
            case "dirt", "hand_dirt" -> Items.DIRT;
            case "brass", "hand_brass" -> AllItems.BRASS_INGOT.get();
            case "deepslate" -> Items.COBBLED_DEEPSLATE;
            case "netherrack" -> Items.NETHERRACK;
            case "golden_sheet" -> AllItems.GOLDEN_SHEET.get();
            case "iron_sheet" -> AllItems.IRON_SHEET.get();
            case "brass_sheet" -> AllItems.BRASS_SHEET.get();
            case "copper_sheet", "conduit" -> AllItems.COPPER_SHEET.get();
            default -> Items.AIR;
        };
    }

    static boolean mixing(String key) { return key.equals("dirt") || key.equals("brass"); }

    private record Probe(List<ConduitObservation.Window> windows, MixingShipment mix, SawmillShipment saw, WashShipment wash) {
        ConduitObservation.Window feed() { return windows.getFirst(); }
        ConduitObservation.Window goods() { return windows.get(1); }
    }
    private static final Map<ServerLevel, Map<UUID, Probe>> ACTIVE = new WeakHashMap<>();

    static void start(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, CompoundTag ticket) {
        String key = ticket.getString(JOB);
        var selected = plan.routes().jobs().installed(level, lot, plan.stage()).stream()
            .filter(job -> job.key().equals(key)).findFirst();
        if (selected.isEmpty()) return;
        var line = new WorkshopConnections(level, lot, selected.get().targets(), Map.of(), new CompoundTag());
        if (!line.fault.isEmpty()) return;
        var active = ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>());
        active.values().removeIf(probe -> {
            var read = probe.goods().read(level);
            return read != null && read.complete();
        });
        if (active.size() >= 8) return;
        if (plan.family() == VillageBlueprint.SAWMILL) {
            var ledger = new SawmillShipment(SawmillJobs.find(plan.stage(), key));
            var windows = ledger.watch(line);
            if (!windows.isEmpty()) active.put(ticket.getUUID(WorkshopTrial.KEY), new Probe(windows, null, ledger, null));
            return;
        }
        var input = line.sinks.stream().filter(e -> selected.get().work().contains(e.conduit().relative(e.arm()))).findFirst();
        boolean washing = plan.family() == VillageBlueprint.WASH_HOUSE;
        var output = line.sinks.stream().filter(e -> washing
            ? e.conduit().relative(e.arm()).equals(lot.local(1, 1, 0))
            : !selected.get().work().contains(e.conduit().relative(e.arm()))).findFirst();
        if (input.isEmpty() || output.isEmpty()) return;
        var feed = watch(line, input.get());
        var goods = watch(line, output.get());
        if (feed != null && goods != null) {
            var mix = mixing(key) ? new MixingShipment(sample(key)) : null;
            if (mix != null) {
                feed.onAccepted(mix::feed);
                goods.onAccepted(mix::collect);
            }
            var wash = washing ? new WashShipment(WashHouseJobs.find(key)) : null;
            if (wash != null) {
                feed.onAccepted(wash::feed);
                goods.onAccepted(wash::collect);
            }
            active.put(ticket.getUUID(WorkshopTrial.KEY), new Probe(List.of(feed, goods), mix, null, wash));
        } else {
            if (feed != null) feed.close();
            if (goods != null) goods.close();
        }
    }

    private static ConduitObservation.Window watch(WorkshopConnections line, ConduitObservation.Endpoint sink) {
        return ConduitObservation.watchShipment(line.level, sink,
            line.sources.stream().filter(e -> e.channel() == sink.channel()).toList());
    }

    private static int delivered(ServerLevel level, ConduitObservation.Window window) {
        var read = window.read(level);
        return read == null ? 0 : read.sources().stream().mapToInt(ConduitObservation.Flow::accepted).sum();
    }

    static boolean sawn(ServerLevel level, UUID id, Item item, long inputs, int results) {
        var probe = ACTIVE.getOrDefault(level, Map.of()).get(id);
        return probe != null && probe.saw != null && !probe.feed().read(level).complete()
            && probe.saw.cut(item, inputs, results);
    }

    static boolean washed(ServerLevel level, UUID id, Item item, long units) {
        var probe = ACTIVE.getOrDefault(level, Map.of()).get(id);
        return probe != null && probe.wash != null && !probe.feed().read(level).complete()
            && probe.wash.produced(item, units);
    }

    static boolean mixed(ServerLevel level, UUID id, Item item) {
        var probe = ACTIVE.getOrDefault(level, Map.of()).get(id);
        return probe != null && probe.mix != null && !probe.feed().read(level).complete() && probe.mix.produced(item);
    }

    static String remaining(ServerLevel level, UUID id, String key) {
        var probe = ACTIVE.getOrDefault(level, Map.of()).get(id);
        if (probe == null) return "Shipment observation unavailable. Restart the test.";
        if (probe.wash != null) return probe.wash.remaining(probe.goods().read(level).complete());
        if (probe.saw != null) return probe.saw.remaining(probe.goods().read(level).complete());
        if (probe.mix != null) return probe.mix.remaining(probe.goods().read(level).complete());
        int need = switch (key) {
            case "deepslate" -> 3;
            case "netherrack" -> 4;
            case "conduit" -> (int) WorkshopOrder.installedPattern(level).stream()
                .filter(stack -> stack.is(AllItems.COPPER_SHEET.get())).count();
            default -> 1;
        };
        boolean charged = delivered(level, probe.feed()) >= need;
        if (charged && delivered(level, probe.goods()) > 0) return "";
        if (probe.goods().read(level).complete()) return "Shipment observation expired. Restart the test.";
        return charged ? "Waiting for the selected delivery." : "Waiting for a complete charge.";
    }

    static void stop(ServerLevel level, UUID id) {
        var active = ACTIVE.get(level);
        if (active == null) return;
        var probe = active.remove(id);
        if (probe != null) probe.windows.forEach(ConduitObservation.Window::close);
    }
}
