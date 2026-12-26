package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.AdvancementTask;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #434: a card's at-a-glance "Opens for you" line names the plans of the lesson it teaches. scripts/quests.py writes which
 * card teaches which lesson to a fixture; this checks each against the game's own lesson table and the live FTB card.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class QuestGlanceGameTests {
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void eachLessonCardTeachesThatLessonsAdvancement(GameTestHelper h) throws Exception {
        JsonObject cards;
        try (var in = QuestGlanceGameTests.class.getResourceAsStream("/fixtures/coppermine/quest_lessons.json")) {
            h.assertTrue(in != null, "the generated quest lesson fixture is missing; run scripts/quests.py build");
            cards = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        h.assertTrue(!cards.isEmpty(), "no card names a lesson");
        var lookup = h.getLevel().registryAccess();
        for (var entry : cards.entrySet()) {
            var name = entry.getValue().getAsString();
            var lesson = Arrays.stream(IntegrationPlan.Mastery.values()).filter(m -> m.getSerializedName().equals(name)).findFirst();
            h.assertTrue(lesson.isPresent(), entry.getKey() + " names an unknown lesson " + name);
            var wanted = Copperline.id(lesson.get().advancement).toString();
            var card = CommissionRewardGameTests.quest(entry.getKey());
            h.assertTrue(card.getTasks().stream().anyMatch(t -> t instanceof AdvancementTask task && advancement(task, lookup).equals(wanted)),
                entry.getKey() + " claims to teach " + name + ", but has no " + wanted + " task");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void glanceFollowsTheLiveTaskAndNamesTheNextVisiblePrerequisite(GameTestHelper h) {
        var team = new TeamData(UUID.randomUUID(), ServerQuestFile.INSTANCE);
        var viewer = UUID.randomUUID();
        var gravel = CommissionRewardGameTests.quest("homestead.hammer");
        var sand = CommissionRewardGameTests.quest("homestead.sand");
        h.assertTrue(QuestGlance.includes(gravel) && QuestGlance.includes(sand), "missing compiler index");
        h.assertTrue(QuestGlance.read(team, sand, viewer).progress().getString().contains(gravel.getTitle().getString()),
            "locked card failed to name its first prerequisite");
        team.setProgress(gravel.getTasks().iterator().next(), 3);
        h.assertTrue(QuestGlance.read(team, gravel, viewer).progress().getString().contains("3/8"),
            "progress changed without updating the glance");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void glanceTracksSharedClaimsAcrossReloadWithoutInventingOldCollectors(GameTestHelper h) {
        var team = new TeamData(UUID.randomUUID(), ServerQuestFile.INSTANCE);
        var me = UUID.randomUUID();
        var mate = UUID.randomUUID();
        var bench = CommissionRewardGameTests.quest(CommissionRewardGameTests.BENCH);
        var rewards = bench.getRewards().iterator();
        h.assertTrue(QuestGlance.read(team, bench, me).available() == 0, "unfinished rewards shown as available");
        team.setCompleted(bench.id, new Date());
        h.assertTrue(QuestGlance.read(team, bench, me).available() == 2, "both earned rewards should be available");
        var first = rewards.next();
        h.assertTrue(team.markRewardAsClaimed(me, first, 1234) && !team.markRewardAsClaimed(mate, first, 2345),
            "a repeat claim replaced the first receipt");
        var partial = QuestGlance.read(team, bench, mate);
        h.assertTrue(partial.claimed() == 1 && partial.available() == 1, "partial payout was flattened");
        team.markRewardAsClaimed(mate, rewards.next(), 3456);
        var tag = team.serializeNBT();
        var reload = new TeamData(team.getTeamId(), ServerQuestFile.INSTANCE);
        reload.deserializeNBT(tag);
        var detail = QuestClaims.detail(reload, bench, me, 1, 0);
        h.assertTrue(detail.mine() == 1 && detail.others() == 1, "collector lost on reload");
        tag.remove("coppermine_collectors");
        reload.deserializeNBT(tag);
        var legacy = QuestClaims.detail(reload, bench, me, 2, 0);
        var state = QuestGlance.read(reload, bench, me);
        h.assertTrue(legacy.mine() == 0 && legacy.others() == 0 && state.claimed() == 2 && state.available() == 0
            && state.render(legacy).getString().contains("Claimed by team"), "legacy claims must stay claimed anonymously");
        h.succeed();
    }

    private static String advancement(AdvancementTask task, HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        task.writeData(tag, lookup);
        return tag.getString("advancement");
    }
}
