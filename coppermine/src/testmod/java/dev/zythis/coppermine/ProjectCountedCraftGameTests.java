package dev.zythis.coppermine;

import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectCountedCraftGameTests {
    private static int address(ProjectTableEntity t,ItemStack sample){
        for(int i=ProjectTableEntity.GRID;i<ProjectTableEntity.GRID+t.drawerSlots();i++)
            if(ItemStack.isSameItemSameComponents(t.getItem(i),sample))return i;
        return -1;
    }
    private static int units(ProjectTableEntity t,ItemStack sample){int i=address(t,sample);return i<0?0:t.drawerCount(i);}
    private static void supply(GameTestHelper h,ProjectTableEntity t,int slot,ItemStack sample,int count){
        StorageMatrixGameTests.room(t,sample,count);
        while(count>0){
            int n=Math.min(count,sample.getMaxStackSize());
            h.assertTrue(t.depositDrawer(slot,sample.copyWithCount(n),false).isEmpty(),"fixture could not deposit "+sample);
            count-=n;
        }
    }
    @GameTest(template="test_room",timeoutTicks=100)
    public static void twoCraftPathsSpendOneNonstackableTypeThreeTimesPerCake(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;
        var dairy=ProjectTableGameTests.marked(Items.MILK_BUCKET,"West dairy",1);
        var spare=ProjectTableGameTests.marked(Items.MILK_BUCKET,"East dairy",1);
        Item[] recipe={Items.MILK_BUCKET,Items.MILK_BUCKET,Items.MILK_BUCKET,Items.SUGAR,Items.EGG,Items.SUGAR,Items.WHEAT,Items.WHEAT,Items.WHEAT};
        for(int i=0;i<9;i++)t.setItem(i,i<3?dairy.copy():new ItemStack(recipe[i]));
        var m=b.open(b.p);b.pin(m);for(int i=0;i<9;i++)t.setItem(i,ItemStack.EMPTY);
        supply(h,t,9,spare,5);supply(h,t,10,dairy,130);
        supply(h,t,11,new ItemStack(Items.EGG),40);supply(h,t,12,new ItemStack(Items.SUGAR),80);supply(h,t,13,new ItemStack(Items.WHEAT),120);
        h.assertTrue(t.getItem(10).getCount()==1&&t.drawerCount(10)==130,"fixture must have a legal one-unit view over 130 exact milk buckets");
        for(int i=0;i<40;i++){
            long rev=t.revision();var probe=ProjectAutoCraft.extract(t,1,true);
            h.assertTrue(probe.is(Items.CAKE)&&rev==t.revision(),"one legal stack view hid three available nonstackable ingredients");
            if((i&1)==0){
                var made=ProjectAutoCraft.extract(t,64,false);
                h.assertTrue(made.is(Items.CAKE)&&made.getCount()==1&&t.bufferedCraft().isEmpty(),"automated cake was not one paid batch");
            }else{
                b.sync(m);b.normal(m,b.p);b.cursor(m,Items.CAKE,1);m.setCarried(ItemStack.EMPTY);
            }
            h.assertTrue(units(t,dairy)==130-3*(i+1)&&units(t,spare)==5&&units(t,new ItemStack(Items.BUCKET))==3*(i+1),"milk, exact name, or bucket refunds changed at craft "+i);
        }
        h.assertTrue(units(t,new ItemStack(Items.BUCKET))==120&&t.getItem(address(t,new ItemStack(Items.BUCKET))).getCount()==16
                &&ItemStack.matches(t.pattern(0),dairy)&&ProjectAutoCraft.peek(t).isEmpty(),"paid buckets escaped their drawer or pattern became spendable");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=100)
    public static void fullRemainderTypeRefusesMachineButCanRefundAPlayer(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var m=b.open(b.p);
        b.item(4,Items.HONEY_BOTTLE,1);b.pin(m);t.setItem(4,ItemStack.EMPTY);
        supply(h,t,9,new ItemStack(Items.HONEY_BOTTLE),71);
        var types=new ItemStack[9+t.drawerSlots()];var counts=new int[types.length];
        types[10]=new ItemStack(Items.GLASS_BOTTLE);counts[10]=t.capacity(new ItemStack(Items.GLASS_BOTTLE))-1;t.commitCounted(types,counts,null);
        long r=t.revision();var saved=t.saveCustomOnly(h.getLevel().registryAccess());
        h.assertTrue(ProjectAutoCraft.extract(t,1,true).is(Items.SUGAR)&&r==t.revision()&&saved.equals(t.saveCustomOnly(h.getLevel().registryAccess())),"probe changed the full counts or ingredients");
        h.assertTrue(ProjectAutoCraft.extract(t,1,false).getCount()==1&&t.bufferedCraft().getCount()==2&&t.drawerCount(9)==70
                &&t.drawerCount(10)==t.capacity(new ItemStack(Items.GLASS_BOTTLE)),"first syrup payment wrong");
        h.assertTrue(ProjectAutoCraft.extract(t,64,false).getCount()==2,"paid residual sugar vanished");
        r=t.revision();saved=t.saveCustomOnly(h.getLevel().registryAccess());
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ProjectAutoCraft.extract(t,3,false).isEmpty()&&r==t.revision()&&saved.equals(t.saveCustomOnly(h.getLevel().registryAccess())),
                "full bottle group created a duplicate address or partially charged failed auto craft");
        int inventory=b.p.getInventory().countItem(Items.GLASS_BOTTLE);
        b.sync(m);b.normal(m,b.p);b.cursor(m,Items.SUGAR,3);
        h.assertTrue(t.drawerCount(9)==69&&t.drawerCount(10)==t.capacity(new ItemStack(Items.GLASS_BOTTLE))&&b.p.getInventory().countItem(Items.GLASS_BOTTLE)==inventory+1,
                "manual craft did not refund the one real bottle to its operator");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void lastOfThreeRefundsRollsBackEveryPriorReservation(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;
        Item[] pattern={Items.MILK_BUCKET,Items.MILK_BUCKET,Items.MILK_BUCKET,Items.SUGAR,Items.EGG,Items.SUGAR,Items.WHEAT,Items.WHEAT,Items.WHEAT};
        for(int i=0;i<9;i++)b.item(i,pattern[i],1);
        var m=b.open(b.p);b.pin(m);for(int i=0;i<9;i++)t.setItem(i,ItemStack.EMPTY);
        supply(h,t,9,new ItemStack(Items.MILK_BUCKET),8);supply(h,t,10,new ItemStack(Items.SUGAR),4);
        supply(h,t,11,new ItemStack(Items.EGG),2);supply(h,t,12,new ItemStack(Items.WHEAT),6);
        var types=new ItemStack[9+t.drawerSlots()];var counts=new int[types.length];
        types[13]=new ItemStack(Items.BUCKET);counts[13]=t.capacity(new ItemStack(Items.BUCKET))-2;t.commitCounted(types,counts,null);
        long before=t.revision();var stock=t.saveCustomOnly(h.getLevel().registryAccess());
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ProjectAutoCraft.extract(t,1,false).isEmpty()
                &&t.revision()==before&&t.saveCustomOnly(h.getLevel().registryAccess()).equals(stock),"blocked third refund spent some ingredients or silently kept the first two buckets");
        h.assertTrue(t.withdrawDrawer(13,1,false).is(Items.BUCKET)&&ProjectAutoCraft.extract(t,1,false).is(Items.CAKE)
                &&t.drawerCount(9)==5&&t.drawerCount(10)==2&&t.drawerCount(11)==1&&t.drawerCount(12)==3&&t.drawerCount(13)==t.capacity(new ItemStack(Items.BUCKET)),
                "making room for the final refund did not complete exactly one whole recipe");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void sortingMovesEntireGroupsAcrossPagesAndPreservesPaidWork(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;t.installDrawer(false);
        t.setItem(4,ProjectTableGameTests.marked(Items.OAK_LOG,"Grid",2));t.setPinned(true);
        var a=ProjectTableGameTests.marked(Items.PAPER,"First ledger",1);a.set(DataComponents.MAX_STACK_SIZE,7);
        var z=ProjectTableGameTests.marked(Items.PAPER,"Later ledger",1);z.set(DataComponents.MAX_STACK_SIZE,7);
        supply(h,t,14,a,140);supply(h,t,45,z,107);supply(h,t,50,new ItemStack(Items.COBBLESTONE),334);
        var paid=ProjectTableGameTests.marked(Items.OAK_PLANKS,"Already paid",3);t.setBufferedCraft(paid);
        var grid=t.getItem(4).copy();var pattern=t.pattern(4);
        h.assertTrue(ProjectDrawerSort.sort(t)&&t.getItem(9).is(Items.COBBLESTONE)&&t.drawerCount(9)==334
                &&ItemStack.isSameItemSameComponents(t.getItem(10),a)&&t.drawerCount(10)==140
                &&ItemStack.isSameItemSameComponents(t.getItem(11),z)&&t.drawerCount(11)==107,"sorting clipped, reordered equal item variants, or split a group");
        for(int i=12;i<9+t.drawerSlots();i++)h.assertTrue(t.drawerCount(i)==0,"sorting duplicated an old address "+i);
        long rev=t.revision();
        h.assertTrue(ProjectDrawerSort.sort(t)&&t.revision()==rev&&ItemStack.matches(t.getItem(4),grid)&&ItemStack.matches(t.pattern(4),pattern)
                &&ItemStack.matches(t.bufferedCraft(),paid),"already sorted state changed grid, pattern, paid batch or revision");
        h.succeed();
    }
}
