package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A placed Project Table exposes a compacting list of fluid types, unlike a row of fixed tanks. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitPoolGameTests {
    private record Line(CopperlineConduitEntity node, CopperlineConduitEntity end,
                        RefineryFluidPool source, RefineryFluidPool near, RefineryFluidPool far) {
        ConduitPort pull() { return node.port(ConduitDomain.FLUID, Direction.WEST); }
        void transfer(GameTestHelper h) { ConduitTransfer.fluids(h.getLevel(), node, Direction.WEST, pull()); }
    }

    private static RefineryFluidPool table(GameTestHelper h, BlockPos pos, int tanks) {
        var level = h.getLevel();
        level.setBlockAndUpdate(pos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var pool = ((ProjectTableEntity) level.getBlockEntity(pos)).fluidPool();
        var stack = new ItemStack(AllBlocks.FLUID_TANK.get().asItem(), tanks);
        h.assertTrue(pool.installTanks(stack, tanks) == tanks, "could not fit test tanks");
        return pool;
    }

    private static Line line(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 3));
        var source = table(h, pos.west(), 3);
        var near = table(h, pos.south(), 4);
        var far = table(h, pos.east().south(), 4);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var end = (CopperlineConduitEntity) level.getBlockEntity(pos.east());
        var line = new Line(node, end, source, near, far);
        line.pull().extract = true;
        line.pull().control = ConduitPort.Control.ALWAYS;
        line.pull().speed = ConduitPort.speeds(ConduitDomain.FLUID) - 1;
        node.port(ConduitDomain.FLUID, Direction.SOUTH).insert = true;
        end.port(ConduitDomain.FLUID, Direction.SOUTH).insert = true;
        node.portsChanged();
        end.portsChanged();
        return line;
    }

    private static void fill(GameTestHelper h, RefineryFluidPool pool, Fluid type, int amount) {
        h.assertTrue(pool.fill(new FluidStack(type, amount), FluidAction.EXECUTE) == amount, "incomplete supply");
    }

    private static void check(GameTestHelper h, String name, RefineryFluidPool pool, int water, int lava) {
        int w = pool.pureAmount(Fluids.WATER), l = pool.pureAmount(Fluids.LAVA);
        h.assertTrue(w == water && l == lava && pool.usedVolume() == water + lava,
                name + " expected water/lava " + water + "/" + lava + ", got " + w + "/" + l);
    }

    @GameTest(template = "test_room", batch = "conduit_pool")
    public static void mixedPoolUsesOneReceiverTurnInEitherOrder(GameTestHelper h) {
        var line = line(h);
        fill(h, line.source, Fluids.WATER, 10_000);
        fill(h, line.source, Fluids.LAVA, 10_000);
        h.runAfterDelay(5, () -> {
            check(h, "source", line.source, 0, 0);
            check(h, "near", line.near, 10_000, 10_000);
            check(h, "far", line.far, 0, 0);
            h.assertTrue(line.pull().cursor == 1, "two types should spend one turn");
            var registries = h.getLevel().registryAccess();
            var saved = line.node.saveWithoutMetadata(registries);
            line.pull().cursor = 0;
            line.node.loadWithComponents(saved, registries);
            fill(h, line.source, Fluids.LAVA, 10_000);
            fill(h, line.source, Fluids.WATER, 10_000);
            line.transfer(h);
            check(h, "second source", line.source, 0, 0);
            check(h, "second near", line.near, 10_000, 10_000);
            check(h, "second far", line.far, 10_000, 10_000);
            h.assertTrue(line.pull().cursor == 2, "lost the saved receiver turn");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "conduit_pool")
    public static void fullPoolCanShiftWithoutChangingTankCount(GameTestHelper h) {
        var line = line(h);
        fill(h, line.source, Fluids.LAVA, 6_000);
        fill(h, line.source, Fluids.WATER, 18_000);
        h.assertTrue(line.source.getTanks() == 2 && line.source.remainingVolume() == 0, "expected full pool");
        line.transfer(h);
        check(h, "source", line.source, 4_000, 0);
        check(h, "near", line.near, 14_000, 6_000);
        check(h, "far", line.far, 0, 0);
        h.assertTrue(line.source.getTanks() == 2 && line.pull().cursor == 1, "expected one type and one fill slot");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_pool")
    public static void poolRespectsLiveReservesAndRefusedTypes(GameTestHelper h) {
        var line = line(h);
        fill(h, line.source, Fluids.WATER, 10_000);
        fill(h, line.source, Fluids.LAVA, 10_000);
        var reserve = line.pull().extractFilter;
        reserve.limit = true;
        reserve.fluids[0] = new FluidStack(Fluids.WATER, 2_000);
        reserve.fluids[1] = new FluidStack(Fluids.LAVA, 1_000);
        for (var node : new CopperlineConduitEntity[]{line.node, line.end}) {
            node.port(ConduitDomain.FLUID, Direction.SOUTH).insertFilter.fluids[0] = new FluidStack(Fluids.LAVA, 1);
        }
        line.transfer(h);
        check(h, "filtered source", line.source, 10_000, 1_000);
        check(h, "filtered near", line.near, 0, 9_000);
        line.transfer(h);
        h.assertTrue(line.pull().cursor == 1, "blocked pull spent a turn");
        line.end.port(ConduitDomain.FLUID, Direction.SOUTH).insertFilter.clear();
        line.transfer(h);
        check(h, "source", line.source, 2_000, 1_000);
        check(h, "near", line.near, 0, 9_000);
        check(h, "far", line.far, 8_000, 0);
        h.assertTrue(line.pull().cursor == 2, "refused type lost its turn");
        h.succeed();
    }
}
