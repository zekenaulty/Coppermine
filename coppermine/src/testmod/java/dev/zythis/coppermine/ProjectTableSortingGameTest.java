package dev.zythis.coppermine;

import invtweaks.util.QuickStack;
import invtweaks.util.Sorting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectTableSortingGameTest {
    private static List<ItemStack> copy(Container inventory,int start,int end) {
        var stacks=new ArrayList<ItemStack>();
        for(int i=start;i<end;i++) stacks.add(inventory.getItem(i).copy());
        return stacks;
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void sortOnlyProjectDrawer(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);
        var t=b.table; var p=b.p;
        t.setItem(4,ProjectTableGameTests.marked(Items.OAK_LOG,"Real grid sample",2));
        var m=b.open(p); b.pin(m);
        var a=ProjectTableGameTests.marked(Items.PAPER,"Zeta mark",1);
        var z=ProjectTableGameTests.marked(Items.PAPER,"Alpha mark",1);
        a.set(DataComponents.MAX_STACK_SIZE,16); z.set(DataComponents.MAX_STACK_SIZE,16);
        t.setItem(11,a.copyWithCount(14)); t.setItem(12,z.copyWithCount(11));
        t.setItem(14,new ItemStack(Items.COBBLESTONE,21)); t.setItem(23,a.copyWithCount(9));
        t.setItem(34,new ItemStack(Items.COBBLESTONE,47)); p.getInventory().setItem(7,a.copyWithCount(3));
        p.getInventory().setItem(13,new ItemStack(Items.COBBLESTONE,7)); b.sync(m);
        var grid=copy(t,0,9); var drawer=copy(t,9,36);
        var player=copy(p.getInventory(),0,p.getInventory().getContainerSize());
        var pattern=new ArrayList<ItemStack>(); for(int n=0;n<9;n++) pattern.add(t.pattern(n));
        var result=m.getSlot(0).getItem().copy();

        // Use the installed mod's actual external sorter and quick-stack implementation with an arbitrary screen name.
        String screen="any.override.can.be.sent";
        h.assertTrue(Sorting.externalSlots(p,screen).isEmpty(),"generic external sort exposed table slots");
        Sorting.executeSort(p,false,screen,null);
        QuickStack.execute(p,false,false,screen);
        h.assertTrue(ItemStack.listMatches(drawer,copy(t,9,36)),"generic external action changed the drawer");
        m.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!m.clickMenuButton(p,1)&&ItemStack.listMatches(drawer,copy(t,9,36))
                &&m.getCarried().is(Items.STICK),"drawer sort accepted a carried item");
        m.setCarried(ItemStack.EMPTY);
        h.assertTrue(m.clickMenuButton(p,1),"dedicated drawer sort refused a valid empty cursor");
        b.slot(9,new ItemStack(Items.COBBLESTONE,64));b.slot(10,a.copyWithCount(16));b.slot(11,z.copyWithCount(11));
        h.assertTrue(t.drawerCount(9)==68&&t.drawerCount(10)==23&&t.drawerCount(11)==11,"sort lost a counted reserve or merged distinct papers");
        for(int n=12;n<36;n++) b.slot(n,ItemStack.EMPTY);
        h.assertTrue(ItemStack.listMatches(grid,copy(t,0,9))&&t.isPinned()&&m.isPinned()
                &&ItemStack.matches(result,m.getSlot(0).getItem()),"drawer sort touched grid, pin or result");
        for(int n=0;n<9;n++) h.assertTrue(ItemStack.matches(pattern.get(n),t.pattern(n))
                && ItemStack.matches(pattern.get(n),m.pattern(n)),"drawer sort touched an authored pattern slot");
        h.assertTrue(ItemStack.listMatches(player,copy(p.getInventory(),0,p.getInventory().getContainerSize()))
                &&m.getCarried().isEmpty(),"drawer sort changed the player's slots or cursor");
        var stable=copy(t,9,36); h.assertTrue(m.clickMenuButton(p,1)&&ItemStack.listMatches(stable,copy(t,9,36)),
                "repeat sort changed equal registry items or component-group order");
        h.succeed();
    }
}
