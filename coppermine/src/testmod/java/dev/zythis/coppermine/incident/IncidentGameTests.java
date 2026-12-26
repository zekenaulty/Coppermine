package dev.zythis.coppermine.incident;

import com.google.gson.Gson;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The private integrated client and physical crank path are exercised separately by McBotty. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IncidentGameTests {
    private static IncidentLog.State state(int quartz) {
        String item = "minecraft:quartz";
        return new IncidentLog.State(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(item, quartz),
                List.of(new IncidentLog.Slot(9, item, quartz)), 0, false, "", "NONE");
    }

    @GameTest(template = "test_room")
    public static void incidentHistoryAndRepeatedBookmarksStayBounded(GameTestHelper h) {
        var log = new IncidentLog();
        var before = state(6);
        log.observe(0, before);
        for (int i = 1; i <= IncidentLog.LIMIT + 10; i++) log.observe(i, state(6 + i % 2));
        String first = log.mark(600, 20);
        h.assertTrue(log.mark(698, 118).equals(first) && !log.due(699) && log.due(700),
                "repeat bookmark replaced the ID or extended the deadline");
        var kept = log.finish(700, before);
        h.assertTrue(kept.events().size() == IncidentLog.LIMIT && kept.gaps().contains("event_limit")
                && kept.events().stream().filter(e -> e.kind().equals("bookmark")).count() == 2,
                "unbounded history or missing markers");
        var old = new IncidentLog();
        old.observe(10, before);
        old.mark(11 + IncidentLog.HISTORY, 999);
        var shortRun = old.finish(12 + IncidentLog.HISTORY, before);
        h.assertTrue(shortRun.gaps().containsAll(List.of("history_expired", "short_aftermath"))
                && shortRun.events().stream().noneMatch(e -> e.tick() == 10), "retained stale evidence or hid a short tail");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void incidentReceiptsPreserveOutcomeAndReportTiming(GameTestHelper h) {
        var log = new IncidentLog();
        var before = state(6);
        var after = state(7);
        log.observe(1, before);
        log.observe(2, before);
        log.add(3, "apply", "world", "press", "pre", "pending", IncidentLog.Evidence.snapshot(before));
        log.add(3, "apply", "world", "press", "result", "committed", IncidentLog.Evidence.snapshot(after));
        log.mark(4, 42);
        for (int n = 100; n > 0; n--) log.timed(n);
        var capture = log.finish(104, after);
        var events = capture.events();
        h.assertTrue(events.size() == 5 && events.get(1).action_id().equals(events.get(2).action_id())
                        && events.get(1).evidence().state().slots().getFirst().count() == 6
                        && events.get(2).evidence().state().slots().getFirst().count() == 7
                        && events.get(2).outcome().equals("committed") && events.get(3).evidence().client_tick() == 42,
                "lost pre-action count, result, correlation or independent client clock");
        var build = new IncidentArchive.Build("expert", "fixture", "fixture", "fixture", "fixture", true,
                "east", Path.of("private-player-path"));
        var report = IncidentArchive.manifest(capture, build);
        h.assertTrue(!report.get("partial").getAsBoolean() && !report.toString().contains("private-player-path")
                && report.get("sample_p50_ns").getAsInt() == 50 && report.get("sample_p99_ns").getAsInt() == 99
                && report.get("sample_max_ns").getAsInt() == 100, "invalid sample or private path exported");
        var missing = new IncidentLog();
        missing.add(1, "apply", "world", "press", "result", "refused", IncidentLog.Evidence.snapshot(before));
        missing.mark(2, 3);
        var refusal = missing.finish(102, before);
        h.assertTrue(refusal.gaps().contains("missing_pre_action")
                && refusal.events().getFirst().outcome().equals("refused"), "missing receipt counted as success");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void incidentWatchRejectsOtherServersAndPrivateItemContent(GameTestHelper h) {
        var reply = new AtomicReference<String>();
        BasinWatch.toggle(h.getLevel().getServer(), BlockPos.ZERO, Path.of("unused"), reply::set);
        h.assertTrue("private".equals(reply.get()), "recorder accepted a GameTest server");
        var named = new ItemStack(Items.QUARTZ, 6);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("player-private"));
        String projected = BasinWatch.item(named);
        h.assertTrue(projected.equals("minecraft:quartz") && BasinWatch.item(new ItemStack(Items.WRITTEN_BOOK)).isEmpty()
                && !new Gson().toJson(new IncidentLog.Slot(9, projected, named.getCount())).contains("player-private"),
                "recorded unrelated inventory or private item components");
        h.succeed();
    }
}
