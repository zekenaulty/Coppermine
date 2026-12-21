package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MiningProfileGameTests {
    private MiningProfileGameTests() {}

    @GameTest(template = "test_room")
    public static void lowerRewardRankDoesNotEraseWorkerPracticeOrCertifyAnIdleOperator(GameTestHelper h) {
        var normal = ProgressionConfig.defaults(IndustrialProfile.NORMAL);
        var easy = ProgressionConfig.defaults(IndustrialProfile.EASY);
        h.assertTrue(ProgressionConfig.mining(h.getLevel().getServer()).equals(normal), "unexpected fresh server profile");
        var skills = new GolemSkills();
        skills.award(GolemSkills.Discipline.MINING, 624500);
        var player = IntegratedKilnGameTests.actor(h, h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        var table = MiningPockets.worker(player, skills);
        h.assertTrue(table.rank() == 1 && easy.effectiveRank(40,1) == 40 && normal.effectiveRank(1,40) == 1,
                "operator or worker limit failed");
        var held = new MiningSkill.GolemPocket(new ItemStack(Items.DIAMOND, 2), new GolemSkills.Ledger(true, 0));
        var safe = MiningSkill.heldPocket(held, skills, player);
        h.assertTrue(safe.gift().is(Items.COAL) && safe.ledger().equals(held.ledger())
                && safe == MiningSkill.heldPocket(safe, skills, player), "retry changed the ledger or kept a classic diamond");
        var rng = RandomSource.create(376);
        for (int i = 0; i < 1000; i++) {
            var reward = table.roll(rng, false, .3);
            h.assertTrue(table.allows(reward) && (reward.is(Items.ANDESITE) || reward.is(Items.COAL)
                    || reward.is(Items.FLINT) || reward.is(Items.IRON_NUGGET) || reward.is(AllItems.COPPER_NUGGET.get())
                    || reward.is(AllItems.ZINC_NUGGET.get())), "capped worker jumped a tier");
        }
        h.assertTrue(MiningSkill.marks(player) == 0 && skills.experience(GolemSkills.Discipline.MINING) == 624500,
                "sampling changed operator or worker practice");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void miningProfilesKeepClassicDrawsAndSeparateProofFromRank(GameTestHelper h) {
        var easy = ProgressionConfig.defaults(IndustrialProfile.EASY);
        var normal = ProgressionConfig.defaults(IndustrialProfile.NORMAL);
        var expert = ProgressionConfig.defaults(IndustrialProfile.EXPERT);
        var extreme = ProgressionConfig.defaults(IndustrialProfile.EXTREME);
        var classic = new MiningPockets(easy, 40, true, false, false);
        var rng = RandomSource.create(376);
        var control = RandomSource.create(376);
        for (int i = 0; i < 800; i++)
            h.assertTrue(ItemStack.matches(classic.roll(rng, false, 0), MiningSkill.supply(control, 10)),
                    "Easy no longer follows the original supply table");
        h.assertTrue(!normal.raw(3) && normal.raw(4) && !normal.minerals(5) && normal.minerals(6)
                && !normal.gold(6) && normal.gold(7) && !normal.diamond(10) && normal.diamond(11)
                && !expert.gold(8) && expert.gold(9) && !expert.diamond(14) && expert.diamond(15)
                && expert.requireProof() && !normal.requireProof() && !extreme.raw(40) && !extreme.minerals(40)
                && !extreme.gold(40) && !extreme.diamond(40), "rank boundaries or processing-only mode changed");
        var fines = new ItemStack(BuiltInRegistries.ITEM.get(Copperline.id("gold_fines")));
        var dust = new ItemStack(BuiltInRegistries.ITEM.get(Copperline.id("coal_dust")));
        var worker = new MiningPockets(normal, 40, true, true, true);
        var locked = new MiningPockets(normal, 40, true, false, false);
        h.assertTrue(worker.allows(fines) && worker.allows(dust) && !locked.allows(fines)
                && !locked.allows(dust) && !worker.allows(new ItemStack(Items.DIAMOND))
                && !worker.allows(new ItemStack(Items.GOLD_NUGGET)), "proof accepted a finished or unearned item");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void miningBonusRatesArePerPocketNotPerStrokeOrExtraItem(GameTestHelper h) {
        var normal = ProgressionConfig.defaults(IndustrialProfile.NORMAL);
        var hand = new MiningPockets(normal, 11, false, true, true);
        var worker = new MiningPockets(normal, 11, true, true, true);
        var fines = BuiltInRegistries.ITEM.get(Copperline.id("gold_fines"));
        var dust = BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
        int gold = 0, diamonds = 0, processed = 0, fuel = 0;
        var random = RandomSource.create(376L);
        for (int i = 0; i < 16384; i++) {
            var gift = hand.roll(random, false, .8);
            if (gift.is(Items.GOLD_NUGGET)) gold += gift.getCount();
            if (gift.is(Items.DIAMOND)) diamonds += gift.getCount();
            var cargo = worker.roll(random, false, .3);
            if (cargo.is(fines)) processed += cargo.getCount();
            if (cargo.is(dust)) fuel += cargo.getCount();
            if (cargo.is(Items.DIAMOND) || cargo.is(Items.GOLD_NUGGET)
                    || hand.roll(random, true, .8).is(Items.DIAMOND)) h.fail("automated or panned finished gem");
        }
        h.assertTrue(Math.abs(gold - 585) < 110 && Math.abs(diamonds - 128) < 50
                && Math.abs(processed - 585) < 110 && Math.abs(fuel - 1092) < 160,
                "expected single rare finds, got " + gold + "/" + diamonds + "/" + processed + "/" + fuel);
        h.succeed();
    }
}
