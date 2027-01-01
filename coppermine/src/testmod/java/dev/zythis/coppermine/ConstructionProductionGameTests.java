package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;
import static net.minecraft.world.item.Items.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConstructionProductionGameTests {
    private static final String BATCH = "construction_manufacturing";

    private static ConstructionSupply.Site site(GameTestHelper h) {
        return new ConstructionSupply.Site(UUID.randomUUID(), UUID.randomUUID(), h.getLevel().dimension().location(),
            h.absolutePos(new BlockPos(3, 2, 5)), Direction.NORTH);
    }

    private static void materials(ProjectTableEntity drawer) {
        put(drawer, "create:andesite_alloy", 2);
        put(drawer, "minecraft:oak_planks", 1);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void priceOnlySawmillAdditions(GameTestHelper h) {
        for (var facing : Direction.Plane.HORIZONTAL) {
            var previous = new java.util.HashSet<BlockPos>();
            var bill = new java.util.LinkedHashMap<net.minecraft.world.item.Item, Integer>();
            var additions = new java.util.LinkedHashMap<net.minecraft.world.item.Item, Integer>();
            for (int tier : List.of(4, 5)) {
                var plan = WorkshopPlan.of(VillageBlueprint.SAWMILL, tier, "timber");
                for (var cell : plan.plan().oriented(facing)) {
                    if (cell.clearance() || cell.symbol() == 'f') continue;
                    if (tier == 4) {
                        previous.add(cell.offset());
                        continue;
                    }
                    var part = cell.symbol() == 'U' ? WATER_BUCKET : cell.sample().getBlock().asItem();
                    bill.merge(part, 1, Integer::sum);
                    if (!previous.contains(cell.offset())) additions.merge(part, 1, Integer::sum);
                }
            }
            if (facing == Direction.NORTH) com.mojang.logging.LogUtils.getLogger().info("Sawmill V {} additions {}", bill, additions);
            h.assertTrue(bill.values().stream().mapToInt(Integer::intValue).sum() == 177
                && additions.values().stream().mapToInt(Integer::intValue).sum() == 11,
                "unexpected drawing " + facing + " " + bill + " additions " + additions);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void allocatePlainUnitsBeforeBatches(GameTestHelper h) {
        var lot = site(h);
        var needs = List.of(List.of(OAK_PLANKS, SPRUCE_PLANKS), List.of(OAK_PLANKS), List.of(STICK), List.of(STICK));
        var missing = ConstructionSupply.bill(lot, needs, Map.of(OAK_PLANKS, 1L, SPRUCE_PLANKS, 1L, OAK_LOG, 3L),
            Map.of(STICK, 1L));
        h.assertTrue(missing.needed().equals(Map.of(STICK, 1L))
            && missing.spare().get(OAK_LOG) == 3L && missing.spare().getOrDefault(OAK_PLANKS, 0L) == 0L,
            "reused exact plank, lost alternative or double-counted a promise " + missing);
        h.assertTrue(ConstructionSupply.bill(lot, needs.subList(0, 3), Map.of(OAK_PLANKS, 1L, SPRUCE_PLANKS, 1L),
            Map.of(STICK, 1L)).needed().isEmpty(), "player help did not eliminate demand");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void manualRefineryRequestControl(GameTestHelper h) {
        var station = CoordinatorGameTests.station(h);
        var drawer = station.table();
        var worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(h.getLevel(), "ManualOrder");
        var target = item("create:cogwheel");
        materials(drawer);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(worker.workRpm() != 0 && !drawer.coordinator().crew(station).isEmpty(), "drive"))
            .thenExecute(() -> {
                var order = WorkshopRequest.submit(player, drawer, new ItemStack(target), 1);
                h.assertTrue(order.order() > 0 && drawer.coordinator().size() == 1, order.message());
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(target) == 1 && drawer.coordinator().size() == 0, worker.status()))
            .thenExecute(() -> {
                String receipt = "manual shafts=" + drawer.countItem(item("create:shaft")) + " alloy=" + drawer.countItem(item("create:andesite_alloy"))
                    + " planks=" + drawer.countItem(OAK_PLANKS) + " subcrafts=" + worker.subCrafts() + " batches=" + worker.batches();
                com.mojang.logging.LogUtils.getLogger().info("Builder control {}", receipt);
                h.assertTrue(drawer.countItem(item("create:shaft")) == 7
                && drawer.countItem(item("create:andesite_alloy")) == 0 && drawer.countItem(OAK_PLANKS) == 0
                && worker.subCrafts() == 0 && worker.batches() == 2, receipt);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void poweredTableQuotesOnlyUncommittedInputs(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var lot = site(h);
        var shaft = item("create:shaft");
        var cog = item("create:cogwheel");
        var alloy = item("create:andesite_alloy");
        materials(table);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(worker.workRpm() != 0 && !table.coordinator().crew(table).isEmpty(), "drive"))
            .thenExecute(() -> {
                var quote = ConstructionProduction.next(h.getLevel(), table, worker, 0, lot, List.of(List.of(cog)));
                h.assertTrue(quote.step() != null && quote.step().product().is(shaft) && quote.maker() == worker,
                    "missing intermediate " + quote);
                var held = ConstructionProduction.next(h.getLevel(), table, worker, 0, lot,
                    List.of(List.of(cog), List.of(alloy)));
                h.assertTrue(held.step() == null, "spent an owed part " + held);
                h.assertTrue(table.setReserveStacks(new ItemStack(alloy), 1), "reserve");
                var shortage = ConstructionProduction.next(h.getLevel(), table, worker, 0, lot, List.of(List.of(cog)));
                h.assertTrue(shortage.step() == null && table.countItem(alloy) == 2 && table.countItem(OAK_PLANKS) == 1
                    && table.coordinator().size() == 0, "reserve or quote debited stock " + shortage);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void tablePaysForShaftsAndCogOnce(GameTestHelper h) { automated(h, false); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void refineryPaysForShaftsAndCogOnce(GameTestHelper h) { automated(h, true); }

    // Station boundary only. A validated placement caller normally supplies the outstanding cell.
    private static void automated(GameTestHelper h, boolean refinery) {
        var level = h.getLevel();
        GolemWorkstation station = refinery ? CoordinatorGameTests.station(h)
            : WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var drawer = station.drawer(level);
        var worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(level, refinery ? "ForgeBill" : "TableBill");
        var pos = station.workstationPos();
        player.setPos(pos.getX() + 1.5, pos.getY(), pos.getZ() + .5);
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), pos.east(2), Direction.NORTH);
        var shaft = item("create:shaft");
        var cog = item("create:cogwheel");
        var alloy = item("create:andesite_alloy");
        materials(drawer);
        var parts = List.of(List.of(cog));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(worker.workRpm() != 0 && station.holdsWorkerLease(worker.workerId()), "drive"))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(player, worker, station, lot, parts);
                h.assertTrue(worker.pendingUnits(new ItemStack(shaft)) == 8 && drawer.countItem(alloy) == 0
                    && drawer.countItem(shaft) == 0 && drawer.countItem(OAK_PLANKS) == 1, "unpaid shaft batch " + status);
                ConstructionMaterials.manufacture(player, worker, station, lot, parts);
                h.assertTrue(worker.pendingUnits(new ItemStack(shaft)) == 8, "duplicate promise");
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(shaft) == 8, worker.status()))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(player, worker, station, lot, parts);
                h.assertTrue(worker.pendingUnits(new ItemStack(cog)) == 1 && drawer.countItem(shaft) == 7
                    && drawer.countItem(OAK_PLANKS) == 0, "cog payment " + status);
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(cog) == 1, worker.status()))
            .thenExecute(() -> {
                ConstructionMaterials.manufacture(player, worker, station, lot, parts);
                h.assertTrue(worker.batches() == 2 && !worker.dispatchPaid() && drawer.countItem(shaft) == 7
                    && drawer.countItem(cog) == 1 && drawer.coordinator().size() == 0, "surplus or queue drift");
            }).thenSucceed();
    }
}
