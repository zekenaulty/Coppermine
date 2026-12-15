package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real harvest actions keep their original products and practice while mastery enriches guarded finds. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class HarvestMasteryGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static ServerPlayer actor(GameTestHelper h, BlockPos at) {
        var player = RollCrusherGameTests.actor(h.getLevel());
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) { }
        };
        player.setGameMode(GameType.SURVIVAL); player.setOnGround(true); player.setNoGravity(true);
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 2.5);
        player.setItemInHand(MAIN, new ItemStack(Items.IRON_AXE));
        return player;
    }

    /** Keep the deterministic find fixtures independent of the purchase/save/refund case below. */
    private static void savedRanks(ServerPlayer player, int mastery, int timber, int bounty) {
        var ranks = Copperline.child(Copperline.child(Copperline.child(Copperline.data(player), "SkillTrees"), "harvest"), "Ranks");
        ranks.putInt("harvest_mastery", mastery); ranks.putInt("harvest_fieldwork", timber); ranks.putInt("harvest_bounty", bounty);
        PassiveSkillEffects.refresh(player);
    }

    private static void forceFind(ServerPlayer player) {
        Copperline.child(Copperline.data(player), "Harvest").putInt("Dry", 9);
    }

    private static void close(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .00001, message + ": " + actual + " expected " + expected);
    }

    private static void buy(GameTestHelper h, ServerPlayer player, String id) {
        var result = SkillTrees.purchase(player, id);
        h.assertTrue(result.success(), id + ": " + result.message());
    }

    @GameTest(template = "test_room")
    public static void nativeTimberFindAddsMasteryOnceWithoutChangingOrdinaryDropsOrStrokeLimit(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(2, 15, 2)); var level = h.getLevel();
        for (boolean mastered : new boolean[]{false, true}) {
            var player = actor(h, at); savedRanks(player, mastered ? 20 : 0, mastered ? 3 : 0, 0); forceFind(player);
            level.setBlockAndUpdate(at, Blocks.OAK_LOG.defaultBlockState());
            // Seed 6 selects one log and three sticks, then rounds additive +80% to two logs and five sticks.
            // Sequential Timbercraft/mastery scaling would instead give two logs and six sticks.
            player.getRandom().setSeed(6); int xp = player.totalExperience;
            h.assertTrue(player.gameMode.destroyBlock(at), "native timber break failed");
            int logs = mastered ? 2 : 1, sticks = mastered ? 5 : 3;
            h.assertTrue(player.getInventory().countItem(Items.OAK_LOG) == logs
                && player.getInventory().countItem(Items.STICK) == sticks,
                "timber mastery was omitted, multiplied separately, or changed the zero-rank yield");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1));
            h.assertTrue(drops.stream().filter(e -> e.getItem().is(Items.OAK_LOG)).mapToInt(e -> e.getItem().getCount()).sum() == 1,
                "mastery changed the ordinary log drop");
            h.assertTrue(HarvestSkill.marks(player) == 2 && player.totalExperience == xp + HarvestSkill.findXp(1),
                "mastery changed timber practice or seeded find XP");
            level.setBlockAndUpdate(at, Blocks.OAK_LOG.defaultBlockState());
            h.assertTrue(player.gameMode.destroyBlock(at), "second native timber break failed");
            h.assertTrue(HarvestSkill.marks(player) == 4 && player.totalExperience == xp + HarvestSkill.findXp(1)
                && player.getInventory().countItem(Items.OAK_LOG) == logs && player.getInventory().countItem(Items.STICK) == sticks,
                "same-tick timber work duplicated a find or failed to credit every block");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1)).forEach(ItemEntity::discard);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeCropAndForageFindsUseBountyPlusMasteryForEveryGift(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(2, 15, 2)); var level = h.getLevel();
        for (boolean crop : new boolean[]{true, false}) {
            var player = actor(h, at); savedRanks(player, 20, 0, 3); forceFind(player);
            level.setBlockAndUpdate(at.below(), (crop ? Blocks.FARMLAND : Blocks.GRASS_BLOCK).defaultBlockState());
            level.setBlockAndUpdate(at, crop ? Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7) : Blocks.SHORT_GRASS.defaultBlockState());
            // Seed 1 rounds a one-item gift to two and a two-item gift to four at combined +80%.
            player.getRandom().setSeed(1); int xp = player.totalExperience;
            h.assertTrue(player.gameMode.destroyBlock(at), "native " + (crop ? "crop" : "forage") + " break failed");
            h.assertTrue(player.getInventory().countItem(Items.WHEAT_SEEDS) == 4
                && player.getInventory().countItem(crop ? Items.WHEAT : Items.STICK) == 2,
                "crop/forage mastery missed a gift, used Timbercraft, or rounded away a one-item bonus");
            h.assertTrue(HarvestSkill.marks(player) == (crop ? 2 : 1)
                && player.totalExperience == xp + HarvestSkill.findXp(1) + HarvestSkill.strokeXp(1),
                "crop/forage material mastery changed practice or seeded XP");
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeShearingEnrichesOnlyTheFindAndCannotRewardAnAlreadyShearedSheep(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 15, 3)); var level = h.getLevel(); var player = actor(h, at);
        savedRanks(player, 20, 0, 3); forceFind(player);
        var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.SHEARING);
        tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SHEAR); player.setItemInHand(MAIN, tool);
        var sheep = EntityType.SHEEP.create(level); h.assertTrue(sheep != null, "sheep fixture failed");
        sheep.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); sheep.setNoAi(true);
        sheep.setColor(DyeColor.WHITE); sheep.setSheared(false); level.addFreshEntity(sheep);
        // Native shearing first rolls the Omni's two tool XP, then the find's XP and fractional wool bonus.
        player.getRandom().setSeed(1); int xp = player.totalExperience;
        h.assertTrue(player.interactOn(sheep, MAIN).consumesAction(), "native sheep shearing failed");
        int ordinaryWool = level.getEntitiesOfClass(ItemEntity.class, sheep.getBoundingBox().inflate(2)).stream()
            .filter(e -> e.getItem().is(Items.WHITE_WOOL)).mapToInt(e -> e.getItem().getCount()).sum();
        h.assertTrue(sheep.isSheared() && ordinaryWool >= 1 && ordinaryWool <= 3
            && player.getInventory().countItem(Items.WHITE_WOOL) == 2,
            "mastery failed to enrich the one-item shearing find or changed ordinary wool");
        h.assertTrue(HarvestSkill.marks(player) == 1 && player.totalExperience == xp + HarvestSkill.findXp(1)
            && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == 2,
            "shearing mastery changed harvest practice, find XP or tool practice");
        player.interactOn(sheep, MAIN);
        h.assertTrue(HarvestSkill.marks(player) == 1 && player.getInventory().countItem(Items.WHITE_WOOL) == 2
            && player.totalExperience == xp + HarvestSkill.findXp(1), "already-sheared sheep paid another mastery find");
        sheep.discard(); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void purchasedWoodlandMasteryKeepsItsLedgerAndLeavesSpeedToRhythm(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 15, 3)); var player = actor(h, at);
        var log = Blocks.OAK_LOG.defaultBlockState(); var crop = Blocks.WHEAT.defaultBlockState();
        double base = player.getDigSpeed(log, player.blockPosition());
        Copperline.child(Copperline.data(player), "Harvest").putLong("Marks", 1024); player.giveExperiencePoints(173);
        for (String id : new String[]{"harvest_rhythm", "harvest_rhythm", "harvest_gleaner", "harvest_gleaner", "harvest_fieldwork", "harvest_bounty"})
            buy(h, player, id);
        close(h, player.getDigSpeed(log, player.blockPosition()), base * 1.1, "Woodland Rhythm lost its axe speed");
        buy(h, player, "harvest_mastery");
        close(h, player.getDigSpeed(log, player.blockPosition()), base * 1.1, "Woodland Mastery still increased axe speed");
        close(h, PassiveSkillEffects.harvestYield(player, log), .2 + .4 / 21, "mastery has the wrong timber yield");
        close(h, PassiveSkillEffects.harvestYield(player, crop), .2 + .4 / 21, "mastery has the wrong field yield");
        h.assertTrue(SkillTrees.spent(player, SkillTrees.Skill.HARVEST) == 400
            && SkillTrees.available(player, SkillTrees.Skill.HARVEST) == 624 && player.totalExperience == 173
            && SkillTrees.node("harvest_mastery").orElseThrow().nextCost(1) == 512,
            "mastery changed its prerequisite cost, budget, next price or vanilla XP");
        var loaded = actor(h, at); loaded.load(player.saveWithoutId(new CompoundTag()));
        loaded.setOnGround(true); PassiveSkillEffects.refresh(loaded);
        h.assertTrue(SkillTrees.rank(loaded, "harvest_mastery") == 1 && SkillTrees.spent(loaded, SkillTrees.Skill.HARVEST) == 400,
            "saved Woodland Mastery lost its rank or expenditure");
        close(h, PassiveSkillEffects.harvestYield(loaded, log), .2 + .4 / 21, "saved mastery lost its reward effect");
        close(h, loaded.getDigSpeed(log, loaded.blockPosition()), base * 1.1, "saved mastery restored its old speed effect");
        var refund = SkillTrees.reset(loaded, SkillTrees.Skill.HARVEST);
        h.assertTrue(refund.success() && refund.amount() == 400 && HarvestSkill.marks(loaded) == 1024
            && SkillTrees.available(loaded, SkillTrees.Skill.HARVEST) == 1024 && loaded.totalExperience == 173,
            "refund lost actual expenditure or changed lifetime practice/vanilla XP");
        close(h, PassiveSkillEffects.harvestYield(loaded, log), 0, "refund retained timber materials");
        close(h, PassiveSkillEffects.harvestYield(loaded, crop), 0, "refund retained field materials");
        close(h, loaded.getDigSpeed(log, loaded.blockPosition()), base, "refund retained Woodland Rhythm speed");
        h.succeed();
    }
}
