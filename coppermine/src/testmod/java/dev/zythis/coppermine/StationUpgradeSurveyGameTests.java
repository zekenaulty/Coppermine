package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitHardware.Key;
import dev.zythis.coppermine.ConduitHardwareEdit.Reading;
import dev.zythis.coppermine.StationExplorerEditGameTests.LongRun;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.StationUpgradeSurvey.scan;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationUpgradeSurveyGameTests {
    private static final String BATCH = "station_upgrade_survey";
    private static final Predicate<BlockPos> ALL = pos -> true;

    private static final class Branch {
        final LongRun run;
        final ServerPlayer player;
        final ProjectTableMenu menu;
        final BlockPos offset;
        final Key key;

        Branch(GameTestHelper h, int hops) {
            run = new LongRun(h, hops);
            run.item.control = ConduitPort.Control.ALWAYS;
            run.pivot.portsChanged();
            offset = run.pivot.getBlockPos().subtract(run.bench.at);
            key = new Key(run.arm, ConduitDomain.ITEM, run.item.extractChannel);
            player = ConduitWorldGameTests.actor(h, run.bench.at.north());
            menu = run.bench.open(player);
            h.assertTrue(menu.clickMenuButton(player, ProjectTableMenu.SIDES) && menu.canExplore(player),
                    "registered player could not enter Item sides");
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void surveyReachesAConduitBeyondTheFirstScene(GameTestHelper h) {
        var b = new Branch(h, 40);
        var first = b.run.read(0, -1).scene();
        h.assertTrue(first.exits() != 0 && first.at(b.offset) == null, "fixture fits on the first page");
        var survey = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(survey.complete() && !survey.hidden() && !survey.unloaded() && !survey.limited()
                && survey.valid(b.player, b.menu, ALL) && survey.pipes() == 39 && survey.rows().size() == 1,
                "lost the remote connection or counted a machine as a conduit");
        var row = survey.rows().getFirst();
        h.assertTrue(row.ordinary() && row.offset().equals(b.offset)
                && row.reading().equals(new Reading(b.key, 0, true, true)), "wrong remote physical key");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void surveyRejectsIdenticalReplacementAndReopenedPath(GameTestHelper h) {
        var b = new Branch(h, 32);
        var original = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(original.valid(b.player, b.menu, ALL) && original.rows().size() == 1, "missing original key");
        var level = h.getLevel();
        var source = b.run.barrel;
        level.setBlockEntity(new BarrelBlockEntity(source, level.getBlockState(source)));
        h.assertTrue(!original.valid(b.player, b.menu, ALL), "survey followed a replacement inventory");
        var fresh = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(fresh.valid(b.player, b.menu, ALL) && fresh.rows().size() == 1, "new inventory omitted");
        b.run.root.setSideClosed(Direction.DOWN, true);
        b.run.root.setSideClosed(Direction.DOWN, false);
        h.assertTrue(!fresh.valid(b.player, b.menu, ALL), "identical-looking reopened prefix retained authority");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void surveyDeduplicatesClippedRulesButKeepsDormantTransports(GameTestHelper h) {
        var b = new Branch(h, 8);
        var node = b.run.pivot;
        var arm = b.run.arm;
        // The last rule uses a second item color. It cannot fit on the 24-rule card.
        for (var side : List.of(Direction.UP, Direction.DOWN)) for (int i = 0; i < 16; i++) {
            var port = node.rule(ConduitDomain.ITEM, arm, side, i);
            port.extract = true;
            port.control = ConduitPort.Control.ALWAYS;
            port.extractChannel = side == Direction.DOWN && i == 15 ? 2 : b.key.color();
        }
        node.portsChanged();
        var fluid = new Key(arm, ConduitDomain.FLUID, b.key.color());
        var power = new Key(arm, ConduitDomain.ENERGY, -1);
        node.hardwareChanged(node.hardware().with(b.key, 1).with(fluid, 2).with(power, 1));
        var card = b.run.read(0, -1).scene().at(b.offset);
        h.assertTrue(card != null && card.clipped() && card.rules().stream().noneMatch(r -> r.extract() == 2),
                "second color was not clipped");
        var before = node.saveWithFullMetadata(h.getLevel().registryAccess());
        int rules = node.routes(ConduitDomain.ITEM, arm).size();
        var survey = scan(b.player, b.menu, Direction.UP, ALL);
        var readings = survey.rows().stream().map(r -> r.reading()).collect(Collectors.toSet());
        h.assertTrue(survey.complete() && survey.rows().size() == 4 && readings.equals(Set.of(
                new Reading(b.key, 1, true, true), new Reading(new Key(arm, ConduitDomain.ITEM, 2), 0, true, true),
                new Reading(fluid, 2, false, false), new Reading(power, 1, false, false))),
                "rule duplicates, channel alias or missing dormant stages " + readings);
        h.assertTrue(node.routes(ConduitDomain.ITEM, arm).size() == rules
                && node.routes(ConduitDomain.FLUID, arm).size() == 1 && node.routes(ConduitDomain.ENERGY, arm).size() == 1
                && before.equals(node.saveWithFullMetadata(h.getLevel().registryAccess())), "survey mutated the ports");
        var crowded = node.hardware();
        for (var side : List.of(Direction.UP, Direction.DOWN, Direction.EAST))
            for (var domain : List.of(ConduitDomain.ITEM, ConduitDomain.FLUID))
                for (int color = 0; color < 16; color++) crowded = crowded.with(new Key(side, domain, color), 1);
        node.hardwareChanged(crowded);
        var capped = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(!capped.complete() && capped.limited() && capped.rows().size() == StationUpgradeSurvey.MAX_KEYS,
                "an oversized installation list was marked complete");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void surveyHidesUntrackedPaidKeysAndRechecksStationAccess(GameTestHelper h) {
        var b = new Branch(h, 32);
        b.run.pivot.hardwareChanged(b.run.pivot.hardware().with(b.key, 1));
        var full = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(full.complete() && full.rows().size() == 1 && full.valid(b.player, b.menu, ALL),
                "paid key missing before loss of tracking");
        Predicate<BlockPos> hidden = p -> !p.equals(b.run.barrel);
        var partial = scan(b.player, b.menu, Direction.UP, hidden);
        h.assertTrue(!full.valid(b.player, b.menu, hidden) && partial.hidden() && !partial.complete()
                && !partial.unloaded() && partial.rows().isEmpty(), "disclosed an untracked contact");
        b.player.getAbilities().mayBuild = false;
        h.assertTrue(!full.valid(b.player, b.menu, ALL), "lost edit permission retained station authority");
        b.player.getAbilities().mayBuild = true;
        b.player.containerMenu = b.player.inventoryMenu;
        h.assertTrue(!full.valid(b.player, b.menu, ALL), "closed menu retained the survey");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void surveyCountsTheMachineAsTheFinalHopEvenOnAFoldedRun(GameTestHelper h) {
        var b = new Branch(h, 65);
        b.run.pivot.hardwareChanged(b.run.pivot.hardware().with(b.key, 1));
        var survey = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(survey.limited() && !survey.complete() && !survey.unloaded() && !survey.hidden()
                && survey.rows().isEmpty(), "survey reached the 65th contact or hid its coverage limit");
        h.assertTrue(b.run.pivot.hardware().count(b.key) == 1, "limited scan changed the remote installation");
        // Hide the only outward edge. An old paid key on the return edge still cannot
        // be reached as a contact at this depth, so its omission must remain visible.
        b.run.pivot.setSideClosed(b.run.arm, true);
        var back = new Key(Direction.NORTH, ConduitDomain.ITEM, 11);
        b.run.pivot.hardwareChanged(b.run.pivot.hardware().with(b.key, 0).with(back, 1));
        var inward = scan(b.player, b.menu, Direction.UP, ALL);
        h.assertTrue(inward.pipes() == 64 && inward.limited() && !inward.complete() && inward.rows().isEmpty(),
                "a paid return edge was silently omitted at the depth boundary");
        h.succeed();
    }
}
