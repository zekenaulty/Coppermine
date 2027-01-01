package dev.zythis.coppermine;

import static dev.zythis.coppermine.WashHouseJobs.item;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashTowerGameTests {
    /** The earned machine can run on its own before a tower. Stage a closed trough in the open II rear bay. */
    @GameTest(template = "works_lot", batch = "wash_bulk", timeoutTicks = 1900)
    public static void ordinaryChamberAndFanShareASiteWithoutTowerCredit(GameTestHelper h) {
        var line = new Line(h, 2, Direction.SOUTH);
        var lot = line.lot;
        var level = h.getLevel();
        var stone = Blocks.COBBLESTONE.defaultBlockState();
        for (int r = -1; r <= 1; r++) {
            for (int d : new int[]{5, 7}) level.setBlockAndUpdate(lot.local(r, 1, d), stone);
            level.setBlockAndUpdate(lot.local(r, 0, 6), stone);
        }
        for (int r : new int[]{-2, 2}) level.setBlockAndUpdate(lot.local(r, 1, 6), stone);
        var spring = lot.local(-1, 1, 6);
        var hub = lot.local(0, 2, 6);
        var at = lot.local(1, 2, 6);
        level.setBlockAndUpdate(hub, WaterMillContent.STANDARD.get().defaultBlockState()
            .setValue(CompactWaterMillBlock.HORIZONTAL_AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(at, FanModuleContent.WASHING_CHAMBER.get().defaultBlockState()
            .setValue(FanModuleBlock.FACING, Direction.NORTH));
        var motor = (CompactWaterMillEntity) level.getBlockEntity(hub);
        var washer = (HydraulicWashingChamberEntity) level.getBlockEntity(at);
        var input = washer.itemPort(Direction.UP);
        var output = washer.itemPort(Direction.DOWN);
        h.assertTrue(motor.setSelectedRpm(64), "compact gearing");
        washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        var site = new WashCommissionGameTests.Site(line);
        var iron = item("iron_fines_pile");
        var wet = item("washed_iron_grain_pile");
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            site.teach(false);
            site.job("wash_piles");
            h.assertTrue(!washer.workingDrive() && input.insertItem(0, new ItemStack(iron, 32), false).isEmpty(),
                "stopped Chamber staging");
        }).thenIdle(40).thenExecute(() -> {
            h.assertTrue(input.getStackInSlot(0).getCount() == 32 && output.getStackInSlot(0).isEmpty(), "dry drive");
            level.setBlockAndUpdate(spring, Blocks.WATER.defaultBlockState());
            line.source.setItem(0, new ItemStack(iron, 32));
        }).thenWaitUntil(() -> h.assertTrue(output.getStackInSlot(0).getCount() == 64, "Chamber load " + washer.getSpeed()))
            .thenExecute(() -> {
                var taken = output.extractItem(0, 64, false);
                h.assertTrue(taken.is(wet) && taken.getCount() == 64 && !washer.washPending()
                    && !WorkshopSpecialists.active(washer) && Math.abs(washer.getSpeed()) == 64
                    && motor.networkBudget() == 1024 && motor.networkDemand() == 512, "unexpected drive or yield");
                LogUtils.getLogger().info("WASH971 II single Chamber 32 piles wet=64 ticks={} incl flow start, rpm={} SU={}/{}",
                    h.getTick() - 130, washer.getSpeed(), motor.networkDemand(), motor.networkBudget());
            }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(wet) == 64, "parallel fan load " + line.street.countItem(wet)))
            .thenExecute(() -> {
                line.safe();
                h.assertTrue(line.source.isEmpty() && line.side.isEmpty() && !washer.washPending()
                    && WorkshopLink.total(line.street) == 64 && site.view().ready(), "parallel stock or site");
                LogUtils.getLogger().info("WASH971 II fan 32 piles wet=64 ticks={} incl barrel transport", h.getTick() - 130);
            }).thenSucceed();
    }

    static HydraulicWashingChamberEntity chamber(Line line, int speed) {
        var level = line.h.getLevel();
        var washer = (HydraulicWashingChamberEntity) level.getBlockEntity(line.lot.local(1, 5, 6));
        var drive = (CompactWaterMillEntity) level.getBlockEntity(line.lot.local(0, 5, 6));
        line.h.assertTrue(drive.setSelectedRpm(speed), "missing rear power");
        return washer;
    }

    @GameTest(template = "works_lot", batch = "wash_bulk", timeoutTicks = 1200)
    public static void dryChamberHoldsUntilWaterThenServesTwoLoads(GameTestHelper h) {
        var line = new Line(h, 4, Direction.SOUTH);
        var washer = chamber(line, 64);
        line.preset("wash_piles");
        var iron = item("iron_fines_pile");
        var grain = item("washed_iron_grain_pile");
        var top = line.bin(1, 7, 6);
        var wet = line.bin(1, 4, 5);
        var port = washer.itemPort(Direction.UP);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            h.assertTrue(line.plan.ready(h.getLevel(), line.lot), line.plan.issue(h.getLevel(), line.lot));
            top.setItem(0, new ItemStack(iron, 32));
            top.setItem(1, new ItemStack(Items.STICK));
            line.source.setItem(0, new ItemStack(iron, 1));
        }).thenIdle(80).thenExecute(() -> {
            h.assertTrue(port.getStackInSlot(0).getCount() == 32 && wet.isEmpty() && washer.workingStack().isEmpty(),
                "dry chamber changed work");
            h.assertTrue(washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000, "water");
        }).thenWaitUntil(() -> h.assertTrue(wet.countItem(grain) == 64, "first real output " + washer.workingStack()))
            .thenExecute(() -> {
                LogUtils.getLogger().info("WASH971 IV 32 piles wet={} ticks={} rpm={}", wet.countItem(grain),
                    h.getTick() - 170, washer.getSpeed());
                top.setItem(0, new ItemStack(iron, 32));
            }).thenWaitUntil(() -> h.assertTrue(wet.countItem(grain) == 128 && line.street.countItem(grain) == 2,
                "missing repeat or parallel output")).thenIdle(40).thenExecute(() -> {
                line.safe();
                h.assertTrue(top.countItem(Items.STICK) == 1 && top.countItem(iron) == 0 && wet.countItem(grain) == 128
                    && washer.mediumReady() && Math.abs(washer.getSpeed()) == 64 && washer.workingStack().isEmpty()
                    && washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty(), "unexpected remainder");
            }).thenSucceed();
    }

    static ConduitPort collection(CopperlineConduitEntity node) {
        return node.routes(ConduitDomain.ITEM, Direction.DOWN).stream()
            .filter(p -> p.target == Direction.DOWN && p.rule == 0).findFirst().orElseThrow();
    }

    static void stop(Line line, int r, int y, Direction face, boolean stop) {
        var node = (CopperlineConduitEntity) line.h.getLevel().getBlockEntity(line.lot.local(r, y, 6));
        var port = face == Direction.DOWN && y == 4 ? collection(node) : node.port(ConduitDomain.ITEM, face);
        port.control = stop ? ConduitPort.Control.NEVER : ConduitPort.Control.WITHOUT_SIGNAL;
        node.portsChanged();
    }

    static void rack(Line line, int r, int depth) {
        line.h.getLevel().setBlockAndUpdate(line.lot.local(r, 5, depth),
            net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
    }

    /** The hardware by itself has no specialist credit. Two ordinary grains, no third grain. */
    @GameTest(template = "works_lot", batch = "wash_bulk", timeoutTicks = 1600)
    public static void returnFuelChargeAndFiredCollectionEachNeedTheirOwnRoute(GameTestHelper h) {
        var line = new Line(h, 5, Direction.WEST);
        var washer = chamber(line, 64);
        var lot = line.lot;
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(lot.local(1, 3, 6));
        var front = lot.forward().getOpposite();
        rack(line, 2, 6);
        rack(line, 1, 7);
        var metals = line.bin(2, 5, 6);
        var fuel = line.bin(2, 3, 5);
        var product = line.bin(1, 4, 5);
        var grain = item("washed_gold_grain");
        var gold = item("gold_fines");
        var lower = washer.itemPort(Direction.DOWN);
        line.preset("wash_recovery");
        stop(line, 2, 6, Direction.DOWN, true);
        stop(line, 1, 4, Direction.UP, true);
        stop(line, 2, 3, front, true);
        stop(line, 1, 4, Direction.DOWN, true);
        h.startSequence().thenIdle(80).thenExecute(() -> {
            line.safe();
            h.assertTrue(line.plan.ready(h.getLevel(), lot), line.plan.issue(h.getLevel(), lot));
            washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            metals.setItem(0, new ItemStack(Items.IRON_NUGGET, 3));
            metals.setItem(1, new ItemStack(gold));
            fuel.setItem(0, new ItemStack(Items.CHARCOAL));
        }).thenIdle(60).thenExecute(() -> {
            h.assertTrue(metals.countItem(gold) == 1 && fuel.countItem(Items.CHARCOAL) == 1, "closed route ran");
            stop(line, 2, 6, Direction.DOWN, false);
        }).thenWaitUntil(() -> h.assertTrue(lower.getStackInSlot(0).is(grain), "no rewash " + washer.workingStack()))
            .thenIdle(40).thenExecute(() -> {
                h.assertTrue(lower.getStackInSlot(0).getCount() == 2 && kiln.isEmpty(), "charge bypass or bonus");
                stop(line, 1, 4, Direction.UP, false);
            }).thenWaitUntil(() -> h.assertTrue(kiln.countItem(grain) == 2, "charge did not arrive"))
            .thenIdle(60).thenExecute(() -> {
                h.assertTrue(fuel.countItem(Items.CHARCOAL) == 1 && kiln.countItem(grain) == 2, "fuel bypass");
                stop(line, 2, 3, front, false);
            }).thenWaitUntil(() -> h.assertTrue(kiln.countItem(Items.GOLD_NUGGET) == 2, "kiln did not finish"))
            .thenIdle(40).thenExecute(() -> {
                h.assertTrue(product.isEmpty() && fuel.isEmpty(), "collection bypass");
                stop(line, 1, 4, Direction.DOWN, false);
            }).thenWaitUntil(() -> h.assertTrue(product.countItem(Items.GOLD_NUGGET) == 2, "collection stalled"))
            .thenIdle(60).thenExecute(() -> {
                line.safe();
                h.assertTrue(product.countItem(Items.GOLD_NUGGET) == 2 && metals.countItem(gold) == 0
                    && metals.countItem(Items.IRON_NUGGET) == 3 && kiln.isEmpty() && lower.getStackInSlot(0).isEmpty(),
                    "unpaid or missing stock");
            }).thenSucceed();
    }
}
