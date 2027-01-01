package dev.zythis.coppermine;

import static dev.zythis.coppermine.PressingHouseJobs.face;

import dev.zythis.coppermine.SawmillCut.Feed;
import dev.zythis.coppermine.SawmillCut.Stock;
import dev.zythis.coppermine.WorkshopRoutes.Face;
import dev.zythis.coppermine.WorkshopRoutes.Job;
import dev.zythis.coppermine.WorkshopRoutes.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Inlet, lift, return, finished timber, building supply and nursery each own a channel.
 * Keep both directions at the buffer distinct even when every conduit joins one network. */
final class SawmillJobs {
    private SawmillJobs() {}

    record Order(Feed feed, boolean boards, boolean building, boolean trees) {
        String key() {
            return (trees ? "tree_" : "") + feed.key + (building ? "_build" : boards ? "_boards" : "_strip");
        }

        String name() {
            return (trees ? "Tree Pot" : feed.title) + " → " + (building ? "Building boards" : boards ? "Planks" : "Stripped");
        }
    }

    private static List<Order> orders(int stage) {
        var orders = new ArrayList<Order>();
        if (stage >= 2) for (var feed : Feed.values()) {
            orders.add(new Order(feed, false, false, false));
            orders.add(new Order(feed, true, false, false));
            if (stage >= 3) orders.add(new Order(feed, true, true, false));
        }
        if (stage >= 4) {
            orders.add(new Order(Feed.LOG, false, false, true));
            orders.add(new Order(Feed.LOG, true, false, true));
            orders.add(new Order(Feed.LOG, true, true, true));
        }
        return orders;
    }

    static Order find(int stage, String key) {
        return orders(stage).stream().filter(o -> o.key().equals(key)).findFirst().orElse(null);
    }

    static List<Job> jobs(ServerLevel level, WorkshopLot lot, int stage) {
        return orders(stage).stream().map(order -> job(lot, stage, order)).toList();
    }

    static List<ItemStack> filter(Feed feed, Function<Stock, Item> cut) {
        return feed.stocks.stream().map(cut).distinct().map(ItemStack::new).toList();
    }

    private static Face surplus(Direction arm, int channel, List<ItemStack> items) {
        var pull = face(arm, channel, items, 0, List.of());
        if (!items.isEmpty()) pull.settings().extractFilter.limit = true;
        return pull;
    }

    private static Job job(WorkshopLot lot, int stage, Order order) {
        var back = lot.forward();
        var street = back.getOpposite();
        var none = List.<ItemStack>of();
        var raw = filter(order.feed, Stock::raw);
        var stripped = filter(order.feed, Stock::stripped);
        var again = order.boards ? stripped : none;
        var product = order.boards ? filter(order.feed, Stock::boards) : stripped;
        var targets = new ArrayList<Target>();
        var feed = face(street, 0, raw, 0, none);
        feed.settings().speed = 0;
        targets.add(new Target("saw.feed", lot.local(1, 1, 1), "Take " + order.feed.title, "Saw",
            List.of(feed, face(back, 0, none, 0, raw))));
        targets.add(new Target("saw.lift", lot.local(1, 2, 3), order.boards ? "Lift stripped timber" : "Park the lift",
            "Return barrel", List.of(face(Direction.DOWN, 1, again, 0, none), face(Direction.UP, 2, again, 1, again))));
        targets.add(new Target("saw.return", lot.local(1, 2, 2), order.boards ? "Return for the second cut" : "Park the return",
            "Saw", List.of(face(Direction.DOWN, 0, none, 2, again))));
        // Drain a whole roll. A one-per-second outlet throttles even a geared blade.
        var collect = face(street, 3, product, 0, none);
        targets.add(new Target("saw.collect", lot.local(1, 1, 4), "Collect " + (order.boards ? "planks" : "stripped timber"),
            "Rear barrel", List.of(collect, face(back, 0, none, 3, product))));
        if (stage >= 3) {
            var boards = order.building ? product : none;
            targets.add(new Target("saw.build", lot.local(1, 1, 6), order.building ? "Send boards above one per kind" : "Keep local stock",
                "Building drawer", List.of(surplus(street, 4, boards), face(back.getClockWise(), 0, none, 4, boards))));
        }
        if (stage >= 4) {
            var logs = order.trees ? raw : none;
            targets.add(new Target("saw.trees", lot.local(0, 1, 5), order.trees ? "Keep one log per kind" : "Keep crew stock",
                "Street feed", List.of(surplus(back, 5, logs))));
            targets.add(new Target("saw.cross", lot.local(0, 1, 4), "Carry logs across", "Outlet crossing", List.of()));
            targets.add(new Target("saw.rise", lot.local(1, 2, 4), "Lift logs past outlet", "Overhead line", List.of()));
            targets.add(new Target("saw.bridge", lot.local(1, 2, 1), "Carry logs over saw", "Street feed", List.of()));
            targets.add(new Target("saw.refill", lot.local(1, 2, 0), order.trees ? "Refill street stock" : "Pause refill",
                "Street feed", List.of(face(Direction.DOWN, 0, none, 5, logs))));
        }
        return new Job(order.key(), order.name(), targets, List.of(lot.local(1, 1, 2),
            lot.local(1, 1, 3), lot.local(1, 3, 3)));
    }
}
