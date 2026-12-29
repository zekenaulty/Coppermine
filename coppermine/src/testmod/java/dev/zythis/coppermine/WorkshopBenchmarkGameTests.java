package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Compare recovery on the same paid ore. Exclude rock generation and packing from both clocks. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopBenchmarkGameTests {
    private static final int RPM = 256, PILES = 8;

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1500)
    public static void oreFoundryRecoveryAgainstFullDrive(GameTestHelper h) {
        compare(h, shop(h, VillageBlueprint.MILL_HOUSE, "ore"));
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1500)
    public static void rollFoundryRecoveryAgainstFullDrive(GameTestHelper h) {
        compare(h, shop(h, VillageBlueprint.MILL_HOUSE, "crusher"));
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1500)
    public static void assayWorksRecoveryAgainstFullDrive(GameTestHelper h) {
        compare(h, shop(h, VillageBlueprint.WASH_HOUSE, "assay"));
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1500)
    public static void smelteryRecoveryAgainstFullDrive(GameTestHelper h) {
        compare(h, shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery"));
    }

    private static ItemStack stock(String name, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Copperline.id(name)).orElseThrow(), count);
    }

    static Shop shop(GameTestHelper h, VillageBlueprint family, String branch) {
        return new Shop(h, family, branch);
    }

    /** Install a commissioned building, including the live drive, machine settings and original starter. */
    static final class Shop {
        final GameTestHelper h;
        final WorkshopLot lot;
        final WorkshopPlan plan;
        final CompoundTag record;
        final HydraulicWashingChamberEntity washer;
        final IntegratedKilnEntity kiln;
        final HopperBlockEntity charge, collection;
        final BarrelBlockEntity output, fuel;

        private Shop(GameTestHelper h, VillageBlueprint family, String branch) {
            this.h = h;
            var level = h.getLevel();
            lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(11, 1, 12)), Direction.SOUTH);
            plan = WorkshopPlan.of(family, 5, branch);
            var cells = plan.plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(cell -> cell.offset().getY())).toList();
            for (var cell : cells) {
                var pos = lot.ground().offset(cell.offset());
                if (cell.clearance() || cell.symbol() == 'U' || cell.symbol() == 'f') continue;
                level.setBlockAndUpdate(pos, cell.sample());
                if (level.getBlockEntity(pos) instanceof CompactWaterMillEntity drive)
                    h.assertTrue(drive.setSelectedRpm(RPM), "cannot select full speed at " + pos);
            }
            for (var cell : cells) if (cell.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
            boolean tower = family == VillageBlueprint.MILL_HOUSE;
            int r = tower ? 5 : 1, d = tower ? 5 : 6;
            if (tower) {
                var column = (MillingColumnEntity) level.getBlockEntity(lot.local(r, 11, d));
                var chute = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(r, 6, d));
                chute.policy.ghosts[0] = stock("iron_fines", 1);
                if (branch.equals("crusher")) {
                    column.setOrder(MillingColumnEntity.GRAVEL);
                    chute.policy.ghosts[1] = stock("copper_fines", 1);
                    chute.policy.ghosts[2] = stock("zinc_fines", 1);
                } else column.setOrder(3);
                // Leave the tower turning. Keep its independently generated fines in the upper barrel.
                chute.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
                chute.changed();
            }
            washer = (HydraulicWashingChamberEntity) level.getBlockEntity(lot.local(r, 5, d));
            washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            charge = (HopperBlockEntity) level.getBlockEntity(lot.local(r, 4, d));
            kiln = (IntegratedKilnEntity) level.getBlockEntity(lot.local(r, 3, d));
            collection = (HopperBlockEntity) level.getBlockEntity(lot.local(r, 2, d));
            output = (BarrelBlockEntity) level.getBlockEntity(lot.local(r, 1, d));
            fuel = (BarrelBlockEntity) level.getBlockEntity(lot.local(r + 1, 4, d));

            var builder = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
            builder.setGameMode(GameType.SURVIVAL);
            var project = new CompoundTag();
            UUID id = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(builder, family, project, "");
            record = VillageCommissions.Villages.in(level).workshop(id);
            record.putString("Branch", branch);
            record.putInt("Stage", 5);
        }

        void ready() {
            String problem = WorkshopTrial.check(h.getLevel(), lot, plan, false);
            h.assertTrue(problem.isEmpty(), plan.branch() + " · " + problem);
            h.assertTrue(Math.abs(washer.getSpeed()) == RPM && !washer.isOverStressed(), "washer below full speed");
        }

        void feed(int piles) {
            var rest = washer.itemPort(Direction.UP).insertItem(0, stock("iron_fines_pile", piles), false);
            h.assertTrue(rest.isEmpty(), "washer rejected " + rest);
        }

        void loadFuel() {
            fuel.setItem(0, new ItemStack(Items.CHARCOAL, 8));
        }
    }

    private static void compare(GameTestHelper h, Shop shop) {
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), RPM);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int credit : new int[]{1, 2, 4, 8, 8, 8})
            h.assertTrue(plant.fitCogCore(credit), "cannot fit cog core " + credit);
        h.assertTrue(plant.driveMultiplier() == 32, "incomplete refinery drive");
        shop.loadFuel();
        var table = plant.table();
        var raw = stock("iron_fines_pile", PILES);
        var washed = stock("washed_iron_grain_pile", 1).getItem();
        // Each observation runs once per world tick. Neither machine is manually stepped.
        class Run {
            long start, plantWash, shopWash, plantSmelt, shopSmelt, delivered;

            void ready() {
                shop.ready();
                h.assertTrue(Math.abs(plant.getSpeed()) == RPM && !plant.isOverStressed()
                        && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED), "waiting for the powered, hot refinery");
                h.assertTrue(shop.kiln.countItem(Items.CHARCOAL) > 0, "waiting for workshop fuel");
            }

            void start() {
                h.assertTrue(table.depositDrawer(-1, raw.copy(), false).isEmpty(), "refinery rejected ore");
                shop.feed(PILES);
                start = h.getTick();
            }

            void observe() {
                long elapsed = h.getTick() - start;
                int ingots = table.countItem(Items.IRON_INGOT);
                // At full drive the washed piles can enter the hot bay on the very tick they leave the wash.
                if (plantWash == 0 && ingots + plant.kilnItems() + table.countItem(washed) == 2 * PILES)
                    plantWash = elapsed;
                if (plantSmelt == 0 && ingots == 2 * PILES) plantSmelt = elapsed;
                if (shopWash == 0 && VillageSchematics.completed(shop.washer, "washing") > 0
                        && shop.washer.workingStack().isEmpty() && shop.washer.itemPort(Direction.UP).getStackInSlot(0).isEmpty())
                    shopWash = elapsed;
                int stored = shop.output.countItem(Items.IRON_INGOT);
                int fired = stored + shop.collection.countItem(Items.IRON_INGOT) + shop.kiln.countItem(Items.IRON_INGOT);
                if (shopSmelt == 0 && fired == 3 * PILES) shopSmelt = elapsed;
                if (delivered == 0 && stored == 3 * PILES) delivered = elapsed;
                h.assertTrue(plantSmelt > 0 && delivered > 0, shop.plan.branch() + " refinery ingots " + ingots
                    + ", workshop fired " + fired + ", stored " + stored + ", wash tick " + shopWash);
            }

            void verify() {
                shop.ready();
                int plantYield = table.countItem(Items.IRON_INGOT);
                int shopYield = shop.output.countItem(Items.IRON_INGOT);
                h.assertTrue(plantWash > 0 && shopWash > 0 && plantSmelt >= plantWash && shopSmelt >= shopWash,
                    "missed an intermediate wash or firing");
                h.assertTrue(plantYield == 2 * PILES && shopYield == 3 * PILES, "incorrect recovery from identical ore");
                h.assertTrue(plant.sourceCharges() == 0 && plant.kilnItems() == 0
                    && table.countItem(raw.getItem()) == 0 && table.countItem(washed) == 0, "unfinished refinery charge");
                h.assertTrue(shop.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                    && shop.charge.isEmpty() && shop.collection.isEmpty() && shop.kiln.countItem(washed) == 0
                    && shop.kiln.countItem(Items.IRON_INGOT) == 0, "uncollected workshop stock");
                LogUtils.getLogger().info("WORKSHOP_RECOVERY branch={} rpm={} iron_fines_piles={} refinery_drive={} "
                        + "refinery_ingots={} refinery_wash_ticks={} refinery_smelt_ticks={} "
                        + "workshop_ingots={} workshop_wash_ticks={} workshop_smelt_ticks={} workshop_barrel_ticks={}",
                    shop.plan.branch(), RPM, PILES, plant.driveMultiplier(), plantYield, plantWash, plantSmelt,
                    shopYield, shopWash, shopSmelt, delivered);
            }
        }
        var run = new Run();
        h.startSequence().thenWaitUntil(run::ready).thenExecute(run::start).thenWaitUntil(run::observe)
            .thenIdle(16).thenExecute(run::verify).thenSucceed();
    }
}
