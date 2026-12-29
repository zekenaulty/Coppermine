package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Drive the real millstone timer and recipe. Neither test writes a production receipt. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillTrialGameTests {
    private static WorkshopLot build(GameTestHelper h, Direction facing) {
        var lot = WorkshopLot.of(VillageBlueprint.MILL_HOUSE, h.absolutePos(new BlockPos(12, 1, 12)), facing);
        var cells = WaterMillPlan.target().oriented(facing);
        // Finish the trough before pouring. Let the water make its own flowing neighbor.
        for (var cell : cells) if (cell.symbol() != 'U' && cell.symbol() != 'f')
            h.getLevel().setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        for (var cell : cells) if (cell.symbol() == 'U')
            h.getLevel().setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        return lot;
    }

    private static void running(GameTestHelper h, WorkshopLot lot, MillstoneBlockEntity mill) {
        h.assertTrue(WaterMillPlan.ready(h.getLevel(), lot), "waiting for the trough to fill");
        h.assertTrue(MillTrial.powered(mill, lot), "waiting for the local wheel, mill RPM " + mill.getSpeed());
    }

    private static void feed(GameTestHelper h, MillstoneBlockEntity mill, int count) {
        h.assertTrue(mill.inputInv.getStackInSlot(0).isEmpty()
            && mill.inputInv.insertItem(0, new ItemStack(Items.WHEAT, count), false).isEmpty(), "mill input backed up");
    }

    private static int flour(MillstoneBlockEntity mill) {
        int total = 0;
        for (int i = 0; i < mill.outputInv.getSlots(); i++) {
            var stack = mill.outputInv.getStackInSlot(i);
            if (stack.is(AllItems.WHEAT_FLOUR.get())) total += stack.getCount();
        }
        return total;
    }

    private static void finished(GameTestHelper h, MillstoneBlockEntity mill, int batches, int previous) {
        h.assertTrue(mill.inputInv.getStackInSlot(0).isEmpty()
            && VillageSchematics.completed(mill, "grinding") == batches, "waiting for batch " + batches);
        int gained = flour(mill) - previous;
        h.assertTrue(gained >= 1 && gained <= 3, "unexpected flour gain " + gained + " on batch " + batches);
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade", timeoutTicks = 1000)
    public static void plantedFlourAndWheatAlreadyUnderwayCannotSignTheTrial(GameTestHelper h) {
        var lot = build(h, Direction.EAST);
        var mill = (MillstoneBlockEntity) h.getLevel().getBlockEntity(lot.local(1, 2, 2));
        var attempt = UUID.randomUUID();
        int[] stored = {0};
        h.startSequence().thenWaitUntil(() -> running(h, lot, mill))
            .thenExecute(() -> feed(h, mill, 2))
            .thenWaitUntil(() -> h.assertTrue(VillageSchematics.completed(mill, "grinding") == 1 && mill.timer > 0,
                "waiting for a real batch and a second in progress"))
            .thenExecute(() -> {
                int first = flour(mill);
                int remaining = mill.timer;
                MillTrial.arm(mill, lot, attempt);
                h.assertTrue(first > 0 && flour(mill) == first && mill.timer == remaining
                    && mill.inputInv.getStackInSlot(0).getCount() == 1, "arming disturbed ongoing work");
                h.assertTrue(mill.outputInv.insertItem(8, new ItemStack(AllItems.WHEAT_FLOUR.get(), 7), false).isEmpty(),
                    "could not stage additional flour");
                stored[0] = first + 7;
                h.assertTrue(MillTrial.armed(mill, lot, attempt) && !MillTrial.proven(mill, lot, attempt),
                    "old or planted flour signed a new attempt");
            })
            .thenWaitUntil(() -> finished(h, mill, 2, stored[0]))
            .thenExecute(() -> {
                h.assertFalse(MillTrial.proven(mill, lot, attempt), "the partial batch signed");
                stored[0] = flour(mill);
                feed(h, mill, 1);
            })
            .thenWaitUntil(() -> finished(h, mill, 3, stored[0]))
            .thenExecute(() -> {
                int expected = flour(mill);
                int collected = 0;
                for (int i = 0; i < mill.outputInv.getSlots(); i++) {
                    var stack = mill.outputInv.extractItem(i, 64, false);
                    if (stack.is(AllItems.WHEAT_FLOUR.get())) collected += stack.getCount();
                }
                h.assertTrue(collected == expected && flour(mill) == 0 && MillTrial.proven(mill, lot, attempt),
                    "collecting real output lost flour or proof");
                var other = UUID.randomUUID();
                h.assertFalse(MillTrial.proven(mill, lot, other), "another attempt borrowed the proof");
                MillTrial.disarm(mill, other);
                h.assertTrue(MillTrial.proven(mill, lot, attempt), "stale cancellation erased the active trial");
                MillTrial.disarm(mill, attempt);
                h.assertFalse(MillTrial.armed(mill, lot, attempt), "canceled trial remained active");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade", timeoutTicks = 1000)
    public static void unknownPowerDuringABatchAndAReplacementWheelRequireFreshWork(GameTestHelper h) {
        var lot = build(h, Direction.NORTH);
        var level = h.getLevel();
        var mill = (MillstoneBlockEntity) level.getBlockEntity(lot.local(1, 2, 2));
        var axle = lot.local(1, 2, 5);
        var wheel = level.getBlockState(axle);
        var attempt = UUID.randomUUID();
        int[] stored = {0};
        h.startSequence().thenWaitUntil(() -> running(h, lot, mill))
            .thenExecute(() -> {
                MillTrial.arm(mill, lot, attempt);
                feed(h, mill, 1);
            })
            .thenWaitUntil(() -> h.assertTrue(mill.timer > 0, "waiting for the first wheat timer"))
            .thenExecute(() -> {
                // Exercise Create's partial network restoration, then remove the uncertainty before completion.
                mill.getOrCreateNetwork().initFromTE(512, 0, 48);
                h.assertFalse(MillTrial.powered(mill, lot), "unloaded generator accepted");
            })
            .thenIdle(6)
            .thenExecute(() -> mill.getOrCreateNetwork().initFromTE(0, 0, 0))
            .thenWaitUntil(() -> finished(h, mill, 1, 0))
            .thenExecute(() -> {
                running(h, lot, mill);
                h.assertFalse(MillTrial.proven(mill, lot, attempt), "power at completion hid a mixed batch");
                stored[0] = flour(mill);
                feed(h, mill, 1);
            })
            .thenWaitUntil(() -> finished(h, mill, 2, stored[0]))
            .thenExecute(() -> {
                h.assertTrue(MillTrial.proven(mill, lot, attempt), "fresh water batch did not sign");
                stored[0] = flour(mill);
                level.removeBlock(axle, false);
                h.assertFalse(MillTrial.proven(mill, lot, attempt), "a disconnected drive still signed");
            })
            .thenIdle(10)
            .thenExecute(() -> level.setBlockAndUpdate(axle, wheel))
            .thenWaitUntil(() -> running(h, lot, mill))
            .thenExecute(() -> {
                h.assertTrue(flour(mill) == stored[0] && MillTrial.armed(mill, lot, attempt)
                    && !MillTrial.proven(mill, lot, attempt), "new wheel inherited credit or lost the stored flour");
                feed(h, mill, 1);
            })
            .thenWaitUntil(() -> finished(h, mill, 3, stored[0]))
            .thenExecute(() -> h.assertTrue(MillTrial.proven(mill, lot, attempt), "replacement wheel could not earn credit"))
            .thenSucceed();
    }
}
