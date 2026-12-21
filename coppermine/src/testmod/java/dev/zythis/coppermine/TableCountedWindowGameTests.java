package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class TableCountedWindowGameTests {
    @GameTest(template="test_room",timeoutTicks=80)
    public static void rawVanillaRollbackAndWindowReplacementPreserveDeepReserves(GameTestHelper h){
        var t=new ProjectTableGameTests.Bench(h).table;
        t.depositDrawer(9,new ItemStack(Items.IRON_INGOT,64),false);
        t.depositDrawer(9,new ItemStack(Items.IRON_INGOT,64),false);
        // Vanilla's failed hopper transfer restores the count directly on the original live reference.
        var old=t.getItem(9);int n=old.getCount();var removed=t.removeItem(9,1);old.setCount(n);
        h.assertTrue(removed.getCount()==1&&t.drawerCount(9)==128,"failed hopper transfer lost or duplicated iron");
        var handling=t.getItem(9);handling.shrink(3);t.setChanged();
        h.assertTrue(t.drawerCount(9)==125&&t.countItem(Items.IRON_INGOT)==125,"raw Container shrink ignored");
        t.setItem(9,new ItemStack(Items.COPPER_INGOT,4));
        h.assertTrue(t.getItem(9).is(Items.COPPER_INGOT)&&t.drawerCount(9)==4&&t.countItem(Items.IRON_INGOT)==61,"replacing the displayed stack erased hidden reserve");
        var tool=new ItemStack(Items.STONE_AXE);tool.set(DataComponents.CUSTOM_NAME,Component.literal("work axe"));
        t.depositDrawer(12,tool.copy(),false);t.depositDrawer(12,tool.copy(),false);
        old=t.getItem(12);n=old.getCount();removed=t.removeItem(12,1);old.setCount(n);t.setItem(12,old);
        h.assertTrue(t.drawerCount(12)==2&&ItemStack.matches(removed,tool)&&t.withdrawDrawer(12,99,true).getCount()==1,"nonstackable vanilla rollback failed or leaked oversize stack");
        var plain=new ItemStack(Items.PAPER,20);var named=plain.copy();named.set(DataComponents.CUSTOM_NAME,Component.literal("manifest"));
        t.depositDrawer(16,plain,false);t.depositDrawer(17,named,false);
        var borrowedPlain=t.getItem(16);var borrowedNamed=t.getItem(17);
        borrowedPlain.set(DataComponents.CUSTOM_NAME,Component.literal("manifest"));borrowedNamed.shrink(5);
        h.assertTrue(t.drawerCount(16)==0&&t.drawerCount(17)==35,"a raw component merge overwrote a second borrowed stack's concurrent quantity delta");h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void aFullGroupCannotSpillIntoASecondAddressOrLoseOtherKinds(GameTestHelper h){
        var t=new ProjectTableGameTests.Bench(h).table;var keys=new ItemStack[t.getContainerSize()];var nums=new int[keys.length];
        for(int i=9;i<keys.length;i++){var part=new ItemStack(Items.PAPER);part.set(DataComponents.CUSTOM_NAME,Component.literal("batch "+i));
            keys[i]=part;nums[i]=i==9?t.capacity(new ItemStack(Items.PAPER)):1;}
        t.commitCounted(keys,nums,null);var full=keys[9];var ref=new ProjectTableItemPort(t,Direction.NORTH);
        h.assertTrue(ItemStack.matches(ref.insertItem(2,full.copy(),false),full)&&t.drawerCount(9)==t.capacity(new ItemStack(Items.PAPER)),"full exact group overflowed");
        boolean rejected=false;try{t.setItem(9,new ItemStack(Items.BRICK));}catch(IllegalStateException expected){rejected=true;}
        h.assertTrue(rejected&&t.drawerCount(9)==t.capacity(new ItemStack(Items.PAPER))&&t.countItem(Items.BRICK)==0,"impossible raw replacement damaged stock");
        keys=new ItemStack[t.getContainerSize()];nums=new int[keys.length];keys[3]=new ItemStack(Items.BRICK);nums[3]=1;keys[10]=full.copy();nums[10]=20;
        rejected=false;try{t.commitCounted(keys,nums,new ItemStack(Items.TORCH));}catch(IllegalArgumentException expected){rejected=true;}
        h.assertTrue(rejected&&t.getItem(3).isEmpty()&&t.bufferedCraft().isEmpty()&&t.drawerCount(10)==1,"duplicate group leaked a partial transaction");
        ref.extractItem(0,64,false);
        h.assertTrue(ref.insertItem(1,full.copyWithCount(64),true).isEmpty()&&t.drawerCount(9)==t.capacity(new ItemStack(Items.PAPER))-64,"simulated fill changed the reserve");
        h.assertTrue(ref.insertItem(1,full.copyWithCount(64),false).isEmpty()&&t.drawerCount(9)==t.capacity(new ItemStack(Items.PAPER)),"cross-address refill lost stock");
        t.setItem(10,ItemStack.EMPTY);h.assertTrue(!t.canPlaceItemThroughFace(10,full,Direction.NORTH),"vanilla whole-stack placement into spare address could overflow a full group");
        h.succeed();
    }
}
