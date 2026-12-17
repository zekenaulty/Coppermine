package dev.mycraft.copperline;

import static dev.mycraft.copperline.StationChannelGameTests.conduit;
import static dev.mycraft.copperline.StationChannelGameTests.network;
import static dev.mycraft.copperline.StationChannelGameTests.switchOn;
import static dev.mycraft.copperline.StationChannelGameTests.table;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.StationSignals.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A station's built-in signals on its channel endpoints (#162): the pause input and the status outputs. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class StationSignalGameTests {
    private StationSignalGameTests() {}

    private static final int ORANGE = DyeColor.ORANGE.getId(), LIME = DyeColor.LIME.getId(), RED = DyeColor.RED.getId(),
            BLUE = DyeColor.BLUE.getId(), YELLOW = DyeColor.YELLOW.getId();

    private static ChannelSwitchEntity panel(GameTestHelper h, BlockPos conduit, Direction side) {
        return (ChannelSwitchEntity) h.getBlockEntity(conduit.relative(side));
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aBoundPauseReadsItsChannelInsteadOfBlockRedstone(GameTestHelper h) {
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 64);
        var signals = plant.table().signals();
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        int pause = StationChannels.index(plant.table().channels().face(Direction.EAST), ORANGE);
        h.setBlock(new BlockPos(3, 2, 2), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(3, () -> {
            h.assertTrue(plant.redstonePaused() && plant.status().equals("Paused by redstone") && plant.hearth.isPaused(),
                    "an unbound pause does not read block redstone: " + plant.status());
            h.assertTrue(signals.bind(pause, Role.PAUSE), "the pause could not be bound");
        });
        h.runAfterDelay(6, () -> {
            h.assertFalse(plant.redstonePaused() || plant.hearth.isPaused(), "a bound pause still reads block redstone");
            h.assertFalse(plant.status().startsWith("Paused"), "the plant did not resume: " + plant.status());
            switchOn(h, east, Direction.EAST, ORANGE);
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(plant.redstonePaused() && plant.status().equals("Paused by redstone") && plant.hearth.isPaused(),
                    "the bound channel does not pause the plant: " + plant.status());
            panel(h, east, Direction.EAST).toggle(0);
        });
        h.runAfterDelay(14, () -> {
            h.assertFalse(plant.redstonePaused(), "the pause held after its channel went off");
            h.assertTrue(signals.bind(pause, null) && signals.endpoint(Role.PAUSE) == StationSignals.UNBOUND, "the pause was not cleared");
        });
        h.runAfterDelay(17, () -> {
            h.assertTrue(plant.redstonePaused(), "a cleared pause does not read block redstone again");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void refineryStatusOutputsDriveTheirChannels(GameTestHelper h) {
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 64);
        var signals = plant.table().signals();
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        var face = plant.table().channels().face(Direction.EAST);
        signals.bind(StationChannels.index(face, LIME), Role.RUNNING);
        signals.bind(StationChannels.index(face, YELLOW), Role.PAUSED);
        signals.bind(StationChannels.index(face, BLUE), Role.NEEDS_FLUIDS);
        signals.bind(StationChannels.index(face, RED), Role.NO_DRIVE);
        signals.bind(StationChannels.index(face, ORANGE), Role.PAUSE);
        h.runAfterDelay(10, () -> {
            h.assertTrue(network(h, east, LIME) == 15 && signals.lit(Role.RUNNING), "a running plant does not light Running: " + plant.status());
            h.assertTrue(network(h, east, YELLOW) + network(h, east, BLUE) + network(h, east, RED) == 0, "an idle status output is lit");
            switchOn(h, east, Direction.EAST, ORANGE);
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(network(h, east, YELLOW) == 15 && network(h, east, LIME) == 0, "a paused plant does not show Paused alone");
            panel(h, east, Direction.EAST).toggle(0);
            plant.water.drain(1000, FluidAction.EXECUTE);
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(network(h, east, BLUE) == 15, "a dry plant does not light Needs fluids: " + plant.status());
            h.assertTrue(network(h, east, LIME) + network(h, east, YELLOW) == 0, "a dry plant still shows Running or Paused");
            plant.water.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000), FluidAction.EXECUTE);
            h.setBlock(new BlockPos(2, 2, 3), Blocks.AIR);
        });
        h.runAfterDelay(32, () -> {
            h.assertTrue(network(h, east, RED) == 15, "a plant without a shaft does not light No drive: " + plant.status());
            h.assertTrue(network(h, east, LIME) + network(h, east, BLUE) == 0, "an undriven plant still shows Running or Needs fluids");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aStationsOwnOutputNeverPausesIt(GameTestHelper h) {
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 64);
        var signals = plant.table().signals();
        // One network over the plant's east side and its top.
        for (var at : new BlockPos[]{new BlockPos(4, 2, 3), new BlockPos(4, 3, 3), new BlockPos(3, 3, 3)}) conduit(h, at);
        var channels = plant.table().channels();
        signals.bind(StationChannels.index(channels.face(Direction.EAST), ORANGE), Role.RUNNING);
        signals.bind(StationChannels.index(Face.TOP, ORANGE), Role.PAUSE);
        for (int tick = 10; tick <= 20; tick++) h.runAfterDelay(tick, () -> {
            h.assertTrue(channels.linked(Face.TOP) && network(h, new BlockPos(3, 3, 3), ORANGE) == 15,
                    "Running does not reach the network the pause reads");
            h.assertFalse(plant.redstonePaused(), "the plant paused on its own Running output");
            h.assertTrue(signals.lit(Role.RUNNING), "the plant's own output stopped it: " + plant.status());
        });
        h.runAfterDelay(21, h::succeed);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aTablePausesOnItsChannelAndSignalsAFullDrawer(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var signals = t.signals();
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        h.assertTrue(signals.offers(Role.PAUSE) && signals.offers(Role.PAUSED) && signals.offers(Role.DRAWER_FULL),
                "a table lacks its own signals");
        h.assertFalse(signals.offers(Role.RUNNING) || signals.bind(StationChannels.index(Face.RIGHT, RED), Role.RUNNING),
                "a table took a refinery's plant output");
        signals.bind(StationChannels.index(Face.RIGHT, LIME), Role.DRAWER_FULL);
        signals.bind(StationChannels.index(Face.RIGHT, ORANGE), Role.PAUSE);
        for (var item : BuiltInRegistries.ITEM) {
            if (t.occupiedDrawerGroups() >= t.drawerSlots()) break;
            if (item != Items.AIR && item.getDefaultMaxStackSize() == 64) t.depositDrawer(-1, new ItemStack(item), false);
        }
        h.assertTrue(t.occupiedDrawerGroups() >= t.drawerSlots(), "the fixture could not fill the drawer");
        h.setBlock(new BlockPos(3, 2, 4), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(3, () -> {
            h.assertTrue(network(h, east, LIME) == 15 && signals.lit(Role.DRAWER_FULL), "a full drawer does not light its channel");
            h.assertFalse(signals.paused(), "a bound table pause still reads block redstone");
            switchOn(h, east, Direction.EAST, ORANGE);
        });
        h.runAfterDelay(7, () -> {
            h.assertTrue(signals.paused(), "the table's bound channel does not pause it");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void bindingsMoveSaveTravelAndReset(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var s = t.signals();
        int a = StationChannels.index(Face.RIGHT, ORANGE), b = StationChannels.index(Face.LEFT, BLUE);
        h.assertTrue(t.isFactoryDefault() && !s.hasBindings(), "a fresh table has bindings");
        h.assertTrue(s.bind(a, Role.PAUSE) && s.at(a) == Role.PAUSE && s.endpoint(Role.PAUSE) == a, "the pause was not bound");
        h.assertTrue(s.bind(b, Role.PAUSE) && s.at(a) == null && s.at(b) == Role.PAUSE, "the pause did not move");
        h.assertTrue(s.bind(b, Role.DRAWER_FULL) && s.endpoint(Role.PAUSE) == StationSignals.UNBOUND && s.at(b) == Role.DRAWER_FULL,
                "a second signal did not replace the first on one endpoint");
        h.assertFalse(s.bind(b, Role.DRAWER_FULL), "an unchanged binding reported a change");
        s.bind(a, Role.PAUSE);
        h.assertFalse(t.isFactoryDefault(), "a table with bindings counts as factory default");
        var registries = h.getLevel().registryAccess();
        var copy = new ProjectTableEntity(t.getBlockPos(), t.getBlockState());
        copy.loadWithComponents(t.saveWithoutMetadata(registries), registries);
        h.assertTrue(copy.signals().at(a) == Role.PAUSE && copy.signals().at(b) == Role.DRAWER_FULL, "bindings did not survive saving");

        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        p.setShiftKeyDown(false);
        var menu = new StationChannelsMenu(1, p.getInventory(), t);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.signal(a) == Role.PAUSE && menu.offers(Role.DRAWER_FULL) && !menu.offers(Role.RUNNING), "the view shows the wrong signals");
        h.assertFalse(menu.bind(p, a, Role.RUNNING.ordinal()), "the view bound a signal the table lacks");
        h.assertFalse(menu.bind(p, StationChannels.ENDPOINTS, Role.PAUSED.ordinal()), "an endpoint out of range was accepted");
        h.assertFalse(menu.bind(p, a, 99), "an unknown signal was accepted");
        boolean could = p.getAbilities().mayBuild;
        p.getAbilities().mayBuild = false;
        try {
            h.assertFalse(menu.bind(p, a, -1), "a read-only viewer cleared a signal");
        } finally { p.getAbilities().mayBuild = could; }
        h.assertTrue(menu.bind(p, a, Role.PAUSED.ordinal()) && menu.signal(a) == Role.PAUSED, "an editor could not bind from the view");
        h.assertTrue(menu.bind(p, a, -1) && menu.signal(a) == null, "an editor could not clear from the view");

        // A packed refinery keeps its bindings.
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(5, 2, 5), 64);
        plant.table().signals().bind(a, Role.KILN_COLD);
        var kit = new ItemStack(AdvancedWorksContent.REFINERY.get());
        kit.applyComponents(plant.collectComponents());
        var at = plant.getBlockPos();
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var next = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
        next.applyComponentsFromItemStack(kit);
        h.assertTrue(next.table().signals().at(a) == Role.KILN_COLD, "a packed refinery lost its bindings");

        t.resetMachine(p);
        h.assertFalse(t.signals().hasBindings(), "a reset table kept its bindings");
        h.succeed();
    }
}
