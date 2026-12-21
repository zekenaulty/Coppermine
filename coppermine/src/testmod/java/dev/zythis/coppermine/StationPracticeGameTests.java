package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class StationPracticeGameTests {
    @GameTest(template="test_room",timeoutTicks=80)
    public static void onlyPaidCraftsTrainTheStation(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var m=b.open(b.p);
        b.item(0,Items.OAK_LOG,1);
        b.sync(m);b.sync(m);
        h.assertTrue(b.table.practice.total()==0,"preview trained station");
        b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,4);
        h.assertTrue(b.table.practice.xp(StationPractice.Trade.BUILDING)==1,"expected one run for four planks");
        b.table.practice.craft(new ItemStack(Items.APPLE),127,null);
        b.sync(m);
        h.assertTrue(m.stationLevel()==2&&b.table.practice.xp(StationPractice.Trade.HARVEST)==127,"food fallback or level incorrect");
        Copperline.child(Copperline.data(b.p),"Building").putLong("Marks",TradeRanks.START[39]);
        b.table.practice.craft(new ItemStack(Items.OAK_PLANKS),1,b.p);
        h.assertTrue(b.table.practice.total()==133,"maximum rank should add four bonus XP");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void diamondRequiresBothMasteriesAndASuccessfulRoll(GameTestHelper h){
        var p=new StationPractice();
        var torch=new ItemStack(Items.TORCH);
        p.craft(torch,127,null);
        p.craft(new ItemStack(Items.OAK_PLANKS),385,null);
        h.assertTrue(p.bonus(0,1).isEmpty(),"level alone enabled diamond");
        p.craft(torch,1,null);
        h.assertTrue(p.bonus(0,0).isEmpty()&&p.bonus(.0001,.0001).isEmpty(),"chance boundary incorrect");
        h.assertTrue(p.bonus(.000099,.0001).is(Items.DIAMOND),"eligible roll failed");
        var low=new StationPractice();
        low.craft(torch,511,null);
        h.assertTrue(low.bonus(0,1).isEmpty(),"Mining alone enabled diamond");
        low.craft(torch,1,null);
        h.assertTrue(low.bonus(0,1).is(Items.DIAMOND),"level five should enable diamond");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void upgradedStationHoldsOneDiamondAcrossBlockedWashReload(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var regs=h.getLevel().registryAccess();
        b.table.practice.craft(new ItemStack(Items.TORCH),512,null);
        var upgraded=RefineryUpgrade.combine(regs,b.table.saveCustomOnly(regs),java.util.List.of()).orElseThrow();
        var plant=AdvancedWorksGameTests.plant(h,new net.minecraft.core.BlockPos(3,3,3),32);
        var table=plant.table();
        table.loadAdditional(upgraded,regs);
        h.assertTrue(table.practice.unlocked(),"placed upgrade lost mastery");
        AdvancedWorksGameTests.put(table,"coppermine:iron_fines_pile",1);
        RefineryOverflowGameTests.fillGroups(table,1);
        plant.wash(32,1);
        plant.wash(100000,1);
        h.assertTrue(table.countItem(Items.DIAMOND)==0,"blocked batch split");
        var saved=new net.minecraft.nbt.CompoundTag();
        plant.writeModule(saved,regs);
        h.assertTrue(saved.contains("WashProducts"),"blocked wash was discarded");
        plant.readModule(saved,regs);
        table.setItem(ProjectTableEntity.GRID+1,ItemStack.EMPTY);
        plant.wash(100000,0);
        plant.wash(100000,0);
        h.assertTrue(table.countItem(Items.DIAMOND)==1&&table.practice.total()==512,"bonus lost, rerolled or earned XP");
        h.succeed();
    }
}
