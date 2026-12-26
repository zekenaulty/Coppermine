package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Snapshot of one open card. All task and claim decisions stay with FTB, including the active profile's rewards. */
public final class QuestGlance {
    private static final Map<Long, String> CARDS = loadCards();
    private QuestGlance() {}

    private static Map<Long, String> loadCards() {
        var cards = new HashMap<Long, String>();
        try (var in = QuestGlance.class.getResourceAsStream("/data/coppermine/copperline/glances.json")) {
            if (in == null) return Map.of();
            JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                .entrySet().forEach(e -> cards.put(Long.parseLong(e.getKey(), 16), e.getValue().getAsString()));
            return Map.copyOf(cards);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static boolean includes(Quest quest) { return CARDS.containsKey(quest.id); }

    public record State(Component progress, int claimed, int available, int blocked, String lesson) {
        public boolean needsDetail() { return claimed > 0 || !lesson.isEmpty(); }

        public Component render(QuestClaims.Detail detail) {
            var line = progress.copy();
            if (detail != null && !lesson.isEmpty()) {
                var mastery = Arrays.stream(IntegrationPlan.Mastery.values())
                    .filter(m -> m.getSerializedName().equals(lesson)).findFirst();
                mastery.ifPresent(m -> line.append(m.in(detail.knowledge())
                    ? " · You know this lesson" : " · You still need this lesson"));
            }
            if (claimed > 0) {
                int mine = detail == null ? 0 : detail.mine();
                int others = detail == null ? 0 : detail.others();
                if (mine > 0) line.append(" · Claimed by you" + count(mine));
                if (others > 0) line.append(" · Claimed by a teammate" + count(others));
                if (claimed > mine + others) line.append(" · Claimed by team" + count(claimed - mine - others));
            }
            if (blocked > 0) line.append(" · Claims blocked" + count(blocked));
            if (available > 0) line.append(Component.literal(" · " + available +
                " available above · Belt first, then inventory").withStyle(ChatFormatting.GOLD));
            return line;
        }

        private String count(int n) {
            return claimed + available + blocked > 1 ? " (" + n + ")" : "";
        }
    }

    public static State read(TeamData team, Quest quest, UUID viewer) {
        boolean complete = team.isCompleted(quest);
        int claimed = 0, available = 0, blocked = 0;
        for (var reward : quest.getRewards()) {
            if (team.isRewardClaimed(viewer, reward)) claimed++;
            else if (complete && team.isRewardReadyToClaim(viewer, reward)) available++;
            else if (complete) blocked++;
        }
        return new State(progress(team, quest, complete), claimed, available, blocked, CARDS.getOrDefault(quest.id, ""));
    }

    private static Component progress(TeamData team, Quest quest, boolean complete) {
        if (complete) return Component.literal("Team complete").withStyle(ChatFormatting.GREEN);
        if (team.isLocked()) return Component.literal("Team progress locked").withStyle(ChatFormatting.YELLOW);
        if (!team.areDependenciesComplete(quest)) {
            var next = quest.streamDependencies().filter(q -> !team.isCompleted(q) && q.isVisible(team)).findFirst();
            return Component.literal("First complete ").withStyle(ChatFormatting.YELLOW)
                .append(next.map(q -> q.getTitle()).orElse(Component.literal("the preceding quests")));
        }
        if (!team.canStartTasks(quest)) return team.getCannotStartReason(quest);
        var tasks = quest.getTasks();
        var remaining = tasks.stream().filter(t -> !team.isCompleted(t)).toList();
        var line = Component.literal("Progress ").withStyle(ChatFormatting.AQUA);
        if (tasks.size() != 1 || remaining.isEmpty())
            line.append((tasks.size() - remaining.size()) + "/" + tasks.size() + " tasks");
        if (!remaining.isEmpty()) {
            var next = remaining.getFirst();
            if (tasks.size() > 1) line.append(" · Next ").append(next.getTitle()).append(" ");
            line.append(team.getProgress(next) + "/" + next.getMaxProgress());
        }
        return line;
    }
}
