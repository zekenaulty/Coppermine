package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** A change at the work surface must leave the registered machine and wheel in service. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopProcessGameTests {
    private static final class Shop {
        final GameTestHelper h;
        final ServerLevel level;
        final WorkshopPlan plan;
        final WorkshopLot lot;
        final BlockPos station, heat;
        final BlockEntity original;
        final CompoundTag ticket = new CompoundTag();

        Shop(GameTestHelper h, VillageBlueprint family, int stage, Direction facing) {
            this.h = h;
            level = h.getLevel();
            lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 1, 12)), facing);
            plan = WorkshopPlan.of(family, stage, stage == 2 ? "water" : "automatic");
            station = lot.local(1, 1, 2);
            heat = station.below();
            var starter = family.cells(lot.ground().above(), facing);
            for (var cell : starter) level.setBlockAndUpdate(cell.pos(), cell.sample(false));
            original = level.getBlockEntity(station.above(2));
            h.assertTrue(original != null, "no starter machine");
            boolean press = family == VillageBlueprint.PRESS_HOUSE;
            var socket = press ? station : heat;
            var fitting = starter.stream().filter(c -> c.pos().equals(socket)).findFirst().orElseThrow();
            if (press) {
                level.setBlockAndUpdate(station, Blocks.BARREL.defaultBlockState());
                h.assertFalse(VillageBlueprint.matches(level, fitting), "a barrel passed as a press work surface");
                level.setBlockAndUpdate(station, AllBlocks.BASIN.getDefaultState());
            } else {
                for (var bad : List.of(Blocks.MAGMA_BLOCK, Blocks.CAMPFIRE, Blocks.LAVA)) {
                    level.setBlock(heat, bad.defaultBlockState(), 2);
                    h.assertFalse(VillageBlueprint.matches(level, fitting), "unsafe heater " + bad);
                }
                for (var heater : List.of(SolarThermalContent.SOLAR_RECEIVER.get(), SolarThermalContent.HEARTH.get())) {
                    level.setBlockAndUpdate(heat, heater.defaultBlockState());
                    h.assertTrue(VillageBlueprint.matches(level, fitting), "rejected solar heater " + heater);
                }
                level.setBlockAndUpdate(heat, AllBlocks.BLAZE_BURNER.getDefaultState()
                    .setValue(BlazeBurnerBlock.HEAT_LEVEL, HeatLevel.SMOULDERING));
            }
            h.assertTrue(starter.stream().allMatch(c -> VillageBlueprint.matches(level, c)), "Tier I rejected the new fitting");
            for (int tier = 2; tier <= 5; tier++) {
                var route = tier == 2 ? "water" : tier == 3 ? "automatic" : WorkshopPlan.specialty(family);
                var part = WorkshopPlan.of(family, tier, route).plan().oriented(facing).stream()
                    .filter(c -> lot.ground().offset(c.offset()).equals(socket)).findFirst().orElseThrow();
                h.assertTrue(part.matches(level, socket), "lost the work surface at tier " + tier);
            }
            var cells = plan.plan().oriented(facing).stream().sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
            for (var cell : cells) {
                var at = lot.ground().offset(cell.offset());
                if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(level, at)) continue;
                h.assertTrue(level.isEmptyBlock(at) || at.equals(lot.drive(family)), "unexpected rebuild at " + at);
                level.setBlockAndUpdate(at, cell.sample());
            }
            for (var cell : cells) if (cell.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        }

        void ready() {
            h.assertTrue(level.getBlockEntity(station.above(2)) == original, "replaced the original machine");
            var issue = WorkshopTrial.check(level, lot, plan, true);
            h.assertTrue(issue.isEmpty(), "waiting to test " + issue);
        }

        void arm() {
            ready();
            WorkshopTrial.arm(level, lot, plan, ticket);
            h.assertFalse(WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(), "credited old work");
        }

        void verified() {
            var issue = WorkshopTrial.check(level, lot, plan, false);
            h.assertTrue(issue.isEmpty(), "workshop changed " + issue);
            var waiting = WorkshopTrial.remaining(level, lot, plan, ticket);
            h.assertTrue(waiting.isEmpty(), waiting);
            h.assertTrue(level.getBlockEntity(station.above(2)) == original, "lost the machine");
        }

        BasinBlockEntity basin() { return (BasinBlockEntity) level.getBlockEntity(station); }

        void fuel() {
            BlazeBurnerBlock.tryInsert(level.getBlockState(heat), level, heat, new ItemStack(Items.CHARCOAL), false, false, false);
            h.assertTrue(WorkshopHeat.at(level, heat).isAtLeast(HeatLevel.KINDLED), "burner never reached Kindled");
        }

        void charge(Item item, int count) {
            var rest = ItemHandlerHelper.insertItemStacked(basin().getInputInventory(), new ItemStack(item, count), false);
            h.assertTrue(rest.isEmpty(), "refused " + rest);
        }
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1000)
    public static void pressCompactsAChargeWithoutReplacingTheDrive(GameTestHelper h) {
        var shop = new Shop(h, VillageBlueprint.PRESS_HOUSE, 2, Direction.EAST);
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            shop.charge(Items.STONE, 1);
            h.assertFalse(WorkshopTrial.check(shop.level, shop.lot, shop.plan, true).isEmpty(), "armed a full Basin");
            h.assertTrue(shop.basin().getInputInventory().extractItem(0, 1, false).is(Items.STONE), "inspection spent the stone");
            shop.arm();
            shop.charge(Items.STONE, 2);
            shop.charge(Items.GRAVEL, 1);
        }).thenWaitUntil(() -> {
            h.assertTrue(OreAssayMachineGameTests.count(shop.basin().getOutputInventory(), Items.COBBLED_DEEPSLATE) == 1,
                "waiting for compacted deepslate");
            shop.verified();
        }).thenExecute(() -> {
            h.assertTrue(VillageSchematics.completed(shop.original, "pressing") == 0, "compaction earned a sheet receipt");
            var receipt = shop.original.getPersistentData().getCompound(WorkshopTrial.KEY);
            receipt.remove("ProcessBatch");
            h.assertFalse(WorkshopTrial.remaining(shop.level, shop.lot, shop.plan, shop.ticket).isEmpty(),
                "legacy sheet receipt accepted a Basin");
            receipt.putBoolean("ProcessBatch", true);
            shop.basin().getOutputInventory().extractItem(0, 1, false);
            shop.level.setBlockAndUpdate(shop.station, AllBlocks.DEPOT.getDefaultState());
            h.assertFalse(WorkshopTrial.remaining(shop.level, shop.lot, shop.plan, shop.ticket).isEmpty(),
                "a different work surface borrowed the last batch");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1000)
    public static void mixerAlloysOverASealedHeater(GameTestHelper h) {
        var shop = new Shop(h, VillageBlueprint.MIX_HOUSE, 2, Direction.SOUTH);
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            shop.arm();
            shop.charge(Items.COPPER_INGOT, 1);
            shop.charge(AllItems.ZINC_INGOT.get(), 1);
        }).thenIdle(100).thenExecute(() -> {
            h.assertTrue(shop.basin().getOutputInventory().isEmpty()
                && !WorkshopTrial.remaining(shop.level, shop.lot, shop.plan, shop.ticket).isEmpty(), "cold brass counted");
            shop.fuel();
        }).thenWaitUntil(() -> {
            h.assertTrue(OreAssayMachineGameTests.count(shop.basin().getOutputInventory(), AllItems.BRASS_INGOT.get()) == 2,
                "waiting for hot brass");
            shop.verified();
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1000)
    public static void pressShipsMeteredDeepslate(GameTestHelper h) {
        ship(h, VillageBlueprint.PRESS_HOUSE, Direction.NORTH, Items.COBBLED_DEEPSLATE, Items.GRAVEL, Items.STONE);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1000)
    public static void mixerShipsOnlyTheSelectedBrassBatch(GameTestHelper h) {
        ship(h, VillageBlueprint.MIX_HOUSE, Direction.WEST, AllItems.BRASS_INGOT.get(), Items.COPPER_INGOT, AllItems.ZINC_INGOT.get());
    }

    private static void ship(GameTestHelper h, VillageBlueprint family, Direction facing, Item result, Item first, Item last) {
        var shop = new Shop(h, family, 3, facing);
        boolean press = family == VillageBlueprint.PRESS_HOUSE;
        var outlet = (PrecisionExtractorEntity) shop.level.getBlockEntity(WorkshopBays.output(family).at(shop.lot));
        var inlet = (PrecisionExtractorEntity) shop.level.getBlockEntity(WorkshopBays.input(family).at(shop.lot));
        var supply = (BarrelBlockEntity) shop.level.getBlockEntity(inlet.getBlockPos().relative(inlet.output().getOpposite()));
        var goods = (BarrelBlockEntity) shop.level.getBlockEntity(outlet.getBlockPos().relative(outlet.output()));
        outlet.policy.ghosts[0] = new ItemStack(result);
        outlet.changed();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            outlet.policy.ghosts[1] = press ? AllItems.COPPER_SHEET.asStack() : new ItemStack(Items.DIRT);
            h.assertFalse(WorkshopTrial.check(shop.level, shop.lot, shop.plan, true).isEmpty(), "mixed filter passed");
            outlet.policy.ghosts[1] = ItemStack.EMPTY;
            if (!press) shop.fuel();
            shop.arm();
            outlet.policy.ghosts[0] = new ItemStack(Items.DIRT);
            h.assertFalse(WorkshopTrial.acceptedInput(inlet, last, 1), "foreign order accepted a partial input");
            var feed = inlet.getPersistentData().getCompound(WorkshopTrial.KEY);
            h.assertTrue(!feed.contains("Ingredients") && !feed.contains("Stone"), "partial credit survived wrong filter");
            outlet.policy.ghosts[0] = new ItemStack(result);
            if (!press) outlet.policy.stockLimit = 1;
            outlet.changed();
            supply.setItem(0, new ItemStack(first));
            if (press) supply.setItem(1, new ItemStack(last));
        }).thenWaitUntil(() -> {
            h.assertTrue(supply.isEmpty() && inlet.buffered() == 0, "waiting for the first ingredients");
            h.assertTrue(VillageSchematics.completed(inlet, "intake") == 0, "an incomplete batch counted as a full delivery");
        }).thenExecute(() -> supply.setItem(0, new ItemStack(last)))
          .thenWaitUntil(() -> h.assertTrue(goods.countItem(result) == 1, "waiting for the first delivery"))
          .thenExecute(() -> {
            if (!press) {
                h.assertFalse(WorkshopTrial.remaining(shop.level, shop.lot, shop.plan, shop.ticket).isEmpty(),
                    "approved half a brass order");
                outlet.policy.stockLimit = 0;
                outlet.changed();
            }
        }).thenWaitUntil(() -> {
            h.assertTrue(goods.countItem(result) == (press ? 1 : 2), "waiting for " + result + " via both funnels");
            shop.verified();
        }).thenExecute(() -> {
            outlet.policy.ghosts[0] = new ItemStack(Items.DIRT);
            h.assertFalse(WorkshopTrial.remaining(shop.level, shop.lot, shop.plan, shop.ticket).isEmpty(),
                "changing the order reused a completed delivery");
        }).thenSucceed();
    }
}
