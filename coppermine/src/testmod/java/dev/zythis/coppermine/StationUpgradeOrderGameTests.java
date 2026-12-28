package dev.zythis.coppermine;

import dev.zythis.coppermine.StationUpgradeBatchGameTests.Rig;
import dev.zythis.coppermine.StationUpgradeOrder.*;
import io.netty.buffer.Unpooled;
import java.util.Collections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.StationUpgradeOrder.Operation.*;
import static dev.zythis.coppermine.StationUpgradeOrder.State.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationUpgradeOrderGameTests {
    private static final String BATCH = "station_upgrade_order";

    @GameTest(template = "test_room", batch = BATCH)
    public static void onePageAndHighBitSelectionStayBounded(GameTestHelper h) {
        var row = new Row(new BlockPos(-62, 1, 0), Direction.WEST, ConduitDomain.ENERGY, -1, 1,
                false, false, false, true);
        var survey = new Survey(128, true, false, true, Collections.nCopies(64, row));
        var keys = new java.util.ArrayList<>(survey.rows());
        keys.set(0, new Row(BlockPos.ZERO, Direction.UP, ConduitDomain.ENERGY, -1, 1, true, false, true, true));
        keys.set(1, new Row(BlockPos.ZERO, Direction.DOWN, ConduitDomain.ENERGY, -1, 1, true, true, false, false));
        keys.set(2, new Row(BlockPos.ZERO, Direction.NORTH, ConduitDomain.ITEM, 1, 0, true, true, false, true));
        keys.set(3, new Row(BlockPos.ZERO, Direction.NORTH, ConduitDomain.ITEM, 2, 1, true, true, false, true));
        keys.set(63, new Row(BlockPos.ZERO, Direction.WEST, ConduitDomain.ENERGY, -1, 1, true, true, false, true));
        var mixed = new Survey(128, true, false, true, keys);
        var groups = mixed.groups(true);
        h.assertTrue(groups.size() == 3 && groups.get(0).domain() == ConduitDomain.ITEM
                && groups.get(0).tier() == 0 && groups.get(0).fitted() == 0 && groups.get(0).mask() == 4
                && groups.get(1).tier() == 1 && groups.get(1).fitted() == 1 && groups.get(1).mask() == 8,
                "item tiers were combined or keys renumbered");
        var energy = groups.get(2);
        long chosen = Long.MIN_VALUE | 3L;
        h.assertTrue(energy.domain() == ConduitDomain.ENERGY && energy.fitted() == 62 && energy.active() == 2
                && energy.dormant() == 59 && energy.excluded() == 61 && energy.eligible() == 1
                && energy.mask() == Long.MIN_VALUE && energy.selected(chosen) == 1,
                "unknown counted dormant, excluded key selected or high bit dropped");
        var returns = mixed.groups(false).get(2);
        h.assertTrue(returns.eligible() == 61 && returns.excluded() == 1 && returns.selected(chosen) == 2
                && returns.dormant() == 59 && !mixed.complete(), "recovery or coverage changed in totals");

        var list = new Report(4, 12, LIST, 14, 2, 2240, 0, 0, 0, survey);
        var recover = new Request(4, 13, RECOVER, 14, Long.MIN_VALUE, true);
        var progress = new Report(4, 15, STALE, 16, 0, 0, 8, 1, 55, null);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            Report.CODEC.encode(buf, list);
            Request.CODEC.encode(buf, recover);
            Report.CODEC.encode(buf, progress);
            h.assertTrue(buf.readableBytes() < 1200 && Report.CODEC.decode(buf).equals(list)
                    && Request.CODEC.decode(buf).equals(recover) && Report.CODEC.decode(buf).equals(progress)
                    && !buf.isReadable() && !survey.complete() && !row.eligible(true) && row.eligible(false),
                    "station packet mismatch");
        } finally { buf.release(); }
        h.succeed();
    }

    private static final class Order {
        final Rig r;
        final StationUpgradeOrder order;
        final Report list;
        Report quote;

        Order(GameTestHelper h) {
            r = new Rig(h);
            var desk = r.desk;
            order = desk.menu.order;
            list = send(SURVEY, desk.read(0, -1).cursor(), 0);
            h.assertTrue(list != null && list.state() == LIST && list.available() == 3
                    && list.survey().complete() && list.survey().rows().size() == 3
                    && list.survey().rows().stream().allMatch(row -> row.eligible(true) && !row.eligible(false)),
                    "missing station purchase list " + list);
        }

        Report send(Operation operation, long token, long mask) {
            var desk = r.desk;
            var request = order.request(desk.menu.containerId, operation, token, mask, false);
            return order.accept(desk.player, desk.menu, request, desk::tracked);
        }

        Report tick() { return order.advance(r.desk.player, r.desk.menu); }

        StationUpgradeBatch.Progress broadcast() {
            // A live ServerPlayer can broadcast before the test callback in this same tick.
            r.desk.menu.broadcastChanges();
            r.h.assertTrue(tick() == null, "repeated broadcast advanced the order twice");
            return r.batch.progress();
        }

        void preview() {
            quote = send(INSTALL, list.token(), 7);
            r.h.assertTrue(quote.state() == QUOTE && quote.remaining() == 3 && quote.available() == 3,
                    "wrong quote " + quote);
            r.check(0, 0, 0, 3);
        }

        void start() {
            var result = send(CONFIRM, quote.token(), 0);
            r.h.assertTrue(result.state() == WORKING && result.completed() == 0 && result.remaining() == 3,
                    "wrong confirmation " + result);
            r.check(0, 0, 0, 3);
        }
    }

    private static StationExplorerSupply.Report reading(boolean partial, StationExplorerSupply.Row... sources) {
        return new StationExplorerSupply.Report(1, 1, new StationExplorerSupply.Focus(0, 0, 1), 100, true,
                partial, StationExplorerSupply.Status.AVAILABLE, java.util.List.of(sources));
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void sharedColorRequiresConsistentSupplyBeforeShowingASpentBudget(GameTestHelper h) {
        var at = BlockPos.ZERO;
        var arm = Direction.WEST;
        var key = new Row(at, arm, ConduitDomain.ITEM, 3, 0, true, true, false, true);
        var spent = new StationExplorerSupply.Row(at, arm, Direction.EAST, 0, 3,
                2, 0, 0, 0, 0, 0, 0, 32, 32, 32, 32, 0, 2, 0, 0);
        var deferred = new StationExplorerSupply.Row(at, arm, Direction.EAST, 1, 3,
                2, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        var blue = new StationExplorerSupply.Row(at, arm, Direction.EAST, 2, 11,
                2, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        h.assertTrue("limit".equals(key.finding(reading(false, blue, spent), 3))
                && "deferred".equals(key.finding(reading(false, deferred), 3))
                && "mismatch".equals(key.finding(reading(false, spent), 11)), "lost channel or source identity");
        h.assertTrue("mixed".equals(key.finding(reading(false, spent, deferred), 3))
                && "mixed".equals(key.finding(reading(false, deferred, spent), 3)), "order changed the diagnosis");
        h.assertTrue(key.finding(reading(true, spent), 3) == null && key.finding(reading(false, blue), 3) == null,
                "incomplete evidence suggested an upgrade");
        h.succeed();
    }

    // Fixture starts can drift. Keep at most two order users in a batch to match the server's read limit.
    @GameTest(template = "test_room", batch = BATCH)
    public static void stopIsBoundToTheConfirmedQuoteAndReportsUnspentRows(GameTestHelper h) {
        var o = new Order(h);
        h.runAfterDelay(2, o::preview);
        h.runAfterDelay(3, () -> {
            o.start();
            var first = o.tick();
            h.assertTrue(first.state() == WORKING && first.completed() == 1 && first.remaining() == 2
                    && o.tick() == null, "duplicate menu broadcast");
            h.assertTrue(o.send(STOP, o.list.token(), 0) == null, "index stopped a payment");
            var repeated = o.send(CONFIRM, o.quote.token(), 0);
            h.assertTrue(first.equals(repeated), "repeated confirmation lost the latest receipt");
            var last = o.send(STOP, o.quote.token(), 0);
            h.assertTrue(last.state() == STOPPED && last.completed() == 1 && last.skipped() == 0
                    && last.remaining() == 2 && o.tick() == null, "wrong interruption receipt " + last);
        });
        h.runAfterDelay(4, () -> {
            h.assertTrue(o.send(CONFIRM, o.quote.token(), 0).state() == STOPPED, "replayed confirmation");
            o.r.check(1, 0, 0, 2);
            // No order began in this second case. Even the first row is unattempted.
            h.runAfterDelay(12, () -> {
                var page = o.r.desk.read(0, -1);
                var again = o.send(SURVEY, page.cursor(), 0);
                h.assertTrue(again.state() == LIST, "fresh survey missing");
                h.runAfterDelay(1, () -> {
                    var quote = o.send(INSTALL, again.token(), 3);
                    h.assertTrue(quote.state() == QUOTE && quote.remaining() == 2, "fresh quote missing");
                    h.runAfterDelay(1, () -> {
                        o.r.lower.portsChanged();
                        var changed = o.send(CONFIRM, quote.token(), 0);
                        h.assertTrue(changed.state() == STALE && changed.token() == quote.token()
                                && changed.completed() == 0 && changed.skipped() == 0 && changed.remaining() == 2,
                                "missing refusal receipt " + changed);
                        o.r.check(1, 0, 0, 2);
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void invalidMasksAndExcessRequestsCannotConsumeAnOrder(GameTestHelper h) {
        var budget = new Budget();
        var batch = new StationUpgradeBatch();
        h.assertTrue(budget.admit(11, true) && budget.admit(11, true) && !budget.admit(11, false),
                "server read allowance");
        // Four preceding orders all completed on tick 12 before either new confirmation.
        for (int i = 0; i < 4; i++) budget.reserve(batch).spent = 12;
        h.assertTrue(!budget.admit(12, true) && !budget.admit(12, true) && budget.admit(13, true),
                "reused a slot on the tick of its final exchange");
        h.runAfterDelay(7, () -> {
            var o = new Order(h);
            var fast = o.send(INSTALL, o.list.token(), 7);
            h.assertTrue(fast != null && fast.state() == BUSY
                    && o.send(INSTALL, o.list.token(), 7) == null, "same-tick refusal missing or unbounded");
            h.runAfterDelay(1, () -> h.assertTrue(o.send(INSTALL, o.list.token(), 8).state() == STALE,
                    "selected a missing row"));
            h.runAfterDelay(2, () -> {
                o.preview();
                var result = o.send(CONFIRM, o.quote.token(), 0);
                h.assertTrue(result != null && result.state() == BUSY, "same-tick confirmation unanswered");
            });
            h.runAfterDelay(3, () -> {
                h.assertTrue(o.send(CONFIRM, o.quote.token(), 0).state() == STALE, "busy payment replayed");
                o.r.check(0, 0, 0, 3);
            });
            h.runAfterDelay(4, o::preview);
            h.runAfterDelay(5, () -> {
                h.assertTrue(o.send(CONFIRM, o.quote.token(), 1).state() == STALE, "mask on confirmation accepted");
                o.r.check(0, 0, 0, 3);
            });
            h.runAfterDelay(6, () -> {
                o.start();
                var desk = o.r.desk;
                desk.menu.broadcastChanges();
                desk.menu.broadcastChanges();
                o.r.check(1, 0, 0, 2);
                desk.menu.removed(desk.player);
                h.assertTrue(!o.r.batch.running(), "menu close left an order alive");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", batch = "station_upgrade_order_long_read", timeoutTicks = 280)
    public static void aLongReadDoesNotExtendAPaymentOrChangeTheSelection(GameTestHelper h) {
        h.runAfterDelay(15, () -> {
            var o = new Order(h);
            h.runAfterDelay(202, o::preview);
            h.runAfterDelay(203, o::start);
            h.runAfterDelay(204, () -> h.assertTrue(o.broadcast().completed() == 1, "missing first payment"));
            h.runAfterDelay(205, () -> h.assertTrue(o.broadcast().completed() == 2, "missing second payment"));
            h.runAfterDelay(206, () -> {
                var end = o.broadcast();
                h.assertTrue(end.verdict() == ConduitHardwareEdit.Verdict.CHANGED && end.completed() == 3 && end.skipped() == 0
                        && end.remaining() == 0 && o.tick() == null, "wrong final receipt");
                var late = o.send(STOP, o.quote.token(), 0);
                h.assertTrue(late.state() == CHANGED && late.completed() == 3, "late Stop lost final payment receipt");
                o.r.check(1, 1, 1, 0);
                h.succeed();
            });
        });
    }
}
