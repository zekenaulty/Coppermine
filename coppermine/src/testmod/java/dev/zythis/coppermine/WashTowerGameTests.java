package dev.zythis.coppermine;

import static dev.zythis.coppermine.WashHouseJobs.item;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashTowerGameTests {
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
}
