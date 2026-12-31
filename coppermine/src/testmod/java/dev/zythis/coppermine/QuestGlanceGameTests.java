package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.AdvancementTask;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;
import java.util.UUID;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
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
        var detail = QuestClaims.detail(reload, bench, me, 1, 0, 0);
        h.assertTrue(detail.mine() == 1 && detail.others() == 1, "collector lost on reload");
        tag.remove("coppermine_collectors");
        reload.deserializeNBT(tag);
        var legacy = QuestClaims.detail(reload, bench, me, 2, 0, 0);
        var state = QuestGlance.read(reload, bench, me);
        h.assertTrue(legacy.mine() == 0 && legacy.others() == 0 && state.claimed() == 2 && state.available() == 0
            && state.render(legacy).getString().contains("Claimed by team"), "legacy claims must stay claimed anonymously");
        h.succeed();
    }

    /** #905: one FTB task, two separate server checks. The card must say which half this player still owes. */
    @GameTest(template = "test_room", batch = "quest_requirements", timeoutTicks = 20)
    public static void theShedCardShowsWhichHalfEachPlayerStillNeeds(GameTestHelper h) {
        var card = CommissionRewardGameTests.quest("assay.wheel_commission");
        var team = new TeamData(UUID.randomUUID(), ServerQuestFile.INSTANCE);
        var miller = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Miller"));
        var weigher = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Weigher"));
        h.assertTrue(QuestGlance.read(team, card, miller.getUUID()).needs().isEmpty(), "a locked card must name its prerequisite instead");
        card.streamDependencies().forEach(q -> team.setCompleted(q.id, new Date()));
        h.assertTrue(line(team, card, miller).equals("Your progress 0/2\nStill needed: Run a Millstone you placed, then pick up an item"
            + "\nStill needed: Hold 9 Iron Fines in one stack, or 1 Pile of Iron Fines"), "wrong start: " + line(team, card, miller));

        // Create's credit alone, then any inventory change.
        miller.getAdvancements().award(h.getLevel().getServer().getAdvancements().get(ResourceLocation.parse("create:millstone")), "0");
        h.assertTrue(QuestGlance.met(miller, card.id) == 0, "Create credit displayed before inventory changed");
        hold(miller, "coppermine:iron_fines", 8);
        h.assertTrue(QuestGlance.met(miller, card.id) == 1, "eight fines or the mill credit was misread");
        // Fines alone. The stock's origin does not matter, and a teammate's half stays the teammate's.
        hold(weigher, "coppermine:iron_fines_pile", 1);
        h.assertTrue(QuestGlance.met(weigher, card.id) == 2 && line(team, card, weigher).contains("Still needed: Run a Millstone")
            && line(team, card, weigher).contains("Done: Hold 9"), "a pile was misread: " + line(team, card, weigher));
        h.assertTrue(!Copperline.has(miller, "assay/mill_batch") && !Copperline.has(weigher, "assay/mill_batch"), "half a card was awarded");

        hold(miller, "coppermine:iron_fines", 9);
        h.assertTrue(QuestGlance.met(miller, card.id) == 3 && Copperline.has(miller, "assay/mill_batch"), "both halves must finish the task");
        // A later pickup can register existing mill credit after a previously weighed sample was spent.
        var collector = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Collector"));
        hold(collector, "coppermine:iron_fines_pile", 1);
        collector.getInventory().removeItemNoUpdate(9);
        collector.getAdvancements().award(h.getLevel().getServer().getAdvancements().get(ResourceLocation.parse("create:millstone")), "0");
        h.assertTrue(QuestGlance.met(collector, card.id) == 2 && !Copperline.has(collector, "assay/mill_batch"),
            "spent pile lost its credit or the pending mill credit counted early");
        hold(collector, "coppermine:iron_fines", 1);
        h.assertTrue(QuestGlance.met(collector, card.id) == 3 && Copperline.has(collector, "assay/mill_batch"),
            "pickup did not register existing mill credit alongside a past sample");

        team.setCompleted(card.id, new Date());
        h.assertTrue(line(team, card, weigher).startsWith("Team complete") && !line(team, card, weigher).contains("needed"),
            "a finished team still sees requirements");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "quest_requirements", timeoutTicks = 20)
    public static void everyListedRequirementExistsAndTogetherTheyFinishTheTask(GameTestHelper h) {
        var advancements = h.getLevel().getServer().getAdvancements();
        int cards = 0;
        for (var chapter : ServerQuestFile.INSTANCE.getAllChapters()) for (var card : chapter.getQuests()) {
            var needs = QuestGlance.needs(card.id);
            if (needs.isEmpty()) continue;
            cards++;
            var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Needs" + cards));
            var task = advancements.get(ResourceLocation.parse(advancement((AdvancementTask) card.getTasks().iterator().next(),
                h.getLevel().registryAccess())));
            for (int i = 0; i < needs.size(); i++) {
                h.assertTrue(QuestGlance.met(player, card.id) == (1 << i) - 1, card.getTitle().getString() + " misread part " + i);
                h.assertTrue(!player.getAdvancements().getOrStartProgress(task).isDone(), card.getTitle().getString() + " finished early");
                var part = advancements.get(needs.get(i).advancement());
                h.assertTrue(part != null, "missing advancement " + needs.get(i).advancement());
                var criterion = needs.get(i).criteria().isEmpty() ? part.value().criteria().keySet().iterator().next()
                    : needs.get(i).criteria().getLast();
                h.assertTrue(player.getAdvancements().award(part, criterion), "unknown criterion " + criterion);
            }
            // The game awards Age II itself once both facts are on record.
            Copperline.age(player);
            if (!task.id().equals(Copperline.id("postmark/signal")))
                h.assertTrue(player.getAdvancements().getOrStartProgress(task).isDone(), card.getTitle().getString() + " asks for something it does not list");
        }
        h.assertTrue(cards == 4, "expected four compound cards, found " + cards);
        h.succeed();
    }

    private static String line(TeamData team, Quest card, ServerPlayer player) {
        var state = QuestGlance.read(team, card, player.getUUID());
        return state.render(QuestClaims.detail(team, card, player.getUUID(), 1, 0, QuestGlance.met(player, card.id))).getString();
    }

    private static void hold(ServerPlayer player, String item, int count) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).orElseThrow(), count);
        player.getInventory().setItem(9, stack);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), stack);
    }

    private static String advancement(AdvancementTask task, HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        task.writeData(tag, lookup);
        return tag.getString("advancement");
    }
}
