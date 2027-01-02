package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static net.minecraft.world.item.Items.REDSTONE;
import static net.minecraft.world.item.Items.REDSTONE_BLOCK;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A finished kit except for both batches of conduit. All payment and placement go through the Builder. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BuilderQuarryGameTests {
    private static final String BATCH = "builder_quarry";

    private static WorkshopBuilderGameTests.Site kit(GameTestHelper h, String name, boolean refinery) {
        var s = new WorkshopBuilderGameTests.Site(h, name, VillageBlueprint.SAWMILL, "timber", 5, Direction.SOUTH,
            false, false, new BlockPos(11, 1, 8), new BlockPos(18, 2, 10), refinery);
        s.anchor();
        h.assertTrue(s.bill.remove(item("coppermine:copperline_conduit")) == 10, "ten conduit positions");
        s.stock();
        s.put(item("create:copper_sheet"), 8);
        s.put(item("create:andesite_alloy"), 4);
        s.put(item("create:shaft"), 2);
        s.put(item("create:fluid_pipe"), 2);
        return s;
    }

    private static void add(WorkshopBuilderGameTests.Site s, ItemStack stack) {
        s.h.assertTrue(s.drawer.depositDrawer(-1, stack.copy(), false).isEmpty(), "stock " + stack);
    }

    private static void receipt(WorkshopBuilderGameTests.Site s, int batches, int grit) {
        var pipe = item("coppermine:copperline_conduit");
        var placed = s.cells(5).stream().filter(c -> !c.clearance()
            && s.level.getBlockState(s.lot.ground().offset(c.offset())).getBlock().asItem() == pipe).count();
        s.h.assertTrue(placed == 10 && s.count(pipe) == 6 && s.worker.batches() == batches, "ten placed, six spare");
        s.h.assertTrue(s.count(item("coppermine:redstone_grit")) == grit && s.count(REDSTONE) == 0, "dust cost");
        for (var id : List.of("create:copper_sheet", "create:andesite_alloy", "create:shaft", "create:fluid_pipe"))
            s.h.assertTrue(s.count(item(id)) == 0, "unpaid " + id);
    }

    private static ConstructionProduction.Quote quote(WorkshopBuilderGameTests.Site s, GolemWorkstation station) {
        var where = new ConstructionSupply.Site(s.player.getUUID(), s.id, s.level.dimension().location(),
            s.lot.ground(), s.lot.forward());
        return ConstructionProduction.next(s.level, station, s.worker, IntegrationPlan.Mastery.earned(s.player),
            where, List.of(List.of(item("coppermine:copperline_conduit"))));
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void exactGritAndPaidReload(GameTestHelper h) {
        var s = kit(h, "ExactGrit", false);
        s.put(item("coppermine:redstone_grit"), 8);
        s.assign();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.dispatchPaid()
            && s.count(item("coppermine:redstone_grit")) == 0 && Copperline.id("quarry_redstone").equals(s.worker.paidRecipe()), s.info()))
            .thenExecute(() -> {
                var waiting = quote(s, s.drawer);
                h.assertTrue(waiting.step() == null && waiting.status().contains("Waiting for paid Redstone"),
                    "second dust in flight " + waiting.status());
                var regs = s.level.registryAccess();
                var drive = s.worker.getBlockPos().south();
                s.level.removeBlock(drive, false);
                var station = s.drawer.saveCustomOnly(regs);
                var maker = s.worker.saveCustomOnly(regs);
                s.drawer.loadCustomOnly(station, regs);
                s.worker.loadCustomOnly(maker, regs);
                h.runAfterDelay(3, () -> RollCrusherGameTests.motor(s.level, drive, Direction.NORTH, 256));
            }).thenWaitUntil(s::built).thenExecute(() -> {
                receipt(s, 4, 0);
                h.assertTrue(s.drawer.physicalSupplyType(REDSTONE) == 0, "no duplicate dust");
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void spareGritStaysInDrawer(GameTestHelper h) {
        var s = kit(h, "SpareGrit", false);
        s.put(item("coppermine:redstone_grit"), 12);
        s.assign();
        h.startSequence().thenWaitUntil(s::built).thenExecute(() -> {
            receipt(s, 4, 4);
            h.assertTrue(s.drawer.physicalSupplyType(REDSTONE) == 0, "no extra dust");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void plainAheadOfQuarry(GameTestHelper h) { mixed(h, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void quarryAheadOfPlain(GameTestHelper h) { mixed(h, true); }

    private static void mixed(GameTestHelper h, boolean stampedFirst) {
        var s = kit(h, stampedFirst ? "StampFirst" : "PlainFirst", false);
        var dust = ConstructionProduction.quarryDust(s.level);
        h.assertTrue(!dust.isEmpty() && !dust.isComponentsPatchEmpty(), "loaded recipe");
        if (stampedFirst) add(s, dust);
        s.put(REDSTONE, 1);
        if (!stampedFirst) add(s, dust);
        s.assign();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.dispatchPaid(), s.info()))
            .thenExecute(() -> {
                h.assertTrue(s.count(REDSTONE) == 0 && s.drawer.physicalSupply(dust) == 1, "plain first");
                h.assertTrue(GolemSupplies.reservePlain(List.of(s.drawer), List.of(Ingredient.of(REDSTONE))) == null,
                    "no stamped payment outside the Builder quote");
            }).thenWaitUntil(s::built).thenExecute(() -> {
                receipt(s, 2, 0);
                h.assertTrue(s.drawer.physicalSupply(dust) == 0, "second batch paid with quarry dust");
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void protectedDustWaitsForResupply(GameTestHelper h) {
        var s = kit(h, "KeptDust", false);
        var dust = ConstructionProduction.quarryDust(s.level);
        var named = dust.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Souvenir"));
        var altered = dust.copy();
        altered.remove(DataComponents.LORE);
        add(s, named);
        add(s, altered);
        add(s, dust.copyWithCount(64));
        h.assertTrue(s.drawer.setReserveStacks(dust, 1), "reserve the stamped stack");
        s.assign();
        var id = s.worker.buildOrder().assignment();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.status().contains("Quarry Redstone also works")
                && s.worker.status().contains("Supply"), s.info()))
            .thenExecute(() -> {
                com.mojang.logging.LogUtils.getLogger().info("BUILDER_QUARRY shortage {}", s.worker.status());
                h.assertTrue(s.worker.batches() == 0 && !s.worker.dispatchPaid() && s.drawer.physicalSupply(dust) == 64,
                    "protected dust spent");
                add(s, dust.copyWithCount(2));
                h.assertTrue(id.equals(s.worker.buildOrder().assignment()), "same assignment");
            }).thenWaitUntil(s::built).thenExecute(() -> {
                receipt(s, 2, 0);
                h.assertTrue(s.drawer.physicalSupply(dust) == 64 && s.drawer.reserveStacks(dust) == 1
                    && s.drawer.physicalSupply(named) == 1 && s.drawer.physicalSupply(altered) == 1, "keepsakes and reserve");
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void quoteRespectsChangedStockAndPausedOrder(GameTestHelper h) {
        var s = kit(h, "QuoteDust", true);
        h.assertTrue(s.drawer.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "fit Coordinator");
        var dust = ConstructionProduction.quarryDust(s.level);
        add(s, dust);
        h.startSequence().thenIdle(30).thenExecute(() -> {
            var refinery = StationNavigationState.refinery(s.drawer);
            var first = quote(s, refinery);
            h.assertTrue(first.step() != null && first.step().recipe().equals(Copperline.id("copperline_conduit")), first.status());
            var stores = List.of(s.drawer);
            var tx = GolemSupplies.reservePlain(stores, first.payment());
            h.assertTrue(tx != null && ItemStack.isSameItemSameComponents(tx.paid(3), dust), "component identity");
            h.assertTrue(s.drawer.setReserveStacks(dust, 1), "protect quoted dust");
            h.assertTrue(!tx.commit() && GolemSupplies.reservePlain(stores, first.payment()) == null,
                "payment outlived supply change");
            s.put(REDSTONE, 1);
            h.assertTrue(GolemSupplies.reservePlain(stores, first.payment()) == null, "stale quote substituted plain dust");
            var row = WorkshopRequest.submit(s.player, s.drawer, new ItemStack(item("coppermine:copperline_conduit")), 8);
            h.assertTrue(row.order() > 0, row.message());
            var book = s.drawer.coordinator();
            book.pause(row.order(), true);
            var hold = quote(s, refinery);
            h.assertTrue(hold.step() == null && hold.status().contains("paused") && book.size() == 1
                && s.drawer.physicalSupply(dust) == 1 && s.count(REDSTONE) == 1 && s.count(item("create:copper_sheet")) == 8,
                hold.status());
            s.finish();
        });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 400)
    public static void oneRecipeCanSpendBothKindsOfDust(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var player = VillageBoardGameTests.viewer(level, "DustBlock");
        var at = table.getBlockPos().west(2);
        player.setPos(at.getCenter());
        var where = new ConstructionSupply.Site(player.getUUID(), java.util.UUID.randomUUID(),
            level.dimension().location(), at, Direction.NORTH);
        var request = new ConstructionProduction.Request(where, List.of(List.of(REDSTONE_BLOCK)), (p, w, s) -> true);
        var quarry = ConstructionProduction.quarryDust(level);
        h.assertTrue(table.depositDrawer(-1, quarry.copyWithCount(6), false).isEmpty(), "six stamped dust");
        AdvancedWorksGameTests.put(table, "minecraft:redstone", 4);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(table.holdsWorkerLease(worker.workerId())
            && worker.workRpm() != 0, "powered worker")).thenExecute(() -> {
                String status = ConstructionMaterials.manufacture(player, worker, table, request);
                h.assertTrue(worker.dispatchPaid() && table.physicalSupplyType(REDSTONE) == 1
                    && table.physicalSupply(quarry) == 1, status);
            }).thenWaitUntil(() -> h.assertTrue(table.countItem(REDSTONE_BLOCK) == 1, worker.status()))
            .thenExecute(() -> h.assertTrue(worker.batches() == 1 && table.physicalSupply(quarry) == 1, "single payment"))
            .thenSucceed();
    }
}
