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
    private record Line(CopperlineConduitEntity node, CopperlineConduitEntity end, ConduitTestEndpoint source,
                        ConduitTestEndpoint near, ConduitTestEndpoint far) {
        ConduitPort pull(ConduitDomain domain) { return node.port(domain, Direction.WEST); }
    }

    private static Line line(GameTestHelper h, ConduitDomain... domains) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 54, 40);
        var near = ConduitTestEndpoint.place(level, pos.south(), 27, 2);
        var far = ConduitTestEndpoint.place(level, pos.east().south(), 27, 2);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        ConduitTestEndpoint.stopAfterTest(h, node, Direction.WEST);
        var end = (CopperlineConduitEntity) level.getBlockEntity(pos.east());
        for (var domain : domains) {
            node.port(domain, Direction.SOUTH).insert = end.port(domain, Direction.SOUTH).insert = true;
            var p = node.port(domain, Direction.WEST);
            p.control = ConduitPort.Control.ALWAYS;
            p.speed = ConduitPort.speeds(domain) - 1;
            p.extract = true;
        }
        end.portsChanged();
        node.portsChanged();
        return new Line(node, end, source, near, far);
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

    private static void pullBoth(GameTestHelper h, Line line) {
        ConduitTransfer.items(h.getLevel(), line.node, Direction.WEST, line.pull(ConduitDomain.ITEM));
        ConduitTransfer.fluids(h.getLevel(), line.node, Direction.WEST, line.pull(ConduitDomain.FLUID));
    }

    @GameTest(template = "test_room")
    public static void receiverTurnsSurviveBlockedPartialAndReload(GameTestHelper h) {
        var line = line(h, ConduitDomain.ITEM, ConduitDomain.FLUID);
        line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 32));
        line.source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 10_000));
        for (var sink : new ConduitTestEndpoint[]{line.near, line.far}) {
            for (int i = 0; i < sink.items.getSlots(); i++) sink.items.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
            for (var tank : sink.tanks) tank.setFluid(new FluidStack(Fluids.LAVA, tank.getCapacity()));
        }
        pullBoth(h, line);
        h.assertTrue(iron(line.source) == 32 && water(line.source) == 10_000
                && line.pull(ConduitDomain.ITEM).cursor == 0 && line.pull(ConduitDomain.FLUID).cursor == 0,
                "blocked receivers spent stock or a turn");

        // Only part of one offer fits. Reopening the other receiver must respect the saved turn.
        line.near.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 56));
        line.near.tanks[0].setFluid(new FluidStack(Fluids.WATER, 318_000));
        pullBoth(h, line);
        h.assertTrue(iron(line.near) == 64 && iron(line.source) == 24
                && water(line.near) == 320_000 && water(line.source) == 8_000, "partial acceptance did not balance");
        var registries = h.getLevel().registryAccess();
        var saved = line.node.saveWithoutMetadata(registries);
        line.pull(ConduitDomain.ITEM).cursor = line.pull(ConduitDomain.FLUID).cursor = 0;
        line.node.loadWithComponents(saved, registries);
        h.assertTrue(line.pull(ConduitDomain.ITEM).cursor == 1 && line.pull(ConduitDomain.FLUID).cursor == 1,
                "partial delivery did not save one turn");
        for (var sink : new ConduitTestEndpoint[]{line.near, line.far}) {
            sink.items.setStackInSlot(0, ItemStack.EMPTY);
            sink.tanks[0].setFluid(FluidStack.EMPTY);
        }
        pullBoth(h, line);
        h.assertTrue(iron(line.near) == 0 && iron(line.far) == 24 && iron(line.source) == 0
                && water(line.near) == 0 && water(line.far) == 8_000 && water(line.source) == 0,
                "reopened far receiver missed its saved turn");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void receiverTurnsRespectPriorityAndDisabledRotation(GameTestHelper h) {
        var line = line(h, ConduitDomain.ITEM, ConduitDomain.FLUID);
        for (var domain : new ConduitDomain[]{ConduitDomain.ITEM, ConduitDomain.FLUID}) {
            line.pull(domain).roundRobin = false;
        }
        for (int i = 0; i < 4; i++) {
            if (i == 2) {
                h.assertTrue(iron(line.near) == 128 && water(line.near) == 40_000, "nearest receiver did not win with rotation off");
                for (var domain : new ConduitDomain[]{ConduitDomain.ITEM, ConduitDomain.FLUID}) {
                    line.pull(domain).roundRobin = true;
                    line.end.port(domain, Direction.SOUTH).priority = 1;
                }
            }
            for (int slot = 0; slot < 2; slot++) {
                line.source.items.setStackInSlot(slot, new ItemStack(Items.IRON_INGOT, 32));
                line.source.tanks[slot].setFluid(new FluidStack(Fluids.WATER, 10_000));
            }
            pullBoth(h, line);
            h.assertTrue(iron(line.source) == 0 && water(line.source) == 0, "missed part of a fragmented batch");
        }
        h.assertTrue(iron(line.far) == 128 && water(line.far) == 40_000 && iron(line.near) == 128 && water(line.near) == 40_000,
                "rotation bypassed the high-priority receiver");
        h.succeed();
    }
}
