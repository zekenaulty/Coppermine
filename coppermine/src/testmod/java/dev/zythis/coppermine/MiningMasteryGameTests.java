package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native pocket and mesh payouts exercise mastery without changing trade practice or payment rules. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MiningMasteryGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND, OFF = InteractionHand.OFF_HAND;

    private static ServerPlayer actor(GameTestHelper h) {
        var player = RollCrusherGameTests.actor(h.getLevel());
        player.setGameMode(GameType.SURVIVAL); player.setOnGround(true); player.setNoGravity(true);
        var at = h.absolutePos(new BlockPos(3, 15, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 2.5);
        return player;
    }

    /** Isolate reward-size fixtures from the separate, real-purchase/save/refund test below. */
    private static void savedRanks(ServerPlayer player, int mastery, int seams) {
        var ranks = Copperline.child(Copperline.child(Copperline.child(Copperline.data(player), "SkillTrees"), "mining"), "Ranks");
        ranks.putInt("mining_mastery", mastery); ranks.putInt("mining_rich_seams", seams);
        PassiveSkillEffects.refresh(player);
    }

    private static void close(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .00001, message + ": " + actual + " expected " + expected);
    }

    private static void buy(GameTestHelper h, ServerPlayer player, String id) {
        var result = SkillTrees.purchase(player, id);
        h.assertTrue(result.success(), id + ": " + result.message());
    }

    private static void inStream(GameTestHelper h, Consumer<BlockPos> test) {
        var source = h.absolutePos(new BlockPos(2, 15, 3)); var stream = source.east();
        HydraulicRigGameTests.flume(h.getLevel(), source, Direction.EAST, 1, 4);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(
            h.getLevel().getFluidState(stream).getFlow(h.getLevel(), stream).horizontalDistanceSqr() > .01,
            "waiting for native stream")).thenExecute(() -> test.accept(stream)).thenSucceed();
    }

    private static ServerPlayer sifter(GameTestHelper h, BlockPos stream) {
        var player = actor(h);
        player.setPos(stream.getX() + .5, stream.getY() + 1.05, stream.getZ() + .5);
        player.setXRot(90); player.setYRot(0);
        player.setItemInHand(MAIN, new ItemStack(RefinerContent.FIBER_MESH.get()));
        player.setItemInHand(OFF, new ItemStack(Items.COBBLESTONE, 8));
        // Keep the first-sift advancement and Ada's one-time copper parcel out of the seeded mastery roll.
        Copperline.data(player).putBoolean(FoldstoneContent.RECEIPT, true);
        Copperline.record(player, "quarry/first_hand_sift");
        return player;
    }

    private static void use(ServerPlayer player) {
        player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), MAIN);
    }

    @GameTest(template = "test_room")
    public static void nativeOrePocketAddsYieldOnceAndPreservesBeltOverflowAndStrokeLimit(GameTestHelper h) {
        var player = actor(h); player.setItemInHand(MAIN, new ItemStack(Items.IRON_PICKAXE));
        savedRanks(player, 20, 3); close(h, PassiveSkillEffects.miningYield(player, true), .55, "pocket bonuses did not add");
        var ledger = Copperline.child(Copperline.data(player), "Mining");
        ledger.putLong("Marks", 384); ledger.putInt("Dry", 11);
        var belt = new ItemStack(BeltContent.BELT.get()); BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get())); player.setItemInHand(OFF, belt);
        var data = BeltContent.read(belt); var stock = BeltContent.storage(data, player.registryAccess());
        int capacity = stock.capacity(new ItemStack(Items.RAW_IRON));
        for (int left = capacity - 1; left > 0;) {
            int amount = Math.min(64, left);
            h.assertTrue(BeltContent.insert(stock, new ItemStack(Items.RAW_IRON, amount)).isEmpty(), "belt fixture did not fit");
            left -= amount;
        }
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        var at = h.absolutePos(new BlockPos(2, 15, 2)); h.getLevel().setBlockAndUpdate(at, Blocks.IRON_ORE.defaultBlockState());
        // Rank 4 pays two raw iron. Seed 1 rounds the combined +55% to three; sequential +30%, +25% would pay four.
        player.getRandom().setSeed(1); int xp = player.totalExperience;
        h.assertTrue(player.gameMode.destroyBlock(at), "native ore break failed");
        h.assertTrue(BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(Items.RAW_IRON) == capacity
            && player.getInventory().countItem(Items.RAW_IRON) == 2, "combined pocket was rounded twice or lost its belt remainder");
        h.assertTrue(player.totalExperience == xp + MiningSkill.pocketXp(4) + MiningSkill.strokeXp(4), "material mastery changed pocket XP");
        int paidXp = player.totalExperience;
        h.getLevel().setBlockAndUpdate(at, Blocks.IRON_ORE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at), "second native ore break failed");
        h.assertTrue(MiningSkill.marks(player) == 390 && player.totalExperience == paidXp
            && player.getInventory().countItem(Items.RAW_IRON) == 2
            && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(Items.RAW_IRON) == capacity,
            "same-tick mining duplicated mastery materials or changed per-block practice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void realMeshPocketBoostsMaterialsAndLeavesRankZeroRollUnchanged(GameTestHelper h) {
        inStream(h, stream -> {
            for (boolean mastered : new boolean[]{false, true}) {
                var player = sifter(h, stream); savedRanks(player, mastered ? 20 : 0, mastered ? 3 : 0);
                Copperline.child(Copperline.data(player), "Mining").putInt("Dry", 11);
                // Seed 5 is the unchanged zero-rank path. Seed 4109 pays six copper with one additive yield roll;
                // applying Rich Seams and mastery separately would pay seven.
                player.getRandom().setSeed(mastered ? 4109 : 5); int xp = player.totalExperience;
                use(player);
                int andesite = mastered ? 2 : 1, copper = mastered ? 6 : 4;
                h.assertTrue(player.getInventory().countItem(Items.ANDESITE) == andesite
                    && player.getInventory().countItem(Items.IRON_NUGGET) == 1
                    && player.getInventory().countItem(AllItems.COPPER_NUGGET.get()) == copper,
                    "native mesh base/pocket materials missed mastery, multiplied passives or changed the zero-rank roll");
                h.assertTrue(MiningSkill.marks(player) == 2 && player.getOffhandItem().getCount() == 4
                    && player.totalExperience == xp + MiningSkill.pocketXp(1) + (mastered ? MiningSkill.strokeXp(1) : 0),
                    "mesh mastery changed cobblestone cost, practice or the seeded trade XP");
                use(player);
                h.assertTrue(player.getOffhandItem().getCount() == 4 && MiningSkill.marks(player) == 2
                    && player.getInventory().countItem(Items.ANDESITE) == andesite
                    && player.getInventory().countItem(Items.IRON_NUGGET) == 1
                    && player.getInventory().countItem(AllItems.COPPER_NUGGET.get()) == copper,
                    "cooldown allowed a second mastered mesh payout");
            }
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void realMeshFleckRoundsSingleItemsWithoutApplyingRichSeams(GameTestHelper h) {
        inStream(h, stream -> {
            var player = sifter(h, stream); savedRanks(player, 20, 3);
            var ledger = Copperline.child(Copperline.data(player), "Mining");
            ledger.putLong("Marks", 32); ledger.putBoolean("Found", true); ledger.putInt("Dry", 0);
            var dust = BuiltInRegistries.ITEM.get(Copperline.id("coal_dust")); h.assertTrue(dust != Items.AIR, "coal dust fixture missing");
            // Seed 7143: first base roll is .261 (no mastery gain), second .046 (one extra nugget),
            // no pocket/XP, then a one-item coal-dust fleck whose .061 roll pays a second item.
            player.getRandom().setSeed(7143); int xp = player.totalExperience; use(player);
            h.assertTrue(player.getInventory().countItem(Items.ANDESITE) == 1
                && player.getInventory().countItem(Items.IRON_NUGGET) == 2 && player.getInventory().countItem(dust) == 2,
                "single-item mastery was rounded away or Rich Seams leaked into the guaranteed mesh minerals");
            h.assertTrue(MiningSkill.marks(player) == 34 && ledger.getInt("Dry") == 1
                && player.totalExperience == xp && player.getOffhandItem().getCount() == 4,
                "mastery replaced a fleck with a pocket, minted XP, or changed the paid handful");
        });
    }

    @GameTest(template = "test_room")
    public static void purchasedMasteryKeepsRanksAndRefundsWhileRhythmAloneProvidesSpeed(GameTestHelper h) {
        var player = actor(h); player.setItemInHand(MAIN, new ItemStack(Items.IRON_PICKAXE));
        var stone = Blocks.STONE.defaultBlockState(); double baseSpeed = player.getDigSpeed(stone, player.blockPosition());
        Copperline.child(Copperline.data(player), "Mining").putLong("Marks", 1024); player.giveExperiencePoints(173);
        for (String id : new String[]{"mining_rhythm", "mining_rhythm", "mining_prospector", "mining_prospector", "mining_deep_work", "mining_rich_seams"})
            buy(h, player, id);
        close(h, player.getDigSpeed(stone, player.blockPosition()), baseSpeed * 1.1, "Quarry Rhythm lost its native speed");
        buy(h, player, "mining_mastery");
        close(h, player.getDigSpeed(stone, player.blockPosition()), baseSpeed * 1.1, "mastery still increased block-breaking speed");
        close(h, PassiveSkillEffects.miningYield(player, false), .5 / 21, "first mastery rank has the wrong material bonus");
        close(h, PassiveSkillEffects.miningYield(player, true), .1 + .5 / 21, "pocket mastery did not retain purchased Rich Seams");
        h.assertTrue(SkillTrees.spent(player, SkillTrees.Skill.MINING) == 400
            && SkillTrees.available(player, SkillTrees.Skill.MINING) == 624 && player.totalExperience == 173
            && SkillTrees.node("mining_mastery").orElseThrow().nextCost(1) == 512,
            "mastery changed its prerequisites, price, budget or vanilla XP");
        var loaded = actor(h); loaded.load(player.saveWithoutId(new CompoundTag()));
        loaded.setOnGround(true); PassiveSkillEffects.refresh(loaded);
        h.assertTrue(SkillTrees.rank(loaded, "mining_mastery") == 1 && SkillTrees.spent(loaded, SkillTrees.Skill.MINING) == 400,
            "saving the changed mastery lost its existing rank or expenditure");
        close(h, PassiveSkillEffects.miningYield(loaded, false), .5 / 21, "saved mastery lost its material effect");
        close(h, loaded.getDigSpeed(stone, loaded.blockPosition()), baseSpeed * 1.1, "saved mastery restored its old speed effect");
        var reset = SkillTrees.reset(loaded, SkillTrees.Skill.MINING);
        h.assertTrue(reset.success() && reset.amount() == 400 && MiningSkill.marks(loaded) == 1024
            && SkillTrees.available(loaded, SkillTrees.Skill.MINING) == 1024 && loaded.totalExperience == 173,
            "reset changed practice or failed to refund the actual historical expenditure");
        close(h, PassiveSkillEffects.miningYield(loaded, true), 0, "refund left pocket yield active");
        close(h, PassiveSkillEffects.miningYield(loaded, false), 0, "refund left mesh yield active");
        close(h, loaded.getDigSpeed(stone, loaded.blockPosition()), baseSpeed, "refund left Quarry Rhythm speed active");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void creativeSpectatorDeadAndFakePlayersReceiveNoMasteryYield(GameTestHelper h) {
        var player = actor(h); savedRanks(player, 20, 3);
        close(h, PassiveSkillEffects.miningYield(player, false), .25, "survival mastery fixture failed");
        for (var mode : new GameType[]{GameType.CREATIVE, GameType.SPECTATOR}) {
            player.setGameMode(mode);
            close(h, PassiveSkillEffects.miningYield(player, true), 0, mode + " received pocket passives");
            close(h, PassiveSkillEffects.miningYield(player, false), 0, mode + " received base-sift mastery");
        }
        player.setGameMode(GameType.SURVIVAL); player.setHealth(0);
        close(h, PassiveSkillEffects.miningYield(player, false), 0, "dead player received mastery");
        var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "MasteryFake"));
        savedRanks(fake, 20, 3);
        close(h, PassiveSkillEffects.miningYield(fake, true), 0, "fake player received pocket passives");
        close(h, PassiveSkillEffects.miningYield(fake, false), 0, "fake player received base-sift mastery");
        h.succeed();
    }
}
