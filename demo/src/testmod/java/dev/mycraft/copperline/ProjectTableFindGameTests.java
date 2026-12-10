package dev.mycraft.copperline;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class ProjectTableFindGameTests {
    @GameTest(template="test_room",timeoutTicks=40)
    public static void findUsesRealStacksRegistryAndTagsAndMovesOnlyTheViewer(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h); var stock=ProjectTableGameTests.marked(Items.IRON_INGOT,"East Landing",11);
        b.table.installDrawer(true); b.table.installDrawer(true); b.table.setItem(251,stock.copy());
        var m=b.open(b.p);
        h.assertTrue(new DrawerFindQuery("  @mine #c:ingots  Landing ").matches(stock)
                &&new DrawerFindQuery("minecraft:iron_ingot").matches(stock)&&new DrawerFindQuery("#ingots").matches(stock),
                "real iron name, item ID, namespace or tag was missed");
        h.assertTrue(!new DrawerFindQuery("@create").matches(stock)&&!new DrawerFindQuery("#c:gems").matches(stock)
                &&!new DrawerFindQuery("south").matches(stock)&&!new DrawerFindQuery("").matches(stock)
                &&!new DrawerFindQuery("iron").matches(ItemStack.EMPTY),"empty or nonmatching stock was admitted");
        var fitting=new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
        h.assertTrue(new DrawerFindQuery("@mycraft barrel_drawer").matches(fitting),"real non-vanilla item namespace was missed");
        int jump=ProjectTableMenu.SELECT_DRAWER_PAGE;
        h.assertTrue(m.clickMenuButton(b.p,jump+8)&&m.page()==8&&!m.clickMenuButton(b.p,jump+9),"page bounds failed");
        m.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!m.clickMenuButton(b.p,jump)&&m.page()==8&&ItemStack.matches(b.table.getItem(251),stock),
                "Find page request moved stock or accepted a carried stack");
        h.succeed();
    }
}
