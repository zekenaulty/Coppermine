package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import dev.zythis.coppermine.SawmillStockGameTests.Yard;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SawmillForestryGameTests {
    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 6100)
    public static void twoCropsFeedTheBladeWhileTheArtisanCrafts(GameTestHelper h) {
        var yard = new Yard(h);
        yard.install(5);
        var tree = (GardenPotEntity) yard.at(1, 7);
        var gardener = (GardenerGolemEntity) yard.at(0, 7);
        var artisan = (ArtisanGolemEntity) yard.at(-1, 6);
        var crew = (ProjectTableEntity) yard.at(0, 6);
        var order = (ProjectTableEntity) yard.at(2, 6);
        var saw = (SawBlockEntity) yard.at(1, 2);
        var feed = (BarrelBlockEntity) yard.at(1, 0);
        var stock = (BarrelBlockEntity) yard.at(1, 5);
        yard.level.setBlockAndUpdate(yard.lot.local(-1, 1, 7), Blocks.BARREL.defaultBlockState());
        var neighbor = (BarrelBlockEntity) yard.at(-1, 7);
        neighbor.setItem(0, new ItemStack(Items.OAK_LOG, 12));
        class Crop {
            int logs;

            void count() {
                int crop = crew.countItem(Items.OAK_LOG) - (logs == 0 ? 0 : 1);
                h.assertTrue(crop >= 4 && crop <= 6, "unexpected crop " + crop);
                logs += crop;
            }

            void settled() {
                h.assertTrue(stock.countItem(Items.OAK_PLANKS) == 1 && order.countItem(Items.OAK_PLANKS) == (logs - 1) * 6 - 1,
                    "unbalanced planks from " + logs + " logs");
                h.assertTrue(feed.isEmpty() && saw.inventory.isEmpty() && crew.countItem(Items.OAK_LOG) == 1,
                    "work left in line or reserve lost");
            }
        }
        var crop = new Crop();
        h.startSequence().thenIdle(90).thenExecute(() -> {
            yard.commission();
            yard.choose("tree_log_build");
            h.assertTrue(tree.setSoil(new ItemStack(Items.DIRT)) && tree.plant(new ItemStack(Items.OAK_SAPLING))
                && tree.pour(1000) == 1000 && tree.ticksLeft() == 1800, "planting");
        }).thenWaitUntil(() -> h.assertTrue(gardener.harvests() == 1, "first harvest"))
        .thenExecute(crop::count).thenWaitUntil(() -> h.assertTrue(!saw.inventory.isEmpty(), "surplus never reached blade"))
        .thenExecute(() -> {
            artisan.select(new ItemStack(Items.BIRCH_PLANKS), ResourceLocation.withDefaultNamespace("birch_planks"));
            artisan.configureProduction(ProductionSettings.CONTINUOUS);
            AdvancedWorksGameTests.put(crew, "minecraft:birch_wood", 4);
        }).thenWaitUntil(() -> h.assertTrue(crew.countItem(Items.BIRCH_PLANKS) == 16, "independent craft"))
        .thenWaitUntil(crop::settled).thenWaitUntil(() -> h.assertTrue(gardener.harvests() == 2, "second harvest"))
        .thenExecute(crop::count).thenWaitUntil(crop::settled).thenExecute(() -> yard.choose("log_build"))
        .thenWaitUntil(() -> h.assertTrue(gardener.harvests() == 3, "third harvest")).thenIdle(220).thenExecute(() -> {
            h.assertTrue(crew.countItem(Items.OAK_LOG) >= 5 && neighbor.countItem(Items.OAK_LOG) == 12
                && tree.plant().is(Items.OAK_SAPLING) && tree.water() == 1000, "lost planting, reserve or adjacent stock");
            h.assertTrue(feed.isEmpty() && stock.countItem(Items.OAK_PLANKS) == 1
                && order.countItem(Items.OAK_PLANKS) == (crop.logs - 1) * 6 - 1, "disabled surplus still moving");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_exotics", timeoutTicks = 1400)
    public static void earlierTrayCanSupplyLogsButCannotEarnAHarvest(GameTestHelper h) {
        var yard = new Yard(h);
        yard.install(4);
        var tree = (GardenPotEntity) yard.at(1, 7);
        var gardener = (GardenerGolemEntity) yard.at(0, 7);
        var crew = (ProjectTableEntity) yard.at(0, 6);
        var stock = (BarrelBlockEntity) yard.at(1, 5);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            yard.commission();
            yard.choose("tree_log_strip");
            h.assertTrue(tree.setSoil(new ItemStack(Items.DIRT)) && tree.plant(new ItemStack(Items.SPRUCE_SAPLING))
                && tree.ticksLeft() == 3600, "dry planting");
            for (int i = 0; i < 6; i++) h.assertTrue(tree.boneMeal(), "growth aid refused");
            h.assertTrue(tree.harvestIntoTray(yard.level), "missing staged tray");
            for (int i = 0; i < 27; i++) {
                var book = new ItemStack(Items.BOOK, 64);
                book.set(DataComponents.CUSTOM_NAME, Component.literal("Taken " + i));
                crew.setItem(ProjectTableEntity.GRID + i, book);
            }
        }).thenIdle(180).thenExecute(() -> {
            h.assertTrue(tree.hasOutputs() && crew.countItem(Items.BOOK) == 1728 && stock.isEmpty(), "overflow");
            yard.arm();
            for (int i = 0; i < 5; i++) crew.removeItem(ProjectTableEntity.GRID + i, 64);
        }).thenWaitUntil(() -> h.assertTrue(stock.countItem(Items.STRIPPED_SPRUCE_LOG) >= 3, "no timber from old tray"))
        .thenExecute(() -> {
            h.assertTrue(gardener.harvests() == 0 && !tree.hasOutputs() && crew.countItem(Items.SPRUCE_LOG) == 1
                && !WorkshopTrial.remaining(yard.level, yard.lot, yard.plan, yard.ticket).isEmpty(), "stale trial credit");
            WorkshopTrial.clear(yard.level, yard.lot, yard.plan, yard.ticket);
        }).thenSucceed();
    }
}
