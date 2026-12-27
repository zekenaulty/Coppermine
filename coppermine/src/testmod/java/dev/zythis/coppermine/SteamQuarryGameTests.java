package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.steamEngine.PoweredShaftBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** #681. One quarry order is four stacks of cobbled deepslate on a common 256 RPM spindle. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SteamQuarryGameTests {
    private static final String BATCH = "steam_quarry";
    private static final BlockPos CELL = new BlockPos(2, 3, 3);
    private static final BlockPos FACE = CELL.east(17);
    private static final int ROLL_TICKS = 68, CAPTURE = ROLL_TICKS * 20;

    private static InsulatedThermalCellEntity cell(GameTestHelper h) {
        h.setBlock(CELL, SolarThermalContent.REINFORCED_CELL.get());
        return (InsulatedThermalCellEntity) h.getBlockEntity(CELL);
    }

    private static SteamQuarryTransfer connect(GameTestHelper h, SteamReserve reserve, SteamTrialDrive.Drive drive) {
        return SteamQuarryTransfer.connect(h.getLevel(), h.absolutePos(CELL.east(2)), reserve, drive);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 110)
    public static void refusedThenShortReceiptBuysExactlyOneTick(GameTestHelper h) {
        var cell = cell(h);
        var reserve = new SteamReserve(cell);
        cell.setStoredJoules(12_000);
        reserve.fill(new FluidStack(Fluids.WATER, 400), EXECUTE);
        h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 400 && cell.storedJoules() == 0, "unpaid batch");
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(FACE));
        var path = connect(h, reserve, drive);
        path.limit(0);
        path.checkGuards(h, true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(path.attempts() > 0, "no actual conduit offer"))
          .thenExecute(() -> {
            h.assertTrue(path.lastOffer() == 125 && path.received() == 0 && reserve.steam() == 400
                    && drive.remaining() == 0, "late refusal spent stock");
            path.limit(39);
        }).thenWaitUntil(() -> h.assertTrue(path.received() > 0, "no partial delivery"))
          .thenExecute(() -> {
            h.assertTrue(path.lastOffer() == 125 && path.received() == 39 && reserve.steam() == 361
                    && drive.remaining() == 39, "wrong partial debit");
            path.disconnect();
            path.checkGuards(h, false);
            drive.arm(true);
        }).thenIdle(1).thenExecute(() -> {
            h.assertTrue(drive.spent() == 20 && drive.getGeneratedSpeed() == 64, "missing first stroke");
        }).thenIdle(15).thenExecute(() -> {
            h.assertTrue(path.received() == 39 && reserve.steam() == 361 && drive.remaining() == 19
                    && drive.getGeneratedSpeed() == 0 && drive.exhaust() == 0 && drive.vented() == 20,
                    "stale receipt or extra stroke");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 340)
    public static void stockedQuarryFinishesOfflineWhenTheLastVentOpens(GameTestHelper h) {
        var cell = cell(h);
        h.setBlock(CELL.south(), SolarThermalContent.CONDUIT.get());
        h.setBlock(CELL.south(2), CompactReactorContent.BLOCK.get());
        var reactor = (CompactReactorEntity) h.getBlockEntity(CELL.south(2));
        reactor.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false);
        reactor.setEnabled(true);
        var reserve = new SteamReserve(cell);
        reserve.fill(new FluidStack(Fluids.WATER, 1_600), EXECUTE);
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(FACE));
        var line = SteamQuarryLine.local(h.getLevel(), drive.getBlockPos());
        var mill = SteamQuarryLine.sealed(h.getLevel(), h.absolutePos(FACE.west(5).south(2)));
        var path = connect(h, reserve, drive);
        path.limit(0);
        long[] start = new long[1];
        int[] attempts = new int[1];
        int[] warmup = new int[1];
        var seq = h.startSequence().thenWaitUntil(() ->
                h.assertTrue(cell.storedJoules() == 72_000, "three reactor steps, got " + cell.storedJoules()))
          .thenExecute(() -> {
            reactor.setEnabled(false);
            h.setBlock(CELL.south(), Blocks.AIR);
        });
        for (int i = 0; i < 4; ++i) {
            if (i > 0) seq.thenIdle(10);
            seq.thenExecute(() -> h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 400, "missed heat batch"));
        }
        seq.thenExecute(() -> {
            h.assertTrue(cell.storedJoules() == 23_625 && reserve.steam() == 1_600 && reserve.water() == 0,
                    "expected 48 kJ conversion plus three 125 J standby losses, left " + cell.storedJoules());
            start[0] = h.getTick();
            attempts[0] = path.attempts();
            path.limit(Integer.MAX_VALUE);
        }).thenWaitUntil(() -> h.assertTrue(path.received() > 0, "waiting for first scheduled delivery"));
        for (int i = 1; i <= 12; ++i) {
            int n = i;
            if (i > 1) seq.thenIdle(4).thenExecute(() -> h.assertTrue(path.attempts() == attempts[0] + n - 1,
                    "early delivery " + n)).thenIdle(1);
            seq.thenExecute(() -> h.assertTrue(path.attempts() == attempts[0] + n && path.lastOffer() == 125
                    && path.received() == 125 * n && drive.remaining() == path.received()
                    && reserve.steam() + path.received() == 1_600, "wrong scheduled receipt " + n));
        }
        seq.thenExecute(() -> {
            path.disconnect();
            h.assertTrue(drive.remaining() == 1_500 && reserve.steam() == 100, "short delivery");
            LogUtils.getLogger().info("STEAM_QUARRY received_mB={} delivery_ticks={} stranded_mB={}",
                    path.received(), h.getTick() - start[0], reserve.steam());
            drive.arm(true);
        }).thenWaitUntil(() -> line.verifyRunning(h)).thenExecute(() -> {
            warmup[0] = drive.spent();
            mill.verifyRunning(h);
            drive.capture(CAPTURE);
            line.load(h);
            mill.load(h);
        }).thenIdle(ROLL_TICKS).thenExecute(() -> {
            line.snapshot(h);
            mill.snapshot(h);
            h.assertTrue(drive.exhaust() == CAPTURE && drive.spent() == warmup[0] + CAPTURE,
                    "wrong payment at the rolls");
        }).thenIdle(1).thenExecute(() -> {
            mill.verifyDelivered(h);
            line.verifyStopped(h);
            line.verifyHeld(h);
            h.assertTrue(drive.vent(19) == 19, "short vent");
        }).thenIdle(10).thenExecute(() -> {
            line.verifyStopped(h);
            line.verifyHeld(h);
            h.assertTrue(drive.exhaust() == CAPTURE - 19 && drive.spent() == warmup[0] + CAPTURE
                    && drive.remaining() >= 20, "backpressure spent working stock");
            h.assertTrue(drive.vent(1) == 1, "blocked last mB");
        }).thenIdle(1).thenExecute(() -> {
            line.verifyRunning(h);
            line.verifyDelivered(h);
            h.assertTrue(drive.exhaust() == CAPTURE && drive.vented() == warmup[0] + 20, "unpaid last stroke");
        }).thenIdle(10).thenExecute(() -> {
            line.verifyStopped(h);
            line.verifyEmpty(h);
            mill.verifyEmpty(h);
            h.assertTrue(reactor.remaining() == 11_928_000 && reactor.xp() == 0
                    && reactor.port.getStackInSlot(1).getCount() == 1, "second fuel payment");
            h.assertTrue(path.received() == 1_500 && reserve.steam() == 100 && reserve.water() == 0
                    && drive.spent() == warmup[0] + 1_380 && drive.remaining() + drive.spent() == path.received(),
                    "unbalanced end of order");
            LogUtils.getLogger().info("STEAM_QUARRY warmup_mB={} work_mB={} exhaust_mB={} vented_mB={} left_mB={}",
                    warmup[0], drive.spent() - warmup[0], drive.exhaust(), drive.vented(), drive.remaining());
            h.assertTrue(drive.vent(Integer.MAX_VALUE) == CAPTURE && drive.vent(1) == 0, "second exhaust credit");
        }).thenIdle(12).thenExecute(() -> {
            line.verifyEmpty(h);
            line.verifyStopped(h);
            h.assertTrue(drive.remaining() == 0 && drive.spent() == 1_500
                    && drive.exhaust() + drive.vented() + reserve.steam() == 1_600, "runout failed");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 90)
    public static void fullDriveAndReplacedIntakeCannotConsumeAnotherBatch(GameTestHelper h) {
        var cell = cell(h);
        var reserve = new SteamReserve(cell);
        cell.setStoredJoules(12_000);
        reserve.fill(new FluidStack(Fluids.WATER, 400), EXECUTE);
        h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 400, "missing batch");
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(FACE));
        h.assertTrue(drive.fill(7_999) == 7_999, "missing starting balance");
        var path = connect(h, reserve, drive);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(path.received() > 0, "last mB did not fit"))
          .thenIdle(15).thenExecute(() -> {
            h.assertTrue(path.lastOffer() == 1 && path.attempts() == 1 && drive.room() == 0
                    && reserve.steam() == 399 && path.received() == 1, "overbooked inlet");
            // Lose the capability at the same coordinates while both conduits remain paired.
            ConduitTestEndpoint.place(h.getLevel(), h.absolutePos(FACE.west()), 1, 1);
            drive.arm(true);
        }).thenIdle(1).thenExecute(() -> {
            drive.arm(false);
            h.assertTrue(drive.room() == 20, "needed exactly one tick of room");
            path.checkGuards(h, false);
        }).thenIdle(15).thenExecute(() -> {
            h.assertTrue(drive.remaining() == 7_980 && drive.spent() == 20 && reserve.steam() == 399
                    && path.attempts() == 1, "replacement inherited the intake");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 360)
    public static void kindledBoilerRunsTheSameQuarryOverAnOrdinaryShaft(GameTestHelper h) {
        var rig = new NativeBoilerGameTests.Rig(h, false);
        var tank = rig.bottom.getBlockPos().above(2);
        var shaft = tank.east(3);
        var line = SteamQuarryLine.driven(h.getLevel(), shaft, false);
        var seq = h.startSequence().thenWaitUntil(rig::formed).thenExecute(() -> {
            rig.level.setBlockAndUpdate(shaft, AllBlocks.SHAFT.getDefaultState().setValue(AXIS, Direction.Axis.Z));
            rig.level.setBlockAndUpdate(tank.east(), AllBlocks.STEAM_ENGINE.getDefaultState()
                    .setValue(ATTACH_FACE, AttachFace.WALL).setValue(HORIZONTAL_FACING, Direction.EAST));
            h.assertTrue(rig.level.getBlockEntity(shaft) instanceof PoweredShaftBlockEntity, "missing engine shaft");
            rig.feed = 10;
        }).thenWaitUntil(() -> {
            var boiler = rig.bottom.boiler;
            h.assertTrue(boiler.attachedEngines == 1 && boiler.activeHeat == 1 && boiler.waterSupply == 10,
                    "waiting for one Kindled engine");
            line.verifyRunning(h);
        }).thenExecute(() -> {
            rig.credit = rig.reactor.remaining();
            LogUtils.getLogger().info("STEAM_QUARRY native_start_ticks={} start_J={} start_mB={}",
                    h.getTick(), 12_000_000 - rig.credit, rig.supplied);
            rig.supplied = 0;
            line.load(h);
        });
        // A 70-tick sample spans seven complete heat payments. The last tick is idle.
        seq.thenIdle(ROLL_TICKS).thenExecute(() -> line.snapshot(h))
          .thenIdle(1).thenExecute(() -> line.verifyDelivered(h))
          .thenIdle(1).thenExecute(() -> {
            line.verifyRunning(h);
            line.verifyEmpty(h);
            h.assertTrue(rig.supplied == 700 && rig.credit - rig.reactor.remaining() == 31_500, "native quarry bill");
            LogUtils.getLogger().info("STEAM_QUARRY native_ticks=70 heat_J={} water_mB={}",
                    rig.credit - rig.reactor.remaining(), rig.supplied);
            rig.credit = rig.reactor.remaining();
            rig.feed = 0;
        }).thenIdle(110).thenExecute(() -> {
            line.verifyStopped(h);
            line.verifyEmpty(h);
            h.assertTrue(rig.bottom.boiler.waterSupply == 0 && rig.supplied == 700
                    && rig.credit - rig.reactor.remaining() == 49_500, "wrong dry boiler cost");
            rig.reactor.setEnabled(false);
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 170)
    public static void brokenShaftHoldsTheFinalRoll(GameTestHelper h) {
        interruptTransmission(h, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 170)
    public static void unpairedEnderCogHoldsTheFinalRoll(GameTestHelper h) {
        interruptTransmission(h, true);
    }

    private static void interruptTransmission(GameTestHelper h, boolean remote) {
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(CELL));
        var line = SteamQuarryLine.driven(h.getLevel(), drive.getBlockPos(), remote);
        h.assertTrue(drive.fill(2_000) == 2_000, "commissioning fill");
        drive.arm(true);
        int[] warmup = new int[1];
        var seq = h.startSequence().thenWaitUntil(() -> line.verifyRunning(h)).thenExecute(() -> {
            warmup[0] = drive.spent();
            line.load(h);
        }).thenIdle(ROLL_TICKS).thenExecute(() -> {
            line.snapshot(h);
            line.interrupt();
        }).thenIdle(10).thenExecute(() -> {
            line.verifyStopped(h);
            line.verifyHeld(h);
            h.assertTrue(drive.spent() == warmup[0] + CAPTURE + 200, "source stopped burning across an open span");
            line.restore();
            line.verifyHeld(h);
        });
        // Placing a fresh shaft costs one propagation tick before the final stroke.
        if (!remote) seq.thenIdle(1).thenExecute(() -> line.verifyHeld(h));
        seq.thenIdle(1).thenExecute(() -> {
            line.verifyRunning(h);
            line.verifyDelivered(h);
            h.assertTrue(drive.spent() - warmup[0] == (remote ? 1_580 : 1_600), "wrong reconnect debit");
            LogUtils.getLogger().info("STEAM_QUARRY link={} warmup_mB={} order_with_interruption_mB={}",
                    remote ? "cog" : "shaft", warmup[0], drive.spent() - warmup[0]);
            drive.arm(false);
        }).thenIdle(10).thenExecute(() -> {
            line.verifyStopped(h);
            line.verifyEmpty(h);
            h.assertTrue(drive.remaining() + drive.vented() == 2_000 && drive.exhaust() == 0, "lost steam");
        }).thenSucceed();
    }
}
