package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitStageGameTests {
    private static final String BATCH = "conduit_stage";
    private static final int ARM = EAST.ordinal();
    private static final ConduitHardware.Key KEY = new ConduitHardware.Key(EAST, ConduitDomain.ITEM, 3);

    private static final class Rig {
        final GameTestHelper h;
        final ServerPlayer actor;
        final CopperlineConduitEntity node;
        final ConduitMenu menu;
        final ConduitStageSession panel;

        Rig(GameTestHelper h) {
            this.h = h;
            var pos = h.absolutePos(new BlockPos(3, 2, 3));
            var level = h.getLevel();
            level.setBlockAndUpdate(pos.east(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
            node = (CopperlineConduitEntity) level.getBlockEntity(pos);
            actor = ConduitWorldGameTests.actor(h, pos.south(2));
            actor.getInventory().setItem(2, ConduitHardware.stage().copyWithCount(2));
            var port = node.port(ConduitDomain.ITEM, EAST);
            port.extractChannel = 3;
            port.extract = true;
            port.control = ConduitPort.Control.ALWAYS;
            node.portsChanged();
            ConduitMenu.open(actor, node, EAST);
            menu = (ConduitMenu) actor.containerMenu;
            panel = menu.stages;
        }

        void button(int id) { h.assertTrue(menu.clickMenuButton(actor, id), "refused menu command " + id); }

        UUID quote() {
            var selection = panel.select(actor, ARM, 0, 3);
            h.assertTrue(selection != null && selection.reading().usable(), "missing item source");
            var offer = panel.preview(actor, ARM, 0, 3, INSTALL);
            h.assertTrue(offer.verdict() == READY && offer.token() != null, "failed preview " + offer.verdict());
            return offer.token();
        }

        void counts(int bag, int fitted) {
            h.assertTrue(actor.getInventory().countItem(WaterMillContent.gearStage()) == bag
                    && node.hardware().count(KEY) == fitted, "wrong stage count");
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageRejectsMismatchedSelectionAndMalformedChannels(GameTestHelper h) {
        var r = new Rig(h);
        var p = r.panel;
        var old = r.quote();
        h.assertTrue(p.select(r.actor, WEST.ordinal(), 0, 3) == null && p.confirm(r.actor, old) == STALE
                && p.select(r.actor, ARM, 0, 16) == null && p.select(r.actor, ARM, 0, -1) == null
                && p.select(r.actor, ARM, 1, 3) == null, "accepted invalid identity");
        r.button(11);
        h.assertTrue(p.select(r.actor, ARM, 1, 15) != null && p.select(r.actor, ARM, 1, 31) == null, "fluid alias");
        r.button(12);
        h.assertTrue(p.select(r.actor, ARM, 2, -1) != null && p.select(r.actor, ARM, 2, 0) == null, "colored FE");
        r.button(13);
        h.assertTrue(p.select(r.actor, ARM, 3, 0) == null, "signal hardware");
        r.counts(2, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageNavigationAwayAndBackDiscardsTheQuote(GameTestHelper h) {
        var r = new Rig(h);
        for (int[] pair : new int[][]{{WEST.ordinal(), ARM}, {11, 10}, {ConduitMenu.CONFIGURE, ConduitMenu.CONFIGURE}}) {
            var id = r.quote();
            r.button(pair[0]);
            r.button(pair[1]);
            h.assertTrue(r.panel.confirm(r.actor, id) == STALE, "navigation revived a quote");
        }
        var old = r.quote();
        r.panel.select(r.actor, ARM, 0, 8);
        r.panel.select(r.actor, ARM, 0, 3);
        h.assertTrue(r.panel.confirm(r.actor, old) == STALE, "color change revived a quote");
        r.counts(2, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageConsumesTokenOnSuccessAndOnMismatch(GameTestHelper h) {
        var r = new Rig(h);
        var first = r.quote();
        var second = r.quote();
        h.assertTrue(!first.equals(second) && r.panel.confirm(r.actor, first) == STALE
                && r.panel.confirm(r.actor, second) == STALE, "replaced or mismatched quote applied");
        r.counts(2, 0);
        var fresh = r.quote();
        h.assertTrue(r.panel.confirm(r.actor, fresh) == CHANGED && r.panel.confirm(r.actor, fresh) == STALE,
                "commit did not apply exactly once");
        r.counts(1, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageListsDormantColorsWithoutMakingRoutes(GameTestHelper h) {
        var r = new Rig(h);
        h.assertTrue(r.panel.confirm(r.actor, r.quote()) == CHANGED, "fixture installation");
        var port = r.node.port(ConduitDomain.ITEM, EAST);
        port.extractChannel = 9;
        r.node.portsChanged();
        h.getLevel().setBlockAndUpdate(r.node.getBlockPos().east(), Blocks.AIR.defaultBlockState());
        var count = r.node.routes(ConduitDomain.ITEM, EAST).size();
        long revision = r.node.portRevision();
        for (int i = 0; i < 16; i++) {
            var state = r.panel.select(r.actor, ARM, 0, i);
            h.assertTrue(state != null && state.fittedMask() == 8 && state.reading().installed() == (i == 3 ? 1 : 0)
                    && !state.reading().usable() && state.reading().configured() == (i == 9), "bad dormant selection " + i);
        }
        h.assertTrue(count == r.node.routes(ConduitDomain.ITEM, EAST).size() && revision == r.node.portRevision(), "inspection edited routes");
        r.panel.select(r.actor, ARM, 0, 3);
        var back = r.panel.preview(r.actor, ARM, 0, 3, RECOVER);
        h.assertTrue(back.verdict() == READY && r.panel.confirm(r.actor, back.token()) == CHANGED, "dormant return");
        r.counts(2, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageRejectsOldSelectionAndReopenedMenus(GameTestHelper h) {
        var r = new Rig(h);
        var p = r.panel;
        p.select(r.actor, ARM, 0, 3);
        r.node.portsChanged();
        h.assertTrue(p.preview(r.actor, ARM, 0, 3, INSTALL).verdict() == STALE, "preview after changed route");
        var id = r.quote();
        ConduitMenu.open(r.actor, r.node, EAST);
        h.assertTrue(p.confirm(r.actor, id) == STALE
                && ((ConduitMenu)r.actor.containerMenu).stages.confirm(r.actor, id) == STALE, "menu replacement");
        r.counts(2, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageReadsAnIdleSignalWithoutRefreshingOrEmitting(GameTestHelper h) {
        var r = new Rig(h);
        var level = h.getLevel();
        var at = r.node.getBlockPos();
        var extraction = r.node.port(ConduitDomain.ITEM, EAST);
        extraction.control = ConduitPort.Control.WITHOUT_SIGNAL;
        extraction.signalChannel = 6;
        r.node.portsChanged();
        long stamp = ConduitRedstone.refreshedAt(level, at);
        var idle = r.panel.select(r.actor, ARM, 0, 3).reading();
        h.assertTrue(idle.usable() && !idle.signalUnknown() && stamp != level.getGameTime()
                && r.panel.preview(r.actor, ARM, 0, 3, INSTALL).verdict() == READY
                && ConduitRedstone.refreshedAt(level, at) == stamp, "idle control demanded a network refresh");
        var output = r.node.port(ConduitDomain.REDSTONE, WEST);
        output.insert = true;
        output.insertChannel = 6;
        output.invert = true;
        r.node.portsChanged();
        long before = ConduitRedstone.refreshedAt(level, at);
        var unknown = r.panel.select(r.actor, ARM, 0, 3).reading();
        h.assertTrue(!unknown.usable() && unknown.signalUnknown() && r.node.emit(WEST) == 0
                && r.panel.preview(r.actor, ARM, 0, 3, INSTALL).verdict() == UNAVAILABLE
                && ConduitRedstone.refreshedAt(level, at) == before, "cold inspection emitted or guessed zero");
        ConduitRedstone.refresh(level, at);
        var current = r.panel.select(r.actor, ARM, 0, 3).reading();
        h.assertTrue(current.usable() && !current.signalUnknown() && r.node.emit(WEST) == 15,
                "positive control did not refresh");
        r.counts(2, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void localStageRejectsAnotherViewerAndAChangedKey(GameTestHelper h) {
        var r = new Rig(h);
        var second = ConduitWorldGameTests.actor(h, r.node.getBlockPos().north(2));
        ConduitMenu.open(second, r.node, EAST);
        var token = r.quote();
        h.assertTrue(r.panel.confirm(second, token) == STALE && r.panel.confirm(r.actor, token) == STALE, "other actor");
        r.panel.select(r.actor, ARM, 0, 3);
        h.assertTrue(r.panel.preview(r.actor, ARM, 0, 4, INSTALL).verdict() == STALE, "substituted color");
        r.counts(2, 0);
        h.succeed();
    }
}
