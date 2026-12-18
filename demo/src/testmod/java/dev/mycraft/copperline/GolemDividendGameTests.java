package dev.mycraft.copperline;

import static dev.mycraft.copperline.AdvancedWorksGameTests.item;
import static dev.mycraft.copperline.AdvancedWorksGameTests.put;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Golem bench dividends (#259). They are off on the GameTest server ({@link GolemDividendFixture}) so other golem tests
 * keep exact drawer counts; this batch turns them on for its own tests, which run apart from every other batch.
 */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class GolemDividendGameTests {
    private static final String BATCH = "golem_dividends";

    @BeforeBatch(batch = BATCH) public static void dividendsOn(ServerLevel level) { CopperlineConfig.GOLEM_CRAFT_DIVIDENDS.set(true); }
    @AfterBatch(batch = BATCH) public static void dividendsOff(ServerLevel level) { CopperlineConfig.GOLEM_CRAFT_DIVIDENDS.set(false); }

    private static SkillTrees.Node node(String id) { return SkillTrees.node(id).orElseThrow(); }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }

    /** The rank-one dividend table (BuilderSkill.workshopDividend at a bench), with each gift's count. */
    private static Map<Item, Integer> firstRankDividends() {
        return Map.of(item("create:shaft"), 4, item("create:cogwheel"), 2, Items.TORCH, 4, Items.ANDESITE, 3, item("create:andesite_alloy"), 1);
    }

    @GameTest(template = "test_room", timeoutTicks = 20, batch = BATCH)
    public static void dividendsRollThePlayersBenchOddsAndHoldAGiftWithoutRoom(GameTestHelper h) {
        var level = h.getLevel();
        // Which crafts count: the player's refusals of single-item unpacking and reversible packing apply.
        h.assertTrue(BuilderSkill.golemCraftCounts(level, WorkshopPlanner.producer(level, ResourceLocation.parse("minecraft:chest")))
                && BuilderSkill.golemCraftCounts(level, WorkshopPlanner.producer(level, ResourceLocation.parse("minecraft:torch")))
                && !BuilderSkill.golemCraftCounts(level, WorkshopPlanner.producer(level, ResourceLocation.parse("minecraft:oak_planks")))
                && !BuilderSkill.golemCraftCounts(level, WorkshopPlanner.producer(level, ResourceLocation.parse("minecraft:iron_block")))
                && !BuilderSkill.golemCraftCounts(level, null), "the crafts that pay dividends differ from the player's");

        // A first dividend within ten crafts, from the rank-one table, as a player's first is guaranteed.
        var fresh = new GolemSkills();
        var rand = RandomSource.create(2592);
        ItemStack[] got = {ItemStack.EMPTY};
        int crafts = 0;
        while (crafts < 10 && got[0].isEmpty()) { crafts++; BuilderSkill.golemDividend(fresh, rand, gift -> { got[0] = gift; return true; }); }
        h.assertTrue(!got[0].isEmpty() && firstRankDividends().getOrDefault(got[0].getItem(), -1) == got[0].getCount()
                && fresh.ledger(BuilderSkill.GOLEM_DIVIDENDS).equals(new GolemSkills.Ledger(true, 0)),
                "no rank-one dividend within ten crafts: " + got[0] + " after " + crafts);

        // A gift with no room is held as a player's is: nothing stored, and the next craft's roll is a sure find.
        var held = new GolemSkills();
        held.record(BuilderSkill.GOLEM_DIVIDENDS, new GolemSkills.Ledger(false, 9));
        h.assertTrue(!BuilderSkill.golemDividend(held, rand, gift -> false)
                && held.ledger(BuilderSkill.GOLEM_DIVIDENDS).equals(new GolemSkills.Ledger(false, 10)), "a dividend without room was lost or stored");
        h.assertTrue(BuilderSkill.golemDividend(held, rand, gift -> true)
                && held.ledger(BuilderSkill.GOLEM_DIVIDENDS).equals(new GolemSkills.Ledger(true, 0)), "the held dividend did not come on the next craft");

        // Bought nodes: Insight 5, Reserve 3 and Workshop Mastery 4 at 5,000 practice. Seeded rate against the player formula.
        var trained = new GolemSkills();
        trained.award(GolemSkills.Discipline.CRAFTING, 5000);
        h.assertTrue(trained.rank(node("building_craft")) == 5 && trained.rank(node("building_reserve")) == 3
                && trained.rank(node("building_workshop_mastery")) == 4 && trained.spent(SkillTrees.Skill.BUILDING) == 4584,
                "the Building nodes were bought out of order: " + trained.save());
        h.assertTrue(BuilderSkill.benchOdds(0) == 11 && BuilderSkill.benchOdds(5000) == 4, "the bench odds moved");
        trained.record(BuilderSkill.GOLEM_DIVIDENDS, new GolemSkills.Ledger(true, 0));
        double expected = 1.0 / 4 + .10 + .20 * 4 / 24;
        int finds = 0, rolls = 20000;
        for (int i = 0; i < rolls; i++) {
            trained.record(BuilderSkill.GOLEM_DIVIDENDS, new GolemSkills.Ledger(true, 0));
            if (BuilderSkill.golemDividend(trained, rand, gift -> true)) finds++;
        }
        h.assertTrue(Math.abs(finds / (double) rolls - expected) < .01, "dividend rate " + finds / (double) rolls + ", expected " + expected);

        // Workshop Reserve 3 adds 30% to what a dividend holds.
        var reserve = new GolemSkills();
        var tag = new net.minecraft.nbt.CompoundTag();
        var talents = new net.minecraft.nbt.CompoundTag();
        var ranks = new net.minecraft.nbt.CompoundTag();
        ranks.putInt("building_reserve", 3);
        talents.put("Spent", new net.minecraft.nbt.CompoundTag());
        talents.put("Ranks", ranks);
        tag.put(GolemSkills.TALENTS, talents);
        reserve.load(tag);
        h.assertTrue(near(reserve.talent("building_reserve"), .30), "fixture ranks did not load");
        long[] items = new long[2];
        for (int pass = 0; pass < 2; pass++) {
            var who = pass == 0 ? new GolemSkills() : reserve;
            var roll = RandomSource.create(25920);
            for (int i = 0; i < 20000; i++) {
                who.record(BuilderSkill.GOLEM_DIVIDENDS, new GolemSkills.Ledger(false, 9));
                int p = pass;
                BuilderSkill.golemDividend(who, roll, gift -> { items[p] += gift.getCount(); return true; });
            }
        }
        double ratio = items[1] / (double) items[0];
        h.assertTrue(Math.abs(ratio - 1.30) < .03, "Workshop Reserve 3 changed dividend yield by " + ratio + ", expected 1.30");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 400, batch = BATCH)
    public static void anArtisansCraftPaysItsDividendIntoTheWorkshopDrawer(GameTestHelper h) {
        var t = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var g = ArtisanGolemGameTests.artisan(h, t, Direction.NORTH);
        put(t, "minecraft:oak_planks", 8);
        // Nine dry crafts: the tenth is the guaranteed first dividend.
        g.skills().record(BuilderSkill.GOLEM_DIVIDENDS, new GolemSkills.Ledger(false, 9));
        g.select(new ItemStack(Items.CHEST), null);
        h.succeedWhen(() -> {
            h.assertTrue(t.countItem(Items.CHEST) >= 1, "waiting for a chest · " + g.status());
            h.assertTrue(g.skills().ledger(BuilderSkill.GOLEM_DIVIDENDS).equals(new GolemSkills.Ledger(true, 0)),
                    "the dividend was not recorded: " + g.skills().ledger(BuilderSkill.GOLEM_DIVIDENDS));
            long gifts = firstRankDividends().entrySet().stream().filter(e -> t.countItem(e.getKey()) == e.getValue()).count();
            h.assertTrue(gifts == 1, "the drawer should hold one rank-one dividend");
        });
    }
}
