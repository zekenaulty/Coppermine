package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;

/** #681. Replace the stopped controller with its saved block entity, never a second paid lot. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SteamCheckpointGameTests {
    private static final String BATCH = "steam_checkpoint";
    private static final BlockPos CELL = new BlockPos(2, 3, 3);
    private static final BlockPos FACE = CELL.east(17);

    private static SteamTrialDrive.Drive commission(GameTestHelper h) {
        h.setBlock(CELL, SolarThermalContent.REINFORCED_CELL.get());
        var cell = (InsulatedThermalCellEntity) h.getBlockEntity(CELL);
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(FACE));
        cell.setStoredJoules(12_000);
        drive.commission(cell).path().checkGuards(h, true);
        ledger(h, drive, 400, 0, 0, 0);
        return drive;
    }

    private static void ledger(GameTestHelper h, SteamTrialDrive.Drive drive, int stock, int inlet, int spent, int exhaust) {
        var cell = (InsulatedThermalCellEntity) h.getBlockEntity(CELL);
        h.assertTrue(cell.storedJoules() == 0 && stock + inlet + spent == 400 && drive.checkpoint().stock() == stock
                && drive.remaining() == inlet && drive.spent() == spent && drive.exhaust() == exhaust
                && drive.vented() == spent - exhaust && drive.fill(1) == 0,
                "wrong reserve/inlet/spent/exhaust " + drive.checkpoint().stock() + "/" + drive.remaining()
                        + "/" + drive.spent() + "/" + drive.exhaust());
    }

    private static CompoundTag save(GameTestHelper h, SteamTrialDrive.Drive drive) {
        return drive.saveWithFullMetadata(h.getLevel().registryAccess());
    }

    private static SteamTrialDrive.Drive replace(GameTestHelper h, SteamTrialDrive.Drive old, CompoundTag tag) {
        var level = h.getLevel();
        var pos = old.getBlockPos();
        var fresh = (SteamTrialDrive.Drive) BlockEntity.loadStatic(pos, old.getBlockState(), tag, level.registryAccess());
        h.assertTrue(fresh != null && old.stopped(), "expected a valid stopped checkpoint");
        level.removeBlockEntity(pos);
        level.setBlockEntity(fresh);
        h.assertTrue(level.getBlockEntity(pos) == fresh && fresh.stopped() && fresh.getSpeed() == 0
                && fresh.getGeneratedSpeed() == 0 && old.fill(1) == 0 && old.vent(1) == 0 && !old.release(),
                "stale controller or saved motion");
        return fresh;
    }

    private static void shaft(GameTestHelper h, int rpm) {
        var shaft = (KineticBlockEntity) h.getBlockEntity(FACE.south());
        h.assertTrue(Math.abs(shaft.getSpeed()) == rpm, "shaft at " + shaft.getSpeed() + " RPM");
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 180)
    public static void lastIntakeAndExhaustUnitsSurviveStoppedReload(GameTestHelper h) {
        var old = commission(h);
        h.setBlock(FACE.south(), AllBlocks.SHAFT.getDefaultState().setValue(AXIS, Direction.Axis.Z));
        var path = old.checkpoint().path();
        path.limit(39);
        var seq = h.startSequence().thenWaitUntil(() -> h.assertTrue(path.received() > 0, "no 39 mB receipt"))
          .thenExecute(() -> {
            path.limit(0);
            ledger(h, old, 361, 39, 0, 0);
            old.arm(true);
        }).thenIdle(1).thenExecute(() -> {
            shaft(h, 64);
            old.arm(false);
        }).thenIdle(2).thenExecute(() -> {
            shaft(h, 0);
            ledger(h, old, 361, 19, 20, 20);
            h.assertTrue(!old.release(), "released prepaid stock");
            var fresh = replace(h, old, save(h, old));
            path.checkGuards(h, false);
            fresh.arm(true);
            h.assertTrue(fresh.stopped() && fresh.vent(20) == 0 && !fresh.release(), "detached payment");
            ledger(h, fresh, 361, 19, 20, 20);
            var lot = fresh.checkpoint();
            h.assertTrue(lot.reconnect() && !lot.reconnect(), "expected exactly one reattachment");
            path.disconnect();
            path.checkGuards(h, false);
            lot.path().checkGuards(h, true);
            lot.path().limit(1);
        });
        seq.thenWaitUntil(() -> h.assertTrue(current(h).checkpoint().path().received() > 0, "missing final mB"))
          .thenExecute(() -> {
            var drive = current(h);
            drive.checkpoint().path().limit(0);
            ledger(h, drive, 360, 20, 20, 20);
            h.assertTrue(drive.stopped() && !old.checkpoint().release(), "old controller still owns line");
            try {
                old.recordPayment();
                h.fail("old receipt replaced a later payment");
            } catch (IllegalStateException expected) {
                drive.checkpoint().path().checkGuards(h, true);
            }
            drive.arm(true);
        }).thenIdle(2).thenExecute(() -> {
            shaft(h, 0);
            ledger(h, current(h), 360, 20, 20, 20);
            h.assertTrue(current(h).vent(19) == 19, "missing first vent");
        }).thenIdle(3).thenExecute(() -> {
            shaft(h, 0);
            ledger(h, current(h), 360, 20, 20, 1);
            h.assertTrue(current(h).vent(1) == 1, "missing final vent");
        }).thenIdle(1).thenExecute(() -> {
            shaft(h, 64);
            ledger(h, current(h), 360, 0, 40, 20);
            current(h).checkpoint().path().limit(125);
        }).thenWaitUntil(() -> h.assertTrue(current(h).checkpoint().stock() == 0, "remaining stock in transit"))
          .thenExecute(() -> ledger(h, current(h), 0, 360, 40, 20));
        for (int i = 0; i < 18; ++i) {
            seq.thenExecute(() -> h.assertTrue(current(h).vent(20) == 20, "short exhaust")).thenIdle(1);
        }
        seq.thenExecute(() -> {
            var drive = current(h);
            drive.arm(false);
            ledger(h, drive, 0, 0, 400, 20);
            h.assertTrue(!drive.release() && drive.vent(21) == 20 && drive.vent(1) == 0, "exhaust released twice");
        }).thenIdle(2).thenExecute(() -> {
            var drive = current(h);
            var resumed = drive.checkpoint().path();
            ledger(h, drive, 0, 0, 400, 0);
            shaft(h, 0);
            h.assertTrue(path.received() == 39 && resumed.received() == 361 && drive.release()
                    && !drive.release() && h.getLevel().isEmptyBlock(h.absolutePos(FACE)), "unsafe disassembly");
            resumed.checkGuards(h, false);
            LogUtils.getLogger().info("STEAM_CHECKPOINT before_mB={} after_mB={} spent_mB={} vented_mB={}",
                    path.received(), resumed.received(), drive.spent(), drive.vented());
        }).thenSucceed();
    }

    private static SteamTrialDrive.Drive current(GameTestHelper h) {
        return (SteamTrialDrive.Drive) h.getBlockEntity(FACE);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 90)
    public static void previouslyValidImageCannotWithdrawAgain(GameTestHelper h) {
        var drive = commission(h);
        var earlier = save(h, drive);
        var level = h.getLevel();
        var source = h.absolutePos(CELL.east(2));
        var sink = h.absolutePos(FACE.west());
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, source, Direction.EAST);
        var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, sink, Direction.WEST);
        h.assertTrue(items.insertItem(0, new ItemStack(Items.COPPER_INGOT), false).isEmpty()
                && energy.receiveEnergy(75, false) == 75, "failed to seed unrelated domains");
        var path = drive.checkpoint().path();
        path.limit(40);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(path.received() > 0, "no transfer"))
          .thenExecute(() -> {
            path.limit(0);
            ledger(h, drive, 360, 40, 0, 0);
            var latest = save(h, drive);
            var stale = replace(h, drive, earlier);
            h.assertTrue(!stale.checkpoint().reconnect() && stale.room() == 0, "accepted a rollback");
            stale.arm(true);
            path.checkGuards(h, false);
            // Only the matching image can reclaim this line.
            var fresh = replace(h, stale, latest);
            h.assertTrue(fresh.checkpoint().reconnect(), "lost latest receipt");
            h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, source, Direction.EAST) == items
                    && level.getCapability(Capabilities.EnergyStorage.BLOCK, sink, Direction.WEST) == energy
                    && energy.getEnergyStored() == 75 && items.getStackInSlot(0).is(Items.COPPER_INGOT)
                    && items.getStackInSlot(0).getCount() == 1, "fluid reattachment lost items or energy");
            fresh.checkpoint().path().checkGuards(h, true);
        }).thenIdle(11).thenExecute(() -> {
            ledger(h, current(h), 360, 40, 0, 0);
            h.assertTrue(current(h).stopped() && current(h).checkpoint().path().attempts() > 0,
                    "expected an idle drive with a closed inlet");
            current(h).checkpoint().path().disconnect();
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 100)
    public static void interruptionDropsArmAndReplacementCellCannotResume(GameTestHelper h) {
        var drive = commission(h);
        var lot = drive.checkpoint();
        var path = lot.path();
        var near = h.getBlockEntity(CELL.east(3));
        var far = h.getBlockEntity(FACE.west(2));
        path.limit(40);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(path.received() > 0, "no transfer"))
          .thenExecute(() -> {
            path.limit(0);
            drive.arm(true);
            RemotePair.connect(h.getLevel(), near, far, false);
            path.checkGuards(h, false);
        }).thenIdle(3).thenExecute(() -> {
            ledger(h, drive, 360, 40, 0, 0);
            h.assertTrue(drive.stopped(), "armed during interruption");
            var fresh = replace(h, drive, save(h, drive));
            h.assertTrue(!fresh.checkpoint().reconnect(), "reattached a broken pair");
            RemotePair.connect(h.getLevel(), near, far, true);
            h.assertTrue(fresh.checkpoint().reconnect(), "missing original pair");
        }).thenIdle(2).thenExecute(() -> {
            ledger(h, current(h), 360, 40, 0, 0);
            current(h).arm(true);
        }).thenIdle(1).thenExecute(() -> {
            var fresh = current(h);
            ledger(h, fresh, 360, 20, 20, 20);
            h.assertTrue(fresh.vent(20) == 20, "expected room for another tick");
            h.setBlock(CELL, Blocks.AIR);
            h.setBlock(CELL, SolarThermalContent.REINFORCED_CELL.get());
        }).thenIdle(6).thenExecute(() -> {
            var fresh = current(h);
            fresh.checkpoint().path().checkGuards(h, false);
            ledger(h, fresh, 360, 20, 20, 0);
            h.assertTrue(fresh.stopped() && !fresh.release(), "replacement inherited the cell");
            var next = replace(h, fresh, save(h, fresh));
            h.assertTrue(!next.checkpoint().reconnect(), "wrong payer after reload");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void newIntakeAtSamePositionIsNotOurs(GameTestHelper h) {
        var drive = commission(h);
        var fresh = replace(h, drive, save(h, drive));
        var pos = h.absolutePos(FACE.west());
        var other = ConduitTestEndpoint.place(h.getLevel(), pos, 1, 1);
        h.assertTrue(!fresh.checkpoint().reconnect() && h.getLevel().getCapability(
                Capabilities.FluidHandler.BLOCK, pos, Direction.WEST) == other.fluids, "overwrote foreign attachment");
        drive.checkpoint().path().checkGuards(h, false);
        ledger(h, fresh, 400, 0, 0, 0);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void malformedBalancesNeverBecomeFreeFills(GameTestHelper h) {
        var drive = commission(h);
        for (var field : new String[]{"Lot", "Drive", "LastTick", "Inlet", "Spent", "Exhaust", "Reserve"}) {
            var tag = save(h, drive);
            tag.getCompound(SteamCheckpoint.KEY).remove(field);
            reject(h, drive, tag);
        }
        var missing = save(h, drive);
        missing.remove(SteamCheckpoint.KEY);
        reject(h, drive, missing);
        var empty = (SteamTrialDrive.Drive) drive.getType().create(drive.getBlockPos(), drive.getBlockState());
        try {
            empty.read(missing, h.getLevel().registryAccess(), false);
            h.fail("fresh drive accepted prepaid marker without balances");
        } catch (IllegalArgumentException expected) {
            ledger(h, drive, 400, 0, 0, 0);
        }
        var moved = save(h, drive);
        moved.getCompound(SteamCheckpoint.KEY).putLong("Drive", h.absolutePos(FACE.west()).asLong());
        reject(h, drive, moved);
        for (int[] balances : new int[][]{{401, -1, 0, 0}, {400, 1, 0, 0}, {399, 0, 1, 0},
                {360, 0, 40, 21}, {400, 0, 0, 1}, {Integer.MAX_VALUE - 18, Integer.MAX_VALUE, 420, 0}}) {
            var tag = save(h, drive);
            var saved = tag.getCompound(SteamCheckpoint.KEY);
            saved.putInt("Reserve", balances[0]);
            saved.putInt("Inlet", balances[1]);
            saved.putInt("Spent", balances[2]);
            saved.putInt("Exhaust", balances[3]);
            reject(h, drive, tag);
        }
        drive.checkpoint().path().checkGuards(h, true);
        drive.checkpoint().path().disconnect();
        h.succeed();
    }

    private static void reject(GameTestHelper h, SteamTrialDrive.Drive drive, CompoundTag tag) {
        try {
            drive.read(tag, h.getLevel().registryAccess(), false);
        } catch (IllegalArgumentException expected) {
            ledger(h, drive, 400, 0, 0, 0);
            return;
        }
        h.fail("accepted invalid checkpoint " + tag);
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void ordinaryDriveStillLastsOnePlacement(GameTestHelper h) {
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(FACE));
        h.assertTrue(drive.fill(40) == 40, "ordinary drive refused stock");
        var saved = save(h, drive);
        saved.putFloat("Speed", 64f);
        var fresh = replace(h, drive, saved);
        h.assertTrue(fresh.checkpoint() == null && fresh.remaining() == 0 && fresh.spent() == 0
                && fresh.exhaust() == 0 && fresh.fill(1) == 1, "changed one-placement trial");
        h.succeed();
    }
}
