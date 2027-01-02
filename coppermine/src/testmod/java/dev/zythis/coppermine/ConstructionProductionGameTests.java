package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;
import static net.minecraft.world.item.Items.*;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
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

    private static Map<Item, Integer> sawmillBill(Direction facing, boolean upgrade) {
        var previous = new HashSet<BlockPos>();
        var bill = new LinkedHashMap<Item, Integer>();
        for (int tier = upgrade ? 4 : 5; tier <= 5; tier++) {
            var plan = WorkshopPlan.of(VillageBlueprint.SAWMILL, tier, "timber");
            for (var cell : plan.plan().oriented(facing)) {
                if (cell.clearance() || cell.symbol() == 'f') continue;
                if (tier == 4) previous.add(cell.offset());
                else if (!previous.contains(cell.offset())) {
                    var part = cell.symbol() == 'U' ? WATER_BUCKET : cell.sample().getBlock().asItem();
                    bill.merge(part, 1, Integer::sum);
                }
            }
        }
        return bill;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void priceOnlySawmillAdditions(GameTestHelper h) {
        for (var facing : Direction.Plane.HORIZONTAL) {
            var bill = sawmillBill(facing, false);
            var additions = sawmillBill(facing, true);
            h.assertTrue(bill.values().stream().mapToInt(Integer::intValue).sum() == 177
                && additions.values().stream().mapToInt(Integer::intValue).sum() == 11,
                "unexpected drawing " + facing + " " + bill + " additions " + additions);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void tableSuppliesFreshSawmillBill(GameTestHelper h) { sawmill(h, false, false, Direction.NORTH); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void refinerySuppliesFreshSawmillBill(GameTestHelper h) { sawmill(h, true, false, Direction.EAST); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void tableSuppliesSawmillAdditionBill(GameTestHelper h) { sawmill(h, false, true, Direction.SOUTH); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void refinerySuppliesSawmillAdditionBill(GameTestHelper h) { sawmill(h, true, true, Direction.WEST); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void separateSawRemainsAnEligibleTool(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var saw = item("create:mechanical_saw");
        var needs = List.of(List.of(saw), List.of(item("create:shaft")));
        var lot = site(h);
        put(table, "create:mechanical_saw", 1);
        put(table, "create:andesite_alloy", 1);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(builder.workRpm() != 0 && table.holdsWorkerLease(builder.workerId()), "drive"))
            .thenExecute(() -> {
                var blocked = ConstructionProduction.next(h.getLevel(), table, builder, 0, lot, needs);
                h.assertTrue(blocked.step() == null && blocked.status().contains("separate saw"), blocked.status());
                put(table, "create:mechanical_saw", 1);
                var spare = ConstructionProduction.next(h.getLevel(), table, builder, 0, lot, needs);
                h.assertTrue(spare.step() != null && spare.step().kind() == WorkshopPlanner.Kind.PROCESS, spare.status());
                builder.tool.setStackInSlot(0, table.tryWithdrawMatching(s -> s.is(saw), 1));
                var fitted = ConstructionProduction.next(h.getLevel(), table, builder, 0, lot, needs);
                h.assertTrue(fitted.step() != null && fitted.step().recipe().equals(spare.step().recipe())
                    && table.countItem(saw) == 1 && table.countItem(item("create:andesite_alloy")) == 1, fitted.status());
            }).thenSucceed();
    }

    // Keep every other part in the drawer. The station must not consume the building's spruce
    // or dark oak planks just because both also match the cogwheel recipe's ingredient tag.
    private static void sawmill(GameTestHelper h, boolean refinery, boolean upgrade, Direction facing) {
        var level = h.getLevel();
        GolemWorkstation station;
        if (refinery) {
            var plant = AdvancedWorksGameTests.plant(h, new BlockPos(4, 3, 4), 128);
            plant.cobbleEnabled = plant.deepslateEnabled = plant.refiningEnabled = false;
            station = plant;
        } else station = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var drawer = station.drawer(level);
        var builder = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(level, "SawBill" + facing);
        var at = station.workstationPos().east(2);
        player.setPos(at.getCenter());
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, facing);
        var target = sawmillBill(facing, upgrade);
        var parts = new ArrayList<List<Item>>();
        target.forEach((part, n) -> parts.addAll(java.util.Collections.nCopies(n, List.of(part))));
        var request = new ConstructionProduction.Request(lot, parts, (p,w,s) -> true);
        var shaft = item("create:shaft");
        var cog = item("create:cogwheel");
        var kit = new LinkedHashMap<>(target);
        if (upgrade) {
            h.assertTrue(kit.remove(DARK_OAK_PLANKS) == 5, "expected five upgrade planks");
            kit.put(DARK_OAK_LOG, 2);
            if (refinery) {
                h.assertTrue(kit.remove(GLASS) == 1, "expected one upgrade glass");
                kit.put(SAND, 1);
            }
        } else {
            h.assertTrue(kit.remove(shaft) == 2 && kit.remove(cog) == 2, "expected two shafts and two cogs");
            kit.put(item("create:andesite_alloy"), 2);
            kit.put(OAK_PLANKS, 2);
        }
        kit.forEach((part,n) -> put(drawer, BuiltInRegistries.ITEM.getKey(part).toString(), n));
        var expected = new LinkedHashMap<>(target);
        expected.merge(upgrade ? DARK_OAK_PLANKS : shaft, upgrade ? 3 : 4, Integer::sum);
        String[] last = {"drive"};
        h.startSequence().thenWaitUntil(() -> h.assertTrue(builder.workRpm() != 0 && station.holdsWorkerLease(builder.workerId()), "drive"))
        .thenExecute(() -> {
            var quote = request.quote(player, builder, station);
            if (!upgrade) {
                h.assertTrue(quote.step() != null, quote.status());
                h.assertTrue(quote.step().kind() == WorkshopPlanner.Kind.CRAFT,
                    "kit saw counted as available equipment for " + quote.step().recipe());
            }
        }).thenWaitUntil(() -> {
            if (h.getTick() % 10 == 0 && !builder.dispatchPaid())
                last[0] = ConstructionMaterials.manufacture(player, builder, station, request);
            h.assertTrue(!builder.dispatchPaid() && last[0].equals("Use the parts in the drawer"),
                last[0] + " / " + builder.status());
        }).thenIdle(15).thenExecute(() -> {
            var actual = new LinkedHashMap<Item, Integer>();
            for (var group : drawer.spendableGroups()) actual.merge(group.getKey().getItem(), group.getValue().intValue(), Integer::sum);
            h.assertTrue(actual.equals(expected), "unexpected Sawmill drawer " + actual + " expected " + expected);
            h.assertTrue(builder.batches() == (upgrade ? 2 : 3) && drawer.coordinator().size() == 0,
                "unexpected station work " + builder.batches());
            level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }).thenSucceed();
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

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 900)
    public static void ordinaryTableMakesWhiskUsingAPartnerForFiveIntermediates(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var press = AdvancedWorksGameTests.golem(h, table, false, Direction.WEST);
        var player = VillageBoardGameTests.viewer(level, "WorkWhisk");
        var at = table.getBlockPos().west(2);
        player.setPos(at.getCenter());
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.WEST);
        var whisk = item("create:whisk");
        var target = new ConstructionProduction.Request(lot, List.of(List.of(whisk)), (p,w,s) -> true);
        var named = new ItemStack(IRON_INGOT);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Keep me"));
        h.assertTrue(table.depositDrawer(-1, named.copy(), false).isEmpty(), "named fixture");
        put(table, "minecraft:iron_ingot", 4);
        put(table, "create:andesite_alloy", 2);
        String[] message = {"drive"};
        Runnable request = () -> {
            if (h.getTick() % 10 == 0 && !builder.dispatchPaid()) message[0] = ConstructionMaterials.manufacture(player, builder, table, target);
        };
        h.startSequence().thenWaitUntil(() -> {
            request.run();
            h.assertTrue(press.batches() == 4 && table.countItem(item("create:iron_sheet")) == 4, message[0]);
        }).thenIdle(15).thenExecute(() -> {
            var pause = target.quote(player, builder, table);
            h.assertTrue(pause.step() == null && pause.status().contains("plain Iron Ingot for Iron Sheet")
                && !pause.status().contains("Keep me") && table.physicalSupply(named) == 1, pause.status());
            put(table, "minecraft:iron_ingot", 1);
        }).thenWaitUntil(() -> {
            request.run();
            h.assertTrue(table.countItem(whisk) == 1, message[0] + " / " + press.status() + " / " + builder.status());
        }).thenIdle(15).thenExecute(() -> {
            h.assertTrue(!table.hasModule(StationModule.COORDINATOR) && table.coordinator().size() == 0
                && table.physicalSupply(named) == 1 && table.physicalSupply(new ItemStack(IRON_INGOT)) == 0
                && table.countItem(item("create:iron_sheet")) == 0
                && table.countItem(item("create:andesite_alloy")) == 0 && table.countItem(whisk) == 1
                && press.target().isEmpty() && press.batches() == 5 && builder.batches() == 1,
                "whisk receipts " + press.batches() + " / " + builder.batches());
            level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 300)
    public static void noUnpackingPaidCellsToBuyThemBack(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(level, "NoCycle");
        var at = table.getBlockPos().west(2);
        player.setPos(at.getCenter());
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.WEST);
        var request = new ConstructionProduction.Request(lot, List.of(List.of(IRON_INGOT), List.of(IRON_INGOT)), (p,w,s) -> true);
        put(table, "minecraft:iron_ingot", 1);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(worker.workRpm() != 0 && table.holdsWorkerLease(worker.workerId()), "drive"))
            .thenExecute(() -> {
                var message = ConstructionMaterials.manufacture(player, worker, table, request);
                h.assertTrue(!worker.dispatchPaid() && table.countItem(IRON_INGOT) == 1 && table.countItem(IRON_NUGGET) == 0, message);
                put(table, "minecraft:iron_nugget", 9);
                var ready = ConstructionMaterials.manufacture(player, worker, table, request);
                h.assertTrue(worker.pendingUnits(new ItemStack(IRON_INGOT)) == 1, ready);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(IRON_INGOT) == 2, worker.status()))
            .thenExecute(() -> h.assertTrue(worker.batches() == 1 && table.countItem(IRON_NUGGET) == 0, "recycled stock"))
            .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void partnerPaysPlainBehindNamed(GameTestHelper h) { partnerPayment(h, true); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void partnerPaysPlainAheadOfNamed(GameTestHelper h) { partnerPayment(h, false); }

    private static void partnerPayment(GameTestHelper h, boolean namedFirst) {
        var level = h.getLevel();
        var station = CoordinatorGameTests.station(h);
        var table = station.table();
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var press = AdvancedWorksGameTests.golem(h, table, false, Direction.WEST);
        var named = new ItemStack(IRON_INGOT);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Keep me"));
        var player = VillageBoardGameTests.viewer(level, namedFirst ? "NamedFirst" : "PlainFirst");
        var at = station.workstationPos().west(2);
        player.setPos(at.getCenter());
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var site = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.WEST);
        var sheet = item("create:iron_sheet");
        var request = new ConstructionProduction.Request(site, List.of(List.of(sheet)), (p,w,s) -> true);
        if (!namedFirst) put(table, "minecraft:iron_ingot", 1);
        h.assertTrue(table.depositDrawer(-1, named.copy(), false).isEmpty(), "named fixture");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(station.holdsWorkerLease(builder.workerId())
                && station.holdsWorkerLease(press.workerId()) && press.workRpm() != 0 && builder.workRpm() != 0, "drive"))
            .thenExecute(() -> {
                if (namedFirst) {
                    var shortage = request.quote(player, builder, station);
                    h.assertTrue(shortage.step() == null && shortage.status().contains("plain")
                        && table.physicalSupply(named) == 1, shortage.status());
                    put(table, "minecraft:iron_ingot", 1);
                }
                var first = table.drawerPreview(table.nextSupplySlot(ProjectTableEntity.GRID));
                h.assertTrue(first.is(IRON_INGOT) && ItemStack.matches(named, first) == namedFirst, "drawer order");
                var ready = request.quote(player, builder, station);
                h.assertTrue(ready.maker() == press && ready.step() != null, ready.status());
                ConstructionMaterials.manufacture(player, builder, station, request);
                if (namedFirst) {
                    var taken = table.tryWithdrawMatching(i -> i.is(IRON_INGOT) && i.isComponentsPatchEmpty(), 1);
                    h.assertTrue(taken.is(IRON_INGOT), "remove plain stock before the Press claims");
                }
            }).thenExecuteAfter(12, () -> {
                if (!namedFirst) return;
                h.assertTrue(table.physicalSupply(named) == 1 && !press.dispatchPaid()
                    && table.countItem(sheet) == 0 && press.batches() == 0, "stale request spent the named ingot");
                put(table, "minecraft:iron_ingot", 1);
                ConstructionMaterials.manufacture(player, builder, station, request);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(sheet) == 1, press.status()))
            .thenExecute(() -> {
                h.assertTrue(press.batches() == 1 && table.physicalSupply(named) == 1
                    && table.physicalSupply(new ItemStack(IRON_INGOT)) == 0, "plain debit");
                h.assertTrue(ItemStack.matches(named, table.tryWithdrawMatching(s -> ItemStack.matches(s, named), 1)), "name lost");
                level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void builderArtisanRefillsOffCycle(GameTestHelper h) { artisanLava(h, 0, false); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void builderArtisanTopsUpBeforeUsingBucket(GameTestHelper h) { artisanLava(h, 50, false); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void builderArtisanReturnsBucketWithoutSource(GameTestHelper h) { artisanLava(h, 0, true); }

    private static void artisanLava(GameTestHelper h, int initial, boolean bucket) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(level, bucket ? "LavaBucket" : "LavaSolo" + initial);
        var at = table.getBlockPos().west(2);
        player.setPos(at.getCenter());
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.WEST);
        boolean[] authorized = {true};
        var drawing = new ConstructionProduction.Request(lot, List.of(List.of(NETHERRACK)), (p,w,s) -> authorized[0]);
        put(table, "minecraft:cobblestone", 4);
        put(table, "minecraft:redstone", 1);
        var source = builder.getBlockPos().east();
        level.setBlockAndUpdate(source, com.simibubi.create.AllBlocks.FLUID_TANK.getDefaultState());
        var tank = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, source, Direction.WEST);
        var lava = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 500);
        h.assertTrue(tank != null && tank.fill(lava.copy(), FluidAction.EXECUTE) == 500, "supply lava");

        h.startSequence().thenWaitUntil(() -> h.assertTrue(table.holdsWorkerLease(builder.workerId()) && builder.workRpm() != 0
                && level.getGameTime() % 10 == 3, "off-cycle Artisan"))
            .thenExecute(() -> {
                var quote = drawing.quote(player, builder, table);
                h.assertTrue(quote.maker() == builder && quote.step().recipe().equals(Copperline.id("compacting/netherrack_from_lava"))
                    && quote.payment().size() == 5, "empty basin · " + quote.status());
                authorized[0] = false;
                ConstructionMaterials.manufacture(player, builder, table, drawing);
                h.assertTrue(tank.drain(500, FluidAction.EXECUTE).getAmount() == 500, "quote or revoked drawing drew lava");
                authorized[0] = true;
                ConstructionMaterials.manufacture(player, builder, table, drawing);
                h.assertTrue(!builder.dispatchPaid() && builder.tank.isEmpty() && table.countItem(COBBLESTONE) == 4
                    && table.countItem(REDSTONE) == 1, "lost source spent stock");
                if (bucket || initial != 0) put(table, "minecraft:lava_bucket", 1);
                if (!bucket) {
                    h.assertTrue(tank.fill(lava.copy(), FluidAction.EXECUTE) == 500, "restore source");
                    if (initial != 0) {
                        // The first source can only part-fill the basin. Keep it across a fresh quote.
                        var first = builder.getBlockPos().west();
                        level.setBlockAndUpdate(first, com.simibubi.create.AllBlocks.FLUID_TANK.getDefaultState());
                        var small = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, first, Direction.EAST);
                        h.assertTrue(small != null && small.fill(lava.copyWithAmount(initial), FluidAction.EXECUTE) == initial, "prime tank");
                        ConstructionMaterials.manufacture(player, builder, table, drawing);
                        h.assertTrue(!builder.dispatchPaid() && builder.tank.getFluidAmount() == initial && small.getFluidInTank(0).isEmpty()
                            && tank.getFluidInTank(0).getAmount() == 500 && table.countItem(COBBLESTONE) == 4
                            && table.countItem(REDSTONE) == 1 && table.countItem(LAVA_BUCKET) == 1, "partial draw spent stock");
                    }
                }
                String status = ConstructionMaterials.manufacture(player, builder, table, drawing);
                h.assertTrue(builder.dispatchPaid(), status);
                authorized[0] = false;
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(NETHERRACK) == 4, builder.status()))
            .thenIdle(12).thenExecute(() -> {
                h.assertTrue(builder.batches() == 1 && builder.tank.getFluidAmount() == (bucket ? 750 : 0)
                    && tank.getFluidInTank(0).getAmount() == (bucket ? 0 : 250 + initial)
                    && table.countItem(LAVA_BUCKET) == (initial == 0 ? 0 : 1)
                    && table.countItem(BUCKET) == (bucket ? 1 : 0) && table.countItem(COBBLESTONE) == 0
                    && table.countItem(REDSTONE) == 0 && table.countItem(NETHERRACK) == 4 && table.coordinator().size() == 0,
                    "Artisan payment, container or delivery");
                com.mojang.logging.LogUtils.getLogger().info("Builder Artisan lava · source {}, basin {}, full buckets {}, empty {}, Netherrack {}",
                    tank.getFluidInTank(0).getAmount(), builder.tank.getFluidAmount(), table.countItem(LAVA_BUCKET),
                    table.countItem(BUCKET), table.countItem(NETHERRACK));
                level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void builderPressRefillsOnBoundary(GameTestHelper h) { fluidPartner(h, 0); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void builderPressRefillsBetweenBoundaries(GameTestHelper h) { fluidPartner(h, 3); }

    private static void fluidPartner(GameTestHelper h, int phase) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(level, "LavaHelp" + phase);
        var at = table.getBlockPos().west(2);
        player.setPos(at.getCenter());
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.WEST);
        boolean[] authorized = {true};
        var drawing = new ConstructionProduction.Request(lot, List.of(List.of(NETHERRACK)), (p,w,s) -> authorized[0]);
        put(table, "minecraft:cobblestone", 4);
        put(table, "minecraft:redstone", 1);
        var source = table.getBlockPos().east().north();
        level.setBlockAndUpdate(source, com.simibubi.create.AllBlocks.FLUID_TANK.getDefaultState());
        var tank = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, source, Direction.SOUTH);
        var lava = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 500);
        h.assertTrue(tank != null && tank.fill(lava.copy(), FluidAction.EXECUTE) == 500, "supply lava");
        var press = new ProcessGolemEntity[1];
        var claims = new ArrayList<Long>();
        java.util.function.Consumer<WorkshopActivityEvent> listener = event -> {
            if (event.level() == level && event.worker().equals(table.getBlockPos().east())
                    && event.kind() == WorkshopActivityEvent.Kind.ASSIGNED)
                claims.add(level.getGameTime());
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(listener);
        var release = TestResources.listener(listener);
        Runnable checkUnpaid = () -> h.assertTrue(claims.isEmpty() && !press[0].dispatchPaid() && press[0].tank.isEmpty()
            && table.countItem(COBBLESTONE) == 4 && table.countItem(REDSTONE) == 1 && table.countItem(NETHERRACK) == 0,
            "stale assignment spent stock " + claims);
        Runnable request = () -> {
            var quote = drawing.quote(player, builder, table);
            h.assertTrue(quote.maker() == press[0] && quote.step().recipe().equals(Copperline.id("compacting/netherrack_from_lava")),
                "expected lava compacting · " + quote.status());
            ConstructionMaterials.manufacture(player, builder, table, drawing);
        };
        // The Press acquires its lease on the first tick and polls on the next, then every ten.
        h.startSequence().thenWaitUntil(() -> h.assertTrue((level.getGameTime() + 2) % 10 == phase, "place Press"))
            .thenExecute(() -> press[0] = AdvancedWorksGameTests.golem(h, table, false, Direction.WEST))
            .thenIdle(20).thenExecute(() -> {
                request.run();
                authorized[0] = false;
            }).thenIdle(14).thenExecute(() -> {
                checkUnpaid.run();
                authorized[0] = true;
                request.run();
                h.assertTrue(tank.drain(500, FluidAction.EXECUTE).getAmount() == 500, "revoked request drew lava");
            }).thenIdle(14).thenExecute(() -> {
                checkUnpaid.run();
                h.assertTrue(tank.fill(lava.copy(), FluidAction.EXECUTE) == 500, "restore lava");
                request.run();
            }).thenWaitUntil(() -> {
                h.assertTrue(claims.size() <= 1, "repeat claims " + claims);
                if (!press[0].dispatchPaid() && h.getTick() % 10 == 0) request.run();
                h.assertTrue(press[0].dispatchPaid(), "awaiting Press payment " + claims + " · " + press[0].status());
            }).thenExecute(() -> {
                authorized[0] = false;
                h.assertTrue(claims.size() == 1 && claims.getFirst() % 10 == phase, "wrong poll " + phase + " · " + claims);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(NETHERRACK) == 4, press[0].status()))
            .thenIdle(12).thenExecute(() -> {
                release.run();
                h.assertTrue(press[0].batches() == 1 && press[0].tank.isEmpty() && tank.getFluidInTank(0).getAmount() == 250
                    && table.countItem(COBBLESTONE) == 0 && table.countItem(REDSTONE) == 0 && table.countItem(NETHERRACK) == 4
                    && table.coordinator().size() == 0, "wrong payment or delivery " + claims);
                com.mojang.logging.LogUtils.getLogger().info("Builder lava claim {} · {} mB left, {} Netherrack delivered",
                    claims.getFirst(), tank.getFluidInTank(0).getAmount(), table.countItem(NETHERRACK));
                level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void existingOrderKeepsItsRecipePauseAndSingleDelivery(GameTestHelper h) {
        var level = h.getLevel();
        var station = CoordinatorGameTests.station(h);
        var drawer = station.table();
        var builder = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var worker = AdvancedWorksGameTests.golem(h, drawer, false, Direction.WEST);
        var player = VillageBoardGameTests.viewer(level, "Ordered");
        var at = station.workstationPos().west(2);
        player.setPos(at.getCenter());
        var lot = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.NORTH);
        var sheet = item("create:iron_sheet");
        var demand = new ConstructionProduction.Request(lot, List.of(List.of(sheet)), (p,w,s) -> true);
        var book = drawer.coordinator();
        put(drawer, "minecraft:iron_ingot", 5);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(station.holdsWorkerLease(builder.workerId())
                && station.holdsWorkerLease(worker.workerId()) && worker.workRpm() != 0 && builder.workRpm() != 0, "drive"))
            .thenExecute(() -> {
                var row = WorkshopRequest.submit(player, drawer, new ItemStack(sheet), 1);
                h.assertTrue(row.order() > 0 && book.size() == 1, row.message());
                book.pause(row.order(), true);
                var stopped = ConstructionMaterials.manufacture(player, builder, station, demand);
                h.assertTrue(stopped.contains("paused") && !builder.dispatchPaid() && drawer.countItem(IRON_INGOT) == 5, stopped);
                book.pause(row.order(), false);
                var original = book.standing(row.order());
                var waiting = ConstructionMaterials.manufacture(player, builder, station, demand);
                h.assertTrue(waiting.contains("#" + row.order()) && book.standing(row.order()) == original
                    && !builder.dispatchPaid() && !worker.dispatchPaid() && book.size() == 1, waiting);
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(sheet) == 1 && book.size() == 0, worker.status()))
            .thenExecute(() -> {
                ConstructionMaterials.manufacture(player, builder, station, demand);
                h.assertTrue(drawer.countItem(IRON_INGOT) == 4 && drawer.countItem(sheet) == 1 && worker.batches() == 1
                    && !builder.dispatchPaid() && !worker.dispatchPaid() && builder.batches() == 0, "extra charge after fulfillment");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void keepOtherLotsBoardsForPlacementUntilCanceled(GameTestHelper h) {
        adjacentLots(h, false);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void kilnRequestKeepsOtherPartsForTheirOwnLot(GameTestHelper h) {
        adjacentLots(h, true);
    }

    private static void adjacentLots(GameTestHelper h, boolean firing) {
        var level = h.getLevel();
        GolemWorkstation station;
        if (firing) {
            var plant = AdvancedWorksGameTests.plant(h, new BlockPos(4, 3, 4), 128);
            plant.cobbleEnabled = plant.deepslateEnabled = plant.refiningEnabled = false;
            station = plant;
        } else station = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var table = station.drawer(level);
        var first = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var second = ArtisanGolemGameTests.artisan(h, table, Direction.WEST);
        var alice = VillageBoardGameTests.viewer(level, firing ? "GlassLot" : "FrontLot");
        var bob = VillageBoardGameTests.viewer(level, firing ? "CogLot" : "RearLot");
        var at = table.getBlockPos();
        for (var owner : List.of(alice, bob)) {
            owner.setPos(at.west().getCenter());
            CommissionRewardGameTests.login(owner);
            level.addNewPlayer(owner);
        }
        var a = new ConstructionSupply.Site(alice.getUUID(), UUID.randomUUID(), level.dimension().location(), at.north(2), Direction.NORTH);
        var b = new ConstructionSupply.Site(bob.getUUID(), UUID.randomUUID(), level.dimension().location(), at.south(2), Direction.SOUTH);
        boolean[] authorized = {true};
        var exact = new ConstructionProduction.Request(a, List.of(List.of(OAK_PLANKS), List.of(firing ? GLASS : SHROOMLIGHT)),
            (p,w,s) -> authorized[0]);
        var cog = item("create:cogwheel");
        var demand = new ConstructionProduction.Request(b, List.of(List.of(cog)), (p,w,s) -> true);
        put(table, "minecraft:oak_planks", 1);
        put(table, "create:shaft", 1);
        if (firing) put(table, "minecraft:sand", 1);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(station.holdsWorkerLease(first.workerId())
                && station.holdsWorkerLease(second.workerId()) && first.workRpm() != 0 && second.workRpm() != 0
                && (!(station instanceof AdvancedRefineryEntity plant)
                    || plant.getSpeed() != 0 && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED)), "drive and kiln heat"))
            .thenExecute(() -> {
                String wait = ConstructionMaterials.manufacture(alice, first, station, exact);
                if (firing) h.assertTrue(wait.contains("refinery kiln"), wait);
                String status = ConstructionMaterials.manufacture(bob, second, station, demand);
                h.assertTrue(!second.dispatchPaid() && table.countItem(OAK_PLANKS) == 1, "spent other lot's plank " + status);
                authorized[0] = false;
                bob.getAbilities().mayBuild = false;
                status = ConstructionMaterials.manufacture(bob, second, station, demand);
                h.assertTrue(!second.dispatchPaid() && table.countItem(OAK_PLANKS) == 1, "spent after loss of access " + status);
                bob.getAbilities().mayBuild = true;
                status = ConstructionMaterials.manufacture(bob, second, station, demand);
                h.assertTrue(second.pendingUnits(new ItemStack(cog)) == 1 && table.countItem(OAK_PLANKS) == 0, status);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(cog) == 1, second.status()))
            .thenExecute(() -> {
                h.assertTrue(first.batches() == 0 && second.batches() == 1, "wrong worker");
                if (firing) h.assertTrue(table.countItem(SAND) == 1 && table.countItem(GLASS) == 0, "canceled firing charged");
                for (var owner : List.of(alice, bob)) level.removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void secondLotSeesPaidAlternativeAcrossReloadAndBlockedDelivery(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var first = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var second = ArtisanGolemGameTests.artisan(h, table, Direction.WEST);
        var player = VillageBoardGameTests.viewer(level, "SharedTimber");
        var pos = table.getBlockPos();
        player.setPos(pos.west().getCenter());
        var a = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), pos.north(2), Direction.NORTH);
        var b = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), pos.south(2), Direction.SOUTH);
        var exact = new ConstructionProduction.Request(a, List.of(List.of(DARK_OAK_PLANKS)), (p,w,s) -> true);
        var open = new ConstructionProduction.Request(b, List.of(List.of(SPRUCE_PLANKS, DARK_OAK_PLANKS)), (p,w,s) -> true);
        var locked = new ConstructionProduction.Request(b, List.of(List.of(SPRUCE_PLANKS)), (p,w,s) -> true);
        put(table, "minecraft:dark_oak_log", 1);
        put(table, "minecraft:spruce_log", 1);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(table.holdsWorkerLease(first.workerId())
                && table.holdsWorkerLease(second.workerId()) && first.workRpm() != 0 && second.workRpm() != 0, "drive"))
            .thenExecute(() -> {
                ConstructionMaterials.manufacture(player, first, table, exact);
                var status = ConstructionMaterials.manufacture(player, second, table, open);
                h.assertTrue(first.pendingUnits(new ItemStack(DARK_OAK_PLANKS)) == 4 && status.contains("paid")
                    && table.countItem(SPRUCE_LOG) == 1 && !second.dispatchPaid(), "missed incoming alternative " + status);
                h.assertTrue(locked.quote(player, second, table).step() != null, "incoming alternative overrode a locked finish");
                var motor = first.getBlockPos().south();
                level.removeBlock(motor, false);
                first.loadCustomOnly(first.saveCustomOnly(level.registryAccess()), level.registryAccess());
                for (int i = 0; i < table.drawerSlots(); i++) {
                    int slot = ProjectTableEntity.GRID + i;
                    if (!table.drawerPreview(slot).isEmpty()) continue;
                    var filler = new ItemStack(BOOK, 64);
                    filler.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Full " + i));
                    table.setItem(slot, filler);
                }
                h.runAfterDelay(3, () -> RollCrusherGameTests.motor(level, motor, Direction.NORTH, 256));
            }).thenWaitUntil(() -> h.assertTrue(first.status().contains("Output full"), first.status()))
            .thenExecute(() -> {
                var waiting = ConstructionMaterials.manufacture(player, second, table, open);
                h.assertTrue(waiting.contains("paid") && table.countItem(SPRUCE_LOG) == 1
                    && table.countItem(DARK_OAK_PLANKS) == 0 && !second.dispatchPaid(), waiting);
                h.assertTrue(table.tryWithdrawMatching(s -> s.is(BOOK), 64).getCount() == 64, "need one free address");
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(DARK_OAK_PLANKS) == 4, first.status()))
            .thenExecute(() -> {
                ConstructionMaterials.manufacture(player, second, table, open);
                h.assertTrue(first.batches() == 1 && second.batches() == 0 && !second.dispatchPaid()
                    && table.countItem(SPRUCE_LOG) == 1 && table.countItem(DARK_OAK_LOG) == 0
                    && table.countItem(DARK_OAK_PLANKS) == 4, "blocked or replayed work was lost or duplicated");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void upgradeGlassIsOneChargeDespiteContinuousSetting(GameTestHelper h) {
        var level = h.getLevel();
        var station = AdvancedWorksGameTests.plant(h, new BlockPos(4, 3, 4), 128);
        station.refiningEnabled = station.cobbleEnabled = station.deepslateEnabled = false;
        var table = station.table();
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        builder.configureProduction(new ProductionSettings(ProductionPolicy.CONTINUOUS, 1));
        var owner = VillageBoardGameTests.viewer(level, "GlassOrder");
        var ground = table.getBlockPos().east(2);
        owner.setPos(ground.getCenter());
        CommissionRewardGameTests.login(owner);
        level.addNewPlayer(owner);
        var lot = new ConstructionSupply.Site(owner.getUUID(), UUID.randomUUID(), level.dimension().location(), ground, Direction.EAST);
        boolean[] current = {true};
        var drawing = new ConstructionProduction.Request(lot, List.of(List.of(GLASS)), (p,w,s) -> current[0]);
        put(table, "minecraft:sand", 12);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(station.holdsWorkerLease(builder.workerId()) && builder.workRpm() != 0, "drive"))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(owner, builder, station, drawing);
                h.assertTrue(status.contains("Glass"), status);
                current[0] = false;
            }).thenExecuteAfter(15, () -> {
                h.assertTrue(table.countItem(SAND) == 12, "stale glass charge, sand left " + table.countItem(SAND));
                current[0] = true;
            }).thenWaitUntil(() -> {
                var status = ConstructionMaterials.manufacture(owner, builder, station, drawing);
                h.assertTrue(table.countItem(GLASS) >= 1, status);
            }).thenIdle(35).thenExecute(() -> {
                h.assertTrue(table.countItem(SAND) == 11 && table.countItem(GLASS) == 1
                    && builder.personalProduction().policy() == ProductionPolicy.CONTINUOUS,
                    "glass overrun " + table.countItem(GLASS) + ", sand " + table.countItem(SAND));
                level.removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void glassNamesMissingReservoirsAndHeatBeforeOneCharge(GameTestHelper h) {
        var level = h.getLevel();
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(4, 3, 4), 128);
        plant.refiningEnabled = plant.cobbleEnabled = plant.deepslateEnabled = false;
        var drawer = plant.table();
        var builder = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var owner = VillageBoardGameTests.viewer(level, "ColdKiln");
        var at = plant.getBlockPos().east(2);
        owner.setPos(at.getCenter());
        CommissionRewardGameTests.login(owner);
        level.addNewPlayer(owner);
        var site = new ConstructionSupply.Site(owner.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.NORTH);
        var order = new ConstructionProduction.Request(site, List.of(List.of(GLASS)), (p,w,s) -> true);
        var heat = plant.getBlockPos().below();
        level.removeBlock(heat, false);
        var water = plant.water.drain(1, FluidAction.EXECUTE);
        var lava = plant.lava.drain(1, FluidAction.EXECUTE);
        put(drawer, "minecraft:sand", 2);
        java.util.function.Consumer<String> check = expected -> {
            var status = ConstructionMaterials.manufacture(owner, builder, plant, order);
            h.assertTrue(status.contains("Glass") && status.contains(expected) && drawer.countItem(SAND) == 2
                && plant.kilnItems() == 0 && drawer.countItem(GLASS) == 0, status);
        };
        var motor = plant.getBlockPos().west();
        level.removeBlock(motor, false);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(plant.holdsWorkerLease(builder.workerId())
                && builder.workRpm() != 0 && plant.getSpeed() == 0, "only the Artisan should have power"))
            .thenExecute(() -> {
                check.accept("Power the refinery shaft");
                RollCrusherGameTests.motor(level, motor, Direction.EAST, 128);
            }).thenWaitUntil(() -> h.assertTrue(plant.getSpeed() != 0, "waiting for refinery drive"))
            .thenExecute(() -> check.accept("water to 1,000 mB"))
            .thenExecuteAfter(5, () -> {
                plant.water.fill(water, FluidAction.EXECUTE);
                check.accept("lava to 1,000 mB");
            }).thenExecuteAfter(5, () -> {
                plant.lava.fill(lava, FluidAction.EXECUTE);
                check.accept("Heat the refinery");
            }).thenExecuteAfter(5, () -> {
                level.setBlockAndUpdate(heat, SolarThermalContent.HEARTH.get().defaultBlockState());
            }).thenWaitUntil(() -> {
                if (drawer.countItem(GLASS) == 0) ConstructionMaterials.manufacture(owner, builder, plant, order);
                h.assertTrue(drawer.countItem(GLASS) == 1, plant.status());
            }).thenExecuteAfter(10, () -> {
                h.assertTrue(drawer.countItem(SAND) == 1 && drawer.countItem(GLASS) == 1 && plant.kilnItems() == 0, "wrong payment");
                level.removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void refineryReloadDropsUnpaidRequestsAndKeepsPaidWork(GameTestHelper h) {
        var level = h.getLevel();
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(4, 3, 4), 128);
        plant.refiningEnabled = plant.cobbleEnabled = plant.deepslateEnabled = false;
        var drawer = plant.table();
        var builder = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
        var press = AdvancedWorksGameTests.golem(h, drawer, false, Direction.WEST);
        var owner = VillageBoardGameTests.viewer(level, "RenewBill");
        var at = plant.getBlockPos().west(2);
        owner.setPos(at.getCenter());
        CommissionRewardGameTests.login(owner);
        level.addNewPlayer(owner);
        var site = new ConstructionSupply.Site(owner.getUUID(), UUID.randomUUID(), level.dimension().location(), at, Direction.WEST);
        var sheet = item("create:iron_sheet");
        var order = new ConstructionProduction.Request(site, List.of(List.of(GLASS), List.of(sheet)), (p,w,s) -> true);
        var regs = level.registryAccess();
        Runnable reload = () -> {
            // As in ConstructionGolemGameTests, reconnect the test motors after the
            // block entities load. Loading them alone doesn't rebuild Create's network.
            var drive = plant.getBlockPos().west();
            var artisanDrive = builder.getBlockPos().south();
            var pressDrive = press.getBlockPos().east();
            for (var pos : List.of(drive, artisanDrive, pressDrive)) level.removeBlock(pos, false);
            var station = plant.saveCustomOnly(regs);
            var maker = builder.saveCustomOnly(regs);
            var partner = press.saveCustomOnly(regs);
            plant.loadCustomOnly(station, regs);
            builder.loadCustomOnly(maker, regs);
            press.loadCustomOnly(partner, regs);
            h.runAfterDelay(3, () -> {
                RollCrusherGameTests.motor(level, drive, Direction.EAST, 128);
                RollCrusherGameTests.motor(level, artisanDrive, Direction.NORTH, 256);
                RollCrusherGameTests.motor(level, pressDrive, Direction.WEST, 128);
            });
        };
        put(drawer, "minecraft:sand", 2);
        put(drawer, "minecraft:iron_ingot", 2);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(plant.holdsWorkerLease(builder.workerId())
                && plant.holdsWorkerLease(press.workerId()) && press.workRpm() != 0 && builder.workRpm() != 0
                && plant.getSpeed() != 0 && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED),
                "waiting for kiln drive and heat"))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(owner, builder, plant, order);
                h.assertTrue(status.contains("refinery kiln"), status);
                h.assertTrue(plant.portableNeedsDrive(), "missing kiln request before reload");
                reload.run();
                h.assertTrue(!plant.portableNeedsDrive(), "unpaid kiln request survived reload");
            }).thenExecuteAfter(15, () -> {
                h.assertTrue(drawer.countItem(SAND) == 2 && plant.kilnItems() == 0, "unpaid firing survived reload");
                var status = ConstructionMaterials.manufacture(owner, builder, plant, order);
                h.assertTrue(status.contains("refinery kiln"), "renewal " + status);
            }).thenWaitUntil(() -> h.assertTrue(plant.kilnItems() == 1, "waiting for paid sand"))
            .thenExecute(() -> {
                reload.run();
                h.assertTrue(plant.kilnItems() == 1 && drawer.countItem(SAND) == 1, "paid firing lost on reload");
            }).thenWaitUntil(() -> {
                if (drawer.countItem(GLASS) == 0) ConstructionMaterials.manufacture(owner, builder, plant, order);
                h.assertTrue(drawer.countItem(GLASS) == 1, "glass delivery");
            }).thenExecute(() -> {
                var quote = order.quote(owner, builder, plant);
                h.assertTrue(quote.maker() == press, quote.status());
                ConstructionMaterials.manufacture(owner, builder, plant, order);
                reload.run();
            }).thenExecuteAfter(15, () -> {
                h.assertTrue(drawer.countItem(IRON_INGOT) == 2 && !press.dispatchPaid(), "unpaid partner survived reload");
                ConstructionMaterials.manufacture(owner, builder, plant, order);
            }).thenWaitUntil(() -> h.assertTrue(press.pendingUnits(new ItemStack(sheet)) == 1, press.status()))
            .thenExecute(() -> {
                reload.run();
                var pending = plant.activeWorkerLeases().stream()
                    .mapToLong(w -> w.pending().getOrDefault(BuiltInRegistries.ITEM.getKey(sheet), 0L)).sum();
                h.assertTrue(pending == 1 && press.pendingUnits(new ItemStack(sheet)) == 1, "lost paid sheet");
            }).thenWaitUntil(() -> h.assertTrue(builder.workRpm() != 0, "waiting for restored Artisan drive"))
            .thenExecute(() -> {
                var quote = order.quote(owner, builder, plant);
                h.assertTrue(quote.part() == sheet && quote.quantity() == 1 && quote.step() == null, quote.status());
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(sheet) == 1, press.status()))
            .thenExecuteAfter(15, () -> {
                var status = ConstructionMaterials.manufacture(owner, builder, plant, order);
                h.assertTrue(drawer.countItem(SAND) == 1 && drawer.countItem(GLASS) == 1 && plant.kilnItems() == 0
                    && drawer.countItem(IRON_INGOT) == 1 && drawer.countItem(sheet) == 1 && press.batches() == 1
                    && builder.batches() == 0 && drawer.coordinator().size() == 0 && !press.dispatchPaid(), status);
                level.removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 550)
    public static void linkedSawFeedsUpgradeWithoutAnExtraLocalCraft(GameTestHelper h) {
        var level = h.getLevel();
        var mill = WorkshopLot.of(VillageBlueprint.SAWMILL, h.absolutePos(new BlockPos(11, 1, 7)), Direction.SOUTH);
        var line = WorkshopStreetGameTests.manualSaw(h, mill, DARK_OAK_PLANKS);
        var pipe = line.goods().getBlockPos().south();
        var at = pipe.south();
        for (var pos : List.of(pipe, at, at.east(), at.east(2)))
            h.assertTrue(level.isEmptyBlock(pos), "test would replace a working part");
        level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var route = (CopperlineConduitEntity) level.getBlockEntity(pipe);
        route.port(ConduitDomain.ITEM, Direction.NORTH).extract = true;
        route.port(ConduitDomain.ITEM, Direction.SOUTH).insert = true;
        route.portsChanged();
        level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(at);
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.WEST);
        var player = VillageBoardGameTests.viewer(level, "SawSupply");
        player.setPos(at.getCenter());
        var site = new ConstructionSupply.Site(player.getUUID(), UUID.randomUUID(), level.dimension().location(), at.south(2), Direction.SOUTH);
        var drawing = new ConstructionProduction.Request(site, java.util.Collections.nCopies(5, List.of(DARK_OAK_PLANKS)), (p,w,s) -> true);
        line.in().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
        line.supply().setItem(0, new ItemStack(STRIPPED_DARK_OAK_LOG));
        put(table, "minecraft:dark_oak_log", 2);
        h.startSequence().thenExecuteAfter(60, () -> {
            // Quote an alternative bill that needs the same supplier one recipe deeper.
            var slabs = new ConstructionProduction.Request(site, List.of(List.of(DARK_OAK_SLAB)), (p,w,s) -> true);
            var alternative = slabs.quote(player, builder, table);
            h.assertTrue(alternative.step() == null && alternative.status().contains("Need 3 Dark Oak Planks")
                && alternative.status().contains("Feed funnel paused"), alternative.status());
            var status = ConstructionMaterials.manufacture(player, builder, table, drawing);
            h.assertTrue(status.equals("To drawer · Need 5 Dark Oak Planks · Feed funnel paused")
                && !builder.dispatchPaid() && table.countItem(DARK_OAK_LOG) == 2, status);
            line.in().policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
        }).thenWaitUntil(() -> {
            var status = ConstructionMaterials.manufacture(player, builder, table, drawing);
            h.assertTrue(table.countItem(DARK_OAK_PLANKS) == 6, status);
        }).thenExecute(() -> {
            var quote = drawing.quote(player, builder, table);
            h.assertTrue(quote.step() == null && quote.part() == null && builder.batches() == 0 && !builder.dispatchPaid()
                && table.countItem(DARK_OAK_LOG) == 2 && line.supply().isEmpty() && line.goods().isEmpty()
                && line.in().buffered() == 0 && line.out().buffered() == 0, quote.status());
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 450)
    public static void twoLogsCoverFiveUpgradeBoards(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var owner = VillageBoardGameTests.viewer(level, "TimberBill");
        var ground = table.getBlockPos().east(2);
        owner.setPos(ground.getCenter());
        var lot = new ConstructionSupply.Site(owner.getUUID(), UUID.randomUUID(), level.dimension().location(), ground, Direction.SOUTH);
        var drawing = new ConstructionProduction.Request(lot, java.util.Collections.nCopies(5, List.of(DARK_OAK_PLANKS)), (p,w,s) -> true);
        put(table, "minecraft:dark_oak_log", 1);
        put(table, "minecraft:oak_planks", 5);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(builder.workRpm() != 0 && table.holdsWorkerLease(builder.workerId()), "drive"))
            .thenExecute(() -> {
                var ready = ConstructionMaterials.manufacture(owner, builder, table, drawing);
                h.assertTrue(builder.pendingUnits(new ItemStack(DARK_OAK_PLANKS)) == 4, ready);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(DARK_OAK_PLANKS) == 4, builder.status()))
            .thenExecute(() -> {
                var shortage = ConstructionMaterials.manufacture(owner, builder, table, drawing);
                h.assertTrue(!builder.dispatchPaid() && shortage.startsWith("1 more Dark Oak Planks → drawer")
                    && shortage.contains("Supply 1 × Dark Oak Log") && table.countItem(OAK_PLANKS) == 5, shortage);
                put(table, "minecraft:dark_oak_log", 1);
                var next = ConstructionMaterials.manufacture(owner, builder, table, drawing);
                h.assertTrue(builder.pendingUnits(new ItemStack(DARK_OAK_PLANKS)) == 4, next);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(DARK_OAK_PLANKS) == 8, builder.status()))
            .thenExecute(() -> {
                ConstructionMaterials.manufacture(owner, builder, table, drawing);
                h.assertTrue(builder.batches() == 2 && !builder.dispatchPaid() && table.countItem(OAK_PLANKS) == 5
                    && table.countItem(DARK_OAK_LOG) == 0 && table.coordinator().size() == 0, "overpaid or used wrong finish");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 450)
    public static void qualifiedPartnerRechecksBeforePayment(GameTestHelper h) {
        var level = h.getLevel();
        var station = CoordinatorGameTests.station(h);
        var table = station.table();
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var press = AdvancedWorksGameTests.golem(h, table, false, Direction.WEST);
        var owner = VillageBoardGameTests.viewer(level, "SawPartner");
        var ground = table.getBlockPos().west(2);
        owner.setPos(ground.getCenter());
        CommissionRewardGameTests.login(owner);
        level.addNewPlayer(owner);
        var lot = new ConstructionSupply.Site(owner.getUUID(), UUID.randomUUID(), level.dimension().location(), ground, Direction.NORTH);
        var sheet = item("create:iron_sheet");
        boolean[] valid = {true};
        var drawing = new ConstructionProduction.Request(lot, List.of(List.of(sheet)), (p,w,s) -> valid[0]);
        put(table, "minecraft:iron_ingot", 3);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(station.holdsWorkerLease(builder.workerId())
                && station.holdsWorkerLease(press.workerId()) && press.workRpm() != 0 && builder.workRpm() != 0, "drive"))
            .thenExecute(() -> {
                var quote = drawing.quote(owner, builder, station);
                h.assertTrue(quote.maker() == press, quote.status());
                ConstructionMaterials.manufacture(owner, builder, station, drawing);
                valid[0] = false;
            }).thenExecuteAfter(12, () -> {
                h.assertTrue(table.countItem(IRON_INGOT) == 3 && !press.dispatchPaid(), "paid on stale assignment");
                valid[0] = true;
                ConstructionMaterials.manufacture(owner, builder, station, drawing);
                put(table, "create:iron_sheet", 1);
            }).thenExecuteAfter(12, () -> {
                h.assertTrue(table.countItem(IRON_INGOT) == 3 && !press.dispatchPaid(), "ignored player help");
                table.tryWithdrawMatching(s -> s.is(sheet), 1);
                ConstructionMaterials.manufacture(owner, builder, station, drawing);
            }).thenWaitUntil(() -> h.assertTrue(press.pendingUnits(new ItemStack(sheet)) == 1, press.status()))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(owner, builder, station, drawing);
                h.assertTrue(status.contains("paid") && !builder.dispatchPaid(), status);
                valid[0] = false;
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(sheet) == 1, press.status()))
            .thenExecute(() -> {
                h.assertTrue(table.countItem(IRON_INGOT) == 2 && press.batches() == 1 && builder.batches() == 0
                    && table.coordinator().size() == 0 && press.stationJob() == null, "partner paid twice or lost paid goods");
                level.removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }).thenSucceed();
    }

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
        var parts = new ConstructionProduction.Request(lot, List.of(List.of(cog)), (p, w, s) -> true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(worker.workRpm() != 0 && station.holdsWorkerLease(worker.workerId()), "drive"))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(player, worker, station, parts);
                h.assertTrue(worker.pendingUnits(new ItemStack(shaft)) == 8 && drawer.countItem(alloy) == 0
                    && drawer.countItem(shaft) == 0 && drawer.countItem(OAK_PLANKS) == 1, "unpaid shaft batch " + status);
                ConstructionMaterials.manufacture(player, worker, station, parts);
                h.assertTrue(worker.pendingUnits(new ItemStack(shaft)) == 8, "duplicate promise");
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(shaft) == 8, worker.status()))
            .thenExecute(() -> {
                var status = ConstructionMaterials.manufacture(player, worker, station, parts);
                h.assertTrue(worker.pendingUnits(new ItemStack(cog)) == 1 && drawer.countItem(shaft) == 7
                    && drawer.countItem(OAK_PLANKS) == 0, "cog payment " + status);
            }).thenWaitUntil(() -> h.assertTrue(drawer.countItem(cog) == 1, worker.status()))
            .thenExecute(() -> {
                ConstructionMaterials.manufacture(player, worker, station, parts);
                h.assertTrue(worker.batches() == 2 && !worker.dispatchPaid() && drawer.countItem(shaft) == 7
                    && drawer.countItem(cog) == 1 && drawer.coordinator().size() == 0, "surplus or queue drift");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 500)
    public static void builderUsesOwnersLessonAndOnlyPlainFabricationParts(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var builder = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var owner = VillageBoardGameTests.viewer(level, "KilnParts");
        var ground = table.getBlockPos().east(2);
        owner.setPos(ground.getCenter());
        var lot = new ConstructionSupply.Site(owner.getUUID(), UUID.randomUUID(), level.dimension().location(), ground, Direction.SOUTH);
        var kiln = item("coppermine:integrated_kiln");
        var drawing = new ConstructionProduction.Request(lot, List.of(List.of(kiln)), (p,w,s) -> true);
        var named = new ItemStack(CHEST);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Keep me"));
        h.assertTrue(table.depositDrawer(-1, named.copy(), false).isEmpty(), "named fixture");
        var profile = IndustrialProfile.active(level.getServer());
        var bill = new LinkedHashMap<String, Integer>();
        bill.put("minecraft:chest", profile == IndustrialProfile.EASY ? 2 : 3);
        bill.put("minecraft:hopper", profile == IndustrialProfile.EASY ? 1 : 3);
        bill.put("minecraft:furnace", 1);
        switch (profile) {
            case EASY, NORMAL -> bill.put("minecraft:copper_ingot", 2);
            case EXPERT -> {
                bill.put("coppermine:pressure_frame", 1);
                bill.put("coppermine:thermal_regulator", 1);
            }
            case EXTREME -> {
                bill.put("coppermine:frame_bank", 1);
                bill.put("coppermine:regulator_bank", 1);
            }
        }
        bill.forEach((id, n) -> put(table, id, n));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(builder.workRpm() != 0 && table.holdsWorkerLease(builder.workerId()), "drive"))
            .thenExecute(() -> {
                var refusal = ConstructionMaterials.manufacture(owner, builder, table, drawing);
                h.assertTrue(!builder.dispatchPaid() && table.physicalSupply(named) == 1, refusal);
                bill.forEach((id, n) -> h.assertTrue(table.physicalSupply(new ItemStack(item(id))) == n, id + " before lesson"));
                Copperline.data(owner).putInt("FabricationKnowledge", IntegrationPlan.Mastery.KILN.bit);
                var status = ConstructionMaterials.manufacture(owner, builder, table, drawing);
                h.assertTrue(builder.pendingUnits(new ItemStack(kiln)) == 1, status);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(kiln) == 1, builder.status()))
            .thenExecute(() -> {
                bill.forEach((id, n) -> h.assertTrue(table.physicalSupply(new ItemStack(item(id))) == 0, id + " after payment"));
                h.assertTrue(table.physicalSupply(named) == 1 && builder.batches() == 1
                    && table.coordinator().size() == 0, "paid without changing the named chest");
            })
            .thenSucceed();
    }
}
