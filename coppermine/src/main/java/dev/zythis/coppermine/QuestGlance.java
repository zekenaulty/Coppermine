package dev.zythis.coppermine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/** Snapshot of one open card. All task and claim decisions stay with FTB, including the active profile's rewards. */
public final class QuestGlance {
    /** One thing a compound task checks: any of these criteria of an advancement, or the whole advancement if it lists none. */
    public record Need(String title, ResourceLocation advancement, List<String> criteria) {
        boolean met(ServerPlayer player) {
            var holder = player.server.getAdvancements().get(advancement);
            if (holder == null) return false;
            var progress = player.getAdvancements().getOrStartProgress(holder);
            if (criteria.isEmpty()) return progress.isDone();
            return criteria.stream().map(progress::getCriterion).anyMatch(c -> c != null && c.isDone());
        }
    }
    private record Card(String lesson, List<Need> needs) {
        static final Card NONE = new Card("", List.of());
        static Card parse(JsonObject json) {
            var needs = new ArrayList<Need>();
            for (var raw : GsonHelper.getAsJsonArray(json, "needs", new JsonArray())) {
                var need = raw.getAsJsonObject();
                needs.add(new Need(need.get("title").getAsString(), ResourceLocation.parse(need.get("advancement").getAsString()),
                    need.getAsJsonArray("criteria").asList().stream().map(JsonElement::getAsString).toList()));
            }
            return new Card(GsonHelper.getAsString(json, "lesson", ""), List.copyOf(needs));
        }
    }
    private static final Map<Long, Card> CARDS = loadCards();
    private QuestGlance() {}

    private static Map<Long, Card> loadCards() {
        var cards = new HashMap<Long, Card>();
        try (var in = QuestGlance.class.getResourceAsStream("/data/coppermine/copperline/glances.json")) {
            if (in == null) return Map.of();
            JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                .entrySet().forEach(e -> cards.put(Long.parseLong(e.getKey(), 16), Card.parse(e.getValue().getAsJsonObject())));
            return Map.copyOf(cards);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static boolean includes(Quest quest) { return CARDS.containsKey(quest.id); }
    static List<Need> needs(long quest) { return CARDS.getOrDefault(quest, Card.NONE).needs(); }

    /** Which of a card's needs this player has met. FTB credits the team when one member has met them all. */
    static int met(ServerPlayer player, long quest) {
        var needs = needs(quest);
        int mask = 0;
        for (int i = 0; i < needs.size(); i++) if (needs.get(i).met(player)) mask |= 1 << i;
        return mask;
    }

    /** The cards that list any part of this advancement as a need. */
    static List<Long> watching(ResourceLocation advancement) {
        return CARDS.entrySet().stream().filter(c -> c.getValue().needs().stream().anyMatch(n -> n.advancement().equals(advancement)))
            .map(Map.Entry::getKey).toList();
    }

    public record State(Component progress, int claimed, int available, int blocked, String lesson, List<Need> needs) {
        public boolean needsDetail() { return claimed > 0 || !lesson.isEmpty() || !needs.isEmpty(); }

        public Component render(QuestClaims.Detail detail) {
            var line = needs.isEmpty() || detail == null ? progress.copy()
                : Component.literal("Your progress " + Integer.bitCount(detail.met()) + "/" + needs.size()).withStyle(ChatFormatting.AQUA);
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
            for (int i = 0; i < needs.size(); i++) {
                // Say the state in words as well as colour. Until the server answers, claim neither.
                boolean met = detail != null && (detail.met() & 1 << i) != 0;
                line.append(detail == null ? Component.literal("\n• ")
                    : Component.literal(met ? "\nDone: " : "\nStill needed: ").withStyle(met ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
                line.append(Component.literal(needs.get(i).title()).withStyle(met ? ChatFormatting.GRAY : ChatFormatting.WHITE));
            }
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
        var card = CARDS.getOrDefault(quest.id, Card.NONE);
        // A finished or still-locked card has its own answer already.
        var needs = !complete && !team.isLocked() && team.canStartTasks(quest) ? card.needs() : List.<Need>of();
        return new State(progress(team, quest, complete), claimed, available, blocked, card.lesson(), needs);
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
            if (tasks.size() > 1) line.append(" · Next: ").append(next.getTitle()).append(" ");
            line.append(team.getProgress(next) + "/" + next.getMaxProgress());
        }
        return line;
    }
}
