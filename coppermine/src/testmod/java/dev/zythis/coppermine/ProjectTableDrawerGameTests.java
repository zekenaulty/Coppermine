package dev.zythis.coppermine;

import dev.architectury.event.events.common.TickEvent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectTableDrawerGameTests {
    @GameTest(template="test_room",timeoutTicks=120)
    public static void firstPinnedCraftPaysForTheFittingsAndPackingIsReversible(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h); var p=b.p; CommissionRewardGameTests.login(p);
        var m=b.open(p); var card="fieldwork.drawer_fittings";
        var pull=new CommissionRewardGameTests.Supply(card,"drawer_pull",Items.COPPER_INGOT,1);
        var runners=new CommissionRewardGameTests.Supply(card,"drawer_runners",Items.IRON_NUGGET,2);
        CommissionRewardGameTests.claim(p,pull.reward()); CommissionRewardGameTests.claim(p,runners.reward());
        h.assertTrue(p.getInventory().countItem(Items.COPPER_INGOT)==0&&p.getInventory().countItem(Items.IRON_NUGGET)==0,"fresh player claimed metal before a pinned craft");
        b.item(0,Items.COAL,1);b.item(3,Items.STICK,1);b.pin(m);b.normal(m,p);b.cursor(m,Items.TORCH,4);
        m.setCarried(ItemStack.EMPTY);m.clickMenuButton(p,0);
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.runAtTickTime(30,()->{
            CommissionRewardGameTests.claimOnce(h,p,pull);CommissionRewardGameTests.claimOnce(h,p,runners);
            b.table.setItem(1,CommissionRewardGameTests.take(p,Items.COPPER_INGOT));
            b.table.setItem(3,CommissionRewardGameTests.take(p,Items.IRON_NUGGET));
            b.item(4,Items.BARREL,1);
            b.table.setItem(5,CommissionRewardGameTests.take(p,Items.IRON_NUGGET));
            b.sync(m);b.normal(m,p);b.cursor(m,ProjectTableContent.BARREL_DRAWER.get(),1);
            b.table.setItem(0,m.getCarried().copy());m.setCarried(ItemStack.EMPTY);
            // Supply three further drawers. One slot with quantity four cannot satisfy four ingredient cells.
            b.item(0,ProjectTableContent.BARREL_DRAWER.get(),4);b.sync(m);
            h.assertTrue(!m.getSlot(0).hasItem(),"one drawer or four in one cell packed as four fittings");
            for(int i:new int[]{0,1,3,4})b.item(i,ProjectTableContent.BARREL_DRAWER.get(),1);
            b.sync(m);b.normal(m,p);b.cursor(m,ProjectTableContent.PACKED_BARREL_DRAWER.get(),1);
            b.table.setItem(4,m.getCarried().copy());m.setCarried(ItemStack.EMPTY);b.sync(m);
            b.normal(m,p);b.cursor(m,ProjectTableContent.BARREL_DRAWER.get(),4);
            h.assertTrue(b.table.isEmpty()&&p.getInventory().countItem(Items.COPPER_INGOT)==0
                    &&p.getInventory().countItem(Items.IRON_NUGGET)==0,"packing created extra materials");
            h.succeed();
        });
    }

    @GameTest(template="test_room")
    public static void twoViewersUseIndependentPagesAndStaleClicksCannotTakeStock(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var p=b.p;
        var a=b.open(p);var other=b.viewer("Woodworker");var c=b.open(other);
        h.assertTrue(a.pages()==1&&!a.clickMenuButton(p,3),"base table offered an uninstalled page");
        h.assertTrue(t.installDrawer(true)&&t.installDrawer(true),"could not fit two packed sets");
        b.sync(a);b.sync(c);
        for(int i=0;i<8;i++)h.assertTrue(a.clickMenuButton(p,3),"could not reach installed page "+(i+2));
        h.assertTrue(a.page()==8&&a.pages()==9&&c.page()==0&&!a.clickMenuButton(p,3),"page limits or viewer independence failed");
        var named=ProjectTableGameTests.marked(Items.DIAMOND,"The ninth drawer",3);
        t.setItem(251,named.copy());b.item(35,Items.IRON_INGOT,7);b.sync(a);b.sync(c);
        int high=ProjectTableMenu.drawerMenuSlot(242);
        c.clicked(high,0,ClickType.PICKUP,other);c.quickMoveStack(other,high);
        h.assertTrue(c.getCarried().isEmpty()&&other.getInventory().countItem(Items.DIAMOND)==0&&ItemStack.matches(t.getItem(251),named),"hidden last page accepted a stale click");
        a.clicked(high,0,ClickType.PICKUP,p);
        h.assertTrue(ItemStack.matches(a.getCarried(),named)&&t.getItem(251).isEmpty()&&!a.clickMenuButton(p,2),"last-page click or carried-item guard failed");
        c.clicked(ProjectTableMenu.drawerMenuSlot(26),0,ClickType.PICKUP,other);
        b.cursor(c,Items.IRON_INGOT,7);b.slot(35,ItemStack.EMPTY);h.succeed();
    }

    @GameTest(template="test_room")
    public static void openViewerCannotTargetARemovedPageOrReplacementTable(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var actor=b.p;
        var viewer=b.viewer("DrawerReader");var menu=b.open(viewer);
        h.assertTrue(t.installDrawer(true) && menu.clickMenuButton(viewer,ProjectTableMenu.SELECT_DRAWER_PAGE+4),"could not open added fifth page");
        int tail=t.getContainerSize()-1,slot=ProjectTableMenu.drawerMenuSlot(t.drawerSlots()-1);
        var sample=ProjectTableGameTests.marked(Items.DIAMOND,"At the back",2);
        t.setItem(tail,sample.copy());menu.clicked(slot,0,ClickType.PICKUP,viewer);b.cursor(menu,Items.DIAMOND,2);
        t.resetMachine(actor);menu.broadcastChanges();
        h.assertTrue(menu.page()==0 && menu.pages()==1 && !menu.getSlot(slot).isActive(),"open viewer retained a removed page");
        menu.clicked(slot,0,ClickType.PICKUP,viewer);
        h.assertTrue(ItemStack.matches(menu.getCarried(),sample) && t.isEmpty(),"delayed click deposited the cursor into an absent slot");
        // Restoring capacity cannot silently reactivate that former page.
        h.assertTrue(t.installDrawer(true),"could not reinstall drawers");menu.broadcastChanges();
        menu.clicked(slot,0,ClickType.PICKUP,viewer);
        h.assertTrue(menu.page()==0 && ItemStack.matches(menu.getCarried(),sample) && t.isEmpty(),"refitted drawers revived stale selection");
        var stock=ProjectTableGameTests.marked(Items.WHEAT,"Packed seed lot",7);t.setItem(9,stock.copy());
        var gridSample=ProjectTableGameTests.marked(Items.OAK_LOG,"Original grid sample",1);t.setItem(4,gridSample.copy());
        var oldHandler=h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,b.at,net.minecraft.core.Direction.UP);
        actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
        h.assertTrue(actor.gameMode.destroyBlock(b.at),"could not break open table");
        var replacement=ProjectTableGameTests.pickUpAndPlace(h,actor,b.at,b.at,true);
        h.assertTrue(!menu.stillValid(viewer) && !menu.clickMenuButton(viewer,1) && oldHandler.getSlots()==0
                && oldHandler.extractItem(0,7,false).isEmpty(),"removed table could still be sorted or extracted from");
        var oldGrid=menu.getSlot(5);
        h.assertTrue(!oldGrid.isActive() && !oldGrid.mayPickup(viewer) && !oldGrid.mayPlace(gridSample)
                && oldGrid.getItem().isEmpty() && oldGrid.remove(1).isEmpty(),"stale transfer slot exposed packed ingredients");
        oldGrid.set(new ItemStack(Items.DIAMOND));
        menu.clicked(ProjectTableMenu.drawerMenuSlot(0),0,ClickType.PICKUP,viewer);
        h.assertTrue(ItemStack.matches(menu.getCarried(),sample) && ItemStack.matches(replacement.getItem(9),stock),
                "stale menu affected the player's cursor or replacement stock");
        var fresh=new ProjectTableMenu(2,viewer.getInventory(),replacement);
        viewer.containerMenu=fresh;
        fresh.clicked(ProjectTableMenu.drawerMenuSlot(0),0,ClickType.PICKUP,viewer);
        h.assertTrue(ItemStack.matches(fresh.getCarried(),stock) && replacement.getItem(9).isEmpty()
                && ItemStack.matches(replacement.getItem(4),gridSample),"fresh menu could not take the single recovered stack or lost the grid sample");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void lastPageHandlesShiftInsertionPinnedRecipesRemaindersAndSort(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var p=b.p;
        t.installDrawer(true);t.installDrawer(true);var m=b.open(p);
        for(int i=9;i<251;i++)b.table.setItem(i,ProjectTableGameTests.marked(Items.STONE,"Sample "+i,64));
        p.getInventory().setItem(9,new ItemStack(Items.HONEY_BOTTLE,4));
        m.quickMoveStack(p,37);b.slot(251,new ItemStack(Items.HONEY_BOTTLE,4));
        h.assertTrue(p.getInventory().countItem(Items.HONEY_BOTTLE)==0,"shift-click left stock in backpack despite free hidden slot");
        b.item(4,Items.HONEY_BOTTLE,1);b.pin(m);t.setItem(4,ItemStack.EMPTY);t.setItem(250,ItemStack.EMPTY);
        b.sync(m);b.normal(m,p);b.cursor(m,Items.SUGAR,3);b.slot(251,new ItemStack(Items.HONEY_BOTTLE,3));
        b.slot(250,new ItemStack(Items.GLASS_BOTTLE));h.assertTrue(m.page()==0&&t.isPinned(),"craft or remainder changed the visible page or pin");
        m.setCarried(ItemStack.EMPTY);
        var label=ProjectTableGameTests.marked(Items.IRON_INGOT,"Paid stock",23);
        t.setItem(9,label.copy());t.setItem(250,label.copyWithCount(41));b.item(10,Items.IRON_INGOT,1);
        h.assertTrue(m.clickMenuButton(p,1),"whole-drawer sort rejected");
        int labelled=0,plain=0;
        for(int i=9;i<t.getContainerSize();i++){
            var s=t.getItem(i);if(!s.is(Items.IRON_INGOT))continue;
            if(ItemStack.isSameItemSameComponents(s,label)){h.assertTrue(s.getCount()==64,"split the matching labelled stocks");labelled++;}
            else plain+=s.getCount();
        }
        h.assertTrue(labelled==1&&plain==1&&t.isPinned()&&t.pattern(4).is(Items.HONEY_BOTTLE)&&t.getItem(4).isEmpty(),
                "sort merged components or changed the pattern");h.succeed();
    }
}
