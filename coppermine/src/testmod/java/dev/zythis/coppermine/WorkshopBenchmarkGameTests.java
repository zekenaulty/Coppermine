package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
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
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HopperBlock;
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
    private static final int RPM = 256;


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

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1500)
    public static void fullStackRecoveryAgainstFullDrive(GameTestHelper h) {
        compare(h, shop(h, VillageBlueprint.WASH_HOUSE, "assay"), 64);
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
        final HopperBlockEntity charge, collection, fuelHopper;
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
            boolean wash = family == VillageBlueprint.WASH_HOUSE;
            charge = wash ? null : (HopperBlockEntity) level.getBlockEntity(lot.local(r, 4, d));
            kiln = (IntegratedKilnEntity) level.getBlockEntity(lot.local(r, 3, d));
            collection = wash ? null : (HopperBlockEntity) level.getBlockEntity(lot.local(r, 2, d));
            output = (BarrelBlockEntity) level.getBlockEntity(wash ? lot.local(1, 4, 5) : lot.local(r, 1, d));
            fuel = (BarrelBlockEntity) level.getBlockEntity(wash ? lot.local(2, 3, 5) : lot.local(r + 1, 4, d));
            fuelHopper = wash ? null : (HopperBlockEntity) level.getBlockEntity(lot.local(r + 1, 3, d));

            var builder = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
            builder.setGameMode(GameType.SURVIVAL);
            var project = new CompoundTag();
            UUID id = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(builder, family, project, "");
            record = VillageCommissions.Villages.in(level).workshop(id);
            record.putString("Branch", branch);
            record.putInt("Stage", 5);
            if (wash) order("wash_piles");
        }

        // Benchmarks stage settings. WashCommissionGameTests covers the actual paste and switch sequence.
        void order(String key) {
            var level = h.getLevel();
            var job = plan.routes().jobs().installed(level, lot, 5).stream().filter(j -> j.key().equals(key))
                .findFirst().orElseThrow();
            for (var target : job.targets()) PressingHouseGameTests.configure(level, target);
            var state = Copperline.child(record, WorkshopSetup.KEY);
            var routes = new WorkshopConnections(level, lot, job.targets(), java.util.Map.of(), state);
            h.assertTrue(routes.fault.isEmpty(), "benchmark wiring " + routes.fault);
            state.put("Learned", routes.shape);
            state.putString("Job", key);
        }

        boolean emptyLeg(int y) {
            if (plan.family() != VillageBlueprint.WASH_HOUSE) return (y == 4 ? charge : collection).isEmpty();
            // Both Wash legs now share the upper split.
            return h.getLevel().getBlockEntity(lot.local(1, 4, 6)) instanceof CopperlineConduitEntity pipe
                && !pipe.hasPrecisionWork();
        }

        boolean emptyLegs() {
            return emptyLeg(4) && (plan.family() == VillageBlueprint.WASH_HOUSE || emptyLeg(2));
        }

        boolean running(int x, int y, Direction face) {
            var level = h.getLevel();
            var block = level.getBlockEntity(lot.local(x, y, 6));
            if (!(block instanceof CopperlineConduitEntity pipe)) return false;
            var port = face == Direction.DOWN ? WashTowerGameTests.collection(pipe) : pipe.port(ConduitDomain.ITEM, face);
            return port.extract && pipe.allows(level, port);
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

        int charcoal() {
            return fuel.countItem(Items.CHARCOAL) + (fuelHopper == null ? 0 : fuelHopper.countItem(Items.CHARCOAL)) + kiln.countItem(Items.CHARCOAL);
        }

        // Count the running starter and upper tower too. A shared shaft only counts once.
        long stress() {
            return Math.round(plan.plan().oriented(lot.forward()).stream()
                .map(cell -> h.getLevel().getBlockEntity(lot.ground().offset(cell.offset())))
                .filter(KineticBlockEntity.class::isInstance).map(KineticBlockEntity.class::cast)
                .filter(KineticBlockEntity::hasNetwork).map(KineticBlockEntity::getOrCreateNetwork)
                .distinct().mapToDouble(network -> network.calculateStress()).sum());
        }
    }

    private static void compare(GameTestHelper h, Shop shop) {
        compare(h, shop, 8);
    }

    private static void compare(GameTestHelper h, Shop shop, int piles) {
        int plantTarget = 2 * piles, shopTarget = 3 * piles;
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), RPM);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int credit : new int[]{1, 2, 4, 8, 8, 8})
            h.assertTrue(plant.fitCogCore(credit), "cannot fit cog core " + credit);
        h.assertTrue(plant.driveMultiplier() == 32, "incomplete refinery drive");
        shop.loadFuel();
        var table = plant.table();
        var raw = stock("iron_fines_pile", piles);
        var washed = stock("washed_iron_grain_pile", 1).getItem();
        int charcoalTicks = new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING);
        // Each observation runs once per world tick. Neither machine is manually stepped.
        class Run {
            final boolean warm;
            final int plantBase, shopBase;
            long start, plantWash, shopWash, plantSmelt, shopSmelt, matched, delivered;
            int atPlantFinish, fuelStart, burnStart, fuelLeft, burnLeft;

            Run(boolean warm) {
                this.warm = warm;
                plantBase = warm ? plantTarget : 0;
                shopBase = warm ? shopTarget : 0;
            }

            void ready() {
                shop.ready();
                h.assertTrue(WorkshopSpecialists.active(shop.washer) && WorkshopSpecialists.active(shop.kiln),
                    "Tier V registration missing at washer or kiln");
                h.assertTrue(Math.abs(plant.getSpeed()) == RPM && !plant.isOverStressed()
                        && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED), "waiting for the powered, hot refinery");
                if (!warm) h.assertTrue(shop.kiln.countItem(Items.CHARCOAL) > 0, "waiting for workshop fuel");
                if (shop.plan.family() == VillageBlueprint.WASH_HOUSE)
                    h.assertTrue(shop.running(1, 4, Direction.UP) && shop.running(1, 4, Direction.DOWN)
                        && shop.running(2, 3, shop.lot.forward().getOpposite()), "stopped Wash leg");
                else h.assertTrue(shop.fuelHopper.getBlockState().getValue(HopperBlock.ENABLED)
                        && shop.charge.getBlockState().getValue(HopperBlock.ENABLED)
                        && shop.collection.getBlockState().getValue(HopperBlock.ENABLED), "locked workshop hopper");
            }

            void start() {
                fuelStart = shop.charcoal();
                burnStart = shop.kiln.furnaceData(0);
                h.assertTrue(warm ? burnStart > 0 : burnStart == 0 && fuelStart == 8, "wrong starting fuel state");
                h.assertTrue(table.countItem(Items.IRON_INGOT) == plantBase
                        && shop.output.countItem(Items.IRON_INGOT) == shopBase, "unexpected starting metal");
                h.assertTrue(table.depositDrawer(-1, raw.copy(), false).isEmpty(), "refinery rejected ore");
                shop.feed(piles);
                start = h.getTick();
            }

            void observe() {
                long elapsed = h.getTick() - start;
                int ingots = table.countItem(Items.IRON_INGOT) - plantBase;
                int stored = shop.output.countItem(Items.IRON_INGOT) - shopBase;
                // At full drive the washed piles can enter the hot bay on the very tick they leave the wash.
                if (plantWash == 0 && ingots + plant.kilnItems() + table.countItem(washed) == plantTarget)
                    plantWash = elapsed;
                if (plantSmelt == 0 && ingots == plantTarget) {
                    plantSmelt = elapsed;
                    atPlantFinish = stored;
                }
                if (shopWash == 0 && VillageSchematics.completed(shop.washer, "washing") - shopBase == shopTarget
                        && shop.washer.workingStack().isEmpty() && shop.washer.itemPort(Direction.UP).getStackInSlot(0).isEmpty())
                    shopWash = elapsed;
                int fired = stored + (shop.collection == null ? 0 : shop.collection.countItem(Items.IRON_INGOT)) + shop.kiln.countItem(Items.IRON_INGOT);
                if (shopSmelt == 0 && fired == shopTarget) shopSmelt = elapsed;
                if (matched == 0 && stored >= plantTarget) matched = elapsed;
                if (delivered == 0 && stored == shopTarget) {
                    delivered = elapsed;
                    fuelLeft = shop.charcoal();
                    burnLeft = shop.kiln.furnaceData(0);
                }
                h.assertTrue(plantSmelt > 0 && delivered > 0, shop.plan.branch() + " refinery ingots " + ingots
                    + ", workshop fired " + fired + ", stored " + stored + ", wash tick " + shopWash);
            }

            void verify() {
                shop.ready();
                int plantYield = table.countItem(Items.IRON_INGOT) - plantBase;
                int shopYield = shop.output.countItem(Items.IRON_INGOT) - shopBase;
                h.assertTrue(plantWash > 0 && shopWash > 0 && plantSmelt >= plantWash && shopSmelt >= shopWash
                        && matched >= shopWash && matched <= delivered && shopSmelt <= delivered,
                    "missed an intermediate wash or firing");
                h.assertTrue(plantYield == plantTarget && shopYield == shopTarget, "incorrect recovery from identical ore");
                // Count consumed fuel and deduct credit still in the furnace at delivery. The vanilla
                // ignition tick can cook before decrementing the timer. No other unpaid work is allowed.
                int spent = (fuelStart - fuelLeft) * charcoalTicks + burnStart - burnLeft;
                h.assertTrue(fuelStart >= fuelLeft && spent >= 25 * shopTarget - (burnStart == 0 ? 1 : 0)
                        && spent <= 25 * shopTarget + delivered, "unexpected burn cost " + spent);
                h.assertTrue(plant.sourceCharges() == 0 && plant.kilnItems() == 0
                    && table.countItem(raw.getItem()) == 0 && table.countItem(washed) == 0, "unfinished refinery charge");
                h.assertTrue(VillageSchematics.completed(shop.washer, "washing") - shopBase == shopTarget
                    && shop.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                    && shop.emptyLegs() && shop.kiln.countItem(washed) == 0
                    && shop.kiln.countItem(Items.IRON_INGOT) == 0, "uncollected workshop stock");
                LogUtils.getLogger().info("WORKSHOP_RECOVERY branch={} rpm={} iron_fines_piles={} refinery_drive={} "
                        + "refinery_ingots={} refinery_wash_ticks={} refinery_smelt_ticks={} "
                        + "workshop_ingots={} workshop_wash_ticks={} workshop_smelt_ticks={} workshop_barrel_ticks={} "
                        + "warm={} workshop_match_ticks={} workshop_stored_at_refinery_finish={} "
                        + "refinery_su={} refinery_heat_cycle_ticks={} refinery_heat=solar_hearth "
                        + "workshop_su={} charcoal_consumed={} burn_start={} burn_left={} burn_spent={}",
                    shop.plan.branch(), RPM, piles, plant.driveMultiplier(), plantYield, plantWash, plantSmelt,
                    shopYield, shopWash, shopSmelt, delivered, warm, matched, atPlantFinish,
                    Math.round(plant.networkLoad()), plant.heatTicks(), shop.stress(), fuelStart - fuelLeft,
                    burnStart, burnLeft, spent);
            }
        }
        var cold = new Run(false);
        if (piles == 64) {
            h.startSequence().thenWaitUntil(cold::ready).thenExecute(cold::start).thenWaitUntil(cold::observe)
                .thenIdle(16).thenExecute(cold::verify).thenSucceed();
            return;
        }
        var warm = new Run(true);
        // Leave all goods in place, keep the furnace hot, and restart both clocks together.
        h.startSequence().thenWaitUntil(cold::ready).thenExecute(cold::start).thenWaitUntil(cold::observe)
            .thenExecute(cold::verify).thenExecute(warm::ready).thenExecute(warm::start)
            .thenWaitUntil(warm::observe).thenIdle(16).thenExecute(warm::verify).thenSucceed();
    }
}
