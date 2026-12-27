package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import dev.zythis.coppermine.CompactReactorEntity.Status;
import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.StationSignals.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.StationChannelGameTests.conduit;
import static dev.zythis.coppermine.StationChannelGameTests.network;
import static dev.zythis.coppermine.StationChannels.index;

/** Three unrestricted receivers need at least 4,500 J together. The open cartridge has 3,000 J left. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ReactorServiceGameTests {
    private static final String BATCH = "reactor_service";
    private static final BlockPos AT = new BlockPos(3, 2, 3), WIRE = AT.east();
    private static final int STEP = SolarThermalNetwork.STEP_TICKS;
    private static final int HELD = DyeColor.RED.getId(), RUNNING = DyeColor.LIME.getId();

    private static CompactReactorEntity place(GameTestHelper h) {
        h.setBlock(AT, CompactReactorContent.BLOCK.get());
        return (CompactReactorEntity) h.getBlockEntity(AT);
    }

    private static void threeReceivers(GameTestHelper h) {
        for (var pos : new BlockPos[]{AT.west().north(), AT.west(), AT.south()})
            h.setBlock(pos, SolarThermalContent.SOLAR_RECEIVER.get());
    }

    private static final class Rig {
        final GameTestHelper h;
        final CompactReactorEntity core;
        final CompactReactorMenu menu;

        Rig(GameTestHelper h, int completed, int credit) {
            this.h = h;
            core = place(h);
            var regs = h.getLevel().registryAccess();
            var tag = core.saveWithoutMetadata(regs);
            tag.putInt("Credit", credit);
            tag.putInt("Completed", completed);
            // The current cartridge has already paid its shell. Earlier shells have been collected.
            tag.putInt("Cycle", (completed + 1) % 4);
            core.loadWithComponents(tag, regs);
            shells(1);
            conduit(h, WIRE);
            core.signals().bind(index(Face.RIGHT, HELD), Role.OUTPUT_HELD);
            core.signals().bind(index(Face.RIGHT, RUNNING), Role.RUNNING);
            var player = IntegratedKilnGameTests.actor(h, core.getBlockPos());
            menu = new CompactReactorMenu(1, player.getInventory(), core);
        }

        void shells(int count) {
            core.rack.setStackInSlot(CompactReactorEntity.SPENT, new ItemStack(CompactReactorContent.SPENT.get(), count));
        }

        void refill() {
            h.assertTrue(core.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false).isEmpty(),
                    "fuel port refused a fresh cartridge");
        }

        GameTestSequence start() {
            // Sample between settlements, allowing both the station and conduit to refresh their outputs.
            return h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(h.getLevel().getGameTime() % STEP == 4, "align to heat step"))
                    .thenExecute(() -> core.setEnabled(true)).thenIdle(STEP);
        }

        void state(Status expected, int held) {
            h.assertTrue(core.status() == expected && menu.status() == expected,
                    "expected " + expected + ", got reactor " + core.status() + " and gauges " + menu.status());
            int observed = network(h, WIRE, HELD);
            h.assertTrue(observed == held, expected + " drove Output Held " + observed + ", expected " + held);
            h.assertTrue(network(h, WIRE, RUNNING) == core.signal(), "Running disagrees with comparator for " + expected);
        }

        void waiting(Status expected, int held) {
            state(expected, held);
            h.assertTrue(core.lastWatts() == 0 && core.remaining() == 3_000 && menu.creditKj() == 3,
                    "waiting consumed or hid the open cartridge's credit");
        }

        void rolledOver(int xp, int credit, int shells) {
            state(Status.HEATING, 0);
            var heat = SolarThermalNetwork.inspect(h.getLevel(), core.getBlockPos());
            h.assertTrue(heat.activeReceivers() == 3 && heat.lowestDeliveredLevel() == HeatLevel.KINDLED
                    && core.lastWatts() == 27_000, "wrong common tier or delivery " + heat);
            h.assertTrue(core.remaining() == credit && core.xp() == xp,
                    "expected " + credit + " J and " + xp + " completions, got " + core.remaining() + " and " + core.xp());
            h.assertTrue(core.port.getStackInSlot(0).isEmpty() && core.port.getStackInSlot(1).getCount() == shells,
                    "rollover did not exchange one fresh cartridge for one shell");
        }
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 60)
    public static void insufficientTailRequestsFuelAndPaysOnlyTheDifference(GameTestHelper h) {
        var rig = new Rig(h, 0, 3_000);
        threeReceivers(h);
        rig.start().thenExecute(() -> {
            rig.waiting(Status.EMPTY, 0);
            var heat = SolarThermalNetwork.inspect(h.getLevel(), rig.core.getBlockPos());
            h.assertTrue(heat.activeReceivers() == 3 && heat.receiverWatts() == 0 && rig.core.offerWatts() == 6_000,
                    "three cold receivers should still see a 6 kW offer");
            h.assertTrue(rig.core.xp() == 0 && rig.core.port.getStackInSlot(1).getCount() == 1, "inspection opened fuel");
            rig.refill();
        }).thenIdle(STEP).thenExecute(() -> {
            // 3 × 9 kW for half a second costs 13,500 J, of which 3,000 J was already available.
            rig.rolledOver(1, 11_989_500, 2);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 90)
    public static void spentShellHoldYieldsToPauseAndClearsAfterExtraction(GameTestHelper h) {
        var rig = new Rig(h, 0, 3_000);
        threeReceivers(h);
        rig.shells(64);
        rig.start().thenExecute(() -> {
            rig.waiting(Status.EMPTY, 0);
            rig.refill();
        }).thenIdle(STEP).thenExecute(() -> {
            rig.waiting(Status.BLOCKED, 15);
            h.assertTrue(rig.core.port.getStackInSlot(0).getCount() == 1
                    && rig.core.port.extractItem(1, 1, true).is(CompactReactorContent.SPENT.get()), "blocked stock lost");
            h.setBlock(AT.above(), Blocks.REDSTONE_BLOCK);
        }).thenIdle(STEP).thenExecute(() -> {
            rig.waiting(Status.PAUSED, 0);
            h.setBlock(AT.above(), Blocks.AIR);
        }).thenIdle(STEP).thenExecute(() -> {
            rig.waiting(Status.BLOCKED, 15);
            var removed = rig.core.port.extractItem(1, 1, false);
            h.assertTrue(removed.is(CompactReactorContent.SPENT.get()) && removed.getCount() == 1
                    && rig.core.port.getStackInSlot(1).getCount() == 63, "expected one shell back");
        }).thenIdle(STEP).thenExecute(() -> rig.rolledOver(1, 11_989_500, 64)).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 70)
    public static void fullFlecksHoldOnlyTheCartridgeThatOwesABonus(GameTestHelper h) {
        var rig = new Rig(h, 6, 3_000); // Finishing cartridge seven. Opening eight owes a fleck.
        threeReceivers(h);
        rig.refill();
        var core = rig.core;
        core.rack.setStackInSlot(CompactReactorEntity.BONUS, new ItemStack(CompactReactorContent.FLECK.get(), 64));
        rig.start().thenExecute(() -> {
            rig.waiting(Status.BONUS_HELD, 15);
            h.assertTrue(core.xp() == 6 && core.port.getStackInSlot(0).getCount() == 1
                    && core.port.getStackInSlot(1).getCount() == 1, "bonus hold consumed stock");
            h.assertTrue(core.port.extractItem(2, 1, false).is(CompactReactorContent.FLECK.get()), "missing bonus fleck");
        }).thenIdle(STEP).thenExecute(() -> {
            rig.rolledOver(7, 12_589_500, 2);
            h.assertTrue(core.port.getStackInSlot(2).getCount() == 64, "eighth shell did not replenish the fleck");
            // Fast-forward only the credit. Carry the real post-bonus cycle and full output through reload.
            var regs = h.getLevel().registryAccess();
            var tag = core.saveWithoutMetadata(regs);
            tag.putInt("Credit", 3_000);
            core.loadWithComponents(tag, regs);
            rig.refill();
        }).thenIdle(STEP).thenExecute(() -> {
            rig.rolledOver(8, 13_189_500, 3);
            h.assertTrue(core.port.getStackInSlot(2).getCount() == 64, "ninth shell changed the bonus stock");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 70)
    public static void idleAndFullCellDoNotRequestServiceForUsableCredit(GameTestHelper h) {
        var rig = new Rig(h, 0, 3_000);
        rig.refill();
        rig.shells(64);
        var cellAt = AT.west();
        rig.start().thenExecute(() -> {
            rig.waiting(Status.READY, 0);
            h.setBlock(cellAt, SolarThermalContent.THERMAL_CELL.get());
            var cell = (InsulatedThermalCellEntity) h.getBlockEntity(cellAt);
            cell.setStoredJoules(cell.capacity() - 777);
        }).thenIdle(STEP).thenExecute(() -> {
            rig.state(Status.HEATING, 0);
            var cell = (InsulatedThermalCellEntity) h.getBlockEntity(cellAt);
            h.assertTrue(cell.storedJoules() == cell.capacity() && rig.core.lastWatts() == 1_554
                    && rig.core.remaining() == 2_223, "cell did not take exactly the available 777 J");
        }).thenIdle(STEP).thenExecute(() -> {
            rig.state(Status.READY, 0);
            h.assertTrue(rig.core.remaining() == 2_223 && rig.core.port.getStackInSlot(0).getCount() == 1
                    && rig.core.port.getStackInSlot(1).getCount() == 64, "full cell spent fuel");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 70)
    public static void renewableCoverageClearsServiceAndALighterLoadUsesTheTail(GameTestHelper h) {
        var rig = new Rig(h, 0, 3_000);
        threeReceivers(h);
        rig.start().thenExecute(() -> {
            rig.waiting(Status.EMPTY, 0);
            h.setBlock(AT.south(2), SolarThermalContent.MASTER_HEARTH.get());
            // An empty Master Hearth could accept even the reactor's surplus into its built-in cells.
            var hearth = (SolarHearthEntity) h.getBlockEntity(AT.south(2));
            hearth.setStoredJoules(hearth.capacity());
        }).thenIdle(STEP).thenExecute(() -> {
            rig.waiting(Status.READY, 0);
            var heat = SolarThermalNetwork.inspect(h.getLevel(), rig.core.getBlockPos());
            h.assertTrue(heat.activeReceivers() == 4 && heat.lowestDeliveredLevel() == HeatLevel.SEETHING,
                    "hearth failed to cover all loads " + heat);
            h.setBlock(AT.south(2), Blocks.AIR);
            h.setBlock(AT.west().north(2), Blocks.REDSTONE_BLOCK);
        }).thenIdle(STEP).thenExecute(() -> {
            var heat = SolarThermalNetwork.inspect(h.getLevel(), rig.core.getBlockPos());
            h.assertTrue(heat.activeReceivers() == 2 && heat.lowestDeliveredLevel() == HeatLevel.SMOULDERING
                    && rig.core.lastWatts() == 6_000 && rig.core.remaining() == 0 && rig.core.xp() == 1,
                    "two receivers did not finish the paid 3,000 J " + heat);
            h.assertTrue(rig.core.port.getStackInSlot(1).getCount() == 1, "finishing the old cartridge emitted another shell");
            rig.state(Status.EMPTY, 0);
            h.assertTrue(rig.core.signal() == 15, "last delivery did not light the comparator");
        }).thenIdle(STEP).thenExecute(() -> {
            rig.state(Status.EMPTY, 0);
            h.assertTrue(rig.core.signal() == 0 && rig.core.lastWatts() == 0, "empty reactor still running");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 60)
    public static void lastPaidStepCanLightBothRunningAndOutputHeld(GameTestHelper h) {
        var rig = new Rig(h, 0, 4_500);
        threeReceivers(h);
        rig.refill();
        rig.shells(64);
        rig.start().thenExecute(() -> {
            rig.state(Status.BLOCKED, 15);
            h.assertTrue(rig.core.remaining() == 0 && rig.core.lastWatts() == 9_000 && rig.core.signal() == 15,
                    "last paid step did not finish the open cartridge");
        }).thenIdle(STEP).thenExecute(() -> {
            rig.state(Status.BLOCKED, 15);
            h.assertTrue(rig.core.signal() == 0 && rig.core.lastWatts() == 0 && rig.core.xp() == 1
                    && rig.core.port.getStackInSlot(0).getCount() == 1 && rig.core.port.getStackInSlot(1).getCount() == 64,
                    "blocked step spent fuel, changed shells or lit Running");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 90)
    public static void ratedShortfallIsTransientAcrossReloadAndPacking(GameTestHelper h) {
        var rig = new Rig(h, 0, 30_000);
        // 20 positions less reactor, wire and one corner gives a 51 kW floor on a 48 kW machine.
        for (int x = 1; x <= 5; x++) for (int z = 1; z <= 4; z++) {
            var p = new BlockPos(x, 2, z);
            if (!p.equals(AT) && !p.equals(WIRE) && !(x == 1 && z == 1))
                h.setBlock(p, SolarThermalContent.SOLAR_RECEIVER.get());
        }
        var regs = h.getLevel().registryAccess();
        rig.start().thenExecute(() -> {
            rig.state(Status.SHORTFALL, 0);
            h.assertTrue(rig.core.remaining() == 30_000 && rig.core.offerWatts() == 48_000, "rated shortfall spent credit");
            rig.core.loadWithComponents(rig.core.saveWithoutMetadata(regs), regs);
            h.assertTrue(rig.core.enabled() && rig.core.status() == Status.READY, "reload replayed an old shortfall");
        }).thenIdle(STEP).thenExecute(() -> {
            rig.state(Status.SHORTFALL, 0);
            var packed = new ItemStack(CompactReactorContent.ITEM.get());
            packed.applyComponents(rig.core.collectComponents());
            h.setBlock(AT, Blocks.AIR);
            var moved = place(h);
            moved.applyComponentsFromItemStack(packed);
            h.assertTrue(moved.status() == Status.DISABLED && moved.remaining() == 30_000, "packed shortfall armed or lost credit");
            h.setBlock(new BlockPos(5, 2, 1), Blocks.AIR);
            moved.setEnabled(true);
            h.assertTrue(moved.status() == Status.READY, "packed reactor replayed a transient alarm");
        }).thenIdle(STEP).thenExecute(() -> {
            var moved = (CompactReactorEntity) h.getBlockEntity(AT);
            h.assertTrue(moved.status() == Status.HEATING && moved.remaining() == 6_000 && moved.lastWatts() == 48_000
                    && network(h, WIRE, HELD) == 0 && network(h, WIRE, RUNNING) == 15,
                    "sixteen receivers should fit at rated output after packing");
        }).thenSucceed();
    }
}
