package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Builds a whole authorized workshop, machinery included. The server's own drawing fixes every part, position and
 * direction. Nothing here reads a block from another site or accepts a part the drawing does not name.
 * {@link ConstructionJob} has already checked the owner, assignment, site, station and boundaries.
 */
final class WorkshopBuilder {
    private WorkshopBuilder() {}

    /** Every drawing that reserves its own lot. Homes, gardens and surveys keep the older shell limits. */
    static boolean covers(VillageBlueprint family) { return family.reservesLot(); }

    /** One authorized drawing on its lot. An upgrade keeps the work already standing there. */
    record Site(CompoundTag plot, CompoundTag ticket, WorkshopLot lot, VillageBlueprint family, WorkshopPlan upgrade,
                List<ConstructionPlan.Cell> cells, WorkshopDriveChoices drives) {
        boolean done(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell) {
            return upgrade == null ? cell.matches(level, pos)
                : cell.fitsWorkshop(level, pos, family == VillageBlueprint.MILL_HOUSE);
        }

        // A protection callback can cancel the order or choose Keep while the old ticket
        // object still carries both ids. Check the live ledger and this socket again.
        boolean ordered(ServerPlayer player, ConstructionJob job, ArtisanGolemEntity worker, WorkshopDriveChoices.Fit fit) {
            if (!job.equals(worker.buildOrder()) || job.plot(player) != plot || !job.current(plot)
                    || ConstructionJob.ticket(plot) != ticket) return false;
            if (upgrade != null) {
                var plan = WorkshopPlan.read(ticket);
                return plan != null && plan.drives().fits().contains(fit);
            }
            var print = WorkshopPrint.read(ticket);
            return print != null && print.drives().fits().contains(fit);
        }

        // Only a quoted prior hub and the original starter crank may be removed.
        boolean swap(ServerLevel level, BlockPos pos) {
            var fit = drives.at(lot, pos);
            if (fit != null) return fit.swap(level, lot);
            return upgrade != null && upgrade.stage() == 2
                && WaterMillPlan.starterCrank(lot, pos, level.getBlockState(pos), family.name());
        }
    }

    static Site site(ServerPlayer player, CompoundTag plot) {
        var ticket = ConstructionJob.ticket(plot);
        var family = WorkshopLot.family(ticket);
        if (family == null || !covers(family)) return null;
        var lot = WorkshopLot.of(family, Blueprints.ground(plot), Blueprints.facing(plot), WorkshopLot.floorMill(ticket));
        if (ticket != plot) {
            var print = WorkshopPrint.read(ticket);
            return new Site(plot, ticket, lot, family, null, Blueprints.cells(player, plot),
                print == null ? WorkshopDriveChoices.NONE : print.drives());
        }
        var upgrade = WorkshopPlan.read(ticket);
        return upgrade == null ? null : new Site(plot, ticket, lot, family, upgrade, upgrade.oriented(lot), upgrade.drives());
    }

    /** A guide alone proves nothing. Check the registered workshop it names before every placement. */
    static String upgradeIssue(ServerPlayer player, CompoundTag ticket) {
        var id = CompletedBuilding.idOf(ticket);
        var building = id == null ? null : CompletedBuilding.find(player.serverLevel(), id);
        if (building == null || building.lot() == null || !building.owns(player)
                || !MillUpgrade.matchesLot(building.data(), building.lot())
                || !MillUpgrade.matchesGuide(building.lot(), building.family(), building.data(), ticket))
            return "open this upgrade again from your workshop";
        return covers(building.family()) ? "" : "this workshop's upgrade still needs building by hand";
    }

    // ---- What each position needs ----

    private static Item drawn(ConstructionPlan.Cell cell) {
        if (source(cell)) return Items.WATER_BUCKET;
        return placedItem(cell.sample());
    }

    /** The horizontal shaft axis needs Create's separate vertical item, even on a rotated private print. */
    static Item placedItem(BlockState state) {
        if (AllBlocks.GEARBOX.has(state) && state.getValue(BlockStateProperties.AXIS).isHorizontal())
            return AllItems.VERTICAL_GEARBOX.get();
        return state.getBlock().asItem();
    }

    // A private copy of a design keeps the water but not the learned drawing's symbols.
    private static boolean source(ConstructionPlan.Cell cell) { return cell.sample().is(Blocks.WATER) && !running(cell); }

    private static boolean running(ConstructionPlan.Cell cell) {
        return cell.sample().is(Blocks.WATER) && !cell.sample().getFluidState().isSource();
    }

    /** A waterlogged decoration is set dry, then filled from a bucket like any other source. */
    private static boolean pours(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell) {
        if (cell.cover() != null || !wet(cell.sample())) return false;
        var state = level.getBlockState(pos);
        return state.is(cell.sample().getBlock()) && !wet(state)
            && VillageSchematics.matches(state.setValue(BlockStateProperties.WATERLOGGED, true), cell.sample(), cell.properties());
    }

    private static boolean wet(BlockState state) { return state.getOptionalValue(BlockStateProperties.WATERLOGGED).orElse(false); }

    /** Water boils away in an ultrawarm world. Dry starters can still go up there. */
    static boolean tooHot(ServerLevel level, List<ConstructionPlan.Cell> cells) {
        return level.dimensionType().ultraWarm() && cells.stream().anyMatch(c -> c.sample().is(Blocks.WATER) || wet(c.sample()));
    }

    /** The lower half of a door or tall plant pays for both and sets both. */
    private static boolean upper(ConstructionPlan.Cell cell) {
        return cell.sample().getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null) == DoubleBlockHalf.UPPER;
    }

    /** A double slab takes two items and a cluster of candles one each, as the printed bill counts them. */
    private static int units(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell, Item item) {
        return cell.needsCover(level, pos) || source(cell) || pours(level, pos, cell) ? 1 : WorkshopDesign.units(shape(cell, item));
    }

    /** The exact part first. Another finish needs the owner's choice or a position drawn as open to any. */
    static List<Item> options(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell, ConstructionJob job,
                                      Set<Item> stock) {
        if (cell.needsCover(level, pos)) return List.of(cell.cover().getBlock().asItem());
        if (pours(level, pos, cell)) return List.of(Items.WATER_BUCKET);
        var exact = drawn(cell);
        if (job.finish() != null && (finish(cell, job.finish()) || floor(cell, job))) return List.of(job.finish());
        if (undecided(cell, job, stock)) return List.of();
        if (job.masonry() && (cell.symbol() == 'F' || cell.symbol() == 'Z') && ConstructionJob.safe(exact))
            return List.of(Items.STONE_BRICKS);
        if (cell.symbol() == 0 || source(cell) || cell.symbol() == 'b') return List.of(exact);
        var result = new ArrayList<Item>();
        if (!ConstructionJob.safe(exact) || job.allowed(cell, exact)) result.add(exact);
        // A drawn heater is never quietly left out for a floor block.
        if (ConstructionJob.safe(exact)) for (var item : stock) if (!item.equals(exact) && job.allowed(cell, item)) result.add(item);
        return result;
    }

    /** A listed finish or an upgraded barrel the owner picked. Drives keep their own validated choice. */
    private static boolean finish(ConstructionPlan.Cell cell, Item choice) {
        return choice instanceof BlockItem item && cell.drive() == null
            && !(cell.sample().getBlock() instanceof CompactWaterMillBlock)
            && (cell.alternatives().contains(item.getBlock()) || cell.symbol() == 'Q' && AllBlocks.BASIN.has(item.getBlock().defaultBlockState()));
    }

    /** Sheets or compacting is the owner's call. With a Basin on hand, ask instead of assuming the Depot. */
    static boolean undecided(ConstructionPlan.Cell cell, ConstructionJob job, Set<Item> stock) {
        return cell.symbol() == 'Q' && !drawn(cell).equals(job.finish()) && stock.contains(AllBlocks.BASIN.asItem());
    }

    /** A cold shop can have a chosen floor block where the drawing shows a heater. */
    private static boolean floor(ConstructionPlan.Cell cell, ConstructionJob job) {
        return cell.symbol() == 'Z' && !ConstructionJob.safe(drawn(cell)) && job.allowed(cell, job.finish());
    }

    static boolean offers(Site site, Item choice) {
        return site.cells.stream().anyMatch(c -> finish(c, choice) || c.symbol() == 'Q' && drawn(c).equals(choice)
            || c.symbol() == 'Z' && !ConstructionJob.safe(drawn(c)) && ConstructionJob.safe(choice));
    }

    /** Plain spendable parts, how many of each the drawing names, and how many go where nothing else in stock fits. */
    private record Stock(Map<Item, Long> have, Map<Item, Long> owed, Map<Item, Long> strict) {
        // A flexible position may use spare stock, never a part drawn for somewhere else. It leaves its own
        // drawn part for a stricter position when another accepted finish is on hand.
        Item choose(List<Item> options, ToIntFunction<Item> units) {
            if (options.isEmpty()) return null;
            var exact = options.getFirst();
            long held = have.getOrDefault(exact, 0L);
            int need = units.applyAsInt(exact);
            if (held - (options.size() == 1 ? 0 : strict.getOrDefault(exact, 0L)) >= need) return exact;
            for (var item : options.subList(1, options.size()))
                if (have.getOrDefault(item, 0L) - owed.getOrDefault(item, 0L) >= units.applyAsInt(item)) return item;
            return held >= need ? exact : null;
        }
    }

    private static BlockState state(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell, Item item) {
        if (source(cell)) return cell.sample();
        if (pours(level, pos, cell)) return level.getBlockState(pos).setValue(BlockStateProperties.WATERLOGGED, true);
        var state = shape(cell, item);
        if (wet(state)) state = state.setValue(BlockStateProperties.WATERLOGGED, false);
        // A lone lower half would pop off. Its upper half follows in the same placement.
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) ? state : Block.updateFromNeighbourShapes(state, level, pos);
    }

    private static BlockState shape(ConstructionPlan.Cell cell, Item item) {
        var state = cell.sample();
        if (!item.equals(drawn(cell))) {
            state = ((BlockItem) item).getBlock().defaultBlockState();
            for (var property : cell.sample().getProperties()) state = copy(cell.sample(), state, property);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.hasProperty(property) ? to.setValue(property, from.getValue(property)) : to;
    }

    /** Whether running water stops here, as vanilla decides it. A Depot or fan holds water without a full face. */
    private static boolean dams(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlockContainer box
            ? !box.canPlaceLiquid(null, level, pos, state, net.minecraft.world.level.material.Fluids.FLOWING_WATER)
            : state.blocksMotion();
    }

    /** Never pour a source that can escape. Each race cell needs a floor and banks first. */
    private static boolean contained(ServerLevel level, BlockPos pos, Set<BlockPos> race) {
        var seen = new HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>(List.of(pos));
        while (!queue.isEmpty()) {
            var at = queue.remove();
            if (!seen.add(at)) continue;
            for (var side : Direction.values()) {
                if (side == Direction.UP) continue;
                var next = at.relative(side);
                if (race.contains(next)) queue.add(next);
                else if (!level.hasChunkAt(next) || !dams(level, next)) return false;
            }
        }
        return true;
    }

    /** What the drawer still lacks for the rest of the drawing, after counting stock it may spend. */
    static List<String> shortages(ServerPlayer player, Site site, ConstructionJob job, ProjectTableEntity table) {
        var level = player.serverLevel();
        var stock = new LinkedHashMap<Item, Long>();
        for (var group : table.spendableGroups())
            if (group.getKey().isComponentsPatchEmpty()) stock.merge(group.getKey().getItem(), group.getValue(), Long::sum);
        var need = new LinkedHashMap<Item, Integer>();
        var parts = parts(level, site, job, site.cells, stock.keySet());
        parts.sort(Comparator.comparingInt(List::size));
        for (var options : parts) {
            var use = options.stream().filter(i -> stock.getOrDefault(i, 0L) > 0).findFirst();
            if (use.isPresent()) stock.merge(use.get(), -1L, Long::sum);
            else need.merge(options.getFirst(), 1, Integer::sum);
        }
        return need.entrySet().stream().map(e -> e.getValue() + " × " + new ItemStack(e.getKey()).getHoverName().getString()).toList();
    }

    /** One entry per payment unit. A missing conduit or dry ornament can still owe a second, different part. */
    static List<List<Item>> parts(ServerLevel level, Site site, ConstructionJob job, List<ConstructionPlan.Cell> cells,
                                  Set<Item> stock) {
        var parts = new ArrayList<List<Item>>();
        for (var cell : cells) {
            var pos = site.lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos) || cell.clearance() || running(cell) || upper(cell)
                    || cell.symbol() == CrushingHouse.GAP || site.done(level, pos, cell)
                    || !site.drives.creditIssue(site.lot, pos).isEmpty()) continue;
            var choices = options(level, pos, cell, job, stock);
            if (choices.isEmpty()) continue; // The player still owes a Depot/Basin choice.
            for (int n = units(level, pos, cell, choices.getFirst()); n > 0; n--) parts.add(choices);
            if (cell.cover() == null && wet(cell.sample()) && !pours(level, pos, cell))
                parts.add(List.of(Items.WATER_BUCKET));
            if (cell.cover() != null && !cell.cover().isAir() && !cell.needsCover(level, pos))
                parts.add(List.of(cell.cover().getBlock().asItem()));
        }
        return parts;
    }

    /** A delayed charge must pass the same obstruction and loaded-site checks as a placement. */
    static final class Survey {
        final List<ConstructionPlan.Cell> missing = new ArrayList<>();
        final Set<BlockPos> race = new HashSet<>();
        boolean flowing;
        WorkshopDriveChoices.Fit adjustment;

        String read(ServerPlayer player, Site site) {
            var level = player.serverLevel();
            var ground = site.lot.ground();
            if (site.cells.isEmpty()) return "Construction · check the plan at the site";
            if (tooHot(level, site.cells)) return "Construction · " + VillageBlueprint.WATER_WARNING;
            for (var cell : site.cells) {
                var pos = ground.offset(cell.offset());
                if (!level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1)) || !Blueprints.access(player, pos, true))
                    return "Construction · load and check access at " + pos.toShortString();
                if (source(cell) || running(cell)) race.add(pos);
                boolean present = site.done(level, pos, cell);
                var fit = site.drives.at(site.lot, pos);
                if (present) {
                    if (fit != null && !fit.correct(level, site.lot)) {
                        if (!fit.settingOnly() || !fit.authorized(level, site.lot))
                            return "Construction · check the changed hub. " + fit.guide(site.lot);
                        if (adjustment == null) adjustment = fit;
                    }
                    continue;
                }
                var credit = site.drives.creditIssue(site.lot, pos);
                if (!credit.isEmpty()) return "Construction · " + credit;
                if (fit != null && !fit.installable(level, site.lot))
                    return "Construction · check the hub, other loads and supply. " + fit.guide(site.lot);
                for (var wheel : site.drives.wheels())
                    if (wheel.at(site.lot, wheel.hub()).equals(pos) && !SawmillDrives.separate(level, site.lot, wheel))
                        return "Construction · check the other drive or shaft at " + pos.toShortString();
                var state = level.getBlockState(pos);
                // Create forms the wheel gap itself once both wheels stand.
                if (cell.symbol() == CrushingHouse.GAP && (state.isAir() || state.is(cell.sample().getBlock()))) {
                    flowing = true;
                    continue;
                }
                if (running(cell) && (state.isAir() || state.is(Blocks.WATER) && !state.getFluidState().isSource())) {
                    flowing = true; // Fills from the source beside it.
                    continue;
                }
                if (cell.needsCover(level, pos)) {
                    if (cell.cover().isAir() || ConduitFacade.at(level, pos) != null)
                        return "Construction · " + cell.guide(level, pos) + " at " + pos.toShortString();
                } else if (!site.swap(level, pos) && !pours(level, pos, cell)
                        && (cell.clearance() || !level.isEmptyBlock(pos) || level.getBlockEntity(pos) != null))
                    return "Construction · clear " + state.getBlock().getName().getString() + " at " + pos.toShortString()
                        + " by hand · needs " + cell.guide(level, pos);
                missing.add(cell);
            }
            return "";
        }
    }

    // ---- One placement ----

    static String advance(ConstructionJob job, ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws,
                          MobileGolem body, Site site) {
        var level = player.serverLevel();
        var ground = site.lot.ground();
        var scan = new Survey();
        var problem = scan.read(player, site);
        if (!problem.isEmpty()) return problem;
        // A free dial setting must not reserve an item, invalidate another line or end the
        // assignment early. Only advance may apply it, after the entire site passed the survey.
        if (scan.adjustment != null) {
            var fit = scan.adjustment;
            var pos = fit.at(site.lot);
            if (job.mobile() && !pos.closerThan(worker.getBlockPos(), CopperlineConfig.mobileRange()))
                return "Construction · move dock closer to " + pos.toShortString();
            if (!Blueprints.access(player, pos) || !site.ordered(player, job, worker, fit)
                    || !fit.tune(level, site.lot))
                return "Construction · check access and the current setting at " + pos.toShortString();
            return "Construction · set " + fit.label();
        }
        var missing = scan.missing;
        var race = scan.race;
        boolean flowing = scan.flowing;
        if (missing.isEmpty()) return flowing ? "Construction · waiting for water or wheels to settle" : complete(player, site);
        var table = ws.drawer(level);
        if (table == null) return "Construction · reconnect the drawer";
        if (body == null && ws == table && job.masonry()) table.coordinator().beforePaving(player, job);

        // Bottom up, and water last in its layer, so the wheel never covers an open race.
        var trip = worker.builder;
        var order = Comparator.comparingInt((ConstructionPlan.Cell c) -> c.symbol() == '*' ? Integer.MAX_VALUE : c.offset().getY())
            .thenComparingInt(c -> source(c) || pours(level, ground.offset(c.offset()), c) ? 1 : 0);
        if (job.mobile()) order = order.thenComparingInt(c -> trip.priority(ground.offset(c.offset())));
        missing.sort(order.thenComparingInt(c -> c.symbol() == 0 || c.symbol() == 'T' ? 0 : 1));

        // Count the load in hand with the drawer, so a trip picks the same part the station would.
        var load = body == null ? ItemStack.EMPTY : trip.load();
        var samples = new LinkedHashMap<Item, ItemStack>();
        var stock = new Stock(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
        if (!load.isEmpty()) stock.have.put(load.getItem(), (long) load.getCount());
        for (var group : table.spendableGroups()) {
            if (!group.getKey().isComponentsPatchEmpty()) continue;
            samples.putIfAbsent(group.getKey().getItem(), group.getKey());
            stock.have.merge(group.getKey().getItem(), group.getValue(), Long::sum);
        }
        for (var cell : missing) {
            var pos = ground.offset(cell.offset());
            var options = options(level, pos, cell, job, stock.have.keySet());
            if (options.isEmpty() || upper(cell)) continue;
            long units = units(level, pos, cell, options.getFirst());
            stock.owed.merge(options.getFirst(), units, Long::sum);
            if (options.size() == 1) stock.strict.merge(options.getFirst(), units, Long::sum);
        }

        String progress = "Construction · " + missing.size() + " left · ";
        ConstructionPlan.Cell shortage = null, waiting = null;
        for (var cell : missing) {
            var pos = ground.offset(cell.offset());
            // A flying body needs the open sky above each course. Never build over a part still owed below.
            var owed = shortage != null ? shortage : waiting != null && !hangs(level, waiting, ground) ? waiting : null;
            if (job.mobile() && owed != null && cell.offset().getY() > owed.offset().getY()) break;
            var choices = options(level, pos, cell, job, stock.have.keySet());
            var choice = stock.choose(choices, i -> units(level, pos, cell, i));
            if (choice == null) {
                if (shortage == null) shortage = cell;
                continue;
            }
            int units = units(level, pos, cell, choice);
            boolean pour = source(cell) || pours(level, pos, cell);
            if (body != null && (!load.is(choice) || load.getCount() < units)) continue;
            var stack = body != null ? load : samples.get(choice);
            boolean cover = cell.needsCover(level, pos);
            var state = cover ? level.getBlockState(pos) : state(level, pos, cell, stack.getItem());
            if (!cover && (state.isAir() || !state.canSurvive(level, pos)
                    || !level.isUnobstructed(state, pos, CollisionContext.empty())
                    || pour && !contained(level, pos, race))) {
                // A part that hangs from the next course waits for it. Anything else holds the courses above.
                if (waiting == null || hangs(level, waiting, ground)) waiting = cell;
                continue;
            }
            var fit = site.drives.at(site.lot, pos);
            var back = site.swap(level, pos) ? (fit == null ? new ItemStack(AllBlocks.HAND_CRANK.asItem())
                    : fit.recovered(level, site.lot))
                : pour ? new ItemStack(Items.BUCKET) : ItemStack.EMPTY;
            if (!back.isEmpty() && body == null && !table.depositDrawer(-1, back.copy(), true).isEmpty())
                return progress + "make drawer room for the returned " + back.getHoverName().getString();
            if (!Blueprints.access(player, pos) || !job.current(site.plot))
                return progress + "check access at " + pos.toShortString();
            if (job.mobile()) {
                if (!pos.closerThan(worker.getBlockPos(), CopperlineConfig.mobileRange()))
                    return progress + "move dock closer to " + pos.toShortString();
                if (body == null) {
                    int count = units;
                    long most = Math.min(16, stock.have.get(choice));
                    if (back.isEmpty()) for (var c : missing) {
                        var at = ground.offset(c.offset());
                        if (c == cell || c.offset().getY() != cell.offset().getY() || upper(c) || site.swap(level, at)
                                || choice != stock.choose(options(level, at, c, job, stock.have.keySet()), i -> units(level, at, c, i))) continue;
                        int more = units(level, at, c, choice);
                        if (count + more > most) {
                            // Splitting a short run can strand the mobile worker inside the unfinished course.
                            // Supply that run first. Full loads and flexible finishes can still go out normally.
                            if (count + more <= 16 && choices.size() == 1
                                    && stock.strict.getOrDefault(choice, 0L) > most) {
                                if (shortage == null) shortage = cell;
                                count = 0;
                            }
                            break;
                        }
                        count += more;
                    }
                    if (count == 0) continue;
                    return trip.dispatch(table, pos, stack, units, count);
                }
                // A returned part or bucket rides home alone.
                if (!back.isEmpty() && stack.getCount() != 1) continue;
                if (!pos.equals(trip.target())) {
                    trip.aim(pos);
                    return worker.mobility.status();
                }
                if (!body.buildMotion.ready(body, pos)) return "Worker out of reach";
            }
            boolean placed = place(player, table, site, cell, pos, stack, units, state, back, body == null ? null : trip, job, worker);
            if (placed && missing.size() == 1 && !flowing && !pour && site.done(level, pos, cell)) {
                // Let Create attach the new source before the normal completion check.
                if (fit != null) return "Construction · checking " + fit.label();
                return complete(player, site);
            }
            if (placed) progress = "Construction · " + (missing.size() - 1) + " left · ";
            return progress + (placed ? "placed " : "cannot place ") + stack.getHoverName().getString()
                + " at " + pos.toShortString();
        }
        if (body != null) return "Returning surplus for the next course";
        if (shortage != null) {
            // A permitted stone finish is not a paving order. Use the material selected for placement.
            var choices = options(level, ground.offset(shortage.offset()), shortage, job, stock.have.keySet());
            var target = choices.isEmpty() ? null : choices.getFirst();
            if (target == Items.STONE_BRICKS || target == Items.STONE) {
                var id = site.ticket.hasUUID("BuildingId") ? site.ticket.getUUID("BuildingId") : job.copy();
                var place = new ConstructionSupply.Site(job.owner(), id, level.dimension().location(), ground, site.lot.forward());
                return progress + ConstructionMaterials.supply(player, worker, ws, place, target, choices::contains);
            }
        }
        if (shortage != null && undecided(shortage, job, stock.have.keySet()))
            return progress + "choose a Depot for sheets or a Basin for compacting · hold it in your offhand and assign again";
        if (shortage != null)
            return progress + ConstructionMaterials.workshop(player, worker, ws, job, site, missing, shortage);
        var pos = ground.offset(waiting.offset());
        return progress + "make room for " + waiting.guide(level, pos) + " at " + pos.toShortString();
    }

    private static boolean hangs(ServerLevel level, ConstructionPlan.Cell cell, BlockPos ground) {
        var pos = ground.offset(cell.offset());
        return !source(cell) && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && !cell.sample().canSurvive(level, pos);
    }

    private static boolean place(ServerPlayer player, ProjectTableEntity table, Site site, ConstructionPlan.Cell cell,
                                 BlockPos pos, ItemStack sample, int units, BlockState state, ItemStack back, BuilderTrip trip,
                                 ConstructionJob job, ArtisanGolemEntity worker) {
        var level = player.serverLevel();
        boolean cover = cell.needsCover(level, pos), swap = site.swap(level, pos), pour = pours(level, pos, cell);
        var fit = site.drives.at(site.lot, pos);
        if (fit != null && (!site.ordered(player, job, worker, fit) || !fit.installable(level, site.lot)
                || !state.is(fit.preset().block()))) return false;
        if (cover && (!IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND)
                || !ConduitFacade.allowed(cell.cover(), level, pos))) return false;
        var paid = trip != null ? sample.copyWithCount(units)
            : table.tryWithdrawMatching(s -> ItemStack.isSameItemSameComponents(s, sample), units);
        if (paid.isEmpty()) return false;
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        boolean keep = false;
        try {
            if (cover) ((CopperlineConduitEntity) level.getBlockEntity(pos)).setFacade(cell.cover());
            else {
                if (swap) {
                    if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player)).isCanceled()
                            || fit != null && (!fit.swap(level, site.lot) || !ItemStack.matches(back, fit.recovered(level, site.lot))
                                || !site.ordered(player, job, worker, fit) || !Blueprints.access(player, pos, true))
                            || !level.removeBlock(pos, false)) return false;
                }
                if (!level.setBlock(pos, state, Block.UPDATE_ALL_IMMEDIATE)) return false;
                if (!pour && level.getBlockState(pos).is(state.getBlock())) {
                    // Preset a copy before first rotation. A veto returns the original paid unit.
                    var part = fit == null ? paid : fit.prepared(site.lot, paid);
                    var entity = level.getBlockEntity(pos);
                    if (entity != null) {
                        entity.applyComponentsFromItemStack(part);
                        entity.setChanged();
                    }
                    state.getBlock().setPlacedBy(level, pos, level.getBlockState(pos), player, part);
                }
                // A conduit that still needs its cover, or a dry part that still needs its water, is paid and placed. Anything else must match the drawing now.
                if (ConstructionJob.vetoed(player, snapshot, Direction.UP)
                        || fit != null && (!fit.correct(level, site.lot) || !site.ordered(player, job, worker, fit)
                             || !Blueprints.access(player, pos, true))
                        || !site.done(level, pos, cell) && !cell.needsCover(level, pos) && (pour || !pours(level, pos, cell))) return false;
            }
            if (!cell.matches(level, pos) && !site.done(level, pos, cell) && !cell.needsCover(level, pos)
                    && (pour || !pours(level, pos, cell))) return false;
            if (trip != null) trip.spent(pos, units, back);
            keep = true;
            var sound = state.getSoundType(level, pos, player);
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * .8f);
            level.sendParticles(ParticleTypes.WAX_ON, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 8, .3, .1, .3, .03);
            return true;
        } finally {
            if (keep) {
                if (trip == null && !back.isEmpty()) give(player, table, back);
            } else {
                if (cover) ((CopperlineConduitEntity) level.getBlockEntity(pos)).setFacade(null);
                else if (!level.getBlockState(pos).equals(snapshot.getState()))
                    snapshot.restore(snapshot.getFlags() | Block.UPDATE_CLIENTS);
                if (trip == null) give(player, table, paid);
            }
        }
    }

    private static void give(ServerPlayer player, ProjectTableEntity table, ItemStack stack) {
        var rest = table.depositDrawer(-1, stack.copy(), false);
        if (!rest.isEmpty()) player.getInventory().placeItemBackInInventory(rest);
    }

    /** Standing is not commissioned. Issue the setup plan, then say which one remains. */
    private static String complete(ServerPlayer player, Site site) {
        if (site.upgrade == null) Blueprints.refresh(player, site.plot);
        else WorkshopCommission.upgradeTick(player, site.plot);
        boolean registered = site.upgrade == null && !site.plot.contains(Blueprints.PAPER);
        if (!registered && !site.plot.getBoolean("Consumed") && site.upgrade != null && !site.drives.fits().isEmpty())
            Copperline.say(player, "Parts fitted at " + site.lot.ground().toShortString()
                + ". Open Active guide at the workshop. Paste any missing connections and choose Finish when ready.");
        else if (!registered && !site.plot.getBoolean("Consumed"))
            Copperline.say(player, "Every part is in place at " + site.lot.ground().toShortString() + ". Setup is still yours. "
                + (site.upgrade == null ? "Stand at the workshop with its commissioning plan."
                    : "Use the commissioning plan at the workshop, then choose Finish on its guide."));
        return null;
    }
}
