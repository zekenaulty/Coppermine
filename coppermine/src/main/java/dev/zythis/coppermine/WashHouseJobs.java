package dev.zythis.coppermine;

import static dev.zythis.coppermine.PressingHouseJobs.face;

import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WorkshopRoutes.Job;
import dev.zythis.coppermine.WorkshopRoutes.Target;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One grade per wash. The mixed cut leaves six of nine output samples for the complete side roll. */
final class WashHouseJobs {
    private WashHouseJobs() {}

    static final WorkshopRoutes.Source SOURCE = new WorkshopRoutes.Source((level, lot, stage) ->
        orders().stream()
            .filter(order -> !order.rewash() || stage == 5 && WashTower.upright(level, lot, false))
            .map(order -> front(level, lot, stage, order)).toList());

    record Order(String key, String name, List<ItemStack> feed, List<ItemStack> goods, List<ItemStack> sides) {
        boolean rewash() { return key.equals("wash_recovery"); }
        boolean dough() { return key.equals("wash_dough"); }
        boolean piles() { return key.endsWith("_piles"); }
        boolean mixed() { return key.startsWith("mixed_"); }

        List<ItemStack> discharge() {
            var all = new ArrayList<>(goods);
            all.addAll(sides);
            return all;
        }
    }

    private static List<Order> orders() {
        return List.of(metals(false, false), metals(true, false), metals(false, true), metals(true, true),
            new Order("wash_recovery", "Rewash caught Tin and Gold Fines",
                PressingHouseJobs.samples(item("tin_fines"), item("gold_fines")),
                PressingHouseJobs.samples(item("washed_tin_grain"), item("washed_gold_grain")), List.of()),
            new Order("wash_dough", "Dough from Wheat Flour", List.of(AllItems.WHEAT_FLOUR.asStack()),
                List.of(AllItems.DOUGH.asStack()), List.of()));
    }

    static Order find(String key) {
        return orders().stream().filter(order -> order.key.equals(key)).findFirst().orElse(null);
    }

    static Item item(String path) {
        return BuiltInRegistries.ITEM.getOptional(Copperline.id(path)).orElseThrow();
    }

    private static Order metals(boolean piles, boolean mixed) {
        var feed = new ArrayList<ItemStack>();
        var goods = new ArrayList<ItemStack>();
        var sides = new ArrayList<ItemStack>();
        var suffix = piles ? "_pile" : "";
        // A mixed wash produces tin and gold fines. Never treat those as a second raw feed on this pass.
        for (var metal : mixed ? List.of("iron", "copper", "zinc") : List.of("iron", "copper", "zinc", "tin", "gold")) {
            feed.add(new ItemStack(item(metal + "_fines" + suffix)));
            goods.add(new ItemStack(item("washed_" + metal + "_grain" + suffix)));
        }
        sides.add(new ItemStack(Items.GUNPOWDER));
        if (mixed) {
            feed.add(new ItemStack(Items.GRAVEL));
            feed.add(new ItemStack(Items.SAND));
            for (var side : List.of(Items.FLINT, Items.IRON_NUGGET, item("tin_fines"), Items.CLAY_BALL, item("gold_fines")))
                sides.add(new ItemStack(side));
        }
        return new Order((mixed ? "mixed_" : "wash_") + (piles ? "piles" : "fines"),
            (piles ? "Washed piles" : "Washed grains") + (mixed ? " + gravel and sand" : " · five metals"),
            feed, goods, sides);
    }

    private static Job front(net.minecraft.server.level.ServerLevel level, WorkshopLot lot, int stage, Order order) {
        var back = lot.forward();
        var street = back.getOpposite();
        var side = back.getCounterClockWise();
        var none = List.<ItemStack>of();
        var targets = new ArrayList<Target>();
        if (stage >= 4) WashTower.targets(level, lot, stage, order, targets);
        var sides = order.sides;
        if (stage >= 3) targets.add(new Target("wash.relief", lot.local(1, 2, 1),
            sides.isEmpty() ? "Park the relief outlet" : "Collect side products", "Upper relief barrel",
            List.of(face(side, 0, none, 3, sides))));
        targets.add(new Target("wash.split", lot.local(1, 1, 1), "Separate " + order.name, "Street and side barrels",
            List.of(face(back, 3, order.discharge(), 0, none), face(street, 0, none, 3, order.goods),
                face(side, 0, none, 3, sides))));
        targets.add(new Target("wash.feed", lot.local(1, 1, 3), "Take from rear barrel", "Wet Depot",
            List.of(face(back, 2, order.feed, 0, none), face(street, 0, none, 2, order.feed))));
        var work = new ArrayList<net.minecraft.core.BlockPos>();
        work.add(lot.local(1, 1, 2));
        if (stage >= 4) work.add(lot.local(1, 5, 6));
        if (stage == 5) work.add(lot.local(1, 3, 6));
        return new Job(order.key, order.name, targets, work);
    }
}
