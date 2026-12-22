package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ftb.mods.ftbquests.quest.task.AdvancementTask;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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

    private static String advancement(AdvancementTask task, HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        task.writeData(tag, lookup);
        return tag.getString("advancement");
    }
}
