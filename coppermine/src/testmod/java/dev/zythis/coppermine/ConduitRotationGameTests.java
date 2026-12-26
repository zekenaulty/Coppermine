package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The same ordered pair must take turns whether the budget comes from one or several offers. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitRotationGameTests {
    private record Line(CopperlineConduitEntity node, ConduitTestEndpoint source,
                        ConduitTestEndpoint near, ConduitTestEndpoint far) {
        ConduitPort pull(ConduitDomain domain) { return node.port(domain, Direction.WEST); }
    }

    private static Line line(GameTestHelper h, ConduitDomain domain) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 54, 40);
        var near = ConduitTestEndpoint.place(level, pos.south(), 27, 2);
        var far = ConduitTestEndpoint.place(level, pos.east().south(), 27, 2);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var end = (CopperlineConduitEntity) level.getBlockEntity(pos.east());
        node.port(domain, Direction.SOUTH).insert = end.port(domain, Direction.SOUTH).insert = true;
        var p = node.port(domain, Direction.WEST);
        p.control = ConduitPort.Control.ALWAYS;
        p.speed = ConduitPort.speeds(domain) - 1;
        p.extract = true;
        end.portsChanged();
        node.portsChanged();
        return new Line(node, source, near, far);
    }

    private static int iron(ConduitTestEndpoint endpoint) {
        int total = 0;
        for (int i = 0; i < endpoint.items.getSlots(); i++) {
            var stack = endpoint.items.getStackInSlot(i);
            if (stack.is(Items.IRON_INGOT)) total += stack.getCount();
        }
        return total;
    }

    private static int water(ConduitTestEndpoint endpoint) {
        int total = 0;
        for (var tank : endpoint.tanks) if (tank.getFluid().is(Fluids.WATER)) total += tank.getFluidAmount();
        return total;
    }

    private static void scheduledIron(GameTestHelper h, int stackSize) {
        var line = line(h, ConduitDomain.ITEM);
        for (int i = 0; i < 54; i++) line.source.items.setStackInSlot(i, new ItemStack(Items.IRON_INGOT, stackSize));
        h.runAfterDelay(100, () -> {
            int left = iron(line.source), a = iron(line.near), b = iron(line.far);
            int cursor = line.pull(ConduitDomain.ITEM).cursor;
            String result = "stack " + stackSize + ", remaining " + left + ", receivers " + a + "/" + b + ", cursor " + cursor;
            h.assertTrue(left + a + b == 54 * stackSize && a + b == 1280, "lost iron or throughput: " + result);
            h.assertTrue(a == 640 && b == 640 && cursor == 20, "unequal turns: " + result);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 130)
    public static void receiverTurnsWithSplitStacks(GameTestHelper h) { scheduledIron(h, 32); }

    @GameTest(template = "test_room", timeoutTicks = 130)
    public static void receiverTurnsWithWholeStacks(GameTestHelper h) { scheduledIron(h, 64); }

    @GameTest(template = "test_room", timeoutTicks = 130)
    public static void receiverTurnsWithSplitTanks(GameTestHelper h) {
        var line = line(h, ConduitDomain.FLUID);
        for (var tank : line.source.tanks) tank.setFluid(new FluidStack(Fluids.WATER, 10_000));
        h.runAfterDelay(100, () -> {
            int left = water(line.source), a = water(line.near), b = water(line.far);
            int cursor = line.pull(ConduitDomain.FLUID).cursor;
            String result = "remaining mB " + left + ", receivers " + a + "/" + b + ", cursor " + cursor;
            h.assertTrue(left == 0 && a + b == 400_000, "lost water or throughput: " + result);
            h.assertTrue(a == 200_000 && b == 200_000 && cursor == 20, "unequal turns: " + result);
            h.succeed();
        });
    }
}
