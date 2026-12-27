package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitHardware.Key;
import dev.zythis.coppermine.ConduitHardwareEdit.Action;
import dev.zythis.coppermine.ConduitHardwareEdit.Verdict;
import dev.zythis.coppermine.StationExplorer.Request;
import dev.zythis.coppermine.StationExplorer.Snapshot;
import dev.zythis.coppermine.StationNavigationState.Destination;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationUpgradeGameTests {
    private static final String BATCH = "station_upgrades";
    static final Key KEY = new Key(Direction.NORTH, ConduitDomain.ITEM, 3);

    static final class Desk {
        final GameTestHelper h;
        final ServerPlayer player;
        final ProjectTableMenu menu;
        final StationUpgradeBatch upgrades;
        final Direction branch;
        BlockPos untracked;
        int serial;

        Desk(GameTestHelper h, BlockPos at, Direction branch) {
            this.h = h;
            this.branch = branch;
            player = ConduitWorldGameTests.actor(h, at.north());
            player.getInventory().setItem(2, ConduitHardware.stage());
            // Both players can legitimately have the same menu ID at different stations.
            menu = new ProjectTableMenu(1, player.getInventory(), ProjectTableEntity.at(h.getLevel(), at));
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, ProjectTableMenu.SIDES), "could not enter Item sides");
            upgrades = menu.explorer.edits.upgrades;
        }

        int balance() { return player.getInventory().countItem(WaterMillContent.gearStage()); }
        boolean tracked(BlockPos at) { return !at.equals(untracked); }

        Snapshot read(long cursor, int via) {
            var request = new Request(menu.containerId, ++serial, menu.front(), branch, cursor, via);
            return menu.explorer.edits.open(player, menu, request, this::tracked);
        }

        StationUpgradeBatch.Index open(Snapshot page) {
            return upgrades.open(player, menu, page.cursor(), this::tracked);
        }

        // Identical keys on different pipes buy distinct hardware. Repeated rules on one pipe do not.
        long mask(StationUpgradeBatch.Index index, BlockPos at, Key key) {
            h.assertTrue(index.token() != 0 && index.survey() != null, "missing station survey");
            var rows = index.survey().rows();
            var offset = at.subtract(menu.pos());
            long mask = 0;
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (row.offset().equals(offset) && row.reading().key().equals(key)) mask |= 1L << i;
            }
            h.assertTrue(Long.bitCount(mask) == 1, "missing or duplicated key " + key + " at " + offset + " " + rows);
            return mask;
        }

        long ready(Action action) { return ready(read(0, -1), menu.pos().relative(branch), KEY, action, false); }

        long ready(Snapshot page, BlockPos at, Key key, Action action, boolean dormant) {
            var node = page.scene().at(at.subtract(menu.pos()));
            h.assertTrue(page.cursor() != 0 && node != null && node.linked(key.arm()), "missing physical connection");
            var index = open(page);
            long mask = mask(index, at, key);
            var entry = index.survey().rows().get(Long.numberOfTrailingZeros(mask)).reading();
            h.assertTrue(entry.installed() == (action == INSTALL ? 0 : 1)
                    && entry.configured() == !dormant && entry.usable() == !dormant, "wrong hardware reading " + entry);
            var quote = upgrades.preview(player, menu, index.token(), mask, action, false);
            h.assertTrue(quote.token() != 0 && quote.verdict() == READY && quote.mask() == mask
                    && quote.amount() == 1 && quote.action() == action, "could not preview " + action + " " + quote);
            return quote.token();
        }

        Verdict commit(long token) {
            var batch = upgrades;
            var before = StationUpgradeStock.read(player);
            var result = batch.begin(player, menu, token);
            h.assertTrue(StationUpgradeStock.read(player).equals(before), "confirmation alone changed stock");
            if (result != READY) return result;
            var step = batch.tick(player, menu);
            h.assertTrue(!batch.running() && step.remaining() == 0 && step.completed() + step.skipped() == 1
                    && step.completed() == (step.verdict() == CHANGED ? 1 : 0), "wrong one-row receipt " + step);
            return step.verdict();
        }

        void reject(long token, String failure) {
            var result = commit(token);
            h.assertTrue(result != CHANGED && result != READY && commit(token) == STALE, failure + " " + result);
        }
    }

    /** One physical source between a Project Table and the embedded table of a placed Advanced Refinery. */
    static final class Line {
        final GameTestHelper h;
        final Desk west;
        final CopperlineConduitEntity pipe;
        final ConduitPort pull, duplicate;

        Line(GameTestHelper h) {
            this.h = h;
            var level = h.getLevel();
            var at = h.absolutePos(new BlockPos(3, 3, 3));
            level.setBlockAndUpdate(at.west(), ProjectTableContent.BLOCK.get().defaultBlockState());
            level.setBlockAndUpdate(at.east(), AdvancedWorksContent.REFINERY.get().defaultBlockState());
            level.setBlockAndUpdate(at.north(), Blocks.BARREL.defaultBlockState());
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(at, block.defaultBlockState());
            pipe = (CopperlineConduitEntity)level.getBlockEntity(at);
            pipe.port(ConduitDomain.ITEM, Direction.WEST).insert = true;
            pipe.port(ConduitDomain.ITEM, Direction.EAST).insert = true;
            pull = pipe.port(KEY.domain(), KEY.arm());
            duplicate = pipe.rule(KEY.domain(), KEY.arm(), pull.target, 2);
            pull.extract = duplicate.extract = true;
            pull.extractChannel = duplicate.extractChannel = KEY.color();
            pull.control = duplicate.control = ConduitPort.Control.ALWAYS;
            pipe.portsChanged();
            level.setBlockAndUpdate(at, block.computeArms(level, at, pipe.getBlockState()));
            west = new Desk(h, at.west(), Direction.EAST);
        }

        Desk east() { return new Desk(h, pipe.getBlockPos().east(), Direction.WEST); }

        void check(int installed, int balance) {
            h.assertTrue(pipe.hardware().count(KEY) == installed && pipe.hardware().installed().size() == installed
                    && west.balance() == balance, "wrong physical key or inventory balance");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pipe.getBlockPos()).inflate(2))
                    .stream().noneMatch(e -> e.getItem().is(WaterMillContent.gearStage())), "gear stage spilled");
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void twoStationsRaceToInstallAndRecoverOneSharedStage(GameTestHelper h) {
        var line = new Line(h);
        var west = line.west;
        var east = line.east();
        long first = west.ready(INSTALL);
        h.assertTrue(east.commit(first) == STALE, "station accepted a foreign quote");
        h.assertTrue(west.upgrades.preview(west.player, west.menu, 0, 1L, INSTALL, false).verdict() == STALE,
                "accepted a foreign preview");
        long second = east.ready(INSTALL);
        line.check(0, 1);
        h.assertTrue(east.balance() == 1 && west.commit(first) == CHANGED && west.commit(first) == STALE,
                "preview debited a part or install replayed");
        east.reject(second, "second station charged for the same revision");
        line.check(1, 0);
        h.assertTrue(east.balance() == 1, "losing buyer charged");
        h.runAfterDelay(1, () -> {
            long owner = west.ready(RECOVER);
            long peer = east.ready(RECOVER);
            h.assertTrue(east.commit(peer) == CHANGED && east.commit(peer) == STALE, "recovery failed or replayed");
            west.reject(owner, "second refund");
            line.check(0, 0);
            h.assertTrue(east.balance() == 2 && line.pull.extract && line.duplicate.extract, "lost refund or changed rules");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void dormantPaidColorWaitsForInventoryRoomThenRefundsOnce(GameTestHelper h) {
        var line = new Line(h);
        var desk = line.west;
        h.assertTrue(desk.commit(desk.ready(INSTALL)) == CHANGED, "could not install");
        // The arm remains visible through a different color. Neither route uses the paid key now.
        line.pull.extractChannel = 12;
        line.duplicate.extract = false;
        line.pipe.portsChanged();
        var at = line.pipe.getBlockPos();
        long refund = desk.ready(desk.read(0, -1), at, KEY, RECOVER, true);
        var items = desk.player.getInventory().items;
        for (int i = 0; i < items.size(); i++) items.set(i, new ItemStack(Items.STONE, 64));
        h.assertTrue(desk.commit(refund) == NO_SPACE, "refund bypassed full inventory");
        line.check(1, 0);
        h.assertTrue(desk.player.getInventory().countItem(Items.STONE) == 64 * items.size(), "refund displaced stock");
        items.set(2, ItemStack.EMPTY);
        h.assertTrue(desk.commit(refund) == STALE, "failed refund replayed after space opened");
        h.runAfterDelay(1, () -> {
            long retry = desk.ready(desk.read(0, -1), at, KEY, RECOVER, true);
            h.assertTrue(desk.commit(retry) == CHANGED && ItemStack.matches(items.get(2), ConduitHardware.stage())
                    && line.pull.extractChannel == 12 && !line.duplicate.extract, "retry changed settings or lost payment");
            line.check(0, 1);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void disconnectedHardwareRequiresTrackedAccessAndCanOnlyBeRecovered(GameTestHelper h) {
        var line = new Line(h);
        var desk = line.west;
        h.assertTrue(desk.commit(desk.ready(INSTALL)) == CHANGED, "could not install");
        var at = line.pipe.getBlockPos();
        var face = at.relative(KEY.arm());
        h.getLevel().setBlockAndUpdate(face, Blocks.AIR.defaultBlockState());
        var page = desk.read(0, -1);
        var node = page.scene().at(at.subtract(desk.menu.pos()));
        h.assertTrue(node != null && !node.linked(KEY.arm()), "missing conduit or still connected");
        desk.untracked = face;
        var hidden = desk.open(page);
        h.assertTrue(hidden.token() != 0 && hidden.survey().hidden() && hidden.survey().rows().isEmpty(),
                "exposed a disconnected untracked position");
        var denied = desk.upgrades.preview(desk.player, desk.menu, hidden.token(), 1L, RECOVER, true);
        h.assertTrue(denied.verdict() == STALE && denied.token() == 0, "recovered from an untracked position");
        line.check(1, 0);
        desk.untracked = null;
        h.runAfterDelay(1, () -> {
            var index = desk.open(desk.read(0, -1));
            long mask = desk.mask(index, at, KEY);
            var entries = index.survey().rows();
            h.assertTrue(entries.size() == 1 && entries.getFirst().reading().installed() == 1
                    && !entries.getFirst().reading().usable(), "lost dormant hardware");
            var buy = desk.upgrades.preview(desk.player, desk.menu, index.token(), mask, INSTALL, false);
            h.assertTrue(buy.verdict() == UNAVAILABLE && buy.token() == 0, "disconnected purchase available");
            var recover = desk.upgrades.preview(desk.player, desk.menu, index.token(), mask, RECOVER, false);
            h.assertTrue(recover.verdict() == READY && recover.mask() == mask && desk.commit(recover.token()) == CHANGED
                    && desk.commit(recover.token()) == STALE, "lost or replayed refund");
            line.check(0, 1);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void paidKeyDoesNotOpenTheSixtyFifthHopOfAFoldedRoute(GameTestHelper h) {
        var run = new StationExplorerEditGameTests.LongRun(h, 65);
        var key = new Key(run.arm, ConduitDomain.ITEM, 11);
        run.pivot.hardwareChanged(run.pivot.hardware().with(key, 1));
        var desk = new Desk(h, run.bench.at, Direction.UP);
        var page = desk.read(0, -1);
        for (int i = 0; i < 2; i++)
            page = desk.read(page.cursor(), Integer.numberOfTrailingZeros(page.scene().exits()));
        var node = page.scene().at(run.pivot.getBlockPos().subtract(run.bench.at));
        h.assertTrue(node != null && node.boundary(run.arm) && page.scene().stop() == StationExplorer.Stop.DEPTH,
                "missing final conduit on folded route");
        var index = desk.open(page);
        h.assertTrue(index.token() != 0 && index.survey().limited() && !index.survey().complete()
                && index.survey().rows().isEmpty(), "survey crossed the depth bound");
        var denied = desk.upgrades.preview(desk.player, desk.menu, index.token(), 1L, RECOVER, true);
        h.assertTrue(denied.token() == 0 && denied.verdict() == STALE && desk.balance() == 1
                && run.pivot.hardware().count(key) == 1, "selection crossed the depth bound");
        h.succeed();
    }

    private static long remote(Desk desk, StationExplorerEditGameTests.LongRun run) {
        var first = desk.read(0, -1);
        desk.h.assertTrue(Integer.bitCount(first.scene().exits()) == 1, "expected one continuation");
        var page = desk.read(first.cursor(), Integer.numberOfTrailingZeros(first.scene().exits()));
        run.rule(page);
        return desk.ready(page, run.pivot.getBlockPos(), new Key(run.arm, ConduitDomain.ITEM, 11), INSTALL, false);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void replacementAndSplitOfHiddenPrefixRevokeRemotePurchase(GameTestHelper h) {
        var run = new StationExplorerEditGameTests.LongRun(h, 32);
        run.item.control = ConduitPort.Control.ALWAYS;
        run.pivot.portsChanged();
        var desk = new Desk(h, run.bench.at, Direction.UP);
        var level = h.getLevel();
        long quote = remote(desk, run);
        long revision = run.pivot.portRevision();
        var root = run.root.getBlockPos();
        var state = run.root.getBlockState();
        var saved = run.root.saveWithFullMetadata(level.registryAccess());
        // Replacing through air also recalculates the arms. Change only the hidden block entity.
        var replacement = new CopperlineConduitEntity(root, state);
        replacement.loadWithComponents(saved, level.registryAccess());
        level.setBlockEntity(replacement);
        h.assertTrue(level.getBlockEntity(root) == replacement && level.getBlockState(root) == state
                && replacement.getBlockState() == state, "hidden replacement failed");
        desk.reject(quote, "purchase crossed replacement of an identical hidden conduit");
        // An arm redraw can keep the conduit entity even without a settings edit.
        // Its block-state setter must still advance the revision pinned by the survey.
        long redraw = remote(desk, run);
        long rootRevision = replacement.portRevision();
        level.setBlock(root, state.setValue(CopperlineConduitBlock.DOWN, CopperlineConduitBlock.Link.NONE), 18);
        h.assertTrue(level.getBlockEntity(root) == replacement && replacement.portRevision() > rootRevision
                && !StationExplorer.open(replacement, Direction.DOWN), "arm redraw missed the revision change");
        desk.reject(redraw, "purchase crossed the redrawn station arm");
        level.setBlock(root, state, 18);
        long next = remote(desk, run);
        replacement.setSideClosed(Direction.DOWN, true);
        desk.reject(next, "purchase crossed a severed hidden path");
        h.assertTrue(desk.balance() == 1 && run.pivot.hardware().installed().isEmpty()
                && run.pivot.portRevision() == revision, "remote hardware or inventory changed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void stationRailAndExplorerRefreshRetirePendingPurchases(GameTestHelper h) {
        var line = new Line(h);
        var desk = line.west;
        long rail = desk.ready(INSTALL);
        h.assertTrue(desk.menu.clickMenuButton(desk.player, Destination.WORKBENCH.action()) && !desk.menu.showingSides()
                && desk.menu.clickMenuButton(desk.player, Destination.ROUTING.action()) && desk.menu.showingSides(),
                "station rail did not leave and return to routing");
        desk.reject(rail, "station rail retained a purchase");
        long refresh = desk.ready(INSTALL);
        desk.read(0, -1);
        desk.reject(refresh, "new page retained a purchase");
        long closed = desk.ready(INSTALL);
        desk.upgrades.close();
        desk.reject(closed, "closed panel retained a purchase");
        line.check(0, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void stationRechecksModificationAndTrackingBeforePayment(GameTestHelper h) {
        var line = new Line(h);
        var desk = line.west;
        long restricted = desk.ready(INSTALL);
        desk.player.getAbilities().mayBuild = false;
        desk.reject(restricted, "charged after edit permission was revoked");
        desk.player.getAbilities().mayBuild = true;
        long hidden = desk.ready(INSTALL);
        desk.untracked = line.pipe.getBlockPos().relative(KEY.arm());
        desk.reject(hidden, "charged for an untracked endpoint");
        line.check(0, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 240)
    public static void stationRejectsExpiredPagesAndExpiredHardwareQuotes(GameTestHelper h) {
        var line = new Line(h);
        var desk = line.west;
        var other = line.east();
        h.runAfterDelay(3, () -> {
            var page = desk.read(0, -1);
            int index = page.scene().nodes().indexOf(page.scene().at(BlockPos.ZERO.east()));
            h.assertTrue(index >= 0 && page.cursor() != 0, "missing initial page");
            long token = other.ready(INSTALL);
            long revision = line.pipe.portRevision();
            h.runAfterDelay(62, () -> {
                h.assertTrue(desk.open(page).token() == 0, "expired cursor opened a new survey");
            });
            h.runAfterDelay(201, () -> {
                h.assertTrue(other.menu.canExplore(other.player) && line.pipe.portRevision() == revision,
                        "fixture changed before quote expiry");
                other.reject(token, "expired hardware quote still committed");
                line.check(0, 1);
                h.assertTrue(other.balance() == 1, "expired purchase took a stage");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void splitAStarvedProductOnTheSameArmBeforeBuyingHardware(GameTestHelper h) {
        var line = new Line(h);
        var pipe = line.pipe;
        var level = h.getLevel();
        var at = pipe.getBlockPos();
        var track = AdvancedWorksGameTests.item("create:track");
        level.setBlockAndUpdate(at.south(), Blocks.BARREL.defaultBlockState());
        var source = (net.minecraft.world.level.block.entity.BarrelBlockEntity)level.getBlockEntity(at.north());
        var receiver = (net.minecraft.world.level.block.entity.BarrelBlockEntity)level.getBlockEntity(at.south());
        var sink = pipe.port(ConduitDomain.ITEM, Direction.SOUTH);
        sink.insert = true;
        sink.insertChannel = KEY.color();
        line.duplicate.extract = false;
        line.pull.speed = line.duplicate.speed = ConduitPort.speeds(ConduitDomain.ITEM) - 1;
        line.pull.roundRobin = line.duplicate.roundRobin = false;
        pipe.portsChanged();
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().computeArms(level, at, pipe.getBlockState()));
        for (int i = 0; i < 8; i++) source.setItem(i, new ItemStack(Items.IRON_INGOT, 64));
        for (int i = 8; i < 12; i++) source.setItem(i, new ItemStack(track, 64));
        var desk = line.west;
        var first = StationUpgradeSurvey.scan(desk.player, desk.menu, desk.branch, desk::tracked);
        h.assertTrue(first.complete() && first.rows().size() == 1, "missing shared source");
        for (int i = 0; i < 4; i++) line.pull.schedule.pull(level, pipe, KEY.arm(), i * 5);
        h.assertTrue(receiver.countItem(Items.IRON_INGOT) == 256 && receiver.countItem(track) == 0
                && source.countItem(Items.IRON_INGOT) == 256 && source.countItem(track) == 256,
                "expected four full pulls and no tracks");
        line.pull.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.duplicate.extract = true;
        line.duplicate.extractFilter.items[0] = new ItemStack(track);
        pipe.portsChanged();
        var split = StationUpgradeSurvey.scan(desk.player, desk.menu, desk.branch, desk::tracked);
        h.assertTrue(!first.valid(desk.player, desk.menu, desk::tracked) && split.complete()
                && split.rows().equals(first.rows()), "two rules changed the physical purchase");
        for (int i = 4; i < 8; i++) line.pull.schedule.pull(level, pipe, KEY.arm(), i * 5);
        h.assertTrue(receiver.countItem(Items.IRON_INGOT) == 384 && receiver.countItem(track) == 128
                && source.countItem(Items.IRON_INGOT) == 128 && source.countItem(track) == 128,
                "the second four pulls should move the same total with both products represented");
        line.check(0, 1);
        h.succeed();
    }
}
