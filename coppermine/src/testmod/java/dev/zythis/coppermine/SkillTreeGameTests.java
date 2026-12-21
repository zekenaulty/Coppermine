package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Purchases exercise old-save migration, native player persistence, menu transport and server-owned payment. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SkillTreeGameTests {
    /** Keep all eight practice-funded disciplines under the original allocation/refund contract. */
    private static java.util.List<SkillTrees.Skill> disciplines() {
        return java.util.Arrays.stream(SkillTrees.Skill.values()).filter(skill -> skill != SkillTrees.Skill.GENERAL).toList();
    }
    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "SkillLearner"));
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false);
        return player;
    }
    private static void earned(ServerPlayer player, SkillTrees.Skill skill, long amount) {
        if (skill == SkillTrees.Skill.EXPLORATION) {
            var atlas = Copperline.child(Copperline.data(player), "TravelAtlas");
            atlas.putLong("Charted", amount / 4); atlas.putLong("Discoveries", 0);
        } else Copperline.child(Copperline.data(player), skill.ledger()).putLong("Marks", amount);
    }
    private static SkillTrees.Node node(String id) { return SkillTrees.node(id).orElseThrow(); }
    private static void buy(GameTestHelper h, ServerPlayer player, String id) {
        var result = SkillTrees.purchase(player, id);
        h.assertTrue(result.success(), "purchase failed for " + id + ": " + result.message());
    }
    private static void openBranches(GameTestHelper h, ServerPlayer player, SkillTrees.Skill skill) {
        var nodes = SkillTrees.nodes(skill);
        buy(h, player, nodes.get(0).id()); buy(h, player, nodes.get(0).id());
        buy(h, player, nodes.get(1).id()); buy(h, player, nodes.get(1).id());
        buy(h, player, nodes.get(2).id()); buy(h, player, nodes.get(3).id());
    }
    private static CompoundTag allocation(ServerPlayer player, SkillTrees.Skill skill) {
        return Copperline.child(Copperline.child(Copperline.data(player), "SkillTrees"), skill.id());
    }

    @GameTest(template="test_room")
    public static void oldTradePracticeFundsPurchasesWithoutDemotingUnlocksOrSpendingVanillaXp(GameTestHelper h) {
        var player = actor(h);
        earned(player, SkillTrees.Skill.MINING, 14336); earned(player, SkillTrees.Skill.HARVEST, 128);
        player.giveExperiencePoints(315); long money = MiningShop.points(player); int rank = MiningSkill.rank(player);
        h.assertTrue(!Copperline.data(player).contains("SkillTrees") && SkillTrees.available(player, SkillTrees.Skill.MINING) == 14336,
            "reading an old skill failed to grant its existing practice budget");
        buy(h, player, "mining_rhythm"); buy(h, player, "mining_rhythm"); buy(h, player, "mining_deep_work");
        h.assertTrue(SkillTrees.spent(player, SkillTrees.Skill.MINING) == 136
            && SkillTrees.available(player, SkillTrees.Skill.MINING) == 14200 && MiningSkill.marks(player) == 14336
            && MiningSkill.rank(player) == rank && MiningShop.holds(player, "mining:9")
            && MiningShop.points(player) == money && SkillTrees.available(player, SkillTrees.Skill.HARVEST) == 128,
            "allocation changed lifetime rank, an existing rank gate, another tree's balance or currency XP");
        TradeRanks.add(Copperline.child(Copperline.data(player), "Mining"), 7);
        h.assertTrue(SkillTrees.available(player, SkillTrees.Skill.MINING) == 14207,
            "a later legacy/commission award was not available without migrating or intercepting the award path");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void prerequisiteRoutesAndLifetimeGatesRejectAtomicallyThenOpenMastery(GameTestHelper h) {
        var player = actor(h); earned(player, SkillTrees.Skill.COMBAT, 127);
        buy(h, player, "combat_slayer"); buy(h, player, "combat_slayer");
        var before = Copperline.data(player).copy();
        var locked = SkillTrees.purchase(player, "combat_execution");
        h.assertTrue(!locked.success() && locked.message().contains("128") && before.equals(Copperline.data(player)),
            "a lifetime gate spent points or failed to explain the required XP");
        earned(player, SkillTrees.Skill.COMBAT, 1024); buy(h, player, "combat_execution");
        long spent = SkillTrees.spent(player, SkillTrees.Skill.COMBAT);
        locked = SkillTrees.purchase(player, "combat_mastery");
        h.assertTrue(!locked.success() && locked.message().contains("Extra Hearts")
            && SkillTrees.spent(player, SkillTrees.Skill.COMBAT) == spent,
            "strength bypassed the heart prerequisite");
        buy(h, player, "combat_guard"); buy(h, player, "combat_guard"); buy(h, player, "combat_recovery");
        earned(player, SkillTrees.Skill.COMBAT, 16000);
        for (int i = 0; i < 20; i++) buy(h, player, "combat_hearts");
        buy(h, player, "combat_mastery");
        h.assertTrue(SkillTrees.rank(player, "combat_mastery") == 1 && SkillTrees.spent(player, SkillTrees.Skill.COMBAT) == 13840,
            "two visible routes did not unlock and charge the mastery rank exactly once");
        var empty = actor(h); earned(empty, SkillTrees.Skill.MINING, 24); buy(h, empty, "mining_rhythm");
        before = Copperline.data(empty).copy(); locked = SkillTrees.purchase(empty, "mining_rhythm");
        h.assertTrue(!locked.success() && locked.message().contains("48") && before.equals(Copperline.data(empty)),
            "an unaffordable next rank was free, partial, or quoted the wrong price");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void eachSkillHasItsOwnBudgetAndExplorationDerivesFromUniqueAtlasEvidence(GameTestHelper h) {
        var player = actor(h);
        for (var skill : disciplines()) earned(player, skill, 2000);
        var atlas = Copperline.child(Copperline.data(player), "TravelAtlas");
        atlas.putLong("Discoveries", 3);
        h.assertTrue(SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == 2048,
            "existing charted chunks and surveyed sites did not both contribute their documented XP");
        for (var skill : disciplines()) {
            long available = SkillTrees.available(player, skill);
            buy(h, player, SkillTrees.nodes(skill).get(0).id());
            h.assertTrue(SkillTrees.available(player, skill) == available - 24, "purchase did not debit its own tree");
        }
        for (var skill : disciplines())
            h.assertTrue(SkillTrees.spent(player, skill) == 24, "another skill's purchase changed this tree's expenditure");
        long available = SkillTrees.available(player, SkillTrees.Skill.EXPLORATION);
        h.assertTrue(ExplorationSkill.visit(atlas, "test:skill_tree", 193, -147)
            && !ExplorationSkill.visit(atlas, "test:skill_tree", 193, -147)
            && SkillTrees.available(player, SkillTrees.Skill.EXPLORATION) == available + 4,
            "charting the same chunk twice minted duplicate skill XP");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void fullRefundRemovesEveryDependentRankWithoutHealingOrTouchingOtherSkills(GameTestHelper h) {
        var player = actor(h); earned(player, SkillTrees.Skill.COMBAT, 4000); earned(player, SkillTrees.Skill.MINING, 100);
        buy(h, player, "mining_rhythm"); openBranches(h, player, SkillTrees.Skill.COMBAT);
        buy(h, player, "combat_hearts"); buy(h, player, "combat_hearts");
        long spent = SkillTrees.spent(player, SkillTrees.Skill.COMBAT);
        player.setHealth(10);
        var result = SkillTrees.reset(player, SkillTrees.Skill.COMBAT);
        h.assertTrue(result.success() && result.amount() == spent && spent == 464
            && SkillTrees.available(player, SkillTrees.Skill.COMBAT) == 4000
            && SkillTrees.spent(player, SkillTrees.Skill.MINING) == 24 && SkillTrees.rank(player, "mining_rhythm") == 1,
            "refund lost paid XP, minted practice, or reset another skill");
        for (var node : SkillTrees.nodes(SkillTrees.Skill.COMBAT)) h.assertTrue(SkillTrees.rank(player, node) == 0, "dependent rank survived a full refund");
        h.assertTrue(player.getHealth() == 10 && player.getAttributeValue(Attributes.MAX_HEALTH) == 20,
            "refunding maximum health healed the player or left a stale attribute");
        h.assertTrue(!SkillTrees.reset(player, SkillTrees.Skill.COMBAT).success(), "an empty tree refunded a second time");
        openBranches(h, player, SkillTrees.Skill.COMBAT); buy(h, player, "combat_hearts");
        h.assertTrue(player.getHealth() == 10, "repurchasing maximum health healed the player");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void savedPlayerAndNativeDeathRestoreKeepAllocationsAndLifetimePractice(GameTestHelper h) {
        var player = actor(h); earned(player, SkillTrees.Skill.MARKSMANSHIP, 4000);
        openBranches(h, player, SkillTrees.Skill.MARKSMANSHIP); buy(h, player, "marksmanship_mastery");
        player.giveExperiencePoints(200);
        var stored = player.saveWithoutId(new CompoundTag());
        var loaded = actor(h); loaded.load(stored);
        var clone = CopperlineGameTests.actor(h.getLevel(), player.getGameProfile()); clone.restoreFrom(player, false);
        for (var restored : new ServerPlayer[]{loaded, clone}) {
            h.assertTrue(SkillTrees.earned(restored, SkillTrees.Skill.MARKSMANSHIP) == 4000
                && SkillTrees.spent(restored, SkillTrees.Skill.MARKSMANSHIP) == 400
                && SkillTrees.available(restored, SkillTrees.Skill.MARKSMANSHIP) == 3600
                && SkillTrees.rank(restored, "marksmanship_mastery") == 1,
                "native player persistence lost or duplicated the allocation ledger");
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void menuPreservesLongXpAndLargeMasteryRanksAcrossVanillaShortDataFields(GameTestHelper h) {
        var player = actor(h); earned(player, SkillTrees.Skill.MINING, Long.MAX_VALUE - 12345);
        var data = allocation(player, SkillTrees.Skill.MINING); long spent = (1L << 44) + 65539;
        data.putLong("Spent", spent); Copperline.child(data, "Ranks").putInt("mining_mastery", 65539);
        var server = new SkillTreeMenu(17, player.getInventory(), SkillTrees.Skill.MINING);
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        wire.writeVarInt(SkillTrees.Skill.MINING.ordinal());
        var mirror = new SkillTreeMenu(17, player.getInventory(), wire); wire.release();
        server.addSlotListener(new ContainerListener() {
            @Override public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) {}
            @Override public void dataChanged(AbstractContainerMenu menu, int field, int value) { mirror.setData(field, (short)value); }
        });
        server.broadcastChanges();
        h.assertTrue(mirror.earned(SkillTrees.Skill.MINING) == Long.MAX_VALUE - 12345
            && mirror.spent(SkillTrees.Skill.MINING) == spent
            && mirror.available(SkillTrees.Skill.MINING) == Long.MAX_VALUE - 12345 - spent
            && mirror.rank("mining_mastery") == 65539,
            "the native short transport truncated or signed an XP total or repeatable rank");
        data.putLong("Spent", spent + 24); server.broadcastChanges();
        h.assertTrue(mirror.spent(SkillTrees.Skill.MINING) == spent + 24,
            "the open screen did not receive a later balance change");
        player.containerMenu = mirror;
        h.assertTrue(!mirror.clickMenuButton(player, node("mining_rhythm").index()) && SkillTrees.rank(player, "mining_rhythm") == 0,
            "a client-only mirror executed a purchase");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void menuRejectsWrongOwnerStaleMenuAndOutOfRangeButtonsBeforeAnyPayment(GameTestHelper h) {
        var player = actor(h); var other = actor(h); earned(player, SkillTrees.Skill.MINING, 1000);
        var menu = new SkillTreeMenu(19, player.getInventory(), SkillTrees.Skill.MINING);
        other.containerMenu = menu;
        h.assertTrue(!menu.clickMenuButton(other, 0), "a different player controlled the owner's skill menu");
        h.assertTrue(!menu.clickMenuButton(player, 0), "a stale menu accepted a purchase after closing");
        player.containerMenu = menu;
        for (int button : new int[]{-1, SkillTrees.nodes().size(), SkillTreeMenu.RESET_BASE - 1, SkillTreeMenu.RESET_BASE + SkillTrees.Skill.values().length, Integer.MAX_VALUE})
            h.assertTrue(!menu.clickMenuButton(player, button), "an unknown button mutated a skill");
        h.assertTrue(SkillTrees.spent(player, SkillTrees.Skill.MINING) == 0, "rejected menu requests changed expenditure");
        h.assertTrue(menu.clickMenuButton(player, node("mining_rhythm").index())
            && SkillTrees.spent(player, SkillTrees.Skill.MINING) == 24 && SkillTrees.rank(player, "mining_rhythm") == 1,
            "a legitimate current-menu purchase did not debit and allocate together");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void finiteDamageCapsAndRepeatableMasteryCannotOverflowIntoCheapOrFreeRanks(GameTestHelper h) {
        var player = actor(h); earned(player, SkillTrees.Skill.COMBAT, Long.MAX_VALUE);
        for (int i = 0; i < 5; i++) buy(h, player, "combat_slayer");
        long spent = SkillTrees.spent(player, SkillTrees.Skill.COMBAT);
        h.assertTrue(!SkillTrees.purchase(player, "combat_slayer").success()
            && SkillTrees.spent(player, SkillTrees.Skill.COMBAT) == spent
            && Math.abs(SkillTrees.value(player, "combat_slayer") - .15) < .0000001,
            "the early damage node remained an unlimited sink or exceeded its advertised cap");
        var mastery = node("combat_mastery");
        h.assertTrue(mastery.nextCost(0) == 128 && mastery.nextCost(1) == 512 && mastery.nextCost(2) == 1152
            && mastery.value(2) - mastery.value(1) == 1
            && mastery.value(Integer.MAX_VALUE) == HeartProgress.MAX_TIER,
            "strength lost its quadratic prices or bounded linear gains");
        var data = allocation(player, SkillTrees.Skill.COMBAT); var ranks = Copperline.child(data, "Ranks");
        ranks.putInt("combat_execution", 1); ranks.putInt("combat_recovery", 1); ranks.putInt("combat_mastery", 1_000_000_000);
        var before = data.copy();
        h.assertTrue(mastery.nextCost(1_000_000_000) == SkillTrees.UNPAYABLE
            && !SkillTrees.purchase(player, "combat_mastery").success() && before.equals(data),
            "an overflowing mastery price became purchasable or changed the saved allocation");
        ranks.putInt("combat_mastery", Integer.MAX_VALUE); before = data.copy();
        h.assertTrue(!SkillTrees.purchase(player, "combat_mastery").success() && before.equals(data),
            "maximum saved rank wrapped to a free negative rank");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void malformedCountersUnknownNodesAndIneligibleActorsCannotMintOrSpendPractice(GameTestHelper h) {
        var player = actor(h); earned(player, SkillTrees.Skill.MINING, -12);
        allocation(player, SkillTrees.Skill.MINING).putLong("Spent", -50);
        h.assertTrue(SkillTrees.available(player, SkillTrees.Skill.MINING) == 0
            && !SkillTrees.purchase(player, "mining_rhythm").success()
            && !SkillTrees.purchase(player, "unknown_passive").success()
            && !SkillTrees.purchase(player, null).success(),
            "malformed counters or unknown nodes created credit or escaped validation");
        var atlas = Copperline.child(Copperline.data(player), "TravelAtlas");
        atlas.putLong("Charted", Long.MAX_VALUE); atlas.putLong("Discoveries", Long.MAX_VALUE);
        h.assertTrue(SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == Long.MAX_VALUE,
            "old atlas counters overflowed into negative or low XP");
        h.assertTrue(ExplorationSkill.visit(atlas, "test:saturated_atlas", 71, -39)
            && ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM,
                h.absolutePos(new net.minecraft.core.BlockPos(6, 6, 6)), "saturated survey")
            && atlas.getLong("Charted") == Long.MAX_VALUE && atlas.getLong("Discoveries") == Long.MAX_VALUE
            && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == Long.MAX_VALUE,
            "the next actual charted chunk or surveyed site wrapped a saturated lifetime counter");
        earned(player, SkillTrees.Skill.MINING, 1000); player.setGameMode(GameType.CREATIVE);
        h.assertTrue(!SkillTrees.purchase(player, "mining_rhythm").success(), "creative allocation was accepted");
        player.setGameMode(GameType.SPECTATOR);
        h.assertTrue(!SkillTrees.purchase(player, "mining_rhythm").success(), "spectator allocation was accepted");
        var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "FakeSkillLearner"));
        earned(fake, SkillTrees.Skill.MINING, 1000);
        h.assertTrue(!SkillTrees.purchase(fake, "mining_rhythm").success(), "fake player allocated passive ranks");
        player.setGameMode(GameType.SURVIVAL); player.setHealth(0);
        h.assertTrue(!SkillTrees.purchase(player, "mining_rhythm").success(), "dead player allocated passive ranks");
        h.succeed();
    }
}
