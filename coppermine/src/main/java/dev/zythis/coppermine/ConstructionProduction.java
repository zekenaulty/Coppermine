package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** A quote for the next native operation. Rebuild from the live drawing at the point of use.
 * No stored queue entry or right to spend survives the assignment. */
final class ConstructionProduction {
    private ConstructionProduction() {}

    record Quote(Item part, long quantity, WorkshopPlanner.Step step, AbstractMechanicalGolemEntity maker,
                 List<Ingredient> payment, String status) {
        static Quote waitFor(Item part, long quantity, String status) {
            return new Quote(part, quantity, null, null, List.of(), status);
        }
    }

    private static String name(Item item) { return item.getDescription().getString(); }

    static Quote next(ServerLevel level, GolemWorkstation station, ArtisanGolemEntity builder, int knowledge,
                      ConstructionSupply.Site site, List<List<Item>> parts) {
        var drawer = station.drawer(level);
        if (drawer == null || drawer.isRemoved()) return Quote.waitFor(null, 0, "Reconnect the station drawer");
        var stock = new LinkedHashMap<Item, Long>();
        for (var e : drawer.spendableGroups()) if (e.getKey().isComponentsPatchEmpty())
            stock.merge(e.getKey().getItem(), e.getValue(), Long::sum);
        var pending = new LinkedHashMap<Item, Long>();
        for (var lease : station.activeWorkerLeases()) {
            // This snapshot is updated at payment and delivery. Do not add a loaded worker a second time.
            lease.pending().forEach((id, n) -> pending.merge(BuiltInRegistries.ITEM.get(id), n, Long::sum));
        }
        var bill = ConstructionSupply.bill(site, parts, stock, pending);
        if (bill.needed().isEmpty()) {
            for (var options : parts) for (var i : options) if (pending.containsKey(i))
                return Quote.waitFor(i, pending.get(i), "Waiting for paid " + name(i) + " at the drawer");
            return Quote.waitFor(null, 0, "Use the parts in the drawer");
        }
        var first = bill.needed().entrySet().iterator().next();
        var part = first.getKey();
        long count = first.getValue();
        String need = count + " × " + name(part) + " → drawer · ";
        var book = drawer.coordinator();
        var crew = book.crew(station);
        var orders = book.orders(station);
        String hold = waiting(part, pending, orders, drawer, station, level);
        if (!hold.isEmpty()) return Quote.waitFor(part, count, need + hold);

        // Exclude protected stacks and finished parts owed elsewhere in this drawing from recipe search.
        var view = ProjectTableEntity.companionInputs(
            new ProjectTableEntity(drawer.getBlockPos(), drawer.getBlockState()), drawer);
        for (var e : stock.entrySet()) {
            long held = e.getValue() - bill.spare().getOrDefault(e.getKey(), 0L);
            while (held > 0) {
                int n = (int) Math.min(held, e.getKey().getDefaultMaxStackSize());
                if (view.tryWithdrawMatching(s -> s.is(e.getKey()), n).isEmpty())
                    return Quote.waitFor(part, count, need + "Recheck drawer stock");
                held -= n;
            }
        }

        class Crew implements WorkshopPlanner.Abilities {
            final Map<WorkshopPlanner.Producer, AbstractMechanicalGolemEntity> makers = new LinkedHashMap<>();
            String why = "";
            AbstractMechanicalGolemEntity maker(WorkshopPlanner.Producer p) {
                if (makers.containsKey(p)) return makers.get(p);
                var candidate = book.builderWorker(station, crew, builder, p, knowledge);
                makers.put(p, candidate);
                return candidate;
            }
            public boolean runs(WorkshopPlanner.Producer p) { return maker(p) != null; }
            public boolean fires() { return station instanceof AdvancedRefineryEntity; }
            public int grid() { return AbstractMechanicalGolemEntity.gridAt(station); }
            public String blocker(WorkshopPlanner.Producer p) {
                var message = book.fitness(p, station, crew, knowledge);
                return message == null ? "Attach a qualified worker" : message.isEmpty() ? "Check worker power and orders" : message;
            }
            public List<Ingredient> fluidNeeds(WorkshopPlanner.Producer p) {
                if (p.fluids().isEmpty()) return List.of();
                var worker = maker(p);
                return worker == null ? null : worker.fluidNeeds(p);
            }
            public boolean mayDispatch(WorkshopPlanner.Producer p) {
                if (p.kind() == WorkshopPlanner.Kind.SMELT || maker(p) != null) return true;
                if (why.isEmpty()) why = blocker(p);
                return false;
            }
            public String fabricationBlocker(WorkshopPlanner.Producer p) {
                return GolemFabrication.run(level, (IntegrationPlan) p.holder().value(), knowledge, List.of(view), true, true).blocker();
            }
        }
        var available = new Crew();
        // One payable leaf, then reprice. Recipe yield can cover the next cell or the next lot.
        var demand = List.of(Ingredient.of(part));
        var result = WorkshopPlanner.planWithBlocker(level, WorkshopPlanner.tableStock(view), demand, available);
        var step = result.step();
        if (step == null) {
            String why = result.blocker().isEmpty() ? available.why : result.blocker();
            if (why.isEmpty()) why = shortage(level, station, drawer, view, part, crew, knowledge);
            return Quote.waitFor(part, count, need + why);
        }
        var product = step.product().getItem();
        if (product != part) {
            hold = waiting(product, pending, orders, drawer, station, level);
            if (!hold.isEmpty()) return Quote.waitFor(part, count, need + hold);
        }
        var worker = step.kind() == WorkshopPlanner.Kind.SMELT ? builder : available.maker(step.producer());
        var payment = bind(view, step.inputs());
        if (payment == null) return Quote.waitFor(part, count, need + "Recheck supplies for " + name(product));
        return new Quote(part, count, step, worker, payment, need + "Make " + name(product));
    }

    // Bind ingredient tags to the free units in the drawing's allocation. Running the same broad
    // ingredient against the live drawer again could spend an oak plank owed to an exact cell.
    private static List<Ingredient> bind(ProjectTableEntity view, List<Ingredient> inputs) {
        var stock = view.spendableGroups();
        var samples = stock.stream().map(Map.Entry::getKey).toList();
        var quantities = stock.stream().map(e -> e.getValue().intValue()).toList();
        int[] assigned = new int[inputs.size()], used = new int[stock.size()];
        Arrays.fill(assigned, -1);
        for (int i = 0; i < inputs.size(); i++)
            if (!ProjectTableEntity.augmentSupply(i, inputs, samples, quantities, assigned, used, new boolean[stock.size()]))
                return null;
        var exact = new ArrayList<Ingredient>();
        for (int index : assigned) exact.add(Ingredient.of(samples.get(index)));
        return List.copyOf(exact);
    }

    private static String waiting(Item item, Map<Item, Long> pending, List<WorkshopCoordinator.OrderView> orders,
                                  ProjectTableEntity drawer, GolemWorkstation station, ServerLevel level) {
        if (pending.containsKey(item)) return "Waiting for paid " + name(item) + " · check drawer space";
        for (var order : orders) {
            if (!order.target().is(item) || order.keepStock() && order.stock() >= order.quantity()) continue;
            return (order.paused() ? "Resume or remove paused " : "Check existing ") + name(item)
                + " order #" + order.id() + " · " + order.status();
        }
        if (station == drawer && WorkshopSupply.connected(level, drawer)) {
            var source = WorkshopSupply.find(level, drawer, List.of(Ingredient.of(item)));
            if (source != null) return source.status();
        }
        return "";
    }

    private static String shortage(ServerLevel level, GolemWorkstation station, ProjectTableEntity drawer,
                                   ProjectTableEntity view, Item part, List<AbstractMechanicalGolemEntity> crew, int knowledge) {
        String why = "";
        int best = Integer.MAX_VALUE;
        for (var p : WorkshopPlanner.producersFor(level, part)) {
            String reason = drawer.coordinator().fitness(p, station, crew, knowledge);
            if (reason == null || !reason.isEmpty()) {
                if (why.isEmpty() && reason != null) why = reason;
                continue;
            }
            var missing = view.missingIngredients(p.inputs());
            if (missing.isEmpty()) {
                if (!view.transformSupply(p.inputs(), p.outputs(), true)) return "Make room in the drawer";
                continue;
            }
            if (missing.size() >= best) continue;
            best = missing.size();
            why = "Supply " + GolemWorkReport.items(missing) + drawer.reserveHint(missing);
        }
        return why.isEmpty() ? "Supply " + name(part) + " or check available recipes and workers" : why;
    }
}
