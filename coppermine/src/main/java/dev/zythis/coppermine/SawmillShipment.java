package dev.zythis.coppermine;

import dev.zythis.coppermine.SawmillCut.Stock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ObjIntConsumer;
import net.minecraft.world.item.Item;

/** One optional probe follows the first paid piece, even when other species overtake it.
 * No inference from a barrel balance. Only real transfers and completed cuts advance it. */
final class SawmillShipment {
    private final SawmillJobs.Order order;
    private Stock paid;
    private boolean stripped, lifted, returned, sawn;
    private int received, sent;

    SawmillShipment(SawmillJobs.Order order) {
        this.order = order;
    }

    // Each leg has its own channel. Share the normal bounded shipment windows, including
    // the first and last ones. A partial set cannot give evidence, so give those slots back.
    List<ConduitObservation.Window> watch(WorkshopConnections line) {
        var windows = new ArrayList<ConduitObservation.Window>();
        if (watch(line, windows, 0, this::feed) && watch(line, windows, 3, this::collect)
                && (!order.boards() || watch(line, windows, 1, this::lift) && watch(line, windows, 2, this::refeed))
                && (!order.building() || watch(line, windows, 4, this::supply))) return List.copyOf(windows);
        windows.forEach(ConduitObservation.Window::close);
        return List.of();
    }

    private static boolean watch(WorkshopConnections line, List<ConduitObservation.Window> windows,
                                 int channel, ObjIntConsumer<Item> listener) {
        var sink = line.sinks.stream().filter(e -> e.channel() == channel).findFirst();
        if (sink.isEmpty()) return false;
        var window = ConduitObservation.watchShipment(line.level, sink.get(),
            line.sources.stream().filter(e -> e.channel() == channel).toList());
        if (window == null) return false;
        window.onAccepted(listener);
        windows.add(window);
        return true;
    }

    void feed(Item item, int moved) {
        if (paid != null || moved <= 0) return;
        for (var stock : order.feed().stocks) if (stock.raw() == item) {
            paid = stock;
            return;
        }
    }

    void lift(Item item, int moved) {
        if (order.boards() && stripped && moved > 0 && item == paid.stripped()) lifted = true;
    }

    void refeed(Item item, int moved) {
        if (lifted && moved > 0 && item == paid.stripped()) returned = true;
    }

    // The mixin has already checked the input/result pair. Require the actual yield of this batch.
    boolean cut(Item product, long inputs, int results) {
        if (paid == null || inputs < 1) return false;
        if (product == paid.stripped() && results == inputs) {
            stripped = true;
            if (!order.boards()) sawn = true;
        }
        if (returned && product == paid.boards() && results == inputs * paid.yield()) sawn = true;
        return sawn;
    }

    void collect(Item item, int moved) {
        if (sawn && moved > 0 && item == (order.boards() ? paid.boards() : paid.stripped()))
            received = Math.min(required(), received + moved);
    }

    void supply(Item item, int moved) {
        if (order.building() && received > 0 && moved > 0 && item == paid.boards())
            sent = Math.min(received, sent + moved);
    }

    private int required() { return order.boards() ? paid.yield() : 1; }

    String remaining(boolean expired) {
        if (sawn && received == required() && (!order.building() || sent >= required() - 1)) return "";
        if (expired) return "Observation expired. Let the line clear and restart the test.";
        if (paid == null) return "Feed " + order.feed().title + " at the street barrel.";
        if (!stripped) return "Waiting for the first cut. Check the wheel and saw.";
        if (!sawn && !lifted) return "Check the lift over the Depot and room in the return barrel.";
        if (!sawn && !returned) return "Check the return from the high barrel to the saw.";
        if (!sawn) return "Waiting for the second cut.";
        if (received < required()) return "Waiting for " + (required() - received) + " more at the rear barrel.";
        return "Check the building drawer. One plank of each kind stays behind.";
    }
}
