package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.WorkshopBenchmarkGameTests.shop;

import dev.zythis.coppermine.WorkshopBenchmarkGameTests.Shop;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Backpressure and fuel exhaustion on the installed Tier V line, with natural server ticks. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopHeatGameTests {
    private static int waiting(Shop s) {
        return s.kiln.countItem(item("coppermine:washed_iron_grain_pile"));
    }

    private static void delivered(Shop s, int total) {
        s.h.assertTrue(s.output.countItem(Items.IRON_INGOT) == total
                && VillageSchematics.completed(s.kiln, "smelting") == total
                && s.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                && s.charge.isEmpty() && waiting(s) == 0
                && s.kiln.countItem(Items.IRON_INGOT) == 0 && s.collection.isEmpty(),
            "expected exactly " + total + " ingots in the barrel and no metal in transit");
    }

    private static void lock(Shop s, HopperBlockEntity hopper, boolean locked) {
        var level = s.h.getLevel();
        var at = hopper.getBlockPos().relative(s.lot.forward());
        s.h.assertTrue(locked ? level.isEmptyBlock(at) : level.getBlockState(at).is(Blocks.REDSTONE_BLOCK),
            "unexpected block at hopper switch");
        level.setBlockAndUpdate(at, (locked ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
        s.h.assertTrue(hopper.getBlockState().getValue(HopperBlock.ENABLED) != locked, "hopper ignored signal");
        s.ready(); // Prove it is the hopper signal stopping transfer, not a broken structure.
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void poweredHoppersHoldTheChargeAndThenTheFinishedMetal(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
        s.loadFuel();
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            lock(s, s.charge, true);
            lock(s, s.collection, true);
            s.feed(4);
        }).thenWaitUntil(() -> h.assertTrue(VillageSchematics.completed(s.washer, "washing") == 12,
            "waiting for the paid wash")).thenIdle(20).thenExecute(() -> {
            h.assertTrue(!s.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                    && s.charge.isEmpty() && waiting(s) == 0 && s.charcoal() == 8 && s.kiln.furnaceData(0) == 0,
                "locked charge hopper passed goods or spent fuel");
            lock(s, s.charge, false);
        }).thenWaitUntil(() -> h.assertTrue(s.kiln.countItem(Items.IRON_INGOT) == 12,
            "waiting for all twelve ingots inside the kiln")).thenIdle(20).thenExecute(() -> {
            h.assertTrue(s.collection.isEmpty() && s.output.isEmpty() && s.kiln.countItem(Items.IRON_INGOT) == 12,
                "locked collection hopper leaked goods");
            lock(s, s.collection, false);
        }).thenWaitUntil(() -> delivered(s, 12)).thenIdle(16).thenExecute(() -> delivered(s, 12)).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void collectionSkipsBlockedMetalsAndLeavesUnrelatedStacksAlone(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            fill(s.output);
            s.output.setItem(0, new ItemStack(Items.GOLD_INGOT, 61));
            s.output.setItem(1, new ItemStack(Items.STONE, 50));
            s.collection.setItem(0, new ItemStack(Items.IRON_INGOT, 3));
            s.collection.setItem(1, new ItemStack(Items.STONE, 10));
            s.collection.setItem(2, new ItemStack(Items.GOLD_INGOT, 4));
            WorkshopTower.collect(h.getLevel(), s.kiln);
            h.assertTrue(s.output.countItem(Items.GOLD_INGOT) == 64 && s.collection.countItem(Items.GOLD_INGOT) == 1
                    && s.collection.countItem(Items.IRON_INGOT) == 3 && s.collection.countItem(Items.STONE) == 10,
                "a jammed slot blocked a later metal or moved unrelated stock");
        }).thenSucceed();
    }

    private static void fill(Container container) {
        container.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        for (int i = 1; i < container.getContainerSize(); i++) container.setItem(i, new ItemStack(Items.STONE, 64));
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void fullBarrelAndHopperRetainOutputUntilThePlayerMakesRoom(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
        s.loadFuel();
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            fill(s.output);
            fill(s.collection);
            s.feed(4);
        }).thenWaitUntil(() -> h.assertTrue(VillageSchematics.completed(s.kiln, "smelting") == 12,
            "waiting for kiln products")).thenIdle(20).thenExecute(() -> {
            h.assertTrue(s.kiln.countItem(Items.IRON_INGOT) == 12 && s.collection.countItem(Items.IRON_INGOT) == 64
                    && s.output.countItem(Items.IRON_INGOT) == 64, "full containers lost or replaced metal");
            var removed = s.output.removeItem(0, 12);
            h.assertTrue(removed.is(Items.IRON_INGOT) && removed.getCount() == 12, "failed to open twelve spaces");
        }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_INGOT) == 64
                && s.collection.countItem(Items.IRON_INGOT) == 64 && s.kiln.countItem(Items.IRON_INGOT) == 0,
            "held products never filled the twelve spaces")).thenIdle(16).thenExecute(() -> {
            for (Container store : new Container[]{s.output, s.collection})
                h.assertTrue(store.countItem(Items.STONE) == (store.getContainerSize() - 1) * 64
                        && store.countItem(Items.IRON_INGOT) == 64, "unrelated stock changed");
            h.assertTrue(VillageSchematics.completed(s.kiln, "smelting") == 12 && waiting(s) == 0
                    && s.kiln.countItem(Items.IRON_INGOT) == 0, "replayed a held charge");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void oneDustPaysForEightOfTwelveAndTheNextFinishesTheRest(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.MILL_HOUSE, "ore");
        var dust = new ItemStack(item("coppermine:coal_dust"));
        h.assertTrue(dust.getBurnTime(RecipeType.SMELTING) == 200, "expected 200 ticks per coal dust");
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> s.feed(4))
            .thenWaitUntil(() -> h.assertTrue(waiting(s) == 12, "waiting for twelve washed piles"))
            .thenIdle(20).thenExecute(() -> {
                h.assertTrue(waiting(s) == 12 && s.output.isEmpty() && s.kiln.furnaceData(0) == 0,
                    "the cold kiln worked without fuel");
                s.fuel.setItem(0, dust.copy());
            }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_INGOT) == 8, "waiting for first firing"))
            .thenIdle(24).thenExecute(() -> {
                h.assertTrue(waiting(s) == 4 && s.output.countItem(Items.IRON_INGOT) == 8
                        && s.kiln.furnaceData(0) == 0 && VillageSchematics.completed(s.kiln, "smelting") == 8,
                    "exhausted dust paid for the wrong number of ingots");
                s.fuel.setItem(0, dust.copy());
            }).thenWaitUntil(() -> delivered(s, 12)).thenExecute(() -> {
                int credit = s.kiln.furnaceData(0);
                h.assertTrue(credit > 0 && credit <= 100 && s.fuel.isEmpty() && s.fuelHopper.isEmpty()
                        && s.kiln.countItem(dust.getItem()) == 0, "wrong second charge or duplicated fuel");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void aDyingFlameCannotFireAnotherBatchForFree(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.MILL_HOUSE, "crusher");
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(stick.getBurnTime(RecipeType.SMELTING) == 100, "expected a 100-tick stick");
        s.fuel.setItem(0, stick.copy());
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> s.feed(1))
            .thenWaitUntil(() -> delivered(s, 3)).thenIdle(5).thenExecute(() -> {
                int credit = s.kiln.furnaceData(0);
                h.assertTrue(credit > 0 && credit < 25, "expected a dying flame, got " + credit);
                s.feed(1);
            }).thenIdle(110).thenExecute(() -> {
                h.assertTrue(s.kiln.furnaceData(0) == 0 && waiting(s) == 3 && s.output.countItem(Items.IRON_INGOT) == 3
                        && VillageSchematics.completed(s.kiln, "smelting") == 3,
                    "a fractional burn lost or completed the next charge");
                s.fuel.setItem(0, stick.copy());
            }).thenWaitUntil(() -> delivered(s, 6)).thenIdle(16).thenExecute(() -> delivered(s, 6)).thenSucceed();
    }
}
