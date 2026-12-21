package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The workbench progression readout (#140) reads station practice and the viewer's own ranks from synced menu data. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationProgressGameTests {
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void workbenchSyncsStationPracticeViewerRanksAndTheBonus(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        var menu = bench.open(bench.p);
        h.assertTrue(menu.stationLevel() == 1 && menu.stationXp() == 0 && !menu.diamondBonus(), "a fresh table showed progress");
        for (int trade = 0; trade < ProjectTableMenu.TRADES; trade++) {
            int expected = StationPractice.Trade.values()[trade].rank(bench.p);
            h.assertTrue(menu.tradeRank(trade) == expected, "viewer rank for " + ProjectTableMenu.tradeKey(trade) + " was " + menu.tradeRank(trade));
        }
        var saved = new CompoundTag();
        var practice = new CompoundTag();
        practice.putInt("MINING", 700);
        practice.putInt("HARVEST", 40);
        practice.putInt("BUILDING", 0);
        saved.put("StationPractice", practice);
        t.practice.load(saved);
        menu.broadcastChanges();
        h.assertTrue(menu.stationXp() == 740 && menu.tradeXp(ProjectTableMenu.MINING) == 700, "practice did not reach the menu");
        h.assertTrue(menu.stationLevel() == 1 + 740 / ProjectTableMenu.LEVEL_XP && menu.diamondBonus(), "level or bonus was wrong");
        h.assertTrue(menu.diamondPercent() > 0, "the bonus chance was not synced");
        h.assertTrue(ProjectTableMenu.practicePoints(0) == 1 && ProjectTableMenu.practicePoints(25) == 3
                && ProjectTableMenu.practicePoints(99) == 5, "practice per craft does not follow the rank");
        int before = t.practice.total();
        t.practice.craft(new ItemStack(Items.BREAD), 2, null);
        h.assertTrue(t.practice.total() == before + 2, "an unranked craft should add one practice per run");
        h.succeed();
    }
}
