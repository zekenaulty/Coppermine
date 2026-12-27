package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import dev.zythis.coppermine.SteamReserveHallGameTests.Rig;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #681. Two identical shafts. No credit for an unfinished lot or the 224 conduits left as ballast. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SteamTrialBankGameTests {
    private record Row(Rig west, Rig center, Rig east) {
        List<Rig> stations() { return List.of(west, center, east); }

        static Row install(GameTestHelper h, int z) {
            var gearbox = AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
            var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
            for (int x = 4; x <= 18; ++x)
                h.setBlock(new BlockPos(x, 2, z - 1), (x - 4) % 7 == 0 ? gearbox : shaft);
            return new Row(new Rig(h, new BlockPos(4, 2, z)), new Rig(h, new BlockPos(11, 2, z)),
                    new Rig(h, new BlockPos(18, 2, z)));
        }

        long delivered() { return west.output() + center.output() - 224 + east.output(); }

        long pending() { return stations().stream().filter(r -> r.menu.paid()).count(); }

        boolean ready() { return stations().stream().allMatch(r -> r.plant.hall.commissioned()); }

        void order(GameTestHelper h) {
            for (var r : stations()) {
                h.assertTrue(Math.abs(r.plant.getSpeed()) == 64 && r.plant.networkBudget() == 16_384
                        && r.plant.networkLoad() == 14_208 && r.menu.hot(), "wrong shaft or load");
                for (var part : r.bill) r.deposit(part.copyWithCount((r == center ? 1 : 2) * part.getCount()));
                h.assertTrue(r.menu.clickMenuButton(r.player, RefineryHallMenu.DRAW), "draw refused");
                if (r == center) r.leave31Spaces();
                else h.assertTrue(r.menu.clickMenuButton(r.player, RefineryHallMenu.REPEAT), "repeat refused");
            }
        }

        void hold(GameTestHelper h, int ticks) {
            for (var r : List.of(west, east)) {
                r.stock(0, 32);
                h.assertTrue(r.paidJob().getFloat("Travel") == (ticks - 76) * 64, "wrong paid travel");
            }
            center.stock(0, 225);
            h.assertTrue(center.menu.ready(), "blocked lot vanished");
        }

        void finished(GameTestHelper h) {
            for (var r : stations()) {
                r.stock(0, r == center ? 256 : 64);
                h.assertTrue(!r.menu.paid(), "job still pending");
            }
        }
    }

    @GameTest(template = "works_lot", batch = "steam_reserve_hall", timeoutTicks = 290)
    public static void threeHallsShareOneDriveAndKeepIndependentPaidJobs(GameTestHelper h) {
        var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(new BlockPos(11, 2, 4)));
        var sealed = new BlockPos(11, 2, 14);
        h.setBlock(sealed, WaterMillContent.INDUSTRIAL_COMPACT.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
        var mill = (CompactWaterMillEntity) h.getBlockEntity(sealed);
        h.assertTrue(mill.setSelectedRpm(64), "cannot select the control gear");
        var trial = Row.install(h, 6);
        var control = Row.install(h, 16);
        h.assertTrue(drive.fill(800) == 800, "commissioning fill");
        int[] warmup = new int[1];
        drive.arm(true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(trial.ready() && control.ready(), "waiting for two rows"))
          .thenExecute(() -> {
            warmup[0] = drive.spent();
            int refill = 2_140 - drive.remaining();
            h.assertTrue(drive.fill(refill) == refill && drive.remaining() == 2_140, "wrong working reserve");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL stations=3 load_SU={} capacity_SU={} warmup_mB={}",
                    mill.networkDemand(), mill.networkBudget(), warmup[0]);
            trial.order(h);
            control.order(h);
        }).thenIdle(107).thenExecute(() -> {
            trial.hold(h, 107);
            control.hold(h, 107);
            h.assertTrue(drive.remaining() == 0 && drive.spent() - warmup[0] == 2_140, "107-tick debit");
        }).thenIdle(20).thenExecute(() -> {
            trial.hold(h, 107);
            control.hold(h, 127);
            trial.center.openLastSpace();
            control.center.openLastSpace();
        }).thenIdle(24).thenExecute(() -> {
            control.finished(h);
            trial.center.stock(0, 224);
            h.assertTrue(trial.center.menu.ready() && trial.pending() == 3 && drive.spent() - warmup[0] == 2_140,
                    "job lost or steam spent during outage");
            for (var r : List.of(trial.west, trial.east))
                h.assertTrue(r.plant.getSpeed() == 0 && r.paidJob().getFloat("Travel") == 1_984, "unpaid travel");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL row_tick=151 sealed={} finite={} held={} travel={}",
                    control.delivered(), trial.delivered(), trial.pending(), trial.west.paidJob().getFloat("Travel"));
            h.assertTrue(drive.fill(880) == 880, "44-tick restart refused");
        }).thenIdle(44).thenExecute(() -> {
            trial.finished(h);
            control.finished(h);
            h.assertTrue(drive.remaining() == 0 && drive.spent() - warmup[0] == 3_020, "wrong make-up debit");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL row_tick=195 sealed={} finite={} run_mB={} held={}",
                    control.delivered(), trial.delivered(), drive.spent() - warmup[0], trial.pending());
        }).thenIdle(20).thenExecute(() -> {
            trial.finished(h);
            control.finished(h);
            h.assertTrue(drive.spent() - warmup[0] == 3_020 && trial.west.plant.getSpeed() == 0
                    && Math.abs(control.west.plant.getSpeed()) == 64,
                    "drive state after delivery");
        }).thenSucceed();
    }
}
