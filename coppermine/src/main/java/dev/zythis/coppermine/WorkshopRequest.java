package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Quick item requests from an Advanced Refinery's workbench (#165).
 *
 * <p>A request is an ordinary finite Coordinator order. Before it is queued, {@link #explain} walks what the order
 * would take: the recipe dispatch would pick, then each ingredient against the spendable stock (reserves held back),
 * and for each shortfall the producer the attached crew could run. It reads the planner's producer index, depth
 * limit and no-loop rule, and the coordinator's own worker-fitness rules, so the preview explains the work the queue
 * will do rather than planning it a second way. Nothing is consumed, reserved or queued by a preview, and
 * {@link #submit} explains again on the server before it adds the order.
 */
final class WorkshopRequest {
    private WorkshopRequest() {}

    static final int MAX_QUANTITY = 999, MAX_ROWS = 96, BUDGET = 320, OPTIONS = 6, PRODUCERS = 6;

    /** BLOCKED marks a target this crew cannot produce at all; MISSING, an ingredient shortage the player can fill. */
    enum Status { STOCK, MAKE, MISSING, BLOCKED }
    record Row(ItemStack item, long need, long have, Status status, String note, int depth) {}
    record Plan(ItemStack target, int quantity, ResourceLocation recipe, List<Row> rows, boolean actionable, String verdict) {
        CompoundTag save(HolderLookup.Provider regs) {
            var tag = new CompoundTag();
            if (!target.isEmpty()) tag.put("Target", target.save(regs));
            tag.putInt("Quantity", quantity);
            if (recipe != null) tag.putString("Recipe", recipe.toString());
            tag.putBoolean("Actionable", actionable);
            tag.putString("Verdict", verdict);
            var list = new ListTag();
            for (var row : rows) {
                var entry = new CompoundTag();
                entry.put("Item", row.item.copyWithCount(1).save(regs));
                entry.putLong("Need", row.need);
                entry.putLong("Have", row.have);
                entry.putInt("Status", row.status.ordinal());
                entry.putString("Note", row.note);
                entry.putInt("Depth", row.depth);
                list.add(entry);
            }
            tag.put("Rows", list);
            return tag;
        }
    }
    record Result(long order, String message) {}

    /** Why this station cannot take requests now, or "" when the workbench should show the request control. */
    static String unavailable(ProjectTableEntity table) {
        if (table == null || table.isRemoved()) return "Station unavailable.";
        var plant = StationNavigationState.refinery(table);
        if (plant == null) return "Item requests need an Advanced Refinery.";
        if (!table.coordinator().enabled()) return "Fit a Workshop Coordinator to take item requests.";
        if (table.coordinator().crew(plant).isEmpty()) return "Attach or dock a golem to take item requests.";
        return "";
    }

    static Plan explain(ServerLevel level, ProjectTableEntity table, ItemStack target, int quantity, int knowledge) {
        if (target == null || target.isEmpty())
            return new Plan(ItemStack.EMPTY, Math.max(1, quantity), null, List.of(), false, "Choose an item: drag it from JEI or click with one.");
        var goal = target.getItem().getDefaultInstance();
        int count = Math.clamp(quantity, 1, MAX_QUANTITY);
        String name = goal.getHoverName().getString();
        String gate = unavailable(table);
        if (!gate.isEmpty()) return new Plan(goal, count, null, List.of(), false, gate);
        var plant = StationNavigationState.refinery(table);
        var book = table.coordinator();
        if (book.full()) return new Plan(goal, count, null, List.of(), false, book.capacityBlock());
        var crew = book.crew(plant);

        // The recipe dispatch would run: the first variant an attached worker is fit for.
        var variants = WorkshopCoordinator.variants(level, goal);
        if (variants.isEmpty()) return refused(goal, count, null, "No golem recipe makes " + name + ".");
        ResourceLocation chosen = null;
        String blocker = null;
        for (var id : variants) {
            String fit = book.fitness(level, id, plant, crew, knowledge);
            if (fit == null) continue;
            if (fit.isEmpty()) { chosen = id; break; }
            if (blocker == null) blocker = fit;
        }
        if (chosen == null) {
            var first = WorkshopCoordinator.recipe(level, variants.getFirst(), goal);
            String why = blocker != null ? blocker
                : "No attached golem can run " + (first == null ? "its recipe" : via(first.kind(), holder(level, variants.getFirst()))) + ".";
            return refused(goal, count, variants.getFirst(), name + " · " + why);
        }
        var recipe = WorkshopCoordinator.recipe(level, chosen, goal);
        long runs = Math.ceilDiv((long) count, recipe.makes());
        var walk = new Walk(level, table, plant, book, crew, knowledge);
        walk.rows.add(new Row(goal, count, table.countItem(goal.getItem()), Status.MAKE,
            via(recipe.kind(), holder(level, chosen)) + " ×" + runs, 0));
        walk.path.add(goal.getItem());
        walk.inputs(recipe.inputs(), runs, 1);
        if (recipe.producer() != null) walk.fluids(recipe.producer().fluids(), runs, 1);
        var plan = verdict(goal, count, chosen, walk, crew);
        if (!plan.actionable() || !table.portable() || table.depositDrawer(-1, goal.copyWithCount(1), true).isEmpty()) return plan;
        // A belt's crew delivers only to its supplies, one run at a time, so only what the first run uses up makes
        // room. Placed crews can also reach nearby storage, so nothing is said for them.
        var first = new Walk(level, table, plant, book, crew, knowledge);
        first.path.add(goal.getItem());
        first.inputs(recipe.inputs(), 1, 1);
        if (first.rows.stream().anyMatch(r -> r.depth == 1 && r.status == Status.STOCK && table.countItem(r.item.getItem()) <= r.need))
            return plan;
        // Steps made on the way can free a cell of their own, so those orders only may wait.
        boolean steps = first.rows.stream().anyMatch(r -> r.status == Status.MAKE);
        return new Plan(goal, count, chosen, plan.rows(), true,
            "No room in belt · " + (steps ? "may wait" : "waits") + " for space");
    }

    private static Plan refused(ItemStack goal, int count, ResourceLocation recipe, String why) {
        return new Plan(goal, count, recipe, List.of(new Row(goal, count, 0, Status.BLOCKED, why, 0)), false, why);
    }

    private static Plan verdict(ItemStack goal, int count, ResourceLocation recipe, Walk walk,
                                List<AbstractMechanicalGolemEntity> crew) {
        var rows = List.copyOf(walk.rows);
        if (walk.truncated)
            return new Plan(goal, count, recipe, rows, false, "This plan is too large to check here. Request fewer, or add the order from Production.");
        var blocked = rows.stream().filter(r -> r.status == Status.BLOCKED).findFirst();
        if (blocked.isPresent()) return new Plan(goal, count, recipe, rows, false, "Blocked: " + blocked.get().note);
        var missing = rows.stream().filter(r -> r.status == Status.MISSING).toList();
        if (!missing.isEmpty()) {
            var text = new StringBuilder("Missing: ");
            for (int i = 0; i < missing.size() && i < 3; i++) {
                var r = missing.get(i);
                if (i > 0) text.append(", ");
                text.append(r.need - r.have).append(" × ").append(r.item.getHoverName().getString());
            }
            if (missing.size() > 3) text.append(", …");
            return new Plan(goal, count, recipe, rows, false, text.toString());
        }
        boolean ready = crew.stream().anyMatch(w -> w.dispatchAvailability().equals("Ready"));
        String text = "Ready: " + count + " × " + goal.getHoverName().getString()
            + (ready ? "" : " · every worker is busy, so it waits its turn");
        return new Plan(goal, count, recipe, rows, true, text);
    }

    /** Explain again with current stock and crew, then add the finite order. A refused request changes nothing. */
    static Result submit(ServerPlayer player, ProjectTableEntity table, ItemStack target, int quantity) {
        var level = player.serverLevel();
        int knowledge = IntegrationPlan.Mastery.earned(player);
        var plan = explain(level, table, target, quantity, knowledge);
        if (!plan.actionable()) return new Result(0, plan.verdict());
        long id = table.coordinator().add(level, plan.target(), plan.recipe(), false, plan.quantity(), knowledge, true, ProductionMastery.issuer(player));
        if (id <= 0) {
            String full = table.coordinator().capacityBlock();
            return new Result(0, full.isEmpty() ? "The order book refused this request." : full);
        }
        return new Result(id, "Requested " + plan.quantity() + " × " + plan.target().getHoverName().getString() + " · order #" + id);
    }

    static RecipeHolder<?> holder(ServerLevel level, ResourceLocation id) {
        return id == null ? null : level.getRecipeManager().byKey(id).orElse(null);
    }

    static String via(WorkshopPlanner.Kind kind, RecipeHolder<?> holder) {
        return switch (kind) {
            case CRAFT -> "Craft";
            case GRID -> "Crafting grid";
            case SMELT -> "Kiln";
            case STRIP -> "Strip";
            case LAVA -> "Crucible";
            case ASSEMBLY -> "Assembly";
            case FABRICATE -> "Fabricate";
            case PROCESS -> {
                if (holder == null) yield "Process";
                var key = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
                if (key == null) yield "Process";
                var words = key.getPath().replace('_', ' ');
                yield Character.toUpperCase(words.charAt(0)) + words.substring(1);
            }
        };
    }

    /** One read-only pass over the order. Stock is allocated in a private ledger so siblings never share a unit. */
    private static final class Walk {
        final ServerLevel level;
        final ProjectTableEntity table;
        final AdvancedRefineryEntity plant;
        final WorkshopCoordinator book;
        final List<AbstractMechanicalGolemEntity> crew;
        final int knowledge;
        final List<Map.Entry<ItemStack, Long>> stock;
        long[] left;
        final List<Row> rows = new ArrayList<>();
        final Set<Item> path = new HashSet<>();
        int budget = BUDGET;
        boolean truncated;

        Walk(ServerLevel level, ProjectTableEntity table, AdvancedRefineryEntity plant, WorkshopCoordinator book,
             List<AbstractMechanicalGolemEntity> crew, int knowledge) {
            this.level = level; this.table = table; this.plant = plant; this.book = book; this.crew = crew;
            this.knowledge = knowledge;
            stock = table.spendableGroups();
            left = new long[stock.size()];
            for (int i = 0; i < left.length; i++) left[i] = stock.get(i).getValue();
        }

        /** Repeated ingredients ask once: a recipe with three iron ingots needs 3 × runs of one row. */
        void inputs(List<Ingredient> ins, long runs, int depth) {
            var merged = new ArrayList<Ingredient>();
            var counts = new ArrayList<Long>();
            for (var in : ins) {
                if (in.isEmpty()) continue;
                int i = -1;
                for (int j = 0; j < merged.size(); j++) if (merged.get(j).equals(in)) { i = j; break; }
                if (i < 0) { merged.add(in); counts.add(runs); }
                else counts.set(i, counts.get(i) + runs);
            }
            for (int i = 0; i < merged.size(); i++) need(merged.get(i), counts.get(i), depth);
        }

        void fluids(List<SizedFluidIngredient> needs, long runs, int depth) {
            for (var fluid : needs) {
                if (rows.size() >= MAX_ROWS) { truncated = true; return; }
                long want = (long) fluid.amount() * runs;
                long have = Math.min(want, plant.countAvailableFluidMilliBuckets(fluid, FluidStack.EMPTY));
                var stacks = fluid.ingredient().getStacks();
                var bucket = stacks.length == 0 ? new ItemStack(Items.BUCKET) : new ItemStack(stacks[0].getFluid().getBucket());
                if (bucket.isEmpty()) bucket = new ItemStack(Items.BUCKET);
                String name = stacks.length == 0 ? "fluid" : stacks[0].getHoverName().getString();
                rows.add(have >= want
                    ? new Row(bucket, want, have, Status.STOCK, String.format(Locale.ROOT, "%,d mB %s on hand", want, name), depth)
                    : new Row(bucket, want, have, Status.MISSING, String.format(Locale.ROOT, "Needs %,d mB %s", want, name), depth));
            }
        }

        void need(Ingredient in, long count, int depth) {
            if (rows.size() >= MAX_ROWS) { truncated = true; return; }
            ItemStack shown = ItemStack.EMPTY;
            long have = 0;
            for (int g = 0; g < stock.size() && have < count; g++) {
                var sample = stock.get(g).getKey();
                if (left[g] <= 0 || !in.test(sample)) continue;
                long take = Math.min(left[g], count - have);
                left[g] -= take;
                have += take;
                if (shown.isEmpty()) shown = sample;
            }
            if (shown.isEmpty()) shown = display(in);
            long shortfall = count - have;
            if (shortfall <= 0) { rows.add(new Row(shown, count, have, Status.STOCK, "In stock", depth)); return; }
            if (depth > WorkshopPlanner.MAX_DEPTH) {
                rows.add(new Row(shown, count, have, Status.MISSING, "Supply " + shortfall + " (too deep to plan)", depth));
                return;
            }
            // Try each maker the crew can run. Keep the first whose whole branch is covered; failing that, the first
            // that at least reaches stock; otherwise report this ingredient itself as the gap.
            String blocker = null, roleless = null;
            int mark = rows.size();
            long[] before = left.clone();
            List<Row> partial = null;
            long[] partialLeft = null;
            int options = 0;
            var seen = new HashSet<Item>();
            outer:
            for (var option : in.getItems()) {
                var item = option.getItem();
                if (!seen.add(item) || path.contains(item)) continue;
                if (++options > OPTIONS) break;
                int tried = 0;
                for (var p : ranked(item)) {
                    if (++tried > PRODUCERS) break;
                    if (budget-- <= 0) { truncated = true; break outer; }
                    if (loops(p, item)) continue;
                    String fit = support(p);
                    if (fit == null) { if (roleless == null) roleless = "No attached golem can run " + via(p.kind(), p.holder()); continue; }
                    if (!fit.isEmpty()) { if (blocker == null) blocker = option.getHoverName().getString() + " · " + fit; continue; }
                    int makes = 0;
                    for (var out : p.outputs()) if (out.is(item)) makes += out.getCount();
                    long runs = Math.ceilDiv(shortfall, Math.max(1, makes));
                    rows.add(new Row(option.copyWithCount(1), count, have, Status.MAKE, via(p.kind(), p.holder()) + " ×" + runs, depth));
                    path.add(item);
                    try {
                        inputs(p.inputs(), runs, depth + 1);
                        fluids(p.fluids(), runs, depth + 1);
                    } finally { path.remove(item); }
                    var branch = rows.subList(mark, rows.size());
                    boolean covered = branch.stream().noneMatch(r -> r.status == Status.MISSING || r.status == Status.BLOCKED);
                    if (covered && !truncated) return;
                    if (partial == null && branch.stream().anyMatch(r -> r.status == Status.STOCK)) {
                        partial = List.copyOf(branch);
                        partialLeft = left.clone();
                    }
                    branch.clear();
                    left = before.clone();
                    if (truncated) break outer;
                }
            }
            if (partial != null) {
                rows.addAll(partial);
                left = partialLeft;
                return;
            }
            // An ingredient is a shortage the player can fill, even when nobody here can make it; say why not.
            String why = blocker != null ? blocker : roleless;
            rows.add(new Row(shown, count, have, Status.MISSING,
                "Supply " + shortfall + table.reserveHint(List.of(in)) + (why == null ? "" : " · " + why), depth));
        }

        /** Makers whose inputs the stock already holds come first, then the recipe policy's preference. */
        private List<WorkshopPlanner.Producer> ranked(Item item) {
            var all = new ArrayList<>(WorkshopPlanner.producersFor(level, item));
            var sample = item.getDefaultInstance();
            all.sort(Comparator.comparingInt((WorkshopPlanner.Producer p) -> payable(p) ? 0 : 1)
                .thenComparingInt(p -> WorkshopRecipePolicy.priority(level, p.id(), sample)));
            return all;
        }

        private boolean payable(WorkshopPlanner.Producer p) {
            for (var in : p.inputs()) {
                if (in.isEmpty()) continue;
                boolean found = false;
                for (int g = 0; g < stock.size() && !found; g++) found = left[g] > 0 && in.test(stock.get(g).getKey());
                if (!found) return false;
            }
            return true;
        }

        /** The planner's rule: a maker that eats something already being made on this branch would loop. */
        private boolean loops(WorkshopPlanner.Producer p, Item making) {
            for (var in : p.inputs()) {
                if (in.test(new ItemStack(making))) return true;
                for (var item : path) if (in.test(new ItemStack(item))) return true;
            }
            return false;
        }

        /** null: nobody's role covers it; "": the crew can run it; otherwise what is missing. */
        private String support(WorkshopPlanner.Producer p) {
            if (p.kind() == WorkshopPlanner.Kind.SMELT) {
                if (plant.water.getFluidAmount() < AdvancedRefineryEntity.OPERATING || plant.lava.getFluidAmount() < AdvancedRefineryEntity.OPERATING)
                    return "Kiln needs " + AdvancedRefineryEntity.OPERATING + " mB of water and lava";
                return "";
            }
            return book.fitness(p, plant, crew, knowledge);
        }

        private static ItemStack display(Ingredient in) {
            var items = in.getItems();
            return items.length == 0 ? new ItemStack(Items.BARRIER) : items[0].copyWithCount(1);
        }
    }

    static int clampQuantity(int value) { return Math.clamp(value, 1, MAX_QUANTITY); }
}
