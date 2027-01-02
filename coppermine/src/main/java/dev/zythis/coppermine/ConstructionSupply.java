package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * Read-only supply quote for one station's player assignments. The workshop chooses and gates recipes.
 * This only prices their certain, plain-item outputs against one shared snapshot. No queue or world writes.
 */
final class ConstructionSupply {
    // Use the anchored BuildingId for workshop lots and the active paper Copy elsewhere.
    record Site(UUID player, UUID identity, ResourceLocation dimension, BlockPos ground, Direction facing) {
        Site {
            ground = ground.immutable();
        }
    }

    // One list of allowed items per unmatched, single-item cell, in preference order.
    record Assignment(Site site, List<List<Item>> remaining, Map<Item, Route> routes) {
        Assignment {
            remaining = remaining.stream().map(List::copyOf).toList();
            routes = Map.copyOf(routes);
        }
    }

    /** One selected recipe per product. A nonempty blocker is the station's refusal for this issuer. */
    record Route(ResourceLocation recipe, Map<Item, Integer> inputs, int yield, int cookTicks, float work,
                 String blocker) {
        Route {
            // Keep dependency order stable across restarts, even for unordered recipe maps.
            var sorted = new TreeMap<Item, Integer>(Comparator.comparing(BuiltInRegistries.ITEM::getKey));
            sorted.putAll(inputs);
            inputs = Collections.unmodifiableMap(sorted);
            if (yield <= 0 || inputs.isEmpty() || inputs.values().stream().anyMatch(n -> n <= 0)
                    || cookTicks < 0 || !Float.isFinite(work) || work < 0)
                throw new IllegalArgumentException("Invalid construction route");
        }
    }

    /** One continuous fuel lane. Sample any uncommitted burn again on every quote. */
    record Fuel(Item item, int ticks, int burning) {
        Fuel {
            if (ticks <= 0 || burning < 0) throw new IllegalArgumentException("Invalid fuel");
        }
    }

    record Order(Site site, Item item) {}
    record Step(Order order, Route route, long runs, long fuelItems) {}
    record Shortage(Item item, long count, String reason) {}
    record Blocked(Site site, List<Item> choices, long cells, Shortage shortage) {}

    record Plan(Map<Order, Long> ready, Map<Order, Long> waiting, List<Step> forecast, List<Blocked> blocked,
                Map<Item, Long> unused, Map<Item, Long> surplus, Optional<Step> next) {}

    private record Demand(Site site, List<Item> choices) {}

    /**
     * Stock excludes other reservations and paid inputs. Pending values are guaranteed, undelivered units
     * returning to this same pool, even after cancellation. Replace unpaid intentions, never append a forecast.
     */
    static Plan quote(List<Assignment> assignments, Map<Item, Long> stock, Map<Order, Long> pending, Fuel fuel) {
        var book = new Balance();
        if (stock.values().stream().anyMatch(n -> n < 0) || pending.values().stream().anyMatch(n -> n <= 0))
            throw new IllegalArgumentException("Invalid station counts");
        book.free.putAll(stock);
        for (var entry : pending.entrySet()) book.future.merge(entry.getKey().item, entry.getValue(), Math::addExact);
        book.heat = fuel.burning;
        var routes = new HashMap<Site, Map<Item, Route>>();
        var needs = new LinkedHashMap<Demand, Long>();
        for (var assignment : assignments) {
            if (routes.putIfAbsent(assignment.site, assignment.routes) != null)
                throw new IllegalArgumentException("Duplicate construction site");
            for (var choices : assignment.remaining)
                needs.merge(new Demand(assignment.site, choices), 1L, Long::sum);
        }

        var ready = new LinkedHashMap<Order, Long>();
        var waiting = new LinkedHashMap<Order, Long>();
        var ordered = allocateStock(book, needs, ready, waiting);

        var forecast = new ArrayList<Step>();
        Optional<Step> next = Optional.empty();
        var blocked = new ArrayList<Blocked>();
        var search = new Search(fuel);
        for (var demand : ordered) {
            // Another site may just have provided enough excess from a whole batch.
            long left = allocate(demand, needs.get(demand), book.future, waiting);
            if (left == 0) continue;
            Shortage first = null;
            for (var item : demand.choices) {
                if (search.budget <= 0) {
                    first = new Shortage(item, left, "Planning limit");
                    break;
                }
                var trial = new Balance(book);
                var order = new Order(demand.site, item);
                var failure = search.make(trial, routes.get(demand.site), order, left, new HashSet<>());
                if (failure == null) {
                    book = trial;
                    if (forecast.isEmpty() && !book.firstNeedsDelivery) {
                        var step = book.steps.getFirst();
                        if (!pending.containsKey(step.order)) next = Optional.of(step);
                    }
                    forecast.addAll(book.steps);
                    waiting.merge(order, left, Long::sum);
                    first = null;
                    break;
                }
                if (first == null) first = failure;
            }
            if (demand.choices.isEmpty()) first = new Shortage(null, left, "Unsupported cell");
            if (first != null) blocked.add(new Blocked(demand.site, demand.choices, left, first));
        }

        return new Plan(Map.copyOf(ready), Map.copyOf(waiting), List.copyOf(forecast), List.copyOf(blocked),
                Map.copyOf(book.free), Map.copyOf(book.future), next);
    }

    /** Reserve finished goods across all sites before allowing a recipe to spend an ingredient. */
    private static List<Demand> allocateStock(Balance book, Map<Demand, Long> needs,
                                             Map<Order, Long> ready, Map<Order, Long> waiting) {
        var ordered = new ArrayList<>(needs.keySet());
        ordered.sort(Comparator.comparingInt(d -> d.choices.size()));
        var match = new StockMatch(book);
        for (var demand : ordered) {
            long wanted = needs.get(demand);
            needs.put(demand, wanted - match.match(demand, wanted, new HashSet<>(), 0));
        }
        match.apply(book, ready, waiting);
        return ordered;
    }

    record Bill(Map<Item, Long> needed, Map<Item, Long> spare, Map<Item, Long> incoming) {}

    // Price the remaining drawing, then let the station select an actual producer (including tag recipes).
    // Never choose a different finish to manufacture simply because its recipe is cheaper.
    static Bill bill(Site site, List<List<Item>> parts, Map<Item, Long> stock, Map<Item, Long> paid) {
        return bill(site, parts, stock, paid, List.of());
    }

    static Bill bill(Site site, List<List<Item>> parts, Map<Item, Long> stock, Map<Item, Long> paid,
                     List<Assignment> neighbors) {
        var book = new Balance();
        book.free.putAll(stock);
        book.future.putAll(paid);
        var needs = new LinkedHashMap<Demand, Long>();
        for (var options : parts) {
            if (options.isEmpty()) throw new IllegalArgumentException("No selected material");
            needs.merge(new Demand(site, options), 1L, Long::sum);
        }
        for (var lot : neighbors) {
            if (lot.site.equals(site)) continue;
            for (var options : lot.remaining) needs.merge(new Demand(lot.site, options), 1L, Long::sum);
        }
        var waiting = new LinkedHashMap<Order, Long>();
        allocateStock(book, needs, new HashMap<>(), waiting);
        var remaining = new LinkedHashMap<Item, Long>();
        needs.forEach((demand, n) -> {
            if (demand.site.equals(site) && n > 0) remaining.merge(demand.choices.getFirst(), n, Long::sum);
        });
        var incoming = new LinkedHashMap<Item, Long>();
        waiting.forEach((order, n) -> {
            if (order.site.equals(site)) incoming.merge(order.item, n, Long::sum);
        });
        return new Bill(Collections.unmodifiableMap(remaining), Map.copyOf(book.free), Collections.unmodifiableMap(incoming));
    }

    /** Move an earlier flexible allocation to a spare alternative before starting production.
     * Match groups by quantity, so even a large floor takes one transfer per edge, not one per cell. */
    private static final class StockMatch {
        final Map<Item, Map<Demand, Long>> held = new LinkedHashMap<>();
        final Balance spare;

        StockMatch(Balance stock) {
            spare = new Balance(stock);
        }

        long match(Demand demand, long wanted, Set<Item> seen, int depth) {
            long left = wanted;
            for (var pool : List.of(spare.free, spare.future)) {
                for (var item : demand.choices) {
                    if (seen.contains(item)) continue;
                    long n = take(pool, item, left);
                    if (n > 0) held.computeIfAbsent(item, i -> new LinkedHashMap<>()).merge(demand, n, Long::sum);
                    left -= n;
                    if (left == 0) return wanted;
                }
            }
            if (depth < WorkshopPlanner.MAX_DEPTH) {
                for (var item : demand.choices) {
                    var owners = held.get(item);
                    if (owners == null || !seen.add(item)) continue;
                    long moved = 0;
                    for (var entry : owners.entrySet()) {
                        if (entry.getValue() == 0 || entry.getKey().equals(demand)) continue;
                        long n = match(entry.getKey(), Math.min(left, entry.getValue()), seen, depth + 1);
                        entry.setValue(entry.getValue() - n);
                        moved += n;
                        left -= n;
                        if (left == 0) break;
                    }
                    if (moved > 0) owners.merge(demand, moved, Long::sum);
                    if (left == 0) break;
                }
            }
            return wanted - left;
        }

        void apply(Balance book, Map<Order, Long> ready, Map<Order, Long> waiting) {
            held.forEach((item, owners) -> owners.forEach((demand, count) -> {
                var order = new Order(demand.site, item);
                long now = take(book.free, item, count);
                if (now > 0) ready.merge(order, now, Long::sum);
                if (now < count) waiting.merge(order, take(book.future, item, count - now), Long::sum);
            }));
        }
    }

    private static long allocate(Demand demand, long left, Map<Item, Long> pool, Map<Order, Long> into) {
        for (var item : demand.choices) {
            if (left == 0) break;
            long used = take(pool, item, left);
            if (used > 0) into.merge(new Order(demand.site, item), used, Long::sum);
            left -= used;
        }
        return left;
    }

    private static long take(Map<Item, Long> pool, Item item, long count) {
        long available = pool.getOrDefault(item, 0L);
        long used = Math.min(available, count);
        if (used == available) pool.remove(item);
        else pool.put(item, available - used);
        return used;
    }

    /** Discard a failed trial as a unit, including partial inputs, fuel and intermediate outputs. */
    private static final class Balance {
        final Map<Item, Long> free = new HashMap<>(), future = new HashMap<>();
        final List<Step> steps = new ArrayList<>();
        long heat;
        boolean firstNeedsDelivery;

        Balance() {}
        Balance(Balance previous) {
            free.putAll(previous.free);
            future.putAll(previous.future);
            heat = previous.heat;
        }
    }

    private static final class Search {
        final Fuel fuel;
        int budget = WorkshopPlanner.BUDGET;

        Search(Fuel fuel) {
            this.fuel = fuel;
        }

        Shortage make(Balance book, Map<Item, Route> routes, Order order, long count, Set<Item> path) {
            var item = order.item;
            if (!path.add(item)) return new Shortage(item, count, "Cyclic route");
            if (path.size() > WorkshopPlanner.MAX_DEPTH || --budget < 0)
                return new Shortage(item, count, "Planning limit");
            var route = routes.get(item);
            if (route == null) return new Shortage(item, count, "Supply item or enable route");
            if (!route.blocker.isEmpty()) return new Shortage(item, count, route.blocker);

            long runs = Math.ceilDiv(count, route.yield);
            boolean needsDelivery = false;
            try {
                for (var input : route.inputs.entrySet()) {
                    var part = input.getKey();
                    long need = Math.multiplyExact(runs, input.getValue());
                    need -= take(book.free, part, need);
                    long incoming = take(book.future, part, need);
                    if (incoming > 0) needsDelivery = true;
                    need -= incoming;
                    if (need > 0) {
                        var failure = make(book, routes, new Order(order.site, part), need, path);
                        if (failure != null) return failure;
                    }
                }
                long ticks = Math.multiplyExact(runs, route.cookTicks);
                long charges = Math.ceilDiv(Math.max(0, ticks - book.heat), fuel.ticks);
                long missing = charges - take(book.free, fuel.item, charges);
                if (missing > 0) return new Shortage(fuel.item, missing, "Missing fuel");
                book.heat = Math.addExact(book.heat - ticks, Math.multiplyExact(charges, fuel.ticks));
                long spare = Math.multiplyExact(runs, route.yield) - count;
                if (spare > 0) book.future.merge(item, spare, Math::addExact);
                if (book.steps.isEmpty()) book.firstNeedsDelivery = needsDelivery;
                book.steps.add(new Step(order, route, runs, charges));
                path.remove(item);
                return null;
            } catch (ArithmeticException overflow) {
                return new Shortage(item, count, "Quantity limit");
            }
        }
    }
}
