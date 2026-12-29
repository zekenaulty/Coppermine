package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConstructionSupply.*;
import static net.minecraft.world.item.Items.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Private adapter. No station hooks, construction worker registration or live assignments. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConstructionSupplyGameTests {
    private static final String BATCH = "construction_supply781";

    private static Site site(GameTestHelper h) {
        return new Site(UUID.randomUUID(), UUID.randomUUID(), h.getLevel().dimension().location(),
                h.absolutePos(new BlockPos(3, 4, 3)), Direction.WEST);
    }

    private static Site anchored(CompoundTag plot) {
        var paper = plot.getCompound(Blueprints.PAPER);
        var identity = paper.getUUID(paper.hasUUID("BuildingId") ? "BuildingId" : "Copy");
        return new Site(plot.getUUID("Player"), identity, ResourceLocation.parse(plot.getString("Dimension")),
                Blueprints.ground(plot), Blueprints.facing(plot));
    }

    private static Assignment bricks(Site site, int count, Map<Item, Route> routes) {
        return new Assignment(site, Collections.nCopies(count, List.of(STONE_BRICKS)), routes);
    }

    private static Fuel coal() {
        return new Fuel(COAL, new ItemStack(COAL).getBurnTime(RecipeType.SMELTING), 0);
    }

    // Read the selected fuel-lane recipe, and ask dispatch which workers may craft the selected grid recipe.
    private static Map<Item, Route> routes(ProjectTableEntity table, AbstractMechanicalGolemEntity... workers) {
        var level = (ServerLevel) table.getLevel();
        var cobble = new SingleRecipeInput(new ItemStack(COBBLESTONE));
        var smelt = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, cobble, level).orElseThrow();
        var stone = smelt.value().assemble(cobble, level.registryAccess());
        var craft = WorkshopPlanner.producersFor(level, STONE_BRICKS).stream()
                .filter(p -> p.kind() == WorkshopPlanner.Kind.CRAFT && p.inputs().stream().allMatch(i -> i.test(stone)))
                .findFirst().orElseThrow();
        var fit = table.coordinator().fitness(craft, table, List.of(workers), 0);
        var output = craft.outputs().getFirst();
        return Map.of(stone.getItem(), new Route(smelt.id(), Map.of(COBBLESTONE, 1), stone.getCount(),
                        smelt.value().getCookingTime(), 0, ""),
                output.getItem(), new Route(craft.id(), Map.of(stone.getItem(), craft.inputs().size()),
                        output.getCount(), 0, craft.work(), fit == null ? "Missing crafting worker" : fit));
    }

    private static Map<Item, Long> stock(ProjectTableEntity table) {
        var stock = new HashMap<Item, Long>();
        for (var group : table.spendableGroups()) {
            var stack = group.getKey();
            if (stack.isComponentsPatchEmpty()) stock.merge(stack.getItem(), group.getValue(), Long::sum);
        }
        return stock;
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 950)
    public static void fuelKilnThenPoweredArtisanMatchesTheQuote(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var kiln = IntegratedKilnGameTests.kiln(h, new BlockPos(6, 3, 3));
        kiln.setHeatMode(IntegratedKilnEntity.HeatMode.FUEL_ONLY);
        var site = site(h);
        var job = bricks(site, 3, routes(table, artisan));
        var stock = Map.of(COBBLESTONE, 4L, COAL, 1L);
        var quote = quote(List.of(job), stock, Map.of(), coal());
        var fire = quote.next().orElseThrow();
        var craft = quote.forecast().getLast();
        h.assertTrue(quote.forecast().size() == 2 && fire.order().item() == STONE && fire.runs() == 4
                && fire.route().cookTicks() == 200 && fire.fuelItems() == 1 && coal().ticks() == 1600
                && craft.runs() == 1 && craft.route().yield() == 4 && craft.route().work() == 2048
                && quote.unused().isEmpty() && quote.surplus().equals(Map.of(STONE_BRICKS, 1L)),
                "Wrong time, inputs, batch or fuel " + quote);
        kiln.setItem(IntegratedKilnEntity.baySlot(0, 0), new ItemStack(COBBLESTONE, (int) fire.runs()));
        kiln.setItem(IntegratedKilnEntity.baySlot(1, 0), new ItemStack(COAL, (int) fire.fuelItems()));
        h.startSequence().thenIdle(810).thenExecute(() -> {
            var made = kiln.removeItem(IntegratedKilnEntity.baySlot(2, 0), 4);
            h.assertTrue(made.is(STONE) && made.getCount() == 4 && kiln.countItem(COBBLESTONE) == 0
                    && kiln.countItem(COAL) == 0 && kiln.furnaceData(0) > 0, "Fuel lane did not pay for four stone");
            h.assertTrue(table.depositDrawer(-1, made, false).isEmpty(), "Fixture transfer failed");
            var after = quote(List.of(job), stock(table), Map.of(), coal());
            h.assertTrue(after.next().orElseThrow().equals(craft), "Did not reprice delivered stone");
            artisan.select(new ItemStack(STONE_BRICKS), craft.route().recipe());
            artisan.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK, 3));
        }).thenWaitUntil(() -> {
            var done = quote(List.of(job), stock(table), Map.of(), coal());
            h.assertTrue(done.ready().equals(Map.of(new Order(site, STONE_BRICKS), 3L))
                    && done.unused().equals(Map.of(STONE_BRICKS, 1L)) && done.forecast().isEmpty()
                    && artisan.batches() == 1, "Waiting for one paid brick craft " + artisan.status());
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void missingWorkerAssemblyOnlyAndLimitedCraftingStopBeforeSmelting(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var site = site(h);
        var named = new ItemStack(STONE_BRICKS);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
        h.assertTrue(table.depositDrawer(-1, named, false).isEmpty()
                && table.depositDrawer(-1, new ItemStack(STONE_BRICKS), false).isEmpty()
                && table.setReserveStacks(new ItemStack(STONE_BRICKS), 1) && stock(table).isEmpty(),
                "Named or protected bricks counted as plain stock");
        var stock = Map.of(COBBLESTONE, 4L, COAL, 1L);
        var pos = new BlockPos(4, 3, 3);
        h.setBlock(pos, GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState()
                .setValue(AbstractMechanicalGolemBlock.FACING, Direction.WEST));
        var assembly = (AssemblyGolemEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        for (var recipes : List.of(routes(table), routes(table, assembly))) {
            var plan = quote(List.of(bricks(site, 1, recipes)), stock, Map.of(), coal());
            h.assertTrue(plan.blocked().getFirst().shortage().reason().equals("Missing crafting worker")
                    && plan.unused().equals(stock) && plan.forecast().isEmpty(), "Unstaffed craft started a kiln");
        }
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var rule = h.getLevel().getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING);
        boolean old = rule.get();
        try {
            rule.set(true, h.getLevel().getServer());
            var job = bricks(site, 1, routes(table, artisan));
            var plan = quote(List.of(job), stock, Map.of(), coal());
            h.assertTrue(plan.blocked().getFirst().shortage().reason().equals("Limited crafting is enabled")
                    && plan.next().isEmpty(), "Ignored crafting restriction");
            table.setReserveStacks(new ItemStack(STONE_BRICKS), 0);
            var finished = quote(List.of(job), stock(table), Map.of(), coal());
            h.assertTrue(finished.blocked().isEmpty() && finished.forecast().isEmpty()
                    && finished.ready().size() == 1 && finished.unused().isEmpty(), "Wrong spendable stock or unlock");
        } finally {
            rule.set(old, h.getLevel().getServer());
        }
        h.succeed();
    }

    // Only the example's exact brick and 'F' floor are mapped. Never infer every cell's cost from its sample.
    private static Assignment read(GameTestHelper h, Site site, ConstructionPlan plan) {
        var level = h.getLevel();
        var demand = new ArrayList<List<Item>>();
        for (var cell : plan.oriented(site.facing())) {
            var at = site.ground().offset(cell.offset());
            h.assertTrue(level.hasChunkAt(at), "Fixture unloaded");
            if (cell.clearance() || cell.matches(level, at)) continue;
            if (cell.symbol() == 'F') demand.add(List.of(STONE_BRICKS, OAK_PLANKS));
            else if (cell.symbol() == 0 && cell.sample().is(Blocks.STONE_BRICKS)) demand.add(List.of(STONE_BRICKS));
            else demand.add(List.of());
        }
        return new Assignment(site, demand, Map.of());
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void twoCopiesShareStockButHelpAndRecoveryBelongToOneSite(GameTestHelper h) {
        var sample = Blocks.STONE_BRICKS.defaultBlockState();
        var plan = new ConstructionPlan("Road", List.of(
                new ConstructionPlan.Cell(new BlockPos(1, -1, 0), 'F', sample, Set.of()),
                new ConstructionPlan.Cell(BlockPos.ZERO, (char) 0, sample, Set.of()),
                new ConstructionPlan.Cell(BlockPos.ZERO.above(), 'A', Blocks.AIR.defaultBlockState(), Set.of())));
        var a = site(h);
        var b = new Site(a.player(), UUID.randomUUID(), a.dimension(), a.ground().east(2), a.facing());
        var stock = Map.of(STONE_BRICKS, 2L, OAK_PLANKS, 1L);
        var before = quote(List.of(read(h, a, plan), read(h, b, plan)), stock, Map.of(), coal());
        h.assertTrue(before.ready().size() == 3 && before.blocked().size() == 1
                && before.blocked().getFirst().site().equals(b) && before.unused().isEmpty(),
                "Shared stock spent twice or flexible cell took the only exact match");
        h.getLevel().setBlockAndUpdate(a.ground().south().below(), Blocks.OAK_PLANKS.defaultBlockState());
        var after = quote(List.of(read(h, a, plan), read(h, b, plan)), stock, Map.of(), coal());
        h.assertTrue(after.blocked().isEmpty() && after.ready().get(new Order(b, OAK_PLANKS)) == 1
                && after.forecast().isEmpty(), "Rotated below-grade help credited to wrong site");
        var recovered = quote(List.of(read(h, b, plan)), stock, Map.of(), coal());
        h.assertTrue(recovered.unused().equals(Map.of(OAK_PLANKS, 1L))
                && recovered.ready().equals(Map.of(new Order(b, STONE_BRICKS), 2L)), "Recovery held a reservation");
        // Both floors prefer brick. Only the first permits the spare plank.
        var floors = List.of(new Assignment(a, List.of(List.of(STONE_BRICKS, OAK_PLANKS)), Map.of()),
                new Assignment(b, List.of(List.of(STONE_BRICKS, SMOOTH_STONE)), Map.of()));
        var swap = quote(floors, Map.of(STONE_BRICKS, 1L, OAK_PLANKS, 1L), Map.of(), coal());
        h.assertTrue(swap.ready().equals(Map.of(new Order(a, OAK_PLANKS), 1L, new Order(b, STONE_BRICKS), 1L))
                && swap.blocked().isEmpty() && swap.forecast().isEmpty(), "A flexible choice stranded finished stock");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void workshopFloorUsesLotIdentityAcrossAReplacementSheet(GameTestHelper h) {
        var plot = new CompoundTag();
        plot.putUUID("Player", UUID.randomUUID());
        plot.putString("Dimension", h.getLevel().dimension().location().toString());
        plot.putLong("Ground", h.absolutePos(new BlockPos(5, 2, 2)).asLong());
        plot.putString("Facing", "south");
        var paper = new CompoundTag();
        paper.putString("Job", "MILL_HOUSE");
        paper.putUUID("Copy", UUID.randomUUID());
        WorkshopLot.identify(paper);
        plot.put(Blueprints.PAPER, paper);
        var site = anchored(plot);
        var plan = ConstructionPlan.preset(paper.getString("Job"), false, false);
        var floor = quote(List.of(read(h, site, plan)), Map.of(OAK_PLANKS, 16L), Map.of(), coal());
        h.assertTrue(floor.ready().equals(Map.of(new Order(site, OAK_PLANKS), 16L))
                && floor.blocked().size() == 1 && floor.blocked().getFirst().choices().isEmpty()
                && floor.forecast().isEmpty(), "Unmapped machinery must stay blocked alongside the 4x4 floor");

        var replacement = new CompoundTag();
        replacement.putString("Job", "MILL_HOUSE");
        replacement.putUUID("Copy", UUID.randomUUID());
        WorkshopLot.keepIdentity(paper, replacement);
        plot.put(Blueprints.PAPER, replacement);
        h.assertTrue(anchored(plot).equals(site), "Reprinting created another supply identity");
        var separate = new CompoundTag();
        separate.putString("Job", "MILL_HOUSE");
        separate.putUUID("Copy", UUID.randomUUID());
        WorkshopLot.identify(separate);
        plot.put(Blueprints.PAPER, separate);
        h.assertTrue(!anchored(plot).equals(site), "Same design and coordinates inherited a previous assignment");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void pendingSurvivesRestartHelpAndCancellationWithoutResubmitting(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var recipes = routes(table, artisan);
        var site = site(h);
        var job = bricks(site, 5, recipes);
        var initial = Map.of(COBBLESTONE, 8L, COAL, 1L);
        var first = quote(List.of(job), initial, Map.of(), coal());
        var fire = first.next().orElseThrow();
        h.assertTrue(fire.runs() == 8 && fire.fuelItems() == 1 && first.forecast().getLast().runs() == 2
                && first.equals(quote(List.of(job), initial, Map.of(), coal())), "Retry changed the proposal");

        // Fixture journal at admission. Escrow now owns the eight cobble and one coal.
        var saved = new CompoundTag();
        saved.putUUID("Player", site.player());
        var paper = new CompoundTag();
        paper.putUUID("Copy", site.identity());
        saved.put(Blueprints.PAPER, paper);
        saved.putString("Dimension", site.dimension().toString());
        saved.putLong("Ground", site.ground().asLong());
        saved.putString("Facing", site.facing().getName());
        saved.putLong("StoneDue", fire.runs() * fire.route().yield());
        var loaded = saved.copy();
        var recovered = anchored(loaded);
        var paid = Map.of(new Order(recovered, STONE), loaded.getLong("StoneDue"));
        var restart = quote(List.of(bricks(recovered, 5, routes(table, artisan))), initial, paid, coal());
        h.assertTrue(recovered.equals(site) && restart.next().isEmpty() && restart.unused().equals(initial)
                && restart.forecast().equals(List.of(first.forecast().getLast())),
                "Replenished stock paid twice, or forecast spent stone before delivery");

        var partial = quote(List.of(job), initial, Map.of(fire.order(), 4L), coal());
        h.assertTrue(partial.next().isEmpty() && partial.forecast().getFirst().runs() == 4,
                "Partial delivery duplicated the station order or hid the remaining shortage");
        var helped = quote(List.of(bricks(site, 3, recipes)), Map.of(STONE, 8L), Map.of(), coal());
        var craft = helped.next().orElseThrow();
        h.assertTrue(craft.runs() == 1 && helped.unused().equals(Map.of(STONE, 4L)),
                "Player assistance failed to shrink unpaid work");
        var finishing = Map.of(craft.order(), 4L);
        var remaining = quote(List.of(bricks(site, 1, recipes)), helped.unused(), finishing, coal());
        h.assertTrue(remaining.next().isEmpty() && remaining.waiting().equals(Map.of(craft.order(), 1L))
                && remaining.surplus().equals(Map.of(STONE_BRICKS, 3L)), "Paid surplus lost");
        var cancelled = quote(List.of(), helped.unused(), finishing, coal());
        h.assertTrue(cancelled.next().isEmpty() && cancelled.waiting().isEmpty() && cancelled.ready().isEmpty()
                && cancelled.surplus().equals(Map.of(STONE_BRICKS, 4L)) && cancelled.unused().equals(Map.of(STONE, 4L)),
                "Cancellation duplicated a paid input or stranded its output");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fuelLossRollsBackAndTwoSitesCanShareOneWholeBatch(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var recipes = routes(table, ArtisanGolemGameTests.artisan(h, table, Direction.NORTH));
        var a = site(h);
        var b = site(h);
        var job = bricks(a, 9, recipes);
        var shortFuel = Map.of(COBBLESTONE, 12L, COAL, 1L);
        var cold = quote(List.of(job), shortFuel, Map.of(), coal());
        h.assertTrue(cold.blocked().getFirst().shortage().equals(new Shortage(COAL, 1, "Missing fuel"))
                && cold.forecast().isEmpty() && cold.unused().equals(shortFuel), "Partial fuel spent inputs");
        var stock = Map.of(STONE, 8L, COBBLESTONE, 4L);
        var stopped = quote(List.of(job), stock, Map.of(), coal());
        h.assertTrue(stopped.unused().equals(stock) && stopped.next().isEmpty(), "Lost first delivery while cold");
        var resumed = quote(List.of(job), Map.of(STONE, 8L, COBBLESTONE, 4L, COAL, 1L), Map.of(), coal());
        h.assertTrue(resumed.next().orElseThrow().runs() == 4 && resumed.forecast().getLast().runs() == 3
                && resumed.surplus().equals(Map.of(STONE_BRICKS, 3L)), "Restart repeated paid smelting");
        var both = List.of(bricks(a, 3, recipes), bricks(b, 1, recipes));
        var warm = quote(both, Map.of(COBBLESTONE, 4L), Map.of(), new Fuel(COAL, coal().ticks(), 800));
        h.assertTrue(warm.forecast().size() == 2 && warm.next().orElseThrow().fuelItems() == 0
                && warm.surplus().isEmpty() && warm.waiting().size() == 2, "Shared yield or burning fuel counted twice");
        var inFlight = quote(both, Map.of(), Map.of(new Order(a, STONE_BRICKS), 4L), coal());
        h.assertTrue(inFlight.forecast().isEmpty() && inFlight.waiting().equals(warm.waiting())
                && inFlight.ready().isEmpty(), "Shared paid batch ordered twice or offered before delivery");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void cyclicOrUnpayableRouteCannotBorrowFromAnotherCell(GameTestHelper h) {
        var site = site(h);
        var loop = Map.of(STONE_BRICKS, new Route(Copperline.id("brick"), Map.of(STONE, 4), 4, 0, 1, ""),
                STONE, new Route(Copperline.id("cycle"), Map.of(STONE_BRICKS, 1), 1, 0, 1, ""));
        var mixed = new Assignment(site, List.of(List.of(STONE_BRICKS), List.of(STONE)), loop);
        var plan = quote(List.of(mixed), Map.of(STONE, 4L), Map.of(), coal());
        h.assertTrue(plan.ready().equals(Map.of(new Order(site, STONE), 1L))
                && plan.blocked().getFirst().shortage().reason().equals("Cyclic route")
                && plan.unused().equals(Map.of(STONE, 3L)) && plan.forecast().isEmpty(), "Cyclic plan leaked a debit");
        var flexible = new Assignment(site, List.of(List.of(STONE_BRICKS, OAK_PLANKS)),
                Map.of(STONE_BRICKS, loop.get(STONE_BRICKS), STONE, loop.get(STONE),
                        OAK_PLANKS, new Route(Copperline.id("boards"), Map.of(OAK_LOG, 1), 4, 0, 1, "")));
        var fallback = quote(List.of(flexible), Map.of(OAK_LOG, 1L), Map.of(), coal());
        h.assertTrue(fallback.next().orElseThrow().order().item() == OAK_PLANKS
                && fallback.blocked().isEmpty(), "Cyclic preference hid an allowed substitute");
        h.succeed();
    }
}
