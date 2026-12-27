package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.steamEngine.PoweredShaftBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Native Create 6.0.10 control. Seed the equipment and supplies. Let the heat network and Create do the work. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class NativeBoilerGameTests {
    private static final String BATCH = "native_boiler";

    private record Line(PoweredShaftBlockEntity shaft, StressGaugeBlockEntity gauge,
                        MechanicalPressBlockEntity press, DepotBlockEntity depot) {
        static Line mount(GameTestHelper h, BlockPos tank, Direction output) {
            var level = h.getLevel();
            var shaft = tank.south(3);
            var meter = shaft.relative(output);
            var press = meter.relative(output);
            // Let the engine convert a real perpendicular shaft. Leave its piston space empty.
            level.setBlockAndUpdate(shaft, AllBlocks.SHAFT.getDefaultState().setValue(AXIS, Direction.Axis.X));
            level.setBlockAndUpdate(tank.south(), AllBlocks.STEAM_ENGINE.getDefaultState()
                    .setValue(ATTACH_FACE, AttachFace.WALL).setValue(HORIZONTAL_FACING, Direction.SOUTH));
            h.assertTrue(level.getBlockEntity(shaft) instanceof PoweredShaftBlockEntity, "engine missed shaft at " + shaft);
            HydraulicRigGameTests.gauge(level, meter);
            level.setBlockAndUpdate(press.below(2), AllBlocks.DEPOT.getDefaultState());
            level.setBlockAndUpdate(press, AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(HORIZONTAL_FACING, output));
            return new Line((PoweredShaftBlockEntity) level.getBlockEntity(shaft), HydraulicRigGameTests.meter(level, meter),
                    (MechanicalPressBlockEntity) level.getBlockEntity(press), (DepotBlockEntity) level.getBlockEntity(press.below(2)));
        }

        void check(GameTestHelper h, int rpm, int capacity) {
            h.assertTrue(shaft.getGeneratedSpeed() == rpm && gauge.getSpeed() == rpm && press.getSpeed() == rpm,
                    "expected " + rpm + " RPM at " + press.getBlockPos() + ", got shaft/gauge/press "
                            + shaft.getGeneratedSpeed() + "/" + gauge.getSpeed() + "/" + press.getSpeed());
            if (rpm > 0) {
                h.assertTrue(!gauge.isOverStressed() && gauge.getNetworkStress() == 8 * rpm
                                && Math.abs(gauge.getNetworkCapacity() - capacity) < 0.01f,
                        "wrong press stress/capacity at " + press.getBlockPos() + ": "
                                + gauge.getNetworkStress() + "/" + gauge.getNetworkCapacity());
            }
        }

        void load() { depot.setHeldItem(new ItemStack(Items.COPPER_INGOT)); }

        void checkItem(GameTestHelper h, boolean stamped) {
            var item = depot.getHeldItem();
            var expected = stamped ? CopperlineGameTests.sheet() : Items.COPPER_INGOT;
            h.assertTrue(item.is(expected) && item.getCount() == 1,
                    "expected one " + expected + " at " + depot.getBlockPos() + ", got " + item);
        }
    }

    private static final class Rig {
        final GameTestHelper h;
        final ServerLevel level;
        final CompactReactorEntity reactor;
        final SolarHeatReceiverEntity receiver;
        final FluidTankBlockEntity bottom, top;
        final boolean twin;
        Line first, second;
        int feed, supplied, credit;

        Rig(GameTestHelper h, boolean twin) {
            this.h = h;
            this.level = h.getLevel();
            this.twin = twin;
            var base = h.absolutePos(new BlockPos(3, twin ? 3 : 2, 2));
            level.setBlockAndUpdate(base.below(), SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
            level.setBlockAndUpdate(base.below().west(), CompactReactorContent.BLOCK.get().defaultBlockState());
            receiver = (SolarHeatReceiverEntity) level.getBlockEntity(base.below());
            reactor = (CompactReactorEntity) level.getBlockEntity(base.below().west());
            receiver.setCap(twin ? HeatLevel.SEETHING : HeatLevel.KINDLED);
            reactor.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false);
            reactor.setEnabled(true);
            var corner = twin ? base.offset(1, 1, 1) : base.above(3);
            for (BlockPos pos : BlockPos.betweenClosed(base, corner))
                level.setBlockAndUpdate(pos.immutable(), AllBlocks.FLUID_TANK.getDefaultState());
            bottom = (FluidTankBlockEntity) level.getBlockEntity(base);
            top = (FluidTankBlockEntity) level.getBlockEntity(corner);
            h.onEachTick(() -> {
                if (feed == 0) return;
                int accepted = port(top).fill(water(feed), EXECUTE);
                h.assertTrue(accepted == feed, "boiler accepted " + accepted + " of " + feed + " mB");
                supplied += accepted;
            });
        }

        void formed() {
            h.assertTrue(bottom.isController() && top.getControllerBE() == bottom
                    && bottom.getTotalTankSize() == (twin ? 8 : 4), "ordinary tanks did not form");
            h.assertTrue(receiver.heatLevel() == receiver.heatCap(), "waiting for reactor heat");
        }

        void mount() {
            if (twin) {
                // Offset both presses outwards so their shafts, depots and work spaces stay independent.
                first = Line.mount(h, bottom.getBlockPos().south(), Direction.WEST);
                second = Line.mount(h, top.getBlockPos(), Direction.EAST);
            } else {
                first = Line.mount(h, bottom.getBlockPos().above(2), Direction.EAST);
            }
        }

        IFluidHandler port(FluidTankBlockEntity tank) {
            // Create invalidates tank capabilities when the first engine attaches or the last leaves.
            var port = level.getCapability(Capabilities.FluidHandler.BLOCK, tank.getBlockPos(),
                    tank == bottom ? Direction.WEST : Direction.UP);
            h.assertTrue(port != null, "missing fluid capability at " + tank.getBlockPos());
            return port;
        }

        void check(int heat, int water, int rpm, int capacity) {
            var boiler = bottom.boiler;
            h.assertTrue(boiler.attachedEngines == (twin ? 2 : 1), "attached engines: " + boiler.attachedEngines);
            h.assertTrue(boiler.activeHeat == heat, "expected heat " + heat + ", got " + boiler.activeHeat);
            h.assertTrue(boiler.waterSupply == water, "expected " + water + " mB/t, got " + boiler.waterSupply);
            first.check(h, rpm, capacity);
            if (twin) second.check(h, rpm, capacity);
        }

        void startSample() {
            credit = reactor.remaining();
            supplied = 0;
            first.load();
        }

        void finishSample(int heat, int joules) {
            check(heat, 20, 64, 16_384);
            first.checkItem(h, true);
            int paid = credit - reactor.remaining();
            h.assertTrue(paid == joules && supplied == 800,
                    "heat " + heat + " over 40 ticks cost " + paid + " J and " + supplied + " mB");
            LogUtils.getLogger().info("Native boiler: 4 tanks, heat {}, 40 ticks, {} J, {} mB, {} RPM, {}/{} SU, 1 copper sheet",
                    heat, paid, supplied, first.press.getSpeed(), first.gauge.getNetworkStress(), first.gauge.getNetworkCapacity());
            first.depot.setHeldItem(ItemStack.EMPTY);
        }
    }

    private static FluidStack water(int amount) { return new FluidStack(Fluids.WATER, amount); }

    private static void storage(GameTestHelper h, IFluidHandler inlet, IFluidHandler outlet) {
        h.assertTrue(inlet.fill(water(250), SIMULATE) == 250 && outlet.getFluidInTank(0).isEmpty(),
                "ordinary tank simulated fill changed contents");
        h.assertTrue(inlet.fill(water(250), EXECUTE) == 250 && outlet.getFluidInTank(0).getAmount() == 250,
                "ordinary tank members did not share the fill");
        h.assertTrue(outlet.drain(250, SIMULATE).getAmount() == 250 && outlet.drain(water(250), SIMULATE).getAmount() == 250
                && inlet.getFluidInTank(0).getAmount() == 250, "ordinary tank simulated drain changed contents");
        h.assertTrue(outlet.drain(water(150), EXECUTE).getAmount() == 150 && outlet.drain(100, EXECUTE).getAmount() == 100
                && inlet.getFluidInTank(0).isEmpty(), "ordinary tank failed to return its entire charge");
        int capacity = inlet.getTankCapacity(0);
        h.assertTrue(capacity > 250 && capacity == outlet.getTankCapacity(0)
                        && inlet.fill(water(capacity - 7), EXECUTE) == capacity - 7,
                "ordinary tank did not share usable capacity");
        h.assertTrue(inlet.fill(water(250), SIMULATE) == 7 && outlet.getFluidInTank(0).getAmount() == capacity - 7
                        && inlet.fill(water(250), EXECUTE) == 7, "partial fill did not respect headroom");
        h.assertTrue(inlet.fill(water(250), SIMULATE) == 0 && inlet.fill(water(250), EXECUTE) == 0
                        && outlet.drain(capacity, EXECUTE).getAmount() == capacity && inlet.getFluidInTank(0).isEmpty(),
                "full store accepted more water or lost stock");
    }

    private static void boilerPorts(Rig rig) {
        for (var tank : new FluidTankBlockEntity[]{rig.bottom, rig.top}) {
            var port = rig.port(tank);
            rig.h.assertTrue(port.fill(water(500), SIMULATE) == 500 && port.getFluidInTank(0).isEmpty(),
                    "unexpected boiler inventory at " + tank.getBlockPos());
            for (var action : IFluidHandler.FluidAction.values()) {
                rig.h.assertTrue(port.fill(new FluidStack(Fluids.LAVA, 500), action) == 0,
                        "boiler accepted lava at " + tank.getBlockPos() + " on " + action);
                rig.h.assertTrue(port.drain(500, action).isEmpty() && port.drain(water(500), action).isEmpty(),
                        "boiler returned fluid at " + tank.getBlockPos() + " on " + action);
            }
        }
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 250)
    public static void tankPortsBecomeWaterOnlyWhenAnEngineAttaches(GameTestHelper h) {
        var rig = new Rig(h, false);
        h.startSequence().thenWaitUntil(rig::formed)
                .thenExecute(() -> {
                    storage(h, rig.port(rig.bottom), rig.port(rig.top));
                    storage(h, rig.port(rig.top), rig.port(rig.bottom));
                    rig.mount();
                })
                .thenWaitUntil(() -> rig.check(1, 0, 0, 0))
                .thenExecute(() -> boilerPorts(rig))
                .thenIdle(15)
                .thenExecute(() -> {
                    rig.check(1, 0, 0, 0);
                    h.assertTrue(rig.port(rig.bottom).fill(water(25), EXECUTE) == 25
                            && rig.port(rig.top).fill(water(25), EXECUTE) == 25, "boiler ports refused water");
                })
                .thenWaitUntil(() -> rig.check(1, 10, 64, 16_384))
                // A single 50 mB pulse can hold the displayed supply through a complete stroke.
                // No further water enters. Never book that peak again as exportable volume.
                .thenExecute(rig::startSample).thenIdle(40)
                .thenExecute(() -> {
                    rig.check(1, 10, 64, 16_384);
                    rig.first.checkItem(h, true);
                    h.assertTrue(rig.supplied == 0 && rig.credit - rig.reactor.remaining() == 18_000,
                            "isolated pulse drew additional water or unexpected heat");
                    boilerPorts(rig);
                    rig.level.setBlockAndUpdate(rig.first.shaft.getBlockPos().north(2), Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> h.assertFalse(rig.bottom.boiler.isActive(), "last engine did not detach"))
                .thenExecute(() -> {
                    storage(h, rig.port(rig.top), rig.port(rig.bottom));
                    LogUtils.getLogger().info("Native boiler: shared tank, 25 + 25 mB once, 1 sheet, no drain, storage restored");
                }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 320)
    public static void fourTanksPressCopperAtBothPaidHeatLevels(GameTestHelper h) {
        var rig = new Rig(h, false);
        h.startSequence().thenWaitUntil(rig::formed).thenExecute(rig::mount)
                .thenExecute(() -> rig.feed = 20)
                .thenWaitUntil(() -> rig.check(1, 20, 64, 16_384))
                .thenExecute(rig::startSample).thenIdle(40)
                .thenExecute(() -> {
                    rig.finishSample(1, 18_000);
                    rig.receiver.setCap(HeatLevel.SEETHING);
                })
                .thenWaitUntil(() -> rig.check(2, 20, 64, 16_384))
                .thenExecute(rig::startSample).thenIdle(40)
                .thenExecute(() -> rig.finishSample(2, 48_000))
                .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 550)
    public static void interruptWaterAndHeatIndependentlyAndResumeRealWork(GameTestHelper h) {
        var rig = new Rig(h, false);
        h.startSequence().thenWaitUntil(rig::formed).thenExecute(rig::mount)
                .thenExecute(() -> rig.feed = 10)
                .thenWaitUntil(() -> rig.check(1, 10, 64, 16_384))
                .thenExecute(() -> {
                    rig.credit = rig.reactor.remaining();
                    rig.feed = 0;
                })
                // Create keeps the peak across ten five-tick samples and recomputes it on wrap.
                .thenIdle(110)
                .thenExecute(() -> {
                    rig.check(1, 0, 0, 0);
                    h.assertTrue(rig.credit - rig.reactor.remaining() == 49_500, "dry receiver stopped paying for Kindled heat");
                    rig.first.load();
                })
                .thenIdle(35)
                .thenExecute(() -> {
                    rig.first.checkItem(h, false);
                    rig.feed = 10;
                })
                .thenWaitUntil(() -> rig.check(1, 10, 64, 16_384))
                .thenWaitUntil(() -> rig.first.checkItem(h, true))
                .thenExecute(() -> {
                    rig.first.depot.setHeldItem(ItemStack.EMPTY);
                    rig.reactor.setEnabled(false);
                    rig.credit = rig.reactor.remaining();
                })
                .thenWaitUntil(() -> rig.check(0, 10, 0, 0))
                .thenExecute(() -> rig.first.load())
                .thenIdle(35)
                .thenExecute(() -> {
                    rig.check(0, 10, 0, 0);
                    rig.first.checkItem(h, false);
                    h.assertTrue(rig.reactor.remaining() == rig.credit, "disabled reactor spent fuel");
                    rig.reactor.setEnabled(true);
                })
                .thenWaitUntil(() -> rig.check(1, 10, 64, 16_384))
                .thenWaitUntil(() -> rig.first.checkItem(h, true))
                .thenExecute(() -> LogUtils.getLogger().info("Native boiler: 110 dry ticks cost 49500 J, heat off cost 0 J, each restart stamped 1 sheet"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 350)
    public static void twoEnginesShareEightTanksAndBothNeedWaterAndHeat(GameTestHelper h) {
        var rig = new Rig(h, true);
        h.startSequence().thenWaitUntil(rig::formed).thenExecute(rig::mount)
                .thenExecute(() -> rig.feed = 10)
                .thenWaitUntil(() -> rig.check(2, 10, 48, 8_192))
                .thenExecute(() -> rig.feed = 20)
                .thenWaitUntil(() -> rig.check(2, 20, 64, 16_384))
                .thenExecute(() -> {
                    rig.first.load();
                    rig.second.load();
                })
                .thenWaitUntil(() -> {
                    rig.first.checkItem(h, true);
                    rig.second.checkItem(h, true);
                })
                .thenExecute(() -> {
                    rig.check(2, 20, 64, 16_384);
                    rig.receiver.setCap(HeatLevel.KINDLED);
                })
                .thenWaitUntil(() -> rig.check(1, 20, 48, 8_192))
                .thenExecute(() -> LogUtils.getLogger().info("Native boiler: 8 tanks, 2 presses, 2 sheets at 2 x 16384 SU; half heat or water gave 2 x 8192 SU"))
                .thenSucceed();
    }
}
