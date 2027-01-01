package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import dev.zythis.coppermine.SawmillCut.Feed;
import dev.zythis.coppermine.SawmillStockGameTests.Yard;
import java.util.HashMap;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SawmillOrdersGameTests {
    // Drive and port fixtures stage settings. The batches below commission each target separately.
    static void configureStrip(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan) {
        var level = h.getLevel();
        var job = plan.routes().jobs().installed(level, lot, plan.stage()).getFirst();
        h.assertTrue(job.key().equals("log_strip"), "first job must teach a single cut");
        for (var target : job.targets()) PressingHouseGameTests.configure(level, target);
        h.assertTrue(WorkshopShipment.selection(level, lot, plan).equals(job.key()), "saw route not recognized");
    }

    static boolean idle(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        return level.getBlockEntity(lot.local(1, 1, 2)) instanceof SawBlockEntity saw && saw.inventory.isEmpty()
            && level.getBlockEntity(lot.local(1, 1, 3)) instanceof DepotBlockEntity depot && depot.getHeldItem().isEmpty()
            && level.getBlockEntity(lot.local(1, 3, 3)) instanceof BarrelBlockEntity buffer && buffer.isEmpty();
    }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 3100)
    public static void logs(GameTestHelper h) { species(h, Feed.LOG); }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 3100)
    public static void bark(GameTestHelper h) { species(h, Feed.WOOD); }

    @GameTest(template = "works_lot", batch = "sawmill_exotics", timeoutTicks = 2400)
    public static void stemsAndHyphae(GameTestHelper h) { species(h, Feed.NETHER); }

    @GameTest(template = "works_lot", batch = "sawmill_exotics", timeoutTicks = 900)
    public static void bambooBlocks(GameTestHelper h) { species(h, Feed.BAMBOO); }

    // Two different raw items can make the same board. The reserve is per product.
    private static void species(GameTestHelper h, Feed group) {
        var yard = new Yard(h);
        yard.install(3);
        var feed = (BarrelBlockEntity) yard.at(1, 0);
        var rear = (BarrelBlockEntity) yard.at(1, 5);
        var drawer = (ProjectTableEntity) yard.at(2, 6);
        var goals = new HashMap<Item, Integer>();
        for (var stock : group.stocks) goals.merge(stock.boards(), stock.yield(), Integer::sum);
        class Batch {
            void begin(String key) {
                if (!yard.inspect().job.key().equals(key)) yard.choose(key);
                yard.ready();
                yard.arm();
                int i = 0;
                for (var stock : group.stocks) feed.setItem(i++, new ItemStack(stock.raw()));
            }

            void verify() {
                yard.verify();
                h.assertTrue(feed.countItem(Items.OAK_SLAB) == 4 && feed.countItem(Items.STRIPPED_OAK_LOG) == 1,
                    "wrong or already cut feed was taken");
                for (var stock : group.stocks) h.assertTrue(feed.countItem(stock.raw()) == 0, "unpaid " + stock.raw());
            }
        }
        var batch = new Batch();
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(() -> {
            yard.commission();
            feed.setItem(12, new ItemStack(Items.OAK_SLAB, 4));
            feed.setItem(13, new ItemStack(Items.STRIPPED_OAK_LOG));
            batch.begin(group.key + "_strip");
        }).thenWaitUntil(() -> {
            for (var stock : group.stocks) h.assertTrue(rear.countItem(stock.stripped()) == 1, "strip " + stock);
        }).thenExecute(() -> {
            batch.verify();
            batch.begin(group.key + "_build");
        }).thenWaitUntil(() -> goals.forEach((item, count) ->
            h.assertTrue(drawer.countItem(item) == count - 1, "missing boards " + item)
        )).thenExecute(() -> {
            batch.verify();
            for (var stock : group.stocks) h.assertTrue(rear.countItem(stock.stripped()) == 1
                && rear.countItem(stock.boards()) == 1, "lost first shipment or reserve " + stock);
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 5700)
    public static void restartOakWithABusyReturn(GameTestHelper h) { refill(h, false); }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 5700)
    public static void refillSpruceAfterOutletPressure(GameTestHelper h) { refill(h, true); }

    private static void refill(GameTestHelper h, boolean building) {
        var yard = new Yard(h);
        if (!building) yard.install(1);
        yard.install(building ? 3 : 2);
        var saw = (SawBlockEntity) yard.at(1, 2);
        var feed = (BarrelBlockEntity) yard.at(1, 0);
        var depot = (DepotBlockEntity) yard.at(1, 3);
        var buffer = (BarrelBlockEntity) yard.level.getBlockEntity(yard.lot.local(1, 3, 3));
        var rear = (BarrelBlockEntity) yard.at(1, 5);
        var table = (ProjectTableEntity) yard.at(2, 6);
        var shaft = yard.lot.local(2, 1, 2);
        var axle = yard.level.getBlockState(shaft);
        var raw = building ? Items.SPRUCE_LOG : Items.OAK_LOG;
        var product = building ? Items.SPRUCE_PLANKS : Items.OAK_PLANKS;
        class Batch {
            void pay() {
                feed.setItem(0, new ItemStack(raw, 10));
            }

            void delivered(int total) {
                h.assertTrue(rear.countItem(product) == (building ? 1 : total)
                    && (!building || table.countItem(product) == total - 1), "missing boards or reserve " + total);
                h.assertTrue(feed.countItem(raw) == 0 && feed.countItem(Items.STICK) == 3 && saw.inventory.isEmpty()
                    && depot.getHeldItem().isEmpty() && buffer.isEmpty(), "line not clear");
                if (building) h.assertTrue(rear.countItem(Items.STONE) == 26 * 64, "lost stock");
                h.assertTrue(yard.level.getEntitiesOfClass(ItemEntity.class, AABB.of(yard.lot.bounds())).isEmpty(),
                    "dropped stock");
            }
        }
        var batch = new Batch();
        h.startSequence().thenIdle(90).thenExecute(() -> {
            yard.commission();
            yard.choose(building ? "log_build" : "log_boards");
            if (building) for (int i = 0; i < 27; i++) rear.setItem(i, new ItemStack(Items.STONE, 64));
            feed.setItem(1, new ItemStack(Items.STICK, 3));
            batch.pay();
        }).thenIdle(242).thenExecute(() -> {
            if (!building) yard.level.removeBlock(shaft, false);
        }).thenIdle(139).thenExecute(() -> {
            for (var part : List.of(feed, rear, buffer, depot, yard.at(1, 1), yard.at(1, 4),
                    yard.level.getBlockEntity(yard.lot.local(1, 2, 2)), yard.level.getBlockEntity(yard.lot.local(1, 2, 3))))
                WorkshopStorageGameTests.reload(part);
        }).thenIdle(79).thenExecute(() -> {
            if (building) {
                h.assertTrue(depot.getHeldItem().is(product) && rear.countItem(Items.STONE) == 27 * 64,
                    "full outlet did not hold the cut");
                h.assertTrue(SawmillOrderGuide.read(yard.inspect()).fault().contains("rear barrel"), "jam hidden");
                rear.setItem(0, ItemStack.EMPTY);
            } else {
                h.assertTrue(saw.getSpeed() == 0, "shaft removal did not stop blade");
                yard.level.setBlockAndUpdate(shaft, axle);
            }
        }).thenWaitUntil(() -> batch.delivered(60)).thenExecute(batch::pay)
            .thenWaitUntil(() -> batch.delivered(120)).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 2000)
    public static void stoppedBladeAndNearbyArtisanAccountSeparately(GameTestHelper h) {
        var yard = new Yard(h);
        yard.install(5);
        var artisan = (ArtisanGolemEntity) yard.at(-1, 6);
        var crew = (ProjectTableEntity) yard.at(0, 6);
        var drawer = (ProjectTableEntity) yard.at(2, 6);
        var rear = (BarrelBlockEntity) yard.at(1, 5);
        var saw = (SawBlockEntity) yard.at(1, 2);
        var street = (BarrelBlockEntity) yard.at(1, 0);
        var shaft = yard.lot.local(2, 1, 2);
        var axle = yard.level.getBlockState(shaft);
        var neighbor = yard.lot.local(-1, 1, 7);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            yard.commission();
            yard.choose("log_boards");
            yard.level.removeBlock(shaft, false);
            artisan.commission(yard.owner);
            artisan.select(new ItemStack(Items.OAK_PLANKS), ResourceLocation.withDefaultNamespace("oak_planks"));
            artisan.configureProduction(ProductionSettings.NEW_ORDER);
            street.setItem(0, new ItemStack(Items.OAK_LOG, 4));
        }).thenIdle(480).thenExecute(() -> {
            var held = saw.inventory.getStackInSlot(0);
            h.assertTrue(saw.getSpeed() == 0 && held.is(Items.OAK_LOG) && held.getCount() == 1
                && street.countItem(Items.OAK_LOG) == 3 && artisan.fetched() == 0 && crew.countItem(Items.OAK_PLANKS) == 0,
                "stopped saw custody");
            // Same shortage, one matching substitute inside the Artisan's reach.
            h.assertTrue(yard.level.isEmptyBlock(neighbor), "occupied test position");
            yard.level.setBlockAndUpdate(neighbor, Blocks.BARREL.defaultBlockState());
            ((BarrelBlockEntity) yard.at(-1, 7)).setItem(0, new ItemStack(Items.STRIPPED_OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(crew.countItem(Items.OAK_PLANKS) == 4, "Artisan did not craft"))
        .thenExecute(() -> {
            h.assertTrue(artisan.fetched() == 1 && ((BarrelBlockEntity) yard.at(-1, 7)).isEmpty()
                && street.countItem(Items.OAK_LOG) == 3, "wrong Artisan source");
            yard.level.setBlockAndUpdate(shaft, axle);
            var change = new WorkshopActions.Change(BuildingSession.Action.JOB, 2);
            h.assertTrue(WorkshopActions.run(yard.owner, yard.inspect(), change, false).preview() == null
                && yard.inspect().job.key().equals("log_boards"), "switched under load");
        }).thenWaitUntil(() -> h.assertTrue(rear.countItem(Items.OAK_PLANKS) == 24 && idle(h, yard.lot), "short after restart"))
        .thenExecute(() -> yard.choose("log_build"))
        .thenWaitUntil(() -> h.assertTrue(drawer.countItem(Items.OAK_PLANKS) == 23, "missing delivery"))
        .thenExecute(() -> h.assertTrue(rear.countItem(Items.OAK_PLANKS) == 1 && crew.countItem(Items.OAK_PLANKS) == 4
            && artisan.fetched() == 1 && street.isEmpty(), "reserve or crew balance")).thenSucceed();
    }
}
