package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

/** A quote for the next native operation. Rebuild from the live drawing at the point of use.
 * No stored queue entry or right to spend survives the assignment. */
final class ConstructionProduction {
    private ConstructionProduction() {}

    /** The drawing must still authorize this exact cell when a partner or kiln is ready to pay. */
    @FunctionalInterface
    interface Check {
        boolean current(ServerPlayer owner, ArtisanGolemEntity builder, GolemWorkstation station);
    }

    record Request(ConstructionSupply.Site site, List<List<Item>> parts, Check check) {
        Request {
            parts = parts.stream().map(List::copyOf).toList();
        }

        boolean current(ServerPlayer player, ArtisanGolemEntity builder, GolemWorkstation ws) {
            var level = player.serverLevel();
            return site.player().equals(player.getUUID()) && site.dimension().equals(level.dimension().location())
                && builder.getLevel() == level && !builder.isRemoved() && ws.holdsWorkerLease(builder.workerId())
                && ws.workstationPos().equals(builder.locateCandidateWorkstationPos())
                && Blueprints.access(player, builder.getBlockPos(), true) && Blueprints.access(player, ws.workstationPos(), true)
                && check.current(player, builder, ws);
        }

        Quote quote(ServerPlayer player, ArtisanGolemEntity builder, GolemWorkstation ws) {
            if (builder.mobility.away() || builder.dispatchPaid() || builder.stationJob() != null
                    || builder.isPausedByRedstone() || builder.isOverStressed() || builder.workRpm() == 0
                    || !current(player, builder, ws))
                return Quote.waitFor(null, 0, "Check assignment, station access and power");
            return next(player.serverLevel(), ws, builder, IntegrationPlan.Mastery.earned(player), site, parts);
        }
    }

    record Quote(Item part, long quantity, WorkshopPlanner.Step step, AbstractMechanicalGolemEntity maker,
                 List<Ingredient> payment, WorkshopCoordinator.Job order, String status) {
        static Quote waitFor(Item part, long quantity, String status) {
            return new Quote(part, quantity, null, null, List.of(), null, status);
        }
    }

    private static String name(Item item) { return item.getDescription().getString(); }

    // The stamp alone also matches keepsakes. Compare the entire stack against the current
    // recipe result, and still require each consuming ingredient to accept that stack.
    static ItemStack quarryDust(ServerLevel level) {
        var dust = level.getRecipeManager().byKey(Copperline.id("quarry_redstone"))
            .map(r -> r.value().getResultItem(level.registryAccess())).orElse(ItemStack.EMPTY);
        var data = dust.get(DataComponents.CUSTOM_DATA);
        return dust.is(Items.REDSTONE) && !dust.has(DataComponents.CUSTOM_NAME)
            && data != null && data.copyTag().getBoolean("coppermine:quarry_redstone") ? dust : ItemStack.EMPTY;
    }

    private static boolean usable(ItemStack stack, ItemStack quarry) {
        return stack.isComponentsPatchEmpty() || ItemStack.isSameItemSameComponents(stack, quarry);
    }

    // Only this transient Builder quote can authorize a stamped debit. Ordinary plain-only
    // callers (including companions) and a copied or rebuilt list retain the plain-only rule.
    static final class Payment extends AbstractList<Ingredient> {
        private final List<Ingredient> inputs;
        private final ItemStack quarry;

        private Payment(List<Ingredient> inputs, ItemStack quarry) {
            this.inputs = List.copyOf(inputs);
            this.quarry = quarry;
        }

        @Override public Ingredient get(int index) { return inputs.get(index); }
        @Override public int size() { return inputs.size(); }
        boolean accepts(ItemStack sample) { return ItemStack.isSameItemSameComponents(sample, quarry); }
    }

    static Quote next(ServerLevel level, GolemWorkstation station, ArtisanGolemEntity builder, int knowledge,
                      ConstructionSupply.Site site, List<List<Item>> parts) {
        var drawer = station.drawer(level);
        if (drawer == null || drawer.isRemoved()) return Quote.waitFor(null, 0, "Reconnect the station drawer");
        var stock = new LinkedHashMap<Item, Long>();
        var groups = drawer.spendableGroups();
        // The drawing holds only plain installable parts. Stamped dust can pay an
        // accepting ingredient below, never stand in for a reserved plain part.
        for (var e : groups) if (e.getKey().isComponentsPatchEmpty())
            stock.merge(e.getKey().getItem(), e.getValue(), Long::sum);
        var pending = new LinkedHashMap<Item, Long>();
        for (var lease : station.activeWorkerLeases()) {
            // This snapshot is updated at payment and delivery. Do not add a loaded worker a second time.
            lease.pending().forEach((id, n) -> pending.merge(BuiltInRegistries.ITEM.get(id), n, Long::sum));
        }
        var book = drawer.coordinator();
        var crew = book.crew(station);
        var bill = ConstructionSupply.bill(site, parts, stock, pending, book.otherDrawings(level, station, crew, builder));
        if (bill.needed().isEmpty()) {
            for (var arrival : bill.incoming().entrySet())
                return Quote.waitFor(arrival.getKey(), arrival.getValue(), "Waiting for " + arrival.getValue()
                    + " paid " + name(arrival.getKey()) + " · check drawer space");
            return Quote.waitFor(null, 0, "Use the parts in the drawer");
        }
        var first = bill.needed().entrySet().iterator().next();
        var part = first.getKey();
        long count = first.getValue();
        String need = count + " more " + name(part) + " → drawer · ";
        var orders = book.orders(station);
        var active = new Orders(book, station, crew, builder, pending, orders);
        var order = active.forPart(part);
        if (!order.hold.isEmpty()) return Quote.waitFor(part, count, need + order.hold);
        boolean linked = station == drawer && WorkshopSupply.connected(level, drawer);
        if (linked) {
            var missing = java.util.Collections.nCopies(Math.toIntExact(count), Ingredient.of(part));
            var source = WorkshopSupply.find(level, drawer, missing);
            if (source != null)
                return Quote.waitFor(part, count, (source.missing() == count ? "To drawer · " : need) + source.status());
        }

        // Exclude protected stacks and finished parts owed elsewhere in this drawing from recipe search.
        var quarry = quarryDust(level);
        var view = drawer.builderInputs(s -> usable(s, quarry));
        for (var e : stock.entrySet()) {
            long held = e.getValue() - bill.spare().getOrDefault(e.getKey(), 0L);
            while (held > 0) {
                int n = (int) Math.min(held, e.getKey().getDefaultMaxStackSize());
                if (view.tryWithdrawMatching(s -> s.is(e.getKey()) && s.isComponentsPatchEmpty(), n).isEmpty())
                    return Quote.waitFor(part, count, need + "Recheck drawer stock");
                held -= n;
            }
        }

        class Crew implements WorkshopPlanner.Abilities {
            final Map<WorkshopPlanner.Producer, AbstractMechanicalGolemEntity> makers = new LinkedHashMap<>();
            final Item saw = AllBlocks.MECHANICAL_SAW.asItem();
            final boolean sawOwed = stock.containsKey(saw) && bill.spare().getOrDefault(saw, 0L) == 0L;
            String why = "";

            // Tool selection also looks in the live drawer. Removing the installation saw
            // from the ingredient view alone still lets the Artisan take it as equipment.
            List<AbstractMechanicalGolemEntity> eligible(WorkshopPlanner.Producer p) {
                if (!sawOwed) return crew;
                boolean strip = p.kind() == WorkshopPlanner.Kind.STRIP;
                if (!strip && (p.holder() == null || p.holder().value().getType() != AllRecipeTypes.CUTTING.getType()))
                    return crew;
                // The Artisan prefers a usable Omni-Tool to an unfitted saw for either operation.
                if (groups.stream().map(Map.Entry::getKey).anyMatch(s -> OmniTool.usable(s)
                        && (strip ? ArtisanGolemEntity.isTool(s) : ArtisanGolemEntity.isSaw(s)))) return crew;
                return crew.stream().filter(w -> !(w instanceof ArtisanGolemEntity a)
                    || (strip ? a.strips() : ArtisanGolemEntity.isSaw(a.fittedTool()))
                    || a.buffer().spendableGroups().stream().map(Map.Entry::getKey)
                        .anyMatch(s -> ArtisanGolemEntity.isSaw(s) || strip && OmniTool.usable(s) && ArtisanGolemEntity.isTool(s)))
                    .toList();
            }

            AbstractMechanicalGolemEntity maker(WorkshopPlanner.Producer p) {
                if (makers.containsKey(p)) return makers.get(p);
                var candidate = book.builderWorker(station, eligible(p), builder, p, knowledge);
                makers.put(p, candidate);
                return candidate;
            }

            // A refused order can still have a powered partner for an intermediate. Explain
            // just that operation, without another recipe walk or exposing the item's custom name.
            String plainInput() {
                if (order.job != null || groups.stream().allMatch(e -> usable(e.getKey(), quarry))) return "";
                for (var entry : makers.entrySet()) {
                    var p = entry.getKey();
                    if (entry.getValue() == null || p.kind() != WorkshopPlanner.Kind.PROCESS
                            || !p.fluids().isEmpty() || p.inputs().size() != 1 || p.outputs().size() != 1) continue;
                    var input = p.inputs().getFirst();
                    var output = p.outputs().getFirst().getItem();
                    if (output == part || input.test(part.getDefaultInstance()) || view.countAvailableIngredient(input) > 0)
                        continue;
                    for (var group : groups) {
                        var sample = group.getKey();
                        if (usable(sample, quarry) || !input.test(sample.getItem().getDefaultInstance())) continue;
                        var prior = active.forPart(output);
                        if (prior.job != null || !prior.hold.isEmpty()) break;
                        return "Add plain " + name(sample.getItem()) + " for " + name(output) + " · ";
                    }
                }
                return "";
            }

            public boolean preferOnHand() { return true; }
            public boolean runs(WorkshopPlanner.Producer p) { return maker(p) != null; }
            public boolean fires() { return station instanceof AdvancedRefineryEntity; }
            public int grid() { return AbstractMechanicalGolemEntity.gridAt(station); }
            public String blocker(WorkshopPlanner.Producer p) {
                var eligible = eligible(p);
                var message = book.fitness(p, station, eligible, knowledge);
                if (eligible.size() < crew.size() && (message == null || !message.isEmpty()))
                    return "Fit a separate saw · the drawer saw is for construction";
                return message == null ? "Attach a qualified worker" : message.isEmpty() ? "Check worker power and orders" : message;
            }
            public List<Ingredient> fluidNeeds(WorkshopPlanner.Producer p) {
                if (p.fluids().isEmpty()) return List.of();
                var worker = maker(p);
                // A station Mixer checks its tank and reachable fluid in dispatchProcessBlocker.
                if (worker instanceof ProcessGolemEntity) return List.of();
                if (worker instanceof ArtisanGolemEntity artisan) return artisan.constructionBuckets(station, p);
                return worker == null ? null : worker.fluidNeeds(p);
            }
            public boolean mayDispatch(WorkshopPlanner.Producer p) {
                if (order.job != null && p.outputs().stream().anyMatch(o -> o.is(part))
                        && !order.job.recipe().equals(p.id())) return false;
                if (p.kind() == WorkshopPlanner.Kind.SMELT) {
                    for (var group : view.spendableGroups()) {
                        var raw = group.getKey();
                        if (!p.inputs().getFirst().test(raw) || RequestedIngredientSmelting.washFirst(raw)) continue;
                        var job = KilnFanHeat.find(level, raw);
                        if (job != null && job.recipe().equals(p.id()) && ItemStack.matches(job.output(), p.outputs().getFirst()))
                            return true;
                    }
                    if (why.isEmpty()) why = "Check refinery firing recipe or wash the fines first";
                    return false;
                }
                if (maker(p) != null) return true;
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
            if (!why.isEmpty()) return Quote.waitFor(part, count, need + why);
            var missing = shortage(level, station, drawer, view, part, crew, knowledge, quarry, pending);
            return Quote.waitFor(part, count, available.plainInput() + need + missing);
        }
        var product = step.product().getItem();
        var row = product == part ? order : active.forPart(product);
        if (!row.hold.isEmpty()) return Quote.waitFor(part, count, need + row.hold);
        if (product != part) {
            if (linked) {
                var missing = view.missingIngredients(step.demand());
                var source = WorkshopSupply.find(level, drawer, missing);
                if (source != null) return Quote.waitFor(part, count, need + source.status());
            }
        }
        var worker = step.kind() == WorkshopPlanner.Kind.SMELT ? builder : available.maker(step.producer());
        if (row.job != null && (worker != builder || !row.job.recipe().equals(step.recipe())))
            return Quote.waitFor(part, count, need + "Check recipe for order #" + row.job.orderId());
        var inputs = new ArrayList<>(step.inputs());
        inputs.addAll(step.extra());
        var payment = bind(view, inputs, quarry);
        if (payment == null) return Quote.waitFor(part, count, need + "Recheck supplies for " + name(product));
        return new Quote(part, count, step, worker, payment, row.job, need + "Making " + name(product)
            + (row.job == null ? "" : " for order #" + row.job.orderId()));
    }

    // Bind ingredient tags to the free units in the drawing's allocation. Running the same broad
    // ingredient against the live drawer again could spend an oak plank owed to an exact cell.
    private static List<Ingredient> bind(ProjectTableEntity view, List<Ingredient> inputs, ItemStack quarry) {
        var stock = new ArrayList<>(view.spendableGroups());
        stock.sort(Comparator.comparing(e -> !e.getKey().isComponentsPatchEmpty()));
        var samples = stock.stream().map(Map.Entry::getKey).toList();
        var quantities = stock.stream().map(e -> e.getValue().intValue()).toList();
        int[] assigned = new int[inputs.size()], used = new int[stock.size()];
        Arrays.fill(assigned, -1);
        for (int i = 0; i < inputs.size(); i++)
            if (!ProjectTableEntity.augmentSupply(i, inputs, samples, quantities, assigned, used, new boolean[stock.size()]))
                return null;
        var exact = new ArrayList<Ingredient>();
        boolean stamped = false;
        for (int index : assigned) {
            var sample = samples.get(index);
            stamped |= !sample.isComponentsPatchEmpty();
            exact.add(sample.is(Items.REDSTONE) ? DataComponentIngredient.of(true, sample) : Ingredient.of(sample));
        }
        return stamped ? new Payment(exact, quarry) : List.copyOf(exact);
    }

    private record Existing(WorkshopCoordinator.Job job, String hold) {}

    /** Shared dispatch skips an assigned Artisan. Only take on the exact finite craft when nobody else can. */
    private record Orders(WorkshopCoordinator book, GolemWorkstation station, List<AbstractMechanicalGolemEntity> crew,
                          ArtisanGolemEntity builder, Map<Item, Long> pending, List<WorkshopCoordinator.OrderView> rows) {
        Existing forPart(Item item) {
            if (pending.containsKey(item)) return new Existing(null, "Waiting for paid " + name(item) + " · check drawer space");
            for (var order : rows) {
                if (!order.target().is(item) || order.keepStock() && order.stock() >= order.quantity()) continue;
                var job = book.standing(order.id());
                if (job != null && job.once() && book.valid(job) && builder.getLevel() instanceof ServerLevel level
                        && !book.canStart(station, order, crew.stream().filter(w -> w != builder).toList())) {
                    var recipe = WorkshopPlanner.producer(level, job.recipe());
                    if (recipe != null && recipe.kind() != WorkshopPlanner.Kind.SMELT
                            && book.builderWorker(station, crew, builder, recipe, job.knowledge()) == builder)
                        return new Existing(job, "");
                }
                return new Existing(null, (order.paused() ? "Resume or remove paused " : "Check existing ") + name(item)
                    + " order #" + order.id() + " · " + order.status());
            }
            return new Existing(null, "");
        }
    }

    private static String shortage(ServerLevel level, GolemWorkstation station, ProjectTableEntity drawer,
                                   ProjectTableEntity view, Item part, List<AbstractMechanicalGolemEntity> crew, int knowledge,
                                   ItemStack quarry, Map<Item, Long> pending) {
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
            boolean acceptsDust = !quarry.isEmpty() && missing.stream().anyMatch(i -> i.test(quarry));
            if (acceptsDust && pending.getOrDefault(Items.REDSTONE, 0L) >= missing.size()
                    && missing.stream().allMatch(i -> i.test(quarry))) {
                why = "Waiting for paid " + name(Items.REDSTONE) + " · check drawer space";
                continue;
            }
            boolean customized = drawer.spendableGroups().stream().map(Map.Entry::getKey)
                .anyMatch(s -> !usable(s, quarry) && missing.stream().anyMatch(i -> i.test(s)));
            why = "Supply " + GolemWorkReport.items(missing) + drawer.reserveHint(missing);
            if (acceptsDust) why += " · Quarry Redstone also works";
            if (customized) why += acceptsDust ? " · Named or modified parts stay in the drawer."
                : " · Use plain items. Named or modified parts stay in the drawer.";
        }
        return why.isEmpty() ? "Supply " + name(part) + " or check available recipes and workers" : why;
    }
}
