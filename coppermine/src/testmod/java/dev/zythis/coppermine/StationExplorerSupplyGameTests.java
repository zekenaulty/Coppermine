package dev.zythis.coppermine;

import dev.zythis.coppermine.StationExplorer.Request;
import dev.zythis.coppermine.StationExplorer.Rule;
import dev.zythis.coppermine.StationExplorer.Snapshot;
import dev.zythis.coppermine.StationExplorerSupply.Focus;
import dev.zythis.coppermine.StationExplorerSupply.Report;
import dev.zythis.coppermine.StationExplorerSupply.Status;
import io.netty.buffer.Unpooled;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationExplorerSupplyGameTests {
    private static final String BATCH = "explorer_supply";
    private static final Direction IN = Direction.NORTH, OUT = Direction.SOUTH;

    private static final class Rig {
        final ProjectTableGameTests.Bench bench;
        final ProjectTableMenu menu;
        final BlockPos pipe;
        final BarrelBlockEntity stock, sink;
        final ConduitPort receiver;
        int serial, attempt;

        Rig(GameTestHelper h, int channel, boolean source) {
            bench = new ProjectTableGameTests.Bench(h);
            var level = h.getLevel();
            pipe = bench.at.east();
            level.setBlockAndUpdate(pipe.north(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pipe.south(), Blocks.BARREL.defaultBlockState());
            stock = (BarrelBlockEntity)level.getBlockEntity(pipe.north());
            sink = (BarrelBlockEntity)level.getBlockEntity(pipe.south());
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(pipe, block.defaultBlockState());
            var conduit = (CopperlineConduitEntity)level.getBlockEntity(pipe);
            var station = conduit.port(ConduitDomain.ITEM, Direction.WEST);
            station.insert = true;
            station.insertChannel = 12;
            if (source) {
                var pull = conduit.rule(ConduitDomain.ITEM, IN, Direction.EAST, 2);
                pull.extract = true;
                pull.extractChannel = 4;
                pull.control = ConduitPort.Control.ALWAYS;
                pull.speed = 1; // Four per 20 ticks.
            }
            receiver = conduit.rule(ConduitDomain.ITEM, OUT, Direction.UP, 3);
            receiver.insert = receiver.extract = true;
            receiver.insertChannel = channel;
            receiver.extractChannel = 11;
            conduit.portsChanged();
            level.setBlockAndUpdate(pipe, block.computeArms(level, pipe, conduit.getBlockState()));
            menu = bench.open(bench.p);
            h.assertTrue(menu.clickMenuButton(bench.p, ProjectTableMenu.SIDES), "could not open Item sides");
        }

        Snapshot read(long cursor, Focus focus, Predicate<BlockPos> tracked) {
            var request = new Request(menu.containerId, ++serial, menu.front(), Direction.EAST, cursor, -1, focus);
            return menu.explorer.edits.open(bench.p, menu, request, tracked);
        }

        Snapshot open() {
            var first = new Request(menu.containerId, ++serial, menu.front(), Direction.EAST, 0, -1);
            return menu.explorer.edits.open(bench.p, menu, first, pos -> true);
        }

        Focus focus(Snapshot page) {
            var node = page.scene().at(BlockPos.ZERO.east());
            int rule = node.rules().indexOf(Rule.of(OUT, receiver));
            bench.h.assertTrue(rule >= 0, "receiver rule missing");
            return new Focus(page.scene().nodes().indexOf(node), rule, ++attempt);
        }

        Report watch(Snapshot page, Focus focus) {
            var next = read(page.cursor(), focus, pos -> true);
            var report = menu.explorer.edits.report();
            bench.h.assertTrue(next.cursor() == page.cursor() && report != null && report.cursor() == next.cursor()
                    && report.menuId() == menu.containerId && report.focus().equals(focus) && report.status() == Status.AVAILABLE,
                    "missing or misattributed supply reading " + report);
            return report;
        }
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 150)
    public static void explorerCountsFiveFullPullsAgainstActualBarrelContents(GameTestHelper h) {
        measure(h, true);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 150)
    public static void readOnlyExplorerDistinguishesMismatchedChannelFromCapacity(GameTestHelper h) {
        measure(h, false);
    }

    private static void measure(GameTestHelper h, boolean matched) {
        var rig = new Rig(h, matched ? 4 : 3, true);
        if (!matched) rig.bench.p.getAbilities().mayBuild = false;
        else {
            // An equivalent extraction rule keeps its own address but earns no second pull.
            var pipe = (CopperlineConduitEntity)h.getLevel().getBlockEntity(rig.pipe);
            var copy = pipe.rule(ConduitDomain.ITEM, IN, Direction.EAST, 3);
            copy.extract = true;
            copy.extractChannel = 4;
            copy.control = ConduitPort.Control.ALWAYS;
            copy.speed = 1;
            pipe.portsChanged();
        }
        // Start two ticks after a scheduled pull. Neither opening nor final read can move uncounted stock.
        long phase = h.getLevel().getGameTime() + rig.pipe.asLong();
        h.runAfterDelay(2 + Math.floorMod(-phase, 20), () -> {
            rig.stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 28));
            var page = rig.open();
            var focus = rig.focus(page);
            h.assertTrue(page.canEdit(focus.node(), focus.rule()) == matched, "wrong viewer permissions");
            h.assertTrue(rig.watch(page, focus).ticks() == 0, "counted opening tick");
            for (int delay = 20; delay <= 100; delay += 20) {
                int ticks = delay - 1;
                h.runAfterDelay(delay, () -> {
                    var reading = rig.watch(page, focus);
                    h.assertTrue(reading.ticks() == ticks && !reading.complete(), "window reset or ended early " + reading);
                });
            }
            h.runAfterDelay(101, () -> {
                var report = rig.watch(page, focus);
                h.assertTrue(report.complete() && report.ticks() == 100 && report.sources().size() == (matched ? 2 : 1),
                        "wrong observation window or included the sink's own extraction " + report);
                var row = report.sources().getFirst();
                int moved = matched ? 20 : 0;
                h.assertTrue(row.offset().equals(BlockPos.ZERO.east()) && row.arm() == IN && row.target() == Direction.EAST
                        && row.number() == 2 && row.channel() == 4 && row.pulses() == 5
                        && row.deferred() == 0 && row.limit() == 20
                        && row.offered() == 20 && row.attempted() == moved && row.accepted() == moved && row.elsewhere() == 0
                        && row.fullPulses() == (matched ? 5 : 0) && row.noRoute() == (matched ? 0 : 5)
                        && row.refused() == 0 && row.receiverExcluded() == 0, "wrong source or delivery diagnosis " + row);
                if (matched) {
                    var copy = report.sources().getLast();
                    h.assertTrue(copy.number() == 3 && copy.pulses() == 5 && copy.deferred() == 5
                            && copy.limit() == 0 && copy.fullPulses() == 0 && copy.accepted() == 0
                            && copy.offered() == 0 && copy.empty() == 0 && copy.noRoute() == 0,
                            "a deferred copy was counted as a delivery, stock probe or failed route " + copy);
                }
                h.assertTrue(rig.stock.countItem(Items.COPPER_INGOT) == 28 - moved
                        && rig.sink.countItem(Items.COPPER_INGOT) == moved, "report disagreed with barrel inventories");
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
                try {
                    var request = new Request(rig.menu.containerId, 10, rig.menu.front(), Direction.EAST, page.cursor(), -1, focus);
                    Request.CODEC.encode(buf, request);
                    Report.CODEC.encode(buf, report);
                    var cancel = new StationExplorerSupply.Cancel(rig.menu.containerId, page.cursor(), focus);
                    StationExplorerSupply.Cancel.CODEC.encode(buf, cancel);
                    h.assertTrue(buf.readableBytes() < 512 && Request.CODEC.decode(buf).equals(request)
                            && Report.CODEC.decode(buf).equals(report)
                            && StationExplorerSupply.Cancel.CODEC.decode(buf).equals(cancel) && !buf.isReadable(),
                            "supply wire mismatch");
                    var next = rig.focus(page);
                    var current = rig.watch(page, next);
                    var edits = rig.menu.explorer.edits;
                    edits.cancelSupply(cancel);
                    edits.cancelSupply(new StationExplorerSupply.Cancel(rig.menu.containerId, page.cursor() + 1, next));
                    h.assertTrue(edits.report() == current, "a delayed close cancelled a new reading");
                    edits.cancelSupply(new StationExplorerSupply.Cancel(rig.menu.containerId, page.cursor(), next));
                    h.assertTrue(edits.report() == null, "closing Supply kept an active reading");
                } finally { buf.release(); }
                rig.menu.explorer.edits.invalidate();
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void explorerCountsOnlyEligibleSourcesAgainstTheLimit(GameTestHelper h) {
        var rig = new Rig(h, 4, false);
        var pipe = (CopperlineConduitEntity)h.getLevel().getBlockEntity(rig.pipe);
        for (int n = 0; n < 16; n++)
            pipe.rule(ConduitDomain.ITEM, IN, Direction.EAST, n).extract = true;
        // North supplies sixteen rules, south extracts from the receiver itself, then west is the
        // seventeenth eligible contact. Ignore the reverse rule but report the omitted source.
        var station = pipe.port(ConduitDomain.ITEM, Direction.WEST);
        station.extract = true;
        pipe.portsChanged();
        var block = SolarThermalContent.CONDUIT.get();
        h.getLevel().setBlockAndUpdate(rig.pipe, block.computeArms(h.getLevel(), rig.pipe, pipe.getBlockState()));
        var page = rig.open();
        var report = rig.watch(page, rig.focus(page));
        h.assertTrue(page.scene().stop() == StationExplorer.Stop.COMPLETE
                && report.sources().size() == 16 && report.partial()
                && report.sources().stream().allMatch(r -> r.arm() == IN), "omitted source hidden " + report);
        pipe.rule(ConduitDomain.ITEM, IN, Direction.EAST, 15).extract = false;
        pipe.portsChanged();
        page = rig.open();
        report = rig.watch(page, rig.focus(page));
        h.assertTrue(report.sources().size() == 16 && !report.partial()
                && report.sources().getLast().arm() == Direction.WEST, "reverse rule took a source slot " + report);
        rig.menu.explorer.edits.invalidate();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void explorerRechecksEarlierSourcesOutsideTheConsumerPage(GameTestHelper h) {
        var run = new StationExplorerEditGameTests.LongRun(h, 32);
        var root = run.root.getBlockPos();
        var source = root.north();
        var level = h.getLevel();
        var block = SolarThermalContent.CONDUIT.get();
        level.setBlockAndUpdate(source, Blocks.BARREL.defaultBlockState());
        var pull = run.root.port(ConduitDomain.ITEM, IN);
        pull.extract = true;
        pull.extractChannel = 3;
        run.root.portsChanged();
        level.setBlockAndUpdate(root, block.computeArms(level, root, run.root.getBlockState()));
        var first = run.read(0, -1);
        var page = run.follow(first);
        var origin = run.bench.at;
        h.assertTrue(first.scene().at(source.subtract(origin)) != null && page.scene().at(source.subtract(origin)) == null,
                "expected a source only on the earlier page");
        var node = page.scene().at(run.pivot.getBlockPos().subtract(origin));
        var focus = new Focus(page.scene().nodes().indexOf(node), node.rules().indexOf(Rule.of(run.arm, run.item)), 1);
        var menu = run.menu;
        var edits = menu.explorer.edits;
        var request = new Request(menu.containerId, ++run.serial, menu.front(), Direction.UP, page.cursor(), -1, focus);
        edits.open(run.bench.p, menu, request, pos -> true);
        var report = edits.report();
        h.assertTrue(report != null && report.partial() && report.sources().size() == 1
                && report.sources().getFirst().offset().equals(root.subtract(origin)), "lost earlier supply " + report);
        // Same coordinates, same model, same hidden path. Only the off-page inventory was replaced.
        level.setBlockEntity(new BarrelBlockEntity(source, level.getBlockState(source)));
        var replaced = edits.open(run.bench.p, menu, request, pos -> true);
        h.assertTrue(replaced.cursor() == page.cursor() && edits.report() != null
                && edits.report().status() == Status.CHANGED && edits.report().sources().isEmpty(),
                "same attempt silently restarted on a different off-page inventory");
        edits.open(run.bench.p, menu, request, pos -> true);
        h.assertTrue(edits.report().status() == Status.CHANGED && edits.report().sources().isEmpty(),
                "retry revived a retired reading");
        var again = new Focus(focus.node(), focus.rule(), 2);
        var restart = new Request(menu.containerId, ++run.serial, menu.front(), Direction.UP, page.cursor(), -1, again);
        edits.open(run.bench.p, menu, restart, pos -> true);
        h.assertTrue(edits.report().sources().size() == 1, "fresh inspection missed the new source");
        edits.open(run.bench.p, menu, restart, pos -> !pos.equals(source));
        h.assertTrue(edits.report() != null && edits.report().sources().isEmpty(), "disclosed an untracked source");
        level.setBlockAndUpdate(source, block.defaultBlockState());
        level.setBlockAndUpdate(source, block.computeArms(level, source, level.getBlockState(source)));
        var fresh = run.read(page.cursor(), -1);
        edits.open(run.bench.p, menu, new Request(menu.containerId, ++run.serial, menu.front(), Direction.UP,
                fresh.cursor(), -1, new Focus(focus.node(), focus.rule(), 3)), pos -> true);
        h.assertTrue(edits.report() != null && edits.report().sources().isEmpty(),
                "counted a pipe-to-pipe link as a machine");
        edits.invalidate();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void explorerRejectsForeignFocusAndNeverCountsTheReceiverAsItsOwnSource(GameTestHelper h) {
        var rig = new Rig(h, 4, false);
        var page = rig.open();
        var focus = rig.focus(page);
        var other = rig.bench.viewer("Inspector");
        var menu = rig.bench.open(other);
        h.assertTrue(menu.clickMenuButton(other, ProjectTableMenu.SIDES), "second viewer missing");
        var stolen = new Request(menu.containerId, 1, menu.front(), Direction.EAST, page.cursor(), -1, focus);
        var denied = menu.explorer.edits.open(other, menu, stolen, pos -> true);
        h.assertTrue(denied.cursor() == 0 && menu.explorer.edits.report() == null, "foreign cursor exposed supply");
        h.assertTrue(rig.watch(page, focus).sources().isEmpty(), "receiver is its own supply");
        // Slot zero is the station itself. This is a well-formed request for a nonexistent rule.
        rig.read(page.cursor(), new Focus(0, 0, 2), pos -> true);
        h.assertTrue(rig.menu.explorer.edits.report() == null, "invalid selection retained the old report");
        // Simulate a saved fitting over a configured port. It must have no live delivery reading.
        var pipe = (CopperlineConduitEntity)h.getLevel().getBlockEntity(rig.pipe);
        pipe.fittings.put(OUT, ConduitWorld.load(new net.minecraft.nbt.CompoundTag()));
        pipe.portsChanged();
        var fitted = rig.open();
        rig.read(fitted.cursor(), rig.focus(fitted), pos -> true);
        var inactive = rig.menu.explorer.edits.report();
        h.assertTrue(inactive != null && inactive.status() == Status.INACTIVE && inactive.sources().isEmpty(),
                "fitted receiver should report an inactive input");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void explorerDropsSupplyWhenSourceTrackingOrReceiverIdentityChanges(GameTestHelper h) {
        var rig = new Rig(h, 4, true);
        var page = rig.open();
        var focus = rig.focus(page);
        rig.watch(page, focus);
        var hidden = rig.read(page.cursor(), focus, pos -> !pos.equals(rig.pipe.north()));
        h.assertTrue(hidden.scene().at(BlockPos.ZERO.east().north()) == null && rig.menu.explorer.edits.report() == null,
                "untracked source stayed visible");
        var fresh = rig.open();
        var selected = rig.focus(fresh);
        rig.watch(fresh, selected);
        h.getLevel().setBlockAndUpdate(rig.pipe.south(), Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(rig.pipe.south(), Blocks.BARREL.defaultBlockState());
        var replaced = rig.read(fresh.cursor(), selected, pos -> true);
        h.assertTrue(replaced.cursor() != fresh.cursor() && rig.menu.explorer.edits.report() == null,
                "supply followed a replacement receiver");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 90)
    public static void explorerDropsObservationOnCursorExpiry(GameTestHelper h) {
        var rig = new Rig(h, 4, true);
        var page = rig.open();
        var focus = rig.focus(page);
        rig.watch(page, focus);
        h.runAfterDelay(61, () -> {
            var expired = rig.read(page.cursor(), focus, pos -> true);
            h.assertTrue(expired.cursor() != 0 && expired.cursor() != page.cursor()
                    && rig.menu.explorer.edits.report() == null,
                    "expired selection resumed its old window");
            h.succeed();
        });
    }
}
