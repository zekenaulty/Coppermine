package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A placed, drain-only source and a receiver that changes its mind after simulation. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitOutletGameTests {
    private static final class Receiver extends FluidTank {
        int limit, simulated, attempts;
        Runnable duringFill = () -> {};

        Receiver(int limit) {
            super(1_000);
            this.limit = limit;
        }

        @Override public int fill(FluidStack stack, FluidAction action) {
            if (action.simulate()) return simulated = super.fill(stack, action);
            attempts++;
            duringFill.run();
            int room = Math.min(stack.getAmount(), limit - getFluidAmount());
            return room <= 0 ? 0 : super.fill(stack.copyWithAmount(room), action);
        }
    }

    private record Line(LavaWellEntity well, IFluidHandler outlet, CopperlineConduitEntity node, Receiver sink) {
        ConduitPort port() { return node.port(ConduitDomain.FLUID, Direction.WEST); }
        void pull(GameTestHelper h) { ConduitTransfer.fluids(h.getLevel(), node, Direction.WEST, port()); }
    }

    private static Line line(GameTestHelper h, int limit) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var at = pos.west();
        level.setBlockAndUpdate(at, FirstLavaContent.LAVA_WELL.get().defaultBlockState());
        var well = (LavaWellEntity) level.getBlockEntity(at);
        var stack = new ItemStack(FirstLavaContent.LAVA_WELL_ITEM.get());
        var tag = new CompoundTag();
        tag.putInt("Lava", 1_000);
        tag.putString("Core", "nether");
        tag.putString("Heat", "coppermine:master_solar_hearth");
        stack.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        well.applyComponentsFromItemStack(stack);
        var outlet = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.EAST);
        var sink = new Receiver(limit);
        ConduitTestEndpoint.place(level, pos.east(), 1, 1).receiver = sink;
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var line = new Line(well, outlet, node, sink);
        line.port().extract = true;
        line.port().control = ConduitPort.Control.ALWAYS;
        line.port().speed = ConduitPort.speeds(ConduitDomain.FLUID) - 1;
        node.port(ConduitDomain.FLUID, Direction.EAST).insert = true;
        node.portsChanged();
        return line;
    }

    private static FluidStack bucket() { return new FluidStack(Fluids.LAVA, 1_000); }

    private static void check(GameTestHelper h, int limit) {
        var line = line(h, limit);
        var offered = line.outlet.drain(bucket(), FluidAction.SIMULATE);
        h.assertTrue(offered.getAmount() == 1_000 && line.sink.fill(offered, FluidAction.SIMULATE) == 1_000
                && line.well.lava() == 1_000 && line.sink.isEmpty(), "simulation changed a tank");
        line.sink.simulated = 0;
        line.pull(h);
        h.assertTrue(line.sink.simulated == 1_000 && line.sink.attempts == 1, "expected one full offer and one execution");
        h.assertTrue(line.sink.getFluidAmount() == limit && (limit == 0 || line.sink.getFluid().is(Fluids.LAVA))
                && line.well.lava() == 1_000 - limit, "expected " + (1_000 - limit) + "/" + limit
                + " lava, got " + line.well.lava() + "/" + line.sink.getFluidAmount());
        int moved = limit == 0 ? 0 : 1;
        h.assertTrue(line.port().cursor == moved && line.node.fluidDirection(Direction.WEST) == -moved
                && line.node.fluidDirection(Direction.EAST) == moved, "cursor or flow disagrees with acceptance");
        for (var action : FluidAction.values())
            h.assertTrue(line.outlet.fill(bucket(), action) == 0, "public fill opened");
        var registries = h.getLevel().registryAccess();
        var saved = line.well.saveWithoutMetadata(registries);
        line.well.loadWithComponents(saved, registries);
        h.assertTrue(line.well.lava() == 1_000 - limit, "serialized a different remainder");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_outlet")
    public static void wellKeepsRefusedBucket(GameTestHelper h) { check(h, 0); }

    @GameTest(template = "test_room", batch = "conduit_outlet")
    public static void wellKeepsPartialRemainder(GameTestHelper h) { check(h, 250); }

    @GameTest(template = "test_room", batch = "conduit_outlet")
    public static void wellDebitsFullAcceptanceOnce(GameTestHelper h) { check(h, 1_000); }
}
