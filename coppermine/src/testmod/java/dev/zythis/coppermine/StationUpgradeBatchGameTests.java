package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitHardware.Key;
import dev.zythis.coppermine.ConduitHardwareEdit.Action;
import dev.zythis.coppermine.ConduitHardwareEdit.Verdict;
import dev.zythis.coppermine.StationUpgradeGameTests.Desk;
import dev.zythis.coppermine.StationUpgradeGameTests.Line;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static dev.zythis.coppermine.StationUpgradeGameTests.KEY;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationUpgradeBatchGameTests {
    private static final String BATCH = "station_upgrade_batch";
    private static final Key SECOND = new Key(KEY.arm(), KEY.domain(), 11);
    private static final long ALL = 0b111L;

    /** Two colors on the first conduit. The upper conduit repeats the first key at a distinct address. */
    static final class Rig {
        final GameTestHelper h;
        final Line line;
        final Desk desk;
        final StationUpgradeBatch batch;
        final CopperlineConduitEntity lower, upper;

        Rig(GameTestHelper h) {
            this.h = h;
            line = new Line(h);
            desk = line.west;
            batch = desk.upgrades;
            lower = line.pipe;
            line.duplicate.extractChannel = SECOND.color();
            lower.portsChanged();
            var level = h.getLevel();
            var at = lower.getBlockPos().above();
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(at.relative(KEY.arm()), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(at, block.defaultBlockState());
            upper = (CopperlineConduitEntity)level.getBlockEntity(at);
            var port = upper.port(KEY.domain(), KEY.arm());
            port.extract = true;
            port.extractChannel = KEY.color();
            port.control = ConduitPort.Control.ALWAYS;
            upper.portsChanged();
            for (var pipe : new CopperlineConduitEntity[]{lower, upper})
                level.setBlockAndUpdate(pipe.getBlockPos(), block.computeArms(level, pipe.getBlockPos(), pipe.getBlockState()));
            desk.player.getInventory().setItem(2, ConduitHardware.stage().copyWithCount(3));
        }

        long open(boolean partial) {
            var page = desk.read(0, -1);
            var index = batch.open(desk.player, desk.menu, page.cursor(), desk::tracked);
            h.assertTrue(index.token() != 0 && index.stock().equals(StationUpgradeStock.read(desk.player)),
                    "missing survey or incorrect stock");
            var survey = index.survey();
            var rows = survey.rows();
            var first = lower.getBlockPos().subtract(desk.menu.pos());
            h.assertTrue(survey.complete() == !partial && survey.hidden() == partial && rows.size() == (partial ? 2 : 3)
                    && rows.get(0).offset().equals(first) && rows.get(0).reading().key().equals(KEY)
                    && rows.get(1).offset().equals(first) && rows.get(1).reading().key().equals(SECOND)
                    && (partial || rows.get(2).offset().equals(first.above()) && rows.get(2).reading().key().equals(KEY)),
                    "unexpected physical rows " + rows);
            return index.token();
        }

        long start(long index, long mask, Action action, boolean partial) {
            var before = StationUpgradeStock.read(desk.player);
            var quote = batch.preview(desk.player, desk.menu, index, mask, action, partial);
            h.assertTrue(quote.token() != 0 && quote.verdict() == READY && quote.amount() == Long.bitCount(mask)
                    && quote.stock().equals(before), "incorrect quote " + quote);
            h.assertTrue(batch.begin(desk.player, desk.menu, quote.token()) == READY
                    && StationUpgradeStock.read(desk.player).equals(before), "begin failed or exchanged early");
            return quote.token();
        }

        void tick(Verdict verdict, int done, int left, int skipped) {
            var result = batch.tick(desk.player, desk.menu);
            h.assertTrue(result != null && result.verdict() == verdict && result.completed() == done
                    && result.remaining() == left && result.skipped() == skipped, "wrong progress for " + verdict + " " + result);
        }

        void check(int first, int second, int top, int stock) {
            h.assertTrue(lower.hardware().count(KEY) == first && lower.hardware().count(SECOND) == second
                    && upper.hardware().count(KEY) == top && StationUpgradeStock.read(desk.player).available() == stock,
                    "wrong hardware or plain stage balance");
        }

        void buyFirst() {
            start(open(false), ALL, INSTALL, false);
            tick(READY, 1, 2, 0);
            check(1, 0, 0, 2);
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void oneExchangePerTickAcrossColorsAndConduits(GameTestHelper h) {
        var r = new Rig(h);
        long token = r.start(r.open(false), ALL, INSTALL, false);
        r.check(0, 0, 0, 3);
        r.tick(READY, 1, 2, 0);
        h.assertTrue(r.batch.begin(r.desk.player, r.desk.menu, token) == STALE, "duplicate begin restarted the batch");
        var stale = r.batch.open(r.desk.player, r.desk.menu, Long.MIN_VALUE, r.desk::tracked);
        h.assertTrue(stale.token() == 0 && r.batch.running(), "obsolete survey interrupted the order");
        r.tick(READY, 1, 2, 0);
        r.check(1, 0, 0, 2);
        h.runAfterDelay(1, () -> {
            r.tick(READY, 2, 1, 0);
            r.check(1, 1, 0, 1);
        });
        h.runAfterDelay(2, () -> {
            r.tick(CHANGED, 3, 0, 0);
            h.assertTrue(r.batch.begin(r.desk.player, r.desk.menu, token) == STALE, "completed quote replayed");
            r.check(1, 1, 1, 0);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void insufficientStockRequiresAnExplicitSmallerSelection(GameTestHelper h) {
        var r = new Rig(h);
        var d = r.desk;
        d.player.getInventory().setItem(2, ConduitHardware.stage());
        long index = r.open(false);
        h.assertTrue(r.batch.preview(d.player, d.menu, index, 1L << 3, INSTALL, false).token() == 0,
                "accepted a row outside the survey");
        var refused = r.batch.preview(d.player, d.menu, index, ALL, INSTALL, false);
        h.assertTrue(refused.token() == 0 && refused.verdict() == MISSING_STAGE && refused.stock().available() == 1,
                "silently reduced an unaffordable order");
        r.check(0, 0, 0, 1);
        var selected = r.batch.preview(d.player, d.menu, index, 1L << 2, INSTALL, false);
        h.assertTrue(selected.verdict() == READY && selected.amount() == 1, "smaller selection refused");
        h.assertTrue(r.batch.preview(d.player, d.menu, index - 1, ALL, INSTALL, false).verdict() == STALE
                && r.batch.begin(d.player, d.menu, selected.token()) == READY, "obsolete preview revoked current quote");
        r.tick(CHANGED, 1, 0, 0);
        r.check(0, 0, 1, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void replacingRemainingPaymentStopsAtTheNextRow(GameTestHelper h) {
        var r = new Rig(h);
        r.buyFirst();
        var named = ProjectTableGameTests.marked(WaterMillContent.gearStage(), "reserved", 2);
        r.desk.player.getInventory().setItem(2, named);
        h.runAfterDelay(1, () -> {
            r.tick(MISSING_STAGE, 1, 1, 1);
            r.check(1, 0, 0, 0);
            h.assertTrue(r.desk.player.getInventory().getItem(2) == named && named.getCount() == 2,
                    "charged a component-bearing part");
            r.desk.player.getInventory().setItem(3, ConduitHardware.stage().copyWithCount(2));
        });
        h.runAfterDelay(2, () -> {
            r.tick(MISSING_STAGE, 1, 1, 1);
            r.check(1, 0, 0, 2);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fillingTheLastRefundSlotPreservesPendingHardware(GameTestHelper h) {
        var r = new Rig(h);
        r.lower.hardwareChanged(r.lower.hardware().with(KEY, 1).with(SECOND, 1));
        r.upper.hardwareChanged(r.upper.hardware().with(KEY, 1));
        var inventory = r.desk.player.getInventory();
        var items = inventory.items;
        for (int i = 0; i < items.size(); i++) items.set(i, new ItemStack(Items.STONE, 64));
        items.set(2, ItemStack.EMPTY);
        r.start(r.open(false), ALL, RECOVER, false);
        r.tick(READY, 1, 2, 0);
        r.check(0, 1, 1, 1);
        int limit = inventory.getMaxStackSize(ConduitHardware.stage());
        items.get(2).grow(limit - 1);
        h.runAfterDelay(1, () -> {
            r.tick(NO_SPACE, 1, 1, 1);
            r.check(0, 1, 1, limit);
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(r.lower.getBlockPos()).inflate(2))
                    .stream().noneMatch(e -> e.getItem().is(WaterMillContent.gearStage())), "refund spilled");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void refineryPurchaseBetweenRowsInvalidatesTableBatch(GameTestHelper h) {
        var r = new Rig(h);
        var east = r.line.east();
        r.buyFirst();
        long token = east.ready(east.read(0, -1), r.lower.getBlockPos(), SECOND, INSTALL, false);
        h.assertTrue(east.commit(token) == CHANGED && east.balance() == 0, "refinery purchase failed");
        h.runAfterDelay(1, () -> {
            r.tick(STALE, 1, 1, 1);
            r.check(1, 1, 0, 2);
            h.assertTrue(east.balance() == 0, "refinery payment changed");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void clipboardRoundTripPreservesHardwareButStopsTheNextPayment(GameTestHelper h) {
        var r = new Rig(h);
        var registries = h.getLevel().registryAccess();
        var scope = ConduitClipboard.Scope.FACE_DOMAIN;
        var original = ConduitClipboard.copy(r.lower, scope, KEY.arm(), KEY.domain(), registries);
        var clear = ConduitClipboard.copy(r.upper, scope, KEY.arm().getOpposite(), KEY.domain(), registries);
        r.buyFirst();
        var version = r.lower.portRevision();
        var removed = ConduitClipboard.paste(r.lower, clear, KEY.arm(), arm -> true, registries, true);
        h.assertTrue(removed.changed() > 0 && r.lower.routes(KEY.domain(), KEY.arm()).stream().noneMatch(p -> p.extract),
                "blank face did not remove both colors");
        r.check(1, 0, 0, 2);
        var restored = ConduitClipboard.paste(r.lower, original, KEY.arm(), arm -> true, registries, true);
        h.assertTrue(restored.changed() > 0 && r.lower.portRevision() > version
                        && original.equals(ConduitClipboard.copy(r.lower, scope, KEY.arm(), KEY.domain(), registries)),
                "clipboard did not restore the original settings");
        r.check(1, 0, 0, 2);
        h.runAfterDelay(1, () -> {
            r.tick(STALE, 1, 1, 1);
            r.check(1, 0, 0, 2);
            r.start(r.open(false), 1L, RECOVER, false);
            h.runAfterDelay(1, () -> {
                r.tick(CHANGED, 1, 0, 0);
                r.check(0, 0, 0, 3);
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void incompleteCoverageNeedsConsentAndDoesNotKeepRevokedAccess(GameTestHelper h) {
        var r = new Rig(h);
        var d = r.desk;
        d.untracked = r.upper.getBlockPos().relative(KEY.arm());
        long index = r.open(true);
        var refused = r.batch.preview(d.player, d.menu, index, 0b11L, INSTALL, false);
        h.assertTrue(refused.token() == 0 && refused.verdict() != READY, "incomplete coverage went unacknowledged");
        r.start(index, 0b11L, INSTALL, true);
        r.tick(READY, 1, 1, 0);
        r.check(1, 0, 0, 2);
        d.player.getAbilities().mayBuild = false;
        h.runAfterDelay(1, () -> {
            r.tick(DENIED, 1, 0, 1);
            r.check(1, 0, 0, 2);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void recheckTheLastSignalBeforeChargingForTheFirstKey(GameTestHelper h) {
        var r = new Rig(h);
        var d = r.desk;
        var last = r.upper.port(KEY.domain(), KEY.arm());
        // The role can also change without an edit to the conduit. Keep the empty
        // Products face as the source through both checks, including the live exchange.
        var level = h.getLevel();
        var source = r.upper.getBlockPos().relative(KEY.arm());
        level.setBlockAndUpdate(source, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var table = ProjectTableEntity.at(level, source);
        TableExtractionTransportGameTests.configure(h, table, last.target, ProjectTableEntity.PortMode.PRODUCTS);
        var roles = r.open(false);
        var all = r.batch.preview(d.player, d.menu, roles, ALL, INSTALL, false);
        h.assertTrue(all.verdict() == READY, "empty output refused");
        TableExtractionTransportGameTests.configure(h, table, last.target, ProjectTableEntity.PortMode.INPUT);
        h.assertTrue(r.batch.begin(d.player, d.menu, all.token()) == UNAVAILABLE,
                "input-only last face allowed the first payment");
        r.check(0, 0, 0, 3);
        TableExtractionTransportGameTests.configure(h, table, last.target, ProjectTableEntity.PortMode.PRODUCTS);
        r.start(r.open(false), 4L, INSTALL, false);
        TableExtractionTransportGameTests.configure(h, table, last.target, ProjectTableEntity.PortMode.INPUT);
        r.tick(UNAVAILABLE, 0, 0, 1);
        r.check(0, 0, 0, 3);
        TableExtractionTransportGameTests.configure(h, table, last.target, ProjectTableEntity.PortMode.PRODUCTS);

        last.signalChannel = -1;
        last.control = ConduitPort.Control.WITHOUT_SIGNAL;
        r.upper.portsChanged();
        var index = r.open(false);
        var quote = r.batch.preview(d.player, d.menu, index, ALL, INSTALL, false);
        h.assertTrue(quote.verdict() == READY, "unpowered fixture unavailable");
        long revision = r.upper.portRevision();
        h.getLevel().setBlockAndUpdate(r.upper.getBlockPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(r.upper.portRevision() == revision && h.getLevel().hasNeighborSignal(r.upper.getBlockPos()),
                "expected only the redstone input to change");
        h.assertTrue(r.batch.begin(d.player, d.menu, quote.token()) == UNAVAILABLE,
                "stale permission to buy the last key allowed the first payment");
        h.assertTrue(r.batch.preview(d.player, d.menu, index, ALL, INSTALL, false).verdict() == UNAVAILABLE,
                "preview ignored the live signal");
        r.check(0, 0, 0, 3);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 240)
    public static void refuseAnOrderThatWouldExpireBeforeTheFinalTick(GameTestHelper h) {
        var r = new Rig(h);
        var d = r.desk;
        h.runAfterDelay(3, () -> {
            long index = r.open(false);
            var quote = r.batch.preview(d.player, d.menu, index, ALL, INSTALL, false);
            h.assertTrue(quote.verdict() == READY, "missing three-part quote");
            h.runAfterDelay(199, () -> {
                h.assertTrue(r.batch.begin(d.player, d.menu, quote.token()) == STALE,
                        "confirmation accepted with only one tick left");
                r.batch.tick(d.player, d.menu);
                r.check(0, 0, 0, 3);
                h.succeed();
            });
        });
    }
}
