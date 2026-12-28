package dev.zythis.coppermine;

import dev.zythis.coppermine.StationUpgradeGameTests.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static dev.zythis.coppermine.StationUpgradeGameTests.KEY;

/** Change power without editing the pipe or waiting for another network poll. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitSignalGameTests {
    private static final String BATCH = "conduit_signal";
    private static final int CHANNEL = 5;
    private enum Phase { LOCAL, BEGIN, EXCHANGE }

    private static Line gated(GameTestHelper h, int channel, boolean withSignal) {
        var line = new Line(h);
        ConduitTestEndpoint.stopAfterTest(h, line.pipe, KEY.arm());
        for (var port : new ConduitPort[]{line.pull, line.duplicate}) {
            port.control = withSignal ? ConduitPort.Control.WITH_SIGNAL : ConduitPort.Control.WITHOUT_SIGNAL;
            port.signalChannel = channel;
        }
        line.pipe.portsChanged();
        return line;
    }

    // A neighboring fixture can invalidate the world's topology during teardown.
    // Wait only for a natural sample. Never repeat a quote or payment on failure.
    private static void afterPoll(GameTestHelper h, BlockPos at, int delay, Runnable test) {
        var level = h.getLevel();
        h.startSequence().thenIdle(delay).thenWaitUntil(() ->
                h.assertTrue(ConduitRedstone.refreshedAt(level, at) == level.getGameTime(), "no natural poll"))
                .thenExecute(test).thenSucceed();
    }

    private static void switched(GameTestHelper h, Phase phase, boolean on, int delay) {
        var line = gated(h, CHANNEL, on);
        var desk = line.west;
        var level = h.getLevel();
        var at = line.pipe.getBlockPos();
        var panel = StationChannelGameTests.switchOn(h, new BlockPos(3, 3, 3), Direction.SOUTH, CHANNEL);
        if (!on) panel.toggle(0);
        afterPoll(h, at, delay, () -> {
            var player = desk.player;
            long time = level.getGameTime(), revision = line.pipe.portRevision();
            int before = on ? 15 : 0;
            h.assertTrue(panel.level(CHANNEL) == before && ConduitRedstone.refreshedAt(level, at) == time
                    && ConduitRedstone.sampledLevel(level, at, CHANNEL) == before, "missing natural tick sample");
            if (phase == Phase.LOCAL) {
                ConduitMenu.open(player, line.pipe, KEY.arm());
                var local = ((ConduitMenu)player.containerMenu).stages;
                int face = KEY.arm().ordinal();
                h.assertTrue(local.select(player, face, 0, KEY.color()).reading().usable(), "selection");
                var quote = local.preview(player, face, 0, KEY.color(), INSTALL);
                h.assertTrue(quote.verdict() == READY, "preview");
                panel.toggle(0);
                h.assertTrue(local.confirm(player, quote.token()) == UNAVAILABLE
                        && local.confirm(player, quote.token()) == STALE, "stale local install or replay");
                line.check(0, 1);
                panel.toggle(0);
                local.select(player, face, 0, KEY.color());
                var fresh = local.preview(player, face, 0, KEY.color(), INSTALL);
                h.assertTrue(fresh.verdict() == READY && local.confirm(player, fresh.token()) == CHANGED,
                        "unchanged signal refused");
                line.check(1, 0);
            } else {
                long token = desk.ready(INSTALL);
                if (phase == Phase.BEGIN) {
                    panel.toggle(0);
                    h.assertTrue(desk.upgrades.begin(player, desk.menu, token) == UNAVAILABLE, "stale preflight");
                } else {
                    h.assertTrue(desk.upgrades.begin(player, desk.menu, token) == READY, "preflight");
                    panel.toggle(0);
                    var step = desk.upgrades.tick(player, desk.menu);
                    h.assertTrue(step.verdict() == UNAVAILABLE && step.completed() == 0 && step.skipped() == 1
                            && step.remaining() == 0 && !desk.upgrades.running(), "wrong receipt " + step);
                }
                h.assertTrue(desk.upgrades.begin(player, desk.menu, token) == STALE, "station replay");
                line.check(0, 1);
            }
            h.assertTrue(level.getGameTime() == time && ConduitRedstone.refreshedAt(level, at) == time
                    && line.pipe.portRevision() == revision + (phase == Phase.LOCAL ? 1 : 0),
                    "unexpected poll or port edit");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localOffToOn(GameTestHelper h) { switched(h, Phase.LOCAL, false, 5); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localOnToOff(GameTestHelper h) { switched(h, Phase.LOCAL, true, 8); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void changedBeforeOrder(GameTestHelper h) { switched(h, Phase.BEGIN, false, 11); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void changedAtExchange(GameTestHelper h) { switched(h, Phase.EXCHANGE, true, 14); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void directPowerChangesDuringFinalPermissionCheck(GameTestHelper h) {
        var line = gated(h, -1, false);
        var desk = line.west;
        var at = line.pipe.getBlockPos();
        int[] calls = {0};
        var quote = offer(desk.player, desk.menu, line.pipe, KEY, INSTALL, (actor, menu, pipe, key) -> {
            if (++calls[0] == 4) h.getLevel().setBlockAndUpdate(at.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            return true;
        });
        h.assertTrue(quote.verdict() == READY && calls[0] == 2, "preview");
        long revision = line.pipe.portRevision();
        h.assertTrue(quote.preview().commit(desk.player, desk.menu) == UNAVAILABLE
                && quote.preview().commit(desk.player, desk.menu) == STALE, "charged or replayed");
        h.assertTrue(calls[0] == 4 && h.getLevel().hasNeighborSignal(at) && revision == line.pipe.portRevision(),
                "expected a power-only change after the handler check");
        line.check(0, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void stationLeverMustPublishBeforeUse(GameTestHelper h) {
        var line = gated(h, CHANNEL, false);
        var desk = line.west;
        var level = h.getLevel();
        var at = line.pipe.getBlockPos();
        var station = ProjectTableEntity.at(level, desk.menu.pos());
        var face = station.channels().face(Direction.EAST);
        var controls = station.controls();
        controls.install(new ItemStack(LightingContent.SWITCH_ITEM.get()), 1);
        var lever = controls.all().getFirst();
        h.assertTrue(controls.bind(StationChannels.index(face, CHANNEL), lever), "bind lever");
        long stamp = ConduitRedstone.refreshedAt(level, at);
        long token = desk.ready(INSTALL);
        h.assertTrue(controls.operate(lever, level.getGameTime()) && station.channels().driven(face, CHANNEL) == 0,
                "expected an unpublished change");
        h.assertTrue(desk.commit(token) == UNAVAILABLE && inspect(level, line.pipe, KEY).signalUnknown()
                && ConduitRedstone.refreshedAt(level, at) == stamp, "accepted or advanced unpublished signal");
        line.check(0, 1);
        h.runAfterDelay(4, () -> {
            h.assertTrue(ConduitRedstone.sampledLevel(level, at, CHANNEL) == 15, "published lever lost");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void unknownWriterBlocksInstallButNeverReturn(GameTestHelper h) {
        var line = gated(h, CHANNEL, false);
        var desk = line.west;
        var level = h.getLevel();
        long stamp = ConduitRedstone.refreshedAt(level, line.pipe.getBlockPos());
        h.assertTrue(desk.commit(desk.ready(INSTALL)) == CHANGED, "quiet station refused");
        line.check(1, 0);
        var channels = ProjectTableEntity.at(level, desk.menu.pos()).channels();
        int[] calls = {0};
        StationChannels.Writer writer = (face, channel) -> ++calls[0];
        channels.addWriter(writer);
        try {
            h.assertTrue(inspect(level, line.pipe, KEY).signalUnknown(), "assumed third-party writer silent");
            var quote = offer(desk.player, desk.menu, line.pipe, KEY, RECOVER, (p, m, n, k) -> true);
            h.assertTrue(quote.verdict() == READY && quote.preview().commit(desk.player, desk.menu) == CHANGED,
                    "unknown power prevented recovery");
            h.assertTrue(calls[0] == 0 && ConduitRedstone.refreshedAt(level, line.pipe.getBlockPos()) == stamp,
                    "menu polled a writer or refreshed the network");
        } finally {
            channels.removeWriter(writer);
        }
        line.check(0, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void unknownConductorOnlyAffectsItsOwnColor(GameTestHelper h) {
        var line = gated(h, CHANNEL, false);
        var level = h.getLevel();
        var at = line.pipe.getBlockPos();
        var input = line.pipe.port(ConduitDomain.REDSTONE, Direction.SOUTH);
        input.extract = true;
        input.extractChannel = CHANNEL;
        line.pipe.portsChanged();
        level.setBlockAndUpdate(at.south(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at.south(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
        afterPoll(h, at, 6, () -> {
            h.assertTrue(ConduitRedstone.refreshedAt(level, at) == level.getGameTime()
                    && inspect(level, line.pipe, KEY).signalUnknown()
                    && ConduitRedstone.sampledLevel(level, at, CHANNEL + 1) == 0, "unsafe channel inference");
            line.check(0, 1);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void virtualSignalThroughAirChangesAfterPoll(GameTestHelper h) {
        var line = gated(h, CHANNEL, false);
        var level = h.getLevel();
        var at = line.pipe.getBlockPos();
        var source = at.south();
        var input = line.pipe.rule(ConduitDomain.REDSTONE, Direction.SOUTH, Direction.EAST, 1);
        input.extract = true;
        input.extractChannel = CHANNEL;
        line.pipe.portsChanged();
        var receiver = source.east();
        level.setBlockAndUpdate(receiver, Blocks.STONE.defaultBlockState());
        var sender = receiver.east();
        level.setBlockAndUpdate(sender, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var owner = (CopperlineConduitEntity)level.getBlockEntity(sender);
        h.assertTrue(level.getBlockState(source).is(Blocks.AIR) && ConduitRedstone.level(level, at, CHANNEL) == 0,
                "expected a quiet air source");
        var desk = line.west;
        var quote = offer(desk.player, desk.menu, line.pipe, KEY, INSTALL, (p, m, n, k) -> true);
        h.assertTrue(quote.verdict() == READY, "virtual preview");
        var virtual = new ConduitSignals();
        try {
            virtual.drive(level, owner, receiver, Direction.WEST, 15, false);
            h.assertTrue(level.getSignal(source, Direction.WEST) == 15, "missing virtual power");
            h.assertTrue(quote.preview().commit(desk.player, desk.menu) == UNAVAILABLE, "ignored virtual power");
            line.check(0, 1);
        } finally {
            virtual.clear(level, owner);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void removalLeavesTheRemainingStationUsable(GameTestHelper h) {
        var line = gated(h, CHANNEL, false);
        var level = h.getLevel();
        var at = line.pipe.getBlockPos();
        h.assertTrue(ConduitRedstone.sampledLevel(level, at, CHANNEL) == 0, "quiet network");
        level.setBlockAndUpdate(at.east(), Blocks.AIR.defaultBlockState());
        h.assertTrue(ConduitRedstone.level(level, at, CHANNEL) == 0
                && ConduitRedstone.sampledLevel(level, at, CHANNEL) == 0, "removed station blocked new install");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void restoredRemoteInputCannotReuseQuietTopology(GameTestHelper h) {
        var line = gated(h, CHANNEL, false);
        var level = h.getLevel();
        var at = line.pipe.getBlockPos();
        var next = at.south();
        level.setBlockAndUpdate(next, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(next.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var other = (CopperlineConduitEntity)level.getBlockEntity(next);
        var input = other.port(ConduitDomain.REDSTONE, Direction.SOUTH);
        input.extract = true;
        input.extractChannel = CHANNEL;
        other.portsChanged();
        var saved = other.saveWithoutMetadata(level.registryAccess());
        input.extract = false;
        other.portsChanged();
        h.assertTrue(ConduitRedstone.level(level, at, CHANNEL) == 0, "expected zero");
        var desk = line.west;
        var quote = offer(desk.player, desk.menu, line.pipe, KEY, INSTALL, (p, m, n, k) -> true);
        h.assertTrue(quote.verdict() == READY, "preview before in-place restore");
        other.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(quote.preview().commit(desk.player, desk.menu) == UNAVAILABLE, "stale topology charged");
        h.assertTrue(ConduitRedstone.level(level, at, CHANNEL) == 15, "restored source missing");
        line.check(0, 1);
        h.succeed();
    }
}
