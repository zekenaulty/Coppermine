package dev.zythis.coppermine;

import dev.zythis.coppermine.StationUpgradeGameTests.Desk;
import dev.zythis.coppermine.StationUpgradeGameTests.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static dev.zythis.coppermine.StationUpgradeGameTests.KEY;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationUpgradeSourceGameTests {
    private static final String BATCH = "station_upgrade_source";

    /** Only the near half touches the conduit. The partner is outside the Explorer scene. */
    private static final class Pair {
        final GameTestHelper h;
        final Line line;
        final Desk desk;
        final StationUpgradeBatch batch;
        final BlockPos near, far;

        Pair(GameTestHelper h) {
            this.h = h;
            line = new Line(h);
            desk = line.west;
            batch = desk.upgrades;
            near = line.pipe.getBlockPos().relative(KEY.arm());
            var left = Blocks.TRAPPED_CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                    .setValue(ChestBlock.TYPE, ChestType.LEFT);
            far = near.relative(ChestBlock.getConnectedDirection(left));
            h.getLevel().setBlock(near, left, 18);
            h.getLevel().setBlock(far, left.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
            var pin = ConduitHardwareEdit.source(desk.player, line.pipe, KEY);
            h.assertTrue(pin != null && near.equals(pin.near()) && far.equals(pin.other())
                    && ConduitHardwareEdit.inspect(desk.player, line.pipe, KEY, pin).usable(), "missing double chest");
        }

        StationUpgradeBatch.Index open() {
            var page = desk.read(0, -1);
            h.assertTrue(page.scene().at(near.subtract(desk.menu.pos())) != null
                    && page.scene().at(far.subtract(desk.menu.pos())) == null, "expected only the near half on the page");
            var index = batch.open(desk.player, desk.menu, page.cursor(), desk::tracked);
            h.assertTrue(index.token() != 0, "could not survey the branch");
            return index;
        }

        long quote() {
            var index = open();
            var rows = index.survey().rows();
            h.assertTrue(index.survey().complete() && rows.size() == 1 && rows.getFirst().reading().key().equals(KEY)
                    && rows.getFirst().reading().usable(), "tracked pair missing or double-counted");
            var offer = batch.preview(desk.player, desk.menu, index.token(), 1L, INSTALL, false);
            h.assertTrue(offer.token() != 0 && offer.verdict() == READY && offer.amount() == 1, "source quote " + offer);
            return offer.token();
        }

        void replacePartner() {
            var level = h.getLevel();
            var original = level.getBlockEntity(near);
            var partner = level.getBlockEntity(far);
            var state = level.getBlockState(far);
            long revision = line.pipe.portRevision();
            level.removeBlockEntity(far);
            level.setBlockEntity(new TrappedChestBlockEntity(far, state));
            h.assertTrue(level.getBlockEntity(near) == original && level.getBlockEntity(far) != partner
                    && level.getBlockState(far) == state && line.pipe.portRevision() == revision
                    && ConduitHardwareEdit.inspect(desk.player, line.pipe, KEY).usable(),
                    "replacement changed the visible arm or disabled the new pair");
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void trackedDoubleChestSupportsOnePhysicalInstallation(GameTestHelper h) {
        var pair = new Pair(h);
        var d = pair.desk;
        long quote = pair.quote();
        h.assertTrue(pair.batch.begin(d.player, d.menu, quote) == READY, "authorized pair refused");
        pair.line.check(0, 1);
        var progress = pair.batch.tick(d.player, d.menu);
        h.assertTrue(progress.verdict() == CHANGED && progress.completed() == 1 && progress.remaining() == 0
                && progress.skipped() == 0, "installation failed " + progress);
        pair.line.check(1, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void hiddenChestPartnerPreventsPurchaseButAllowsNearArmRecovery(GameTestHelper h) {
        var pair = new Pair(h);
        var d = pair.desk;
        pair.line.pipe.hardwareChanged(pair.line.pipe.hardware().with(KEY, 1));
        d.untracked = pair.far;
        var index = pair.open();
        var survey = index.survey();
        var rows = survey.rows();
        h.assertTrue(survey.hidden() && !survey.complete() && rows.size() == 1
                && rows.getFirst().reading().key().equals(KEY) && rows.getFirst().reading().installed() == 1
                && !rows.getFirst().reading().usable(), "hidden partner exposed a source or hid a paid arm");
        var buy = pair.batch.preview(d.player, d.menu, index.token(), 1L, INSTALL, true);
        h.assertTrue(buy.token() == 0 && buy.verdict() != READY, "partial coverage consent exposed the hidden source");
        pair.line.check(1, 1);
        var refund = pair.batch.preview(d.player, d.menu, index.token(), 1L, RECOVER, true);
        h.assertTrue(refund.verdict() == READY && pair.batch.begin(d.player, d.menu, refund.token()) == READY
                && pair.batch.tick(d.player, d.menu).verdict() == CHANGED, "hidden partner stranded a near-arm return");
        pair.line.check(0, 2);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void replacingOnlyThePartnerInvalidatesAQuotedOrStartedOrder(GameTestHelper h) {
        var pair = new Pair(h);
        var d = pair.desk;
        long quote = pair.quote();
        pair.replacePartner();
        h.assertTrue(pair.batch.begin(d.player, d.menu, quote) != READY && !pair.batch.running()
                && pair.batch.begin(d.player, d.menu, quote) == STALE, "old quote followed the replacement");
        pair.line.check(0, 1);
        long fresh = pair.quote();
        h.assertTrue(pair.batch.begin(d.player, d.menu, fresh) == READY, "fresh survey rejected the new pair");
        pair.replacePartner(); // The per-row offer has not been created yet.
        var progress = pair.batch.tick(d.player, d.menu);
        h.assertTrue(progress.completed() == 0 && progress.skipped() == 1 && progress.remaining() == 0
                && !pair.batch.running(), "started order followed the new partner " + progress);
        pair.line.check(0, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void singleArmChoiceCannotOfferAgainstAReplacementPartner(GameTestHelper h) {
        var pair = new Pair(h);
        var d = pair.desk;
        var index = pair.open();
        long mask = d.mask(index, pair.line.pipe.getBlockPos(), KEY);
        h.assertTrue(index.survey().rows().size() == 1 && index.survey().rows().getFirst().reading().usable(),
                "missing selected arm");
        pair.replacePartner();
        var stale = pair.batch.preview(d.player, d.menu, index.token(), mask, INSTALL, false);
        h.assertTrue(stale.token() == 0 && stale.verdict() != READY, "delayed preview repinned a different source");
        pair.line.check(0, 1);
        long fresh = d.ready(INSTALL);
        d.untracked = pair.far;
        d.reject(fresh, "paid after losing partner tracking");
        pair.line.check(0, 1);
        d.untracked = null;
        long confirmed = pair.quote();
        h.assertTrue(pair.batch.begin(d.player, d.menu, confirmed) == READY, "fresh pair was refused");
        d.untracked = pair.far;
        var stopped = pair.batch.tick(d.player, d.menu);
        h.assertTrue(stopped.completed() == 0 && stopped.skipped() == 1 && stopped.remaining() == 0
                && !pair.batch.running() && d.commit(confirmed) == STALE, "lost partner after confirmation " + stopped);
        pair.line.check(0, 1);
        h.succeed();
    }
}
