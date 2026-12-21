package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native travel attributes and unique-site payouts verify all four parts of Wayfarer's Mastery. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ExplorationMasteryGameTests {
    private record Travel(double movement, double landing, double swimming) {}

    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "MasteryExplorer"));
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setOnGround(true);
        h.assertTrue(EquipmentContent.accessory(player, EquipmentContent.LENS.get()).isEmpty(), "unlensed survey fixture has a lens");
        return player;
    }

    private static Travel travel(ServerPlayer player) {
        return new Travel(player.getAttributeValue(Attributes.MOVEMENT_SPEED),
            player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE), player.getAttributeValue(NeoForgeMod.SWIM_SPEED));
    }

    private static void close(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .00001, message + ": " + actual + " expected " + expected);
    }

    private static void travel(GameTestHelper h, ServerPlayer player, Travel base,
                               double movement, double landing, double swimming) {
        var actual = travel(player);
        close(h, actual.movement(), base.movement() * (1 + movement), "movement bonuses did not add once");
        close(h, actual.landing(), base.landing() + landing, "safe-fall bonus has the wrong block distance");
        close(h, actual.swimming(), base.swimming() * (1 + swimming), "swimming bonuses did not add once");
    }

    private static void buy(GameTestHelper h, ServerPlayer player, String id) {
        var result = SkillTrees.purchase(player, id);
        h.assertTrue(result.success(), id + ": " + result.message());
    }

    private static void openBranches(GameTestHelper h, ServerPlayer player, long charted) {
        ExplorationSkill.atlas(player).putLong("Charted", charted);
        for (String id : new String[]{"exploration_stride", "exploration_stride", "exploration_landing",
                "exploration_landing", "exploration_swimming", "exploration_survey"}) buy(h, player, id);
    }

    private static BlockPos site(GameTestHelper h, int index) {
        return h.absolutePos(new BlockPos(10 + index, 20, 10));
    }

    private static void discover(GameTestHelper h, ServerPlayer player, int index) {
        h.assertTrue(ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, site(h, index), "mastery survey"),
            "new survey site was not recorded");
        int paid = player.totalExperience; long earned = SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION);
        h.assertTrue(!ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, site(h, index), "mastery survey")
            && player.totalExperience == paid && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == earned,
            "the same site paid currency or practice twice");
    }

    @GameTest(template = "test_room")
    public static void wayfarerMasteryImprovesAllFourTravelBenefitsAndKeepsChunkXpSeparate(GameTestHelper h) {
        var player = actor(h); var base = travel(player);
        openBranches(h, player, 125000);
        travel(h, player, base, .04, .8, .05);
        buy(h, player, "exploration_mastery");
        travel(h, player, base, .04 + .1 / 21, .8 + 2.0 / 21, .05 + .15 / 21);
        for (int rank = 1; rank < 20; rank++) buy(h, player, "exploration_mastery");
        travel(h, player, base, .09, 1.8, .125);

        int money = player.totalExperience; long earned = SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION);
        for (int i = 0; i < 5; i++) discover(h, player, i);
        h.assertTrue(player.totalExperience == money + 60,
            "rank-20 mastery and Field Survey did not add to five 8-XP site rewards exactly once");
        h.assertTrue(SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == earned + 80,
            "mastery survey currency multiplied exploration practice");
        close(h, ExplorationSkill.atlas(player).getDouble("SurveyXpRemainder"), 0, "whole survey bonuses left a fraction");

        money = player.totalExperience; earned = SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION);
        for (int i = 0; i < 16; i++) ExplorationSkill.travel(player, 100000 + i, -100000);
        h.assertTrue(player.totalExperience == money + 6
            && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == earned + 64,
            "survey mastery changed the ordinary sixteen-chunk currency award or charting practice");

        var control = actor(h); money = control.totalExperience;
        for (int i = 0; i < 5; i++) discover(h, control, i);
        h.assertTrue(control.totalExperience == money + 40, "rank-zero survey rewards changed");
        for (var mode : new GameType[]{GameType.CREATIVE, GameType.SPECTATOR}) {
            player.setGameMode(mode); PassiveSkillEffects.refresh(player);
            travel(h, player, base, 0, 0, 0);
        }
        player.setGameMode(GameType.SURVIVAL); PassiveSkillEffects.refresh(player);
        travel(h, player, base, .09, 1.8, .125);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void wayfarerSurveyFractionSurvivesSavingAndRefundWithoutDuplicatingSites(GameTestHelper h) {
        var player = actor(h); var base = travel(player);
        openBranches(h, player, 256); buy(h, player, "exploration_mastery"); player.giveExperiencePoints(173);
        int money = player.totalExperience; long earned = SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION);
        for (int i = 0; i < 5; i++) discover(h, player, i);
        h.assertTrue(player.totalExperience == money + 49
            && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == earned + 80,
            "first-rank survey mastery rounded away fractional rewards or changed lifetime practice");
        close(h, ExplorationSkill.atlas(player).getDouble("SurveyXpRemainder"), 1.0 / 7, "survey bonus fraction was not retained");

        var loaded = actor(h); loaded.load(player.saveWithoutId(new CompoundTag())); PassiveSkillEffects.refresh(loaded);
        h.assertTrue(SkillTrees.rank(loaded, "exploration_mastery") == 1
            && SkillTrees.spent(loaded, SkillTrees.Skill.EXPLORATION) == 400,
            "saving the compound mastery lost its purchased rank or recorded price");
        travel(h, loaded, base, .04 + .1 / 21, .8 + 2.0 / 21, .05 + .15 / 21);
        close(h, ExplorationSkill.atlas(loaded).getDouble("SurveyXpRemainder"), 1.0 / 7, "save/load lost the earned XP fraction");
        h.assertTrue(!ExplorationSkill.discover(loaded, ExplorationSites.Type.LANDFORM, site(h, 4), "restored survey")
            && loaded.totalExperience == money + 49
            && SkillTrees.earned(loaded, SkillTrees.Skill.EXPLORATION) == earned + 80,
            "reloading let a previously surveyed site pay again");

        var reset = SkillTrees.reset(loaded, SkillTrees.Skill.EXPLORATION);
        h.assertTrue(reset.success() && reset.amount() == 400
            && SkillTrees.spent(loaded, SkillTrees.Skill.EXPLORATION) == 0
            && SkillTrees.earned(loaded, SkillTrees.Skill.EXPLORATION) == earned + 80
            && loaded.totalExperience == money + 49, "refund changed earned practice/currency or failed to return the real expenditure");
        travel(h, loaded, base, 0, 0, 0);
        discover(h, loaded, 5);
        h.assertTrue(loaded.totalExperience == money + 57
            && SkillTrees.earned(loaded, SkillTrees.Skill.EXPLORATION) == earned + 96,
            "refunded survey passives remained active or changed the base new-site award");
        close(h, ExplorationSkill.atlas(loaded).getDouble("SurveyXpRemainder"), 1.0 / 7,
            "refund discarded an already earned fraction or allowed it to pay twice");
        h.succeed();
    }
}
