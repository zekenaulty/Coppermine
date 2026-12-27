package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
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
        final int limit;
        int simulated, attempts;
        Runnable duringFill;

        Receiver(int limit) {
            super(1_000);
            this.limit = limit;
        }

        @Override public int fill(FluidStack stack, FluidAction action) {
            if (action.simulate()) return simulated = super.fill(stack, action);
            attempts++;
            var callback = duringFill;
            duringFill = null; // Only the explicit pull may use a fixture tied to the original well.
            if (callback != null) callback.run();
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
        // Drive the transfer directly. A later world tick may already have a different well in place.
        line.port().control = ConduitPort.Control.NEVER;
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
                && line.node.fluidDirection(Direction.EAST) == moved
                && line.node.fluidLight() == 32 - Integer.numberOfLeadingZeros(limit),
                "cursor or flow disagrees with acceptance");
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

    private static void blockedDuringFill(GameTestHelper h, Line line) {
        var competing = new Receiver(1_000);
        h.assertTrue(line.outlet.drain(bucket(), FluidAction.EXECUTE).isEmpty()
                && line.outlet.drain(500, FluidAction.EXECUTE).isEmpty()
                && line.outlet.drain(500, FluidAction.SIMULATE).isEmpty()
                && ((ConduitFluidOutlet) line.outlet).deliverTo(bucket(), competing) == 0 && competing.attempts == 0,
                "nested extraction reached the reserved outlet");
    }

    @GameTest(template = "test_room", batch = "conduit_outlet")
    public static void wellCannotDrainOrPackUntilReceiverReturns(GameTestHelper h) {
        var line = line(h, 250);
        var level = h.getLevel();
        var at = line.well.getBlockPos();
        var state = level.getBlockState(at);
        var block = FirstLavaContent.LAVA_WELL.get();
        var player = OmniToolGameTests.smith(h);
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false);
        line.sink.duringFill = () -> {
            blockedDuringFill(h, line);
            h.assertTrue(!block.onDestroyedByPlayer(state, level, at, player, true, state.getFluidState()), "allowed player break");
            var use = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(block.onSneakWrenched(state, use) == InteractionResult.FAIL, "allowed wrench pickup");
            h.assertTrue(level.getBlockEntity(at) == line.well, "original well changed during delivery");
        };
        line.pull(h);
        h.assertTrue(line.sink.getFluidAmount() == 250 && line.well.lava() == 750, "nested move changed the balance");
        var drops = Block.getDrops(state, level, at, line.well);
        h.assertTrue(drops.size() == 1 && drops.getFirst().getCount() == 1
                && block.onDestroyedByPlayer(state, level, at, player, true, state.getFluidState()), "pickup remained locked");
        level.setBlockAndUpdate(at, state);
        var replacement = (LavaWellEntity) level.getBlockEntity(at);
        replacement.applyComponentsFromItemStack(drops.getFirst());
        h.assertTrue(replacement != line.well && replacement.lava() == 750 && replacement.core() == CrucibleCore.NETHER
                && replacement.heat().equals("coppermine:master_solar_hearth"), "wrong contents after replacing well");
        var other = new Receiver(1_000);
        h.assertTrue(((ConduitFluidOutlet) line.outlet).deliverTo(bucket().copyWithAmount(500), other) == 0
                && other.attempts == 0 && line.outlet.drain(500, FluidAction.EXECUTE).isEmpty()
                && replacement.lava() == 750, "detached capability still supplied lava");
        line.port().speed = 0;
        var fresh = new Receiver(125);
        ConduitTestEndpoint.place(level, line.node.getBlockPos().east(), 1, 1).receiver = fresh;
        line.pull(h);
        h.assertTrue(fresh.getFluidAmount() == 125 && replacement.lava() == 625, "replacement was unreachable");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_outlet")
    public static void wellDeclinesStaleOffersAndUnlocksAfterFailure(GameTestHelper h) {
        var line = line(h, 1_000);
        var outlet = (ConduitFluidOutlet) line.outlet;
        var named = bucket();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("marked"));
        h.assertTrue(outlet.deliverTo(named, line.sink) == 0
                && outlet.deliverTo(new FluidStack(Fluids.WATER, 1_000), line.sink) == 0
                && outlet.deliverTo(bucket().copyWithAmount(1_001), line.sink) == 0
                && outlet.drain(named, FluidAction.EXECUTE).isEmpty()
                && line.sink.attempts == 0 && line.well.lava() == 1_000, "offered missing or differently typed fluid");
        var failure = new IllegalStateException("receiver failed before accepting");
        line.sink.duringFill = () -> { throw failure; };
        try {
            line.pull(h);
            h.fail("receiver failure hidden");
        } catch (IllegalStateException ex) {
            if (ex != failure) throw ex;
        }
        h.assertTrue(line.port().cursor == 0 && line.sink.isEmpty() && line.well.lava() == 1_000
                && outlet.drain(bucket(), FluidAction.EXECUTE).getAmount() == 1_000
                && line.well.lava() == 0, "failure debited or stranded lava");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_outlet")
    public static void downwardWellPushExcludesCompetingPull(GameTestHelper h) {
        var line = line(h, 1_000);
        var below = new Receiver(250);
        ConduitTestEndpoint.place(h.getLevel(), line.well.getBlockPos().below(), 1, 1).receiver = below;
        below.duringFill = () -> {
            blockedDuringFill(h, line);
            line.pull(h);
        };
        line.well.tick();
        h.assertTrue(below.getFluidAmount() == 250 && line.well.lava() == 750 && line.sink.attempts == 0
                && line.port().cursor == 0, "conduit competed with the direct push");
        line.pull(h);
        h.assertTrue(line.sink.getFluidAmount() == 750 && line.well.lava() == 0 && line.port().cursor == 1,
                "conduit did not recover the remainder");
        h.succeed();
    }
}
