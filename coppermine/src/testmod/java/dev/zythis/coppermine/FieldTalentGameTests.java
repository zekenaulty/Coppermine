package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FieldTalentGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var player = IntegratedKilnGameTests.actor(h, h.absolutePos(new BlockPos(2, 15, 2)));
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        return player;
    }

    private static void learn(ServerPlayer player, SkillTrees.Skill skill, String id, int ranks) {
        Copperline.child(SkillTrees.allocation(player, skill), "Ranks").putInt(id, ranks);
    }

    private static int run(ServerPlayer player, String command) throws CommandSyntaxException {
        return player.server.getCommands().getDispatcher().execute("coppermine " + command,
            player.createCommandSourceStack().withPermission(0));
    }

    @GameTest(template = "test_room")
    public static void replantUsesOneRealDropAndRespectsPlacementVetoes(GameTestHelper h) throws Exception {
        var player = actor(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 15, 2));
        var crop = (CropBlock)Blocks.CARROTS;
        var ripe = crop.getStateForAge(crop.getMaxAge());
        level.setBlockAndUpdate(at.below(), Blocks.FARMLAND.defaultBlockState());
        h.assertTrue(run(player, "harvest replant on") == 0, "replant worked before purchase");
        learn(player, SkillTrees.Skill.HARVEST, "harvest_replant", 1);
        level.setBlockAndUpdate(at, ripe);
        h.assertTrue(player.gameMode.destroyBlock(at) && level.getBlockState(at).isAir(), "replant was on by default");
        h.assertTrue(run(player, "harvest replant on") == 1, "could not enable paid replant");

        var drops = new ArrayList<ItemEntity>();
        var event = new BlockDropsEvent(level, at, ripe, null, drops, player, ItemStack.EMPTY);
        player.getInventory().add(new ItemStack(Items.CARROT, 9));
        int carried = player.getInventory().countItem(Items.CARROT);
        drops.add(new ItemEntity(level, 0, 0, 0, new ItemStack(Items.POTATO)));
        HarvestReplant.onBreak(event, player);
        h.assertTrue(level.getBlockState(at).isAir() && player.getInventory().countItem(Items.CARROT) == carried,
            "spent inventory or the wrong crop");
        var carrots = new ItemEntity(level, 0, 0, 0, new ItemStack(Items.CARROT, 2));
        drops.add(carrots);
        var previous = HarvestSkill.beginRightClick(player);
        try { HarvestReplant.onBreak(event, player); }
        finally { HarvestSkill.endRightClick(previous); }
        h.assertTrue(level.getBlockState(at).isAir() && carrots.getItem().getCount() == 2, "double-paid right-click harvest");
        boolean[] vetoed = {false};
        Consumer<BlockEvent.EntityPlaceEvent> deny = place -> {
            if (place.getEntity() == player && place.getPos().equals(at)) {
                vetoed[0] = true;
                place.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, deny);
        try { HarvestReplant.onBreak(event, player); }
        finally { NeoForge.EVENT_BUS.unregister(deny); }
        h.assertTrue(vetoed[0] && level.getBlockState(at).isAir() && carrots.getItem().getCount() == 2,
            "canceled placement kept a crop or spent a seed");
        HarvestReplant.onBreak(event, player);
        h.assertTrue(level.getBlockState(at).equals(crop.getStateForAge(0)) && carrots.getItem().getCount() == 1
            && drops.size() == 2 && player.getInventory().countItem(Items.CARROT) == carried, "failed seed conservation");

        level.setBlockAndUpdate(at, ripe);
        long before = HarvestSkill.marks(player);
        h.assertTrue(player.gameMode.destroyBlock(at) && level.getBlockState(at).equals(crop.getStateForAge(0))
            && HarvestSkill.marks(player) == before + 2, "native break did not replant exactly once");
        player.setShiftKeyDown(true);
        level.setBlockAndUpdate(at, ripe);
        h.assertTrue(player.gameMode.destroyBlock(at) && level.getBlockState(at).isAir(), "crouch bypass failed");
        player.setShiftKeyDown(false);
        h.assertTrue(SkillTrees.reset(player, SkillTrees.Skill.HARVEST).success(), "harvest reset failed");
        learn(player, SkillTrees.Skill.HARVEST, "harvest_replant", 1);
        HarvestReplant.onBreak(event, player);
        h.assertTrue(level.getBlockState(at).isAir() && drops.size() == 2, "refunded opt-in revived on repurchase");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void surveyBackUsesLastPersonalVisitWithoutAwardingAgain(GameTestHelper h) throws Exception {
        var player = actor(h);
        var atlas = ExplorationSkill.atlas(player);
        var from = player.blockPosition();
        var first = from.offset(3, -2, -4);
        var second = from.west(15);
        var dimension = player.level().dimension().location().toString();
        h.assertTrue(SurveyReturn.bearing(from, first).equals("NE · 5 blocks · 2 down")
            && SurveyReturn.bearing(from, second).equals("W · 15 blocks · same height")
            && SurveyReturn.bearing(from, from.south().above()).equals("S · 1 block · 1 up"), "world compass reversed");
        learn(player, SkillTrees.Skill.EXPLORATION, "exploration_return", 1);
        h.assertTrue(run(player, "survey back") == 0, "pointed at an unvisited site");
        var type = ExplorationSites.Type.LANDFORM;
        h.assertTrue(ExplorationSkill.discover(player, type, first, "ridge")
            && ExplorationSkill.discover(player, type, second, "island"), "could not record first visits");
        int xp = player.totalExperience;
        h.assertTrue(!ExplorationSkill.discover(player, type, first, "ridge") && run(player, "survey back") == 1
            && atlas.getCompound("LastSurvey").getLong(dimension) == first.asLong()
            && atlas.getLong("Discoveries") == 2 && player.totalExperience == xp, "revisit changed XP or failed to update direction");
        h.assertTrue(SkillTrees.reset(player, SkillTrees.Skill.EXPLORATION).success() && run(player, "survey back") == 0,
            "refunded bearing still active");
        learn(player, SkillTrees.Skill.EXPLORATION, "exploration_return", 1);
        var visits = atlas.getCompound("LastSurvey");
        visits.remove(dimension);
        visits.putLong("other:dimension", second.asLong());
        h.assertTrue(run(player, "survey back") == 0, "read another dimension's survey");
        visits.putLong(dimension, from.asLong());
        h.assertTrue(run(player, "survey back") == 0, "accepted a target absent from the personal atlas");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void miningFocusOnlyReweightsKnownPaidSpecimens(GameTestHelper h) throws Exception {
        var player = actor(h);
        var skill = SkillTrees.Skill.MINING;
        var ledger = Copperline.child(Copperline.data(player), "Mining");
        learn(player, skill, "mining_discoveries", 2);
        ledger.putLong("Marks", TradeRanks.START[13]);
        var quartz = player.server.getAdvancements().get(Copperline.id("assay/first_quartz_chips"));
        for (String criterion : quartz.value().criteria().keySet()) player.getAdvancements().award(quartz, criterion);
        h.assertTrue(run(player, "mining focus quartz") == 0, "focus active before rank 15");
        ledger.putLong("Marks", TradeRanks.START[14]);
        h.assertTrue(run(player, "mining focus quartz") == 1 && run(player, "mining focus luminous") == 0
            && SkillTrees.readAllocation(player, skill).getString("SpecimenFocus").equals("quartz"),
            "locked focus selection changed the prior choice");
        h.assertTrue(SkillTrees.reset(player, skill).success() && !SkillTrees.readAllocation(player, skill).contains("SpecimenFocus")
            && MiningFocus.roll(player) == -1, "refunded focus survived or paid an unearned specimen");

        for (int level : new int[]{15, 25, 40}) {
            int weight = level == 15 ? 2 : level == 25 ? 3 : 4;
            int mask = (1 << weight) - 1;
            var random = RandomSource.create(457L);
            int total = 0, focused = 0;
            for (int i = 0; i < 40_000; i++) {
                int result = MiningFocus.roll(random, mask, level, 1);
                if (result < 0) continue;
                h.assertTrue((mask & (1 << result)) != 0, "paid an inactive specimen");
                total++;
                if (result == 1) focused++;
            }
            h.assertTrue(Math.abs(total - 10_000) < 500
                && Math.abs((double)focused / total - (double)weight / (2 * weight - 1)) < .025,
                "changed additive roll chance or wrong conditional weight at rank " + level);
        }
        var old = RandomSource.create(381L);
        var current = RandomSource.create(381L);
        for (int i = 0; i < 200; i++) h.assertTrue(MiningFocus.roll(current, 0b0101, 40, 1)
            == SkillTrees.rollDiscovery(old, 0b0101), "stale choice changed the unfocused reward path");
        h.succeed();
    }
}
