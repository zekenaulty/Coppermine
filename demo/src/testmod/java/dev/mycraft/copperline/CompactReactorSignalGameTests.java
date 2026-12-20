package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.StationSignals.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.mycraft.copperline.StationChannelGameTests.conduit;
import static dev.mycraft.copperline.StationChannelGameTests.network;
import static dev.mycraft.copperline.StationChannelGameTests.switchOn;
import static dev.mycraft.copperline.StationChannels.index;

/** The same station wiring must control actual heat delivery without bypassing local stops. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class CompactReactorSignalGameTests {
    private static final BlockPos AT = new BlockPos(3, 2, 3), EAST = AT.east(), WEST = AT.west();
    private static final int RED = DyeColor.RED.getId(), BLUE = DyeColor.BLUE.getId(), LIME = DyeColor.LIME.getId();

    private static CompactReactorEntity reactor(GameTestHelper h, Direction facing) {
        h.setBlock(AT, CompactReactorContent.BLOCK.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        return (CompactReactorEntity) h.getBlockEntity(AT);
    }

    private static void arm(GameTestHelper h, CompactReactorEntity core) {
        h.setBlock(AT.south(), SolarThermalContent.SOLAR_RECEIVER.get());
        core.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false);
        core.setEnabled(true);
    }

    @GameTest(template = "test_room", timeoutTicks = 85)
    public static void channelSwitchPausesOnlyItsSelectedFaceAndColour(GameTestHelper h) {
        var core = reactor(h, Direction.NORTH);
        conduit(h, EAST);
        conduit(h, WEST);
        var stop = switchOn(h, EAST, Direction.EAST, RED);
        switchOn(h, WEST, Direction.WEST, RED);
        var signals = core.signals();
        signals.bind(index(Face.RIGHT, RED), Role.PAUSE);
        signals.bind(index(Face.LEFT, BLUE), Role.PAUSED);
        signals.bind(index(Face.LEFT, LIME), Role.RUNNING);
        arm(h, core);
        h.runAfterDelay(14, () -> {
            h.assertTrue(core.status() == CompactReactorEntity.Status.PAUSED && core.remaining() == 0
                    && core.port.getStackInSlot(0).getCount() == 1, "a live stop spent the first cartridge");
            h.assertTrue(network(h, WEST, BLUE) == 15 && network(h, EAST, BLUE) == 0
                    && network(h, WEST, LIME) == 0, "paused lamp leaked to the wrong network");
            stop.setChannel(0, BLUE);
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(core.lastWatts() == 24_000 && network(h, WEST, LIME) == 15 && network(h, WEST, BLUE) == 0,
                    "wrong face or colour held the reactor, or the running lamp failed");
            h.setBlock(AT.above(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(44, () -> {
            h.assertTrue(core.lastWatts() == 0 && network(h, WEST, BLUE) == 15, "binding overrode the block stop");
            int credit = core.remaining();
            h.setBlock(AT.above(), Blocks.AIR);
            CopperlineConduitBlock.toggleFace(h.getLevel(), h.absolutePos(EAST), Direction.WEST);
            h.runAfterDelay(15, () -> {
                h.assertTrue(core.remaining() == credit && core.status() == CompactReactorEntity.Status.UNLINKED
                        && !core.channels().linked(Face.RIGHT)
                        && core.channels().observed(Face.RIGHT, BLUE) == 0 && signals.paused(),
                        "a closed input kept stale power or let fuel burn");
                core.setEnabled(false);
                CopperlineConduitBlock.toggleFace(h.getLevel(), h.absolutePos(EAST), Direction.WEST);
                h.runAfterDelay(14, () -> {
                    h.assertTrue(!signals.paused() && !core.enabled() && core.remaining() == credit,
                            "reconnecting the pause input armed a disabled reactor");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 55)
    public static void channelButtonHoldsOnlyDuringItsPulse(GameTestHelper h) {
        var core = reactor(h, Direction.NORTH);
        var line = conduit(h, EAST);
        line.port(ConduitDomain.REDSTONE, Direction.EAST).extract = true;
        line.portsChanged();
        h.setBlock(EAST.east(), LightingContent.BUTTON.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL)
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, Direction.EAST));
        var panel = (ChannelSwitchEntity) h.getBlockEntity(EAST.east());
        panel.setChannel(0, BLUE);
        panel.press(0, h.getLevel().getGameTime());
        h.getLevel().scheduleTick(panel.getBlockPos(), LightingContent.BUTTON.get(), ChannelSwitchEntity.PULSE);
        core.signals().bind(index(Face.RIGHT, BLUE), Role.PAUSE);
        arm(h, core);
        h.runAfterDelay(14, () -> h.assertTrue(core.signals().paused() && core.remaining() == 0,
                "channel button failed to hold heat during its pulse"));
        h.runAfterDelay(36, () -> {
            h.assertTrue(!core.signals().paused() && core.lastWatts() == 24_000, "expired button held heat");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 55)
    public static void sharedNetworkIgnoresItsOwnReactorAndClearsAfterRemoval(GameTestHelper h) {
        var core = reactor(h, Direction.NORTH);
        conduit(h, AT.above());
        conduit(h, EAST.above());
        conduit(h, EAST);
        core.signals().bind(index(Face.RIGHT, BLUE), Role.PAUSE);
        core.signals().bind(index(Face.TOP, BLUE), Role.RUNNING);
        arm(h, core);
        h.runAfterDelay(26, () -> {
            h.assertTrue(network(h, EAST, BLUE) == 15 && core.channels().observed(Face.RIGHT, BLUE) == 0
                    && !core.signals().paused() && core.lastWatts() == 24_000, "the reactor fed its own pause");
            h.setBlock(AT, Blocks.AIR);
            h.runAfterDelay(4, () -> {
                h.assertTrue(network(h, EAST, BLUE) == 0, "stale source after removing reactor");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 45)
    public static void reactorWiringPersistsButLiveLevelsAndArmingDoNotTravel(GameTestHelper h) {
        var core = reactor(h, Direction.NORTH);
        conduit(h, EAST);
        switchOn(h, EAST, Direction.EAST, RED);
        int stop = index(Face.RIGHT, RED);
        core.signals().bind(stop, Role.PAUSE);
        core.signals().bind(index(Face.RIGHT, BLUE), Role.PAUSED);
        core.channels().setLabel(Face.RIGHT, RED, "Emergency stop");
        arm(h, core);
        h.runAfterDelay(5, () -> {
            var regs = h.getLevel().registryAccess();
            h.assertTrue(core.channels().driven(Face.RIGHT, BLUE) == 15, "missing stop output");
            core.loadWithComponents(core.saveWithoutMetadata(regs), regs);
            h.assertTrue(core.enabled() && !core.channels().linked(Face.RIGHT)
                    && core.channels().driven(Face.RIGHT, BLUE) == 0 && !core.signals().lit(Role.PAUSED),
                    "reload lost the local switch or replayed stale levels");
            h.assertTrue(core.offerWatts() == 0 && core.channels().observed(Face.RIGHT, RED) == 15,
                    "first thermal quote ignored a live external stop");
            var packed = new ItemStack(CompactReactorContent.ITEM.get());
            packed.applyComponents(core.collectComponents());
            h.setBlock(AT, Blocks.AIR);
            var moved = reactor(h, Direction.EAST);
            moved.applyComponentsFromItemStack(packed);
            h.assertTrue(!moved.enabled() && moved.channels().face(Direction.SOUTH) == Face.RIGHT
                    && moved.signals().at(stop) == Role.PAUSE && moved.channels().label(Face.RIGHT, RED).equals("Emergency stop"),
                    "config, rotation or safe packing failed");
            moved.setEnabled(true);
            h.assertTrue(moved.offerWatts() == 0, "an unlinked pause face did not hold the reactor");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 50)
    public static void fullProductSlotDrivesHeldUntilSpaceReturns(GameTestHelper h) {
        var core = reactor(h, Direction.NORTH);
        conduit(h, EAST);
        core.signals().bind(index(Face.RIGHT, RED), Role.OUTPUT_HELD);
        core.rack.setStackInSlot(CompactReactorEntity.SPENT, new ItemStack(CompactReactorContent.SPENT.get(), 64));
        arm(h, core);
        h.runAfterDelay(15, () -> {
            h.assertTrue(network(h, EAST, RED) == 15 && core.remaining() == 0
                    && core.port.getStackInSlot(0).getCount() == 1, "blocked cartridge opened or lamp is off");
            core.port.extractItem(1, 1, false);
        });
        h.runAfterDelay(31, () -> {
            h.assertTrue(network(h, EAST, RED) == 0 && core.lastWatts() == 24_000
                    && core.port.getStackInSlot(1).getCount() == 64, "wrong product or stale blocked signal");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void reactorChannelMenuChecksPermissionsIdentityAndStaleAssignments(GameTestHelper h) {
        var core = reactor(h, Direction.NORTH);
        var first = IntegratedKilnGameTests.actor(h, core.getBlockPos());
        var second = IntegratedKilnGameTests.actor(h, core.getBlockPos());
        var a = new StationChannelsMenu(1, first.getInventory(), core);
        var b = new StationChannelsMenu(2, second.getInventory(), core);
        first.containerMenu = a;
        second.containerMenu = b;
        int pin = index(Face.RIGHT, RED), other = index(Face.LEFT, BLUE);
        h.assertTrue(a.reactor() && a.offers(Role.RUNNING) && a.offers(Role.PAUSE)
                && !a.offers(Role.DRAWER_FULL) && !a.offers(Role.NO_DRIVE), "wrong roles in reactor view");
        h.assertFalse(a.bind(first, pin, Role.KILN_COLD.ordinal()) || a.bind(first, pin, StationChannelsMenu.CONTROL + 1)
                || a.bind(second, pin, Role.RUNNING.ordinal()) || a.operate(first, 1), "unsupported or foreign action");
        var stale = b.pendingBinding(pin, Role.PAUSE.ordinal());
        h.assertTrue(a.applyBinding(first, a.pendingBinding(other, Role.PAUSE.ordinal()))
                && !b.applyBinding(second, stale) && core.signals().at(other) == Role.PAUSE, "stale edit moved a stop");
        h.assertTrue(a.rename(first, pin, "Monitor"), "label could not be saved");
        first.getAbilities().mayBuild = false;
        h.assertFalse(a.rename(first, pin, "X") || a.bind(first, other, -1), "read-only player changed wiring");
        h.setBlock(AT, Blocks.AIR);
        reactor(h, Direction.NORTH);
        h.assertFalse(b.stillValid(second) || b.bind(second, pin, Role.RUNNING.ordinal()), "edited a replacement block");
        h.succeed();
    }
}
