package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ProjectTableFindGameTests {
    @GameTest(template="test_room",timeoutTicks=40)
    public static void registryCapacityAndLastPage(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        int pages=ProjectTableEntity.maxPages();
        int items=net.minecraft.core.registries.BuiltInRegistries.ITEM.size();
        int needed=items+9*ProjectTableEntity.PAGE;
        h.assertTrue(pages%2==0 && pages*ProjectTableEntity.PAGE>=needed
                && (pages-2)*ProjectTableEntity.PAGE<needed,"wrong even page limit for "+items+" items");
        while(b.table.installDrawer(true)){}
        while(b.table.installDrawer(false)){}
        var menu=b.open(b.p);
        int last=ProjectTableMenu.SELECT_DRAWER_PAGE+pages-1;
        h.assertTrue(menu.pages()==pages && menu.clickMenuButton(b.p,last) && menu.page()==pages-1
                && menu.getSlot(ProjectTableMenu.drawerMenuSlot(b.table.drawerSlots()-1)).isActive()
                && !menu.clickMenuButton(b.p,last+1),"last drawer page inaccessible or limit exceeded");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void findUsesRealStacksRegistryAndTagsAndMovesOnlyTheViewer(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h); var stock=ProjectTableGameTests.marked(Items.IRON_INGOT,"East Landing",11);
        b.table.installDrawer(true); b.table.installDrawer(true); b.table.setItem(251,stock.copy());
        var m=b.open(b.p);
        h.assertTrue(new DrawerFindQuery("  @mine #c:ingots  Landing %custom_name ").matches(stock)
                &&new DrawerFindQuery("minecraft:iron_ingot").matches(stock)&&new DrawerFindQuery("#ingots").matches(stock),
                "real iron name, item ID, namespace or tag was missed");
        h.assertTrue(!new DrawerFindQuery("@create").matches(stock)&&!new DrawerFindQuery("#c:gems").matches(stock)
                &&!new DrawerFindQuery("south").matches(stock)&&!new DrawerFindQuery("").matches(stock)
                &&!new DrawerFindQuery("iron").matches(ItemStack.EMPTY),"empty or nonmatching stock was admitted");
        var fitting=new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
        h.assertTrue(new DrawerFindQuery("@coppermine barrel_drawer").matches(fitting),"real non-vanilla item namespace was missed");
        int jump=ProjectTableMenu.SELECT_DRAWER_PAGE;
        h.assertTrue(m.clickMenuButton(b.p,jump+8)&&m.page()==8&&!m.clickMenuButton(b.p,jump+9),"page bounds failed");
        m.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!m.clickMenuButton(b.p,jump)&&m.page()==8&&ItemStack.matches(b.table.getItem(251),stock),
                "Find page request moved stock or accepted a carried stack");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void filteredCellsAddressOnlyTheShownPhysicalGroups(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        b.table.installDrawer(false);
        b.table.setItem(9,new ItemStack(Items.DIRT,8));
        b.table.setItem(44,ProjectTableGameTests.marked(Items.IRON_INGOT,"Chosen",15));
        var menu=b.open(b.p);
        int far=ProjectTableMenu.drawerMenuSlot(35),near=ProjectTableMenu.drawerMenuSlot(0);
        h.assertTrue(menu.setDrawerView(true,new int[]{35}) && menu.getSlot(far).isActive()
                && !menu.getSlot(near).isActive() && menu.page()==0,"filtered page moved the physical page");
        h.assertTrue(!menu.setDrawerView(true,new int[]{35,35})&&!menu.setDrawerView(true,new int[]{54}),"invalid view accepted");
        menu.clicked(near,0,net.minecraft.world.inventory.ClickType.PICKUP,b.p);
        h.assertTrue(menu.getCarried().isEmpty()&&b.table.drawerCount(9)==8,"hidden group was clickable");
        menu.clicked(far,0,net.minecraft.world.inventory.ClickType.QUICK_MOVE,b.p);
        h.assertTrue(b.p.getInventory().countItem(Items.IRON_INGOT)==15&&b.table.drawerCount(44)==0,"shift-click missed the displayed far group");
        menu.setDrawerView(true,new int[0]);
        h.assertTrue(!menu.getSlot(far).isActive()&&!menu.getSlot(near).isActive(),"empty filter exposed a hidden slot");
        menu.setDrawerView(false,new int[0]);
        h.assertTrue(menu.getSlot(near).isActive()&&!menu.getSlot(far).isActive(),"closing Find did not restore the physical page");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void drawerSortUsesFullCountsAndStackNames(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var a=ProjectTableGameTests.marked(Items.PAPER,"Alpha",64);
        var z=ProjectTableGameTests.marked(Items.PAPER,"Zulu",64);
        b.table.setItem(10,z.copy());b.table.setItem(11,a.copy());
        b.table.depositDrawer(10,z.copy(),false);
        var m=b.open(b.p);
        h.assertTrue(m.clickMenuButton(b.p,ProjectTableMenu.SORT_BY_NAME)
                &&ItemStack.isSameItemSameComponents(b.table.getItem(9),a),"name sort merged or reordered named variants");
        h.assertTrue(m.clickMenuButton(b.p,ProjectTableMenu.SORT_BY_COUNT)
                &&ItemStack.isSameItemSameComponents(b.table.getItem(9),z)
                &&b.table.drawerCount(9)==128&&b.table.drawerCount(10)==64,"quantity sort used just the visible stack");
        h.succeed();
    }
}
