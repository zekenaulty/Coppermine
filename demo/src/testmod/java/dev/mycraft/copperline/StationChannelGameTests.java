package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Station channel endpoints (#171): 6 faces × 16 channels, isolated per network, one source per station. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class StationChannelGameTests {
    private StationChannelGameTests() {}

    private static final int ORANGE = DyeColor.ORANGE.getId(), BLUE = DyeColor.BLUE.getId(), LIME = DyeColor.LIME.getId(),
            RED = DyeColor.RED.getId(), YELLOW = DyeColor.YELLOW.getId(), CYAN = DyeColor.CYAN.getId();

    /** One installed writer driving one endpoint, as a future control module would. */
    private record Drive(Face face, int channel, int strength) implements StationChannels.Writer {
        @Override public int level(Face f, int ch) { return f == face && ch == channel ? strength : 0; }
    }

    private static ProjectTableEntity table(GameTestHelper h, BlockPos local) {
        h.setBlock(local, ProjectTableContent.BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        return (ProjectTableEntity) h.getBlockEntity(local);
    }

    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos local) {
        h.setBlock(local, SolarThermalContent.CONDUIT.get());
        return (CopperlineConduitEntity) h.getBlockEntity(local);
    }

    /** A switch on the conduit's {@code side}, read by that face set to From block. Returns it switched on. */
    private static ChannelSwitchEntity switchOn(GameTestHelper h, BlockPos conduit, Direction side, int channel) {
        var c = (CopperlineConduitEntity) h.getBlockEntity(conduit);
        c.port(ConduitDomain.REDSTONE, side).extract = true;
        c.portsChanged();
        h.setBlock(conduit.relative(side), LightingContent.SWITCH.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL)
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, side));
        var panel = (ChannelSwitchEntity) h.getBlockEntity(conduit.relative(side));
        panel.setChannel(0, channel);
        panel.toggle(0);
        return panel;
    }

    private static int network(GameTestHelper h, BlockPos conduit, int channel) {
        return ConduitRedstone.level(h.getLevel(), h.absolutePos(conduit), channel);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void isolatedFacesKeepTheSameColourApart(GameTestHelper h) {
        // Front is north, so the table's right is east and its left is west.
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        var west = new BlockPos(2, 2, 3);
        conduit(h, east);
        conduit(h, west);
        switchOn(h, east, Direction.EAST, ORANGE);
        t.channels().addWriter(new Drive(Face.LEFT, BLUE, 15));
        h.runAfterDelay(4, () -> {
            var c = t.channels();
            h.assertTrue(c.linked(Face.RIGHT) && c.linked(Face.LEFT), "faces beside conduits are not linked: " + c.linkedMask());
            h.assertFalse(c.linked(Face.FRONT) || c.linked(Face.TOP), "a face with no conduit is linked");
            h.assertTrue(c.observed(Face.RIGHT, ORANGE) == 15, "the right face does not see its network's orange");
            h.assertTrue(c.observed(Face.LEFT, ORANGE) == 0, "orange leaked to the isolated left face");
            h.assertTrue(c.driven(Face.LEFT, BLUE) == 15 && network(h, west, BLUE) == 15, "the left face does not drive blue");
            h.assertTrue(network(h, east, BLUE) == 0, "the station bridged blue to the other network");
            h.assertTrue(network(h, west, ORANGE) == 0, "the station bridged orange to the other network");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void facesOnOneNetworkShareItWithoutReadingTheirOwnOutput(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        // One network arching over the table: its right, top and left faces all touch it.
        for (var at : new BlockPos[]{new BlockPos(4, 2, 3), new BlockPos(4, 3, 3), new BlockPos(3, 3, 3),
                new BlockPos(2, 3, 3), new BlockPos(2, 2, 3)}) conduit(h, at);
        // A second station, its front against the same network.
        var u = table(h, new BlockPos(4, 2, 4));
        t.channels().addWriter(new Drive(Face.RIGHT, LIME, 15));
        u.channels().addWriter(new Drive(Face.FRONT, RED, 9));
        h.runAfterDelay(4, () -> {
            var c = t.channels();
            h.assertTrue(c.linked(Face.RIGHT) && c.linked(Face.TOP) && c.linked(Face.LEFT), "not every touching face is linked");
            h.assertTrue(network(h, new BlockPos(2, 2, 3), LIME) == 15, "the station's lime did not reach the whole network");
            for (var face : new Face[]{Face.RIGHT, Face.TOP, Face.LEFT}) {
                h.assertTrue(c.observed(face, LIME) == 0, "the station read its own lime back on its " + face + " face");
                h.assertTrue(c.observed(face, RED) == 9, "the " + face + " face does not see the other station's red");
            }
            h.assertTrue(u.channels().observed(Face.FRONT, LIME) == 15, "the other station does not see lime");
            h.assertTrue(u.channels().observed(Face.FRONT, RED) == 0, "the other station read its own red back");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void theStrongestSourceWinsAndEachStationSeesTheOthers(GameTestHelper h) {
        var line = new BlockPos[]{new BlockPos(1, 2, 3), new BlockPos(2, 2, 3), new BlockPos(3, 2, 3), new BlockPos(4, 2, 3), new BlockPos(5, 2, 3)};
        for (var at : line) conduit(h, at);
        var a = table(h, new BlockPos(2, 2, 4));
        var b = table(h, new BlockPos(4, 2, 4));
        var weak = new Drive(Face.FRONT, YELLOW, 7);
        var strong = new Drive(Face.FRONT, YELLOW, 12);
        a.channels().addWriter(weak);
        b.channels().addWriter(strong);
        h.runAfterDelay(4, () -> {
            h.assertTrue(network(h, line[0], YELLOW) == 12, "the network is not the strongest station: " + network(h, line[0], YELLOW));
            h.assertTrue(a.channels().observed(Face.FRONT, YELLOW) == 12, "the weaker station does not see the stronger one");
            h.assertTrue(b.channels().observed(Face.FRONT, YELLOW) == 7, "the stronger station does not see the weaker one");
            switchOn(h, line[4], Direction.EAST, YELLOW);
        });
        h.runAfterDelay(9, () -> {
            h.assertTrue(a.channels().observed(Face.FRONT, YELLOW) == 15 && b.channels().observed(Face.FRONT, YELLOW) == 15,
                    "a switch outranking both stations is not what they see");
            ((ChannelSwitchEntity) h.getBlockEntity(line[4].east())).toggle(0);
            b.channels().removeWriter(strong);
            a.channels().addWriter(new Drive(Face.FRONT, YELLOW, 7));
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(network(h, line[0], YELLOW) == 7, "the network did not fall back to the remaining station");
            h.assertTrue(a.channels().observed(Face.FRONT, YELLOW) == 0, "the only source sees itself");
            h.assertTrue(b.channels().observed(Face.FRONT, YELLOW) == 7 && b.channels().driven(Face.FRONT, YELLOW) == 0,
                    "the released station still drives or does not see the other");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void closingOrRemovingTheConduitUnlinksTheFace(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        var next = new BlockPos(5, 2, 3);
        conduit(h, east);
        conduit(h, next);
        switchOn(h, next, Direction.SOUTH, ORANGE);
        t.channels().addWriter(new Drive(Face.RIGHT, CYAN, 15));
        var level = h.getLevel();
        h.runAfterDelay(4, () -> {
            h.assertTrue(t.channels().observed(Face.RIGHT, ORANGE) == 15 && network(h, next, CYAN) == 15, "the face is not linked to start with");
            CopperlineConduitBlock.toggleFace(level, h.absolutePos(east), Direction.WEST);
        });
        h.runAfterDelay(8, () -> {
            h.assertFalse(t.channels().linked(Face.RIGHT), "a closed conduit side still links the face");
            h.assertTrue(t.channels().observed(Face.RIGHT, ORANGE) == 0, "a closed side still shows the network");
            h.assertTrue(network(h, next, CYAN) == 0, "the station still drives through a closed side");
            CopperlineConduitBlock.toggleFace(level, h.absolutePos(east), Direction.WEST);
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(t.channels().linked(Face.RIGHT) && t.channels().observed(Face.RIGHT, ORANGE) == 15
                    && network(h, next, CYAN) == 15, "reopening the side did not relink the face");
            h.setBlock(east, Blocks.AIR);
        });
        h.runAfterDelay(16, () -> {
            h.assertFalse(t.channels().linked(Face.RIGHT), "a removed conduit still links the face");
            h.assertTrue(t.channels().observed(Face.RIGHT, ORANGE) == 0 && network(h, next, CYAN) == 0, "the face kept its network");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anIdleStationLeavesQuietNetworksUnread(GameTestHelper h) {
        var t = table(h, new BlockPos(1, 2, 1));
        // A long portless line: nothing on it is a source until the station drives.
        for (int z = 2; z <= 6; z++) for (int x = 1; x <= 6; x++) conduit(h, new BlockPos(x, 2, z));
        var far = h.absolutePos(new BlockPos(6, 2, 6));
        var level = h.getLevel();
        var drive = new Drive(Face.BACK, ORANGE, 15);
        // Other tests rebuild every cached network when their conduits load, so check each tick, not one stamp over time.
        for (int tick = 2; tick <= 5; tick++) h.runAfterDelay(tick, () ->
                h.assertTrue(ConduitRedstone.refreshedAt(level, far) != level.getGameTime(), "an idle station read a quiet network"));
        h.runAfterDelay(5, () -> {
            h.assertTrue(t.channels().linked(Face.BACK), "the station's back is not linked");
            t.channels().addWriter(drive);
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(ConduitRedstone.level(level, far, ORANGE) == 15, "the drive did not cross the network");
            t.channels().removeWriter(drive);
        });
        h.runAfterDelay(11, () -> {
            h.assertTrue(ConduitRedstone.level(level, far, ORANGE) == 0, "the released drive stayed on");
        });
        for (int tick = 13; tick <= 16; tick++) h.runAfterDelay(tick, () ->
                h.assertTrue(ConduitRedstone.refreshedAt(level, far) != level.getGameTime(), "the quiet network is still read every tick"));
        h.runAfterDelay(17, h::succeed);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void labelsAreCleanedSavedAndAreTheOnlySavedState(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        conduit(h, new BlockPos(4, 2, 3));
        var c = t.channels();
        h.assertTrue(t.isFactoryDefault(), "a fresh table is not factory default");
        h.assertTrue(c.setLabel(Face.RIGHT, ORANGE, "  Start press\n"), "the label was not set");
        h.assertTrue(c.label(Face.RIGHT, ORANGE).equals("Start press"), "the label was not trimmed: '" + c.label(Face.RIGHT, ORANGE) + "'");
        c.setLabel(Face.RIGHT, BLUE, "§cA very long label for one small channel");
        h.assertTrue(c.label(Face.RIGHT, BLUE).length() <= StationChannels.LABEL_LENGTH && !c.label(Face.RIGHT, BLUE).contains("§"),
                "the label was not cut and cleaned: '" + c.label(Face.RIGHT, BLUE) + "'");
        h.assertTrue(c.label(Face.LEFT, ORANGE).isEmpty(), "a label leaked to another face");
        h.assertFalse(t.isFactoryDefault(), "a labelled table still counts as factory default");
        c.addWriter(new Drive(Face.RIGHT, ORANGE, 15));
        var registries = h.getLevel().registryAccess();
        h.runAfterDelay(3, () -> {
            var copy = new ProjectTableEntity(t.getBlockPos(), t.getBlockState());
            copy.loadWithComponents(t.saveWithoutMetadata(registries), registries);
            h.assertTrue(copy.channels().label(Face.RIGHT, ORANGE).equals("Start press"), "the label did not survive saving");
            h.assertTrue(copy.channels().driven(Face.RIGHT, ORANGE) == 0, "driven levels were saved");
            h.assertTrue(c.setLabel(Face.RIGHT, ORANGE, "   ") && c.label(Face.RIGHT, ORANGE).isEmpty(), "a blank label did not clear");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theChannelsViewShowsLinksLevelsAndTakesLabelsFromEditors(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        switchOn(h, east, Direction.EAST, ORANGE);
        t.channels().addWriter(new Drive(Face.RIGHT, LIME, 6));
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        p.setShiftKeyDown(false);
        var menu = new StationChannelsMenu(1, p.getInventory(), t);
        p.containerMenu = menu;
        h.runAfterDelay(4, () -> {
            menu.broadcastChanges();
            h.assertTrue(menu.linked(Face.RIGHT) && !menu.linked(Face.LEFT), "the view shows the wrong links");
            h.assertTrue(menu.observed(Face.RIGHT, ORANGE) == 15 && menu.driven(Face.RIGHT, LIME) == 6, "the view shows the wrong levels");
            h.assertTrue(menu.rename(p, StationChannels.index(Face.RIGHT, ORANGE), "Start press"), "an editor could not label");
            h.assertTrue(menu.label(Face.RIGHT, ORANGE).equals("Start press"), "the view did not update the label");
            h.assertFalse(menu.rename(p, StationChannels.ENDPOINTS, "Out of range"), "an endpoint out of range was accepted");
            boolean could = p.getAbilities().mayBuild;
            p.getAbilities().mayBuild = false;
            try {
                h.assertFalse(menu.rename(p, StationChannels.index(Face.RIGHT, ORANGE), "Vandal"), "a read-only viewer changed a label");
            } finally { p.getAbilities().mayBuild = could; }
            h.assertTrue(t.channels().label(Face.RIGHT, ORANGE).equals("Start press"), "a refused edit changed the label");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theAdvancedRefineryExposesItsFacesToo(GameTestHelper h) {
        var at = new BlockPos(3, 2, 3);
        h.getLevel().setBlockAndUpdate(h.absolutePos(at), AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getBlockEntity(at);
        var channels = plant.table().channels();
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        switchOn(h, east, Direction.EAST, ORANGE);
        var face = channels.face(Direction.EAST);
        channels.addWriter(new Drive(face, BLUE, 15));
        h.runAfterDelay(4, () -> {
            h.assertTrue(StationChannels.of(plant) == channels, "the refinery's endpoints are not its workbench's");
            h.assertTrue(channels.linked(face) && channels.observed(face, ORANGE) == 15, "the refinery does not see the switch");
            h.assertTrue(network(h, east, BLUE) == 15, "the refinery does not drive its face");
            h.succeed();
        });
    }
}
