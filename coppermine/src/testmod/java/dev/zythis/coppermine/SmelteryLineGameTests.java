package dev.zythis.coppermine;

import static dev.zythis.coppermine.BlastHouseGameTests.smeltery;
import static dev.zythis.coppermine.BlastHouseGameTests.stock;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Integration tests for the indexed kiln cutoff and tower charge seam. All clocks are server ticks. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SmelteryLineGameTests {
    private static final String GRAIN = "washed_iron_grain", PILE = GRAIN + "_pile";

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 600)
    public static void smelteryOneHopperAgainstFullDrive(GameTestHelper h) {
        compare(h, 1, false);
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 600)
    public static void smelterySustainedLooseStockAgainstFullDrive(GameTestHelper h) {
        compare(h, 4, false);
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 600)
    public static void smelteryAlreadyPackedControl(GameTestHelper h) {
        compare(h, 1, true);
    }

    private static void compare(GameTestHelper h, int loads, boolean packed) {
        int total = loads * 35;
        int fuel = Math.ceilDiv(total * 25, new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING));
        var s = smeltery(h);
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 256);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int core : new int[]{1, 2, 4, 8, 8, 8}) h.assertTrue(plant.fitCogCore(core), "cog " + core);
        var table = plant.table();
        var feed = packed ? stock(PILE, 35) : stock(GRAIN, 63);
        int stacks = packed ? 1 : 5;
        StorageMatrixGameTests.room(table, feed, loads * stacks * feed.getCount());
        s.fuel.setItem(0, new ItemStack(Items.CHARCOAL, fuel));
        class Trial {
            long start, shopDone, plantDone;
            int shopPickup, plantPickup, atShopFinish, heat, loaded;

            void load() {
                h.assertTrue(s.charge.isEmpty(), "previous charge still in transit");
                for (int i = 0; i < stacks; i++) {
                    h.assertTrue(table.depositDrawer(-1, feed.copy(), false).isEmpty(), "drawer refused stock");
                    s.charge.setItem(i, feed.copy());
                }
                loaded++;
            }

            void start() {
                load();
                h.assertTrue(s.charge.countItem(feed.getItem()) == stacks * feed.getCount()
                        && table.countItem(feed.getItem()) == stacks * feed.getCount(), "unequal stock");
                start = h.getTick();
            }

            void sample() {
                long t = h.getTick() - start;
                for (int i = 0; i < table.drawerSlots(); i++) {
                    var out = plant.takeProduct(i, 64, false);
                    h.assertTrue(out.isEmpty() || out.is(Items.IRON_INGOT), "unexpected drawer product " + out);
                    plantPickup += out.getCount();
                }
                if (plantDone == 0 && plantPickup == total) plantDone = t;
                var out = s.output.removeItem(0, 64);
                h.assertTrue(out.isEmpty() || out.is(Items.IRON_INGOT), "unexpected barrel product " + out + " tick " + t);
                shopPickup += out.getCount();
                if (shopDone == 0 && shopPickup == total) {
                    shopDone = t;
                    atShopFinish = plantPickup;
                    heat = s.kiln.furnaceData(0);
                }
                if (loaded < loads && t == 5L * loaded) load();
            }

            void verify() {
                h.assertTrue(loaded == loads && shopPickup == total && plantPickup == total
                        && shopDone > 0 && plantDone > 0, "collected " + shopPickup + " vs " + plantPickup);
                var loose = stock(GRAIN, 1).getItem();
                var pile = stock(PILE, 1).getItem();
                int cost = fuel * new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING) - heat;
                h.assertTrue(plant.sourceCharges() == 0 && plant.kilnItems() == 0 && table.countItem(loose) == 0
                        && table.countItem(pile) == 0 && table.countItem(Items.IRON_INGOT) == 0, "refinery residual");
                h.assertTrue(s.charge.isEmpty() && s.collection.isEmpty() && s.output.isEmpty() && s.charcoal() == 0
                        && s.kiln.countItem(loose) + s.kiln.countItem(pile) + s.kiln.countItem(Items.IRON_INGOT)
                            + s.kiln.countItem(Items.IRON_NUGGET) == 0
                        && VillageSchematics.completed(s.kiln, "smelting") == total, "uncollected metal or unpaid fuel");
                h.assertTrue(cost >= total * 25 && cost <= total * 25 + shopDone
                        && (packed || shopDone < plantDone && atShopFinish < total),
                    "expected measured packing advantage, cost " + cost + " ticks " + shopDone + "/" + plantDone);
                LogUtils.getLogger().info("SMELTERY TRIAL packed={} loads={} rpm=256 pickup={}/{} ticks={}/{} at_shop_finish={} "
                        + "SU={}/{} charcoal={} spent={} left={} refinery_heat=solar",
                    packed, loads, shopPickup, plantPickup,
                    shopDone, plantDone, atShopFinish, s.stress(), Math.round(plant.networkLoad()), fuel, cost, heat);
            }
        }
        var trial = new Trial();
        h.startSequence().thenWaitUntil(() -> {
            s.ready();
            h.assertTrue(WorkshopSpecialists.active(s.kiln) && s.kiln.countItem(Items.CHARCOAL) == fuel
                    && Math.abs(plant.getSpeed()) == 256 && !plant.isOverStressed() && plant.driveMultiplier() == 32
                    && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED), "waiting for fuel or refinery");
        }).thenExecute(trial::start).thenExecuteFor(180, trial::sample).thenExecute(trial::verify).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 600)
    public static void smelteryHoldsPaidHeatAndResumesWithoutReplaying(GameTestHelper h) {
        var s = smeltery(h);
        var level = h.getLevel();
        var hood = s.lot.local(1, 2, 2);
        var slab = level.getBlockState(hood);
        var lock = s.charge.getBlockPos().relative(s.lot.forward());
        var stop = s.kiln.getBlockPos().relative(s.lot.forward());
        int[] heat = {0};
        int burn = new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING);
        s.fuel.setItem(0, new ItemStack(Items.CHARCOAL));
        h.startSequence().thenWaitUntil(() -> {
            s.ready();
            h.assertTrue(s.kiln.countItem(Items.CHARCOAL) == 1, "waiting for fuel");
        }).thenExecute(() -> {
            h.assertTrue(level.isEmptyBlock(lock) && level.isEmptyBlock(stop), "cutoff space obstructed");
            level.setBlockAndUpdate(lock, Blocks.REDSTONE_BLOCK.defaultBlockState());
            s.charge.setItem(0, stock(GRAIN, 45));
        }).thenIdle(12).thenExecute(() -> {
            h.assertTrue(s.charge.getItem(0).getCount() == 45 && s.kiln.furnaceData(0) == 0
                    && s.charcoal() == 1, "real hopper lock bypassed");
            level.removeBlock(lock, false);
        }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_INGOT) == 5, "first batch missing"))
            .thenExecute(() -> {
                heat[0] = s.kiln.furnaceData(0);
                h.assertTrue(heat[0] == burn - 125 && s.charcoal() == 0, "first heat debit " + heat[0]);
                level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
                s.kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, 0), stock(PILE, 3));
            }).thenIdle(12).thenExecute(() -> {
                h.assertFalse(s.kiln.getBlockState().getValue(AbstractFurnaceBlock.LIT), "cutoff still lit");
                h.assertTrue(s.kiln.furnaceData(0) == heat[0] && s.kiln.furnaceData(2) == 0, "spent heat under cutoff");
                level.removeBlock(hood, false);
                level.removeBlock(stop, false);
            }).thenIdle(20).thenExecute(() -> {
                var loaded = (IntegratedKilnEntity) BlockEntity.loadStatic(s.kiln.getBlockPos(), s.kiln.getBlockState(),
                    s.kiln.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                h.assertTrue(loaded != null && loaded.furnaceData(0) == heat[0] && loaded.furnaceData(2) == 0
                        && ItemStack.matches(loaded.getItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, 0)),
                            stock(PILE, 3)) && s.output.countItem(Items.IRON_INGOT) == 5
                        && !s.kiln.getBlockState().getValue(AbstractFurnaceBlock.LIT), "unguarded fallback or lost paid stock");
                level.setBlockAndUpdate(hood, slab);
            }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_INGOT) == 8, "restart failed"))
            .thenExecute(() -> {
                int remaining = s.kiln.furnaceData(0);
                h.assertTrue(remaining == heat[0] - 75 && s.charcoal() == 0 && s.charge.isEmpty()
                        && s.kiln.countItem(stock(PILE, 1).getItem()) == 0 && s.collection.isEmpty()
                        && VillageSchematics.completed(s.kiln, "smelting") == 8, "restart replayed or lost work");
                // Spend five delivered ingots on an actual downstream fitting. Only the chest is staged.
                var bar = s.output.removeItem(0, 5);
                var i = bar.copyWithCount(1);
                var grid = CraftingInput.of(3, 3, List.of(i, ItemStack.EMPTY, i, i, new ItemStack(Items.CHEST), i,
                    ItemStack.EMPTY, i, ItemStack.EMPTY));
                var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
                h.assertTrue(bar.is(Items.IRON_INGOT) && bar.getCount() == 5 && s.output.countItem(Items.IRON_INGOT) == 3
                        && ItemStack.matches(recipe.value().assemble(grid, level.registryAccess()), new ItemStack(Items.HOPPER)),
                    "delivered bars cannot supply the next tower");
                checkContainment(h, s.lot);
                LogUtils.getLogger().info("SMELTERY TRIAL lock=12 cutoff=12 hood=20 heat={}/{}/{} delivered=8",
                    burn, heat[0], remaining);
            }).thenSucceed();
    }

    private static void checkContainment(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        for (var pos : BlockPos.betweenClosed(lot.local(-2, 0, 0), lot.local(6, 8, 8)))
            if (level.getBlockState(pos).is(BlockTags.FIRE) || level.getFluidState(pos).is(FluidTags.LAVA))
                h.fail("open heat at " + pos);
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 700)
    public static void smelteryRefuelsAfterEmptyAndFiresTheTailLoose(GameTestHelper h) {
        var s = smeltery(h);
        s.fuel.setItem(0, new ItemStack(Items.CHARCOAL));
        h.startSequence().thenWaitUntil(() -> {
            s.ready();
            h.assertTrue(s.kiln.countItem(Items.CHARCOAL) == 1, "waiting for first fuel");
        }).thenExecute(() -> s.charge.setItem(0, stock(PILE, 64)))
            .thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_INGOT) == 64, "one stack not delivered"))
            .thenExecute(() -> {
                h.assertTrue(s.kiln.furnaceData(0) == 0 && s.charcoal() == 0, "unpaid or spare heat");
                s.charge.setItem(0, stock(GRAIN, 20));
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(s.kiln.countItem(stock(PILE, 1).getItem()) == 2
                        && s.kiln.countItem(stock(GRAIN, 1).getItem()) == 2
                        && VillageSchematics.completed(s.kiln, "smelting") == 64, "fuel outage lost or cooked the tail");
                s.fuel.setItem(0, new ItemStack(Items.CHARCOAL));
            }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_INGOT) == 66
                    && s.output.countItem(Items.IRON_NUGGET) == 2, "missing refuel output"))
            .thenExecute(() -> {
                h.assertTrue(s.kiln.furnaceData(0) == 1500 && s.charcoal() == 0 && s.charge.isEmpty()
                        && s.kiln.countItem(stock(PILE, 1).getItem()) + s.kiln.countItem(stock(GRAIN, 1).getItem()) == 0
                        && VillageSchematics.completed(s.kiln, "smelting") == 68, "incorrect tail cost or receipts");
                LogUtils.getLogger().info("SMELTERY TRIAL empty=25 prepacked=64 loose=20 delivered=66+2n heat=1600+100");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 800)
    public static void smelteryCutoffProtectsTheOrdinaryKilnBeforeSpecialization(GameTestHelper h) {
        var s = smeltery(h);
        // The upper machines are installed, but the specialist test has not been signed.
        s.record.putInt("Stage", 4);
        var l = h.getLevel();
        var stop = s.kiln.getBlockPos().relative(s.lot.forward());
        int[] saved = new int[2];
        s.fuel.setItem(0, new ItemStack(Items.CHARCOAL));
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            h.assertFalse(WorkshopSpecialists.active(s.kiln), "unsigned bonus");
            s.charge.setItem(0, stock(GRAIN, 9));
        }).thenWaitUntil(() -> h.assertTrue(s.kiln.furnaceData(2) >= 20, "ordinary furnace not cooking"))
            .thenExecute(() -> {
                saved[0] = s.kiln.furnaceData(0);
                saved[1] = s.kiln.furnaceData(2);
                l.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
            }).thenIdle(40).thenExecute(() -> {
                h.assertTrue(s.kiln.furnaceData(0) == saved[0] && s.kiln.furnaceData(2) == saved[1]
                        && !s.kiln.getBlockState().getValue(AbstractFurnaceBlock.LIT)
                        && s.kiln.countItem(stock(GRAIN, 1).getItem()) + s.charge.countItem(stock(GRAIN, 1).getItem()) == 9,
                    "ordinary kiln spent fuel, packed or lost progress");
                l.removeBlock(stop, false);
            }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_NUGGET) == 1, "no ordinary pickup"))
            .thenExecute(() -> h.assertTrue(s.kiln.countItem(stock(GRAIN, 1).getItem()) == 8
                    && s.charge.isEmpty() && s.output.countItem(Items.IRON_INGOT) == 0
                    && VillageSchematics.completed(s.kiln, "smelting") == 1, "ordinary path gained extra output"))
            .thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 500)
    public static void smelteryKeepsAnAlreadyTransferredGrainLoose(GameTestHelper h) {
        var s = smeltery(h);
        var level = h.getLevel();
        var stop = s.kiln.getBlockPos().relative(s.lot.forward());
        s.fuel.setItem(0, new ItemStack(Items.CHARCOAL));
        h.startSequence().thenWaitUntil(() -> {
            s.ready();
            h.assertTrue(s.kiln.countItem(Items.CHARCOAL) == 1, "waiting for fuel");
        }).thenExecute(() -> {
            level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
            s.charge.setItem(0, stock(GRAIN, 64));
        }).thenWaitUntil(() -> h.assertTrue(s.kiln.countItem(stock(GRAIN, 1).getItem()) == 1, "ordinary drop blocked"))
            .thenExecute(() -> {
                h.assertTrue(s.charge.getItem(0).getCount() == 63 && s.kiln.furnaceData(0) == 0 && s.charcoal() == 1,
                    "cutoff fired or changed stock");
                level.removeBlock(stop, false);
            }).thenWaitUntil(() -> h.assertTrue(s.output.countItem(Items.IRON_NUGGET) == 1
                    && s.output.countItem(Items.IRON_INGOT) == 7, "expected separate loose and packed products"))
            .thenExecute(() -> h.assertTrue(s.charge.isEmpty() && s.collection.isEmpty()
                    && s.kiln.furnaceData(0) == 1400 && s.charcoal() == 0
                    && VillageSchematics.completed(s.kiln, "smelting") == 8, "mixed stock cost or receipt mismatch"))
            .thenSucceed();
    }
}
