package dev.mycraft.copperline;

import java.util.List;
import mezz.jei.common.transfer.BasicRecipeTransferHandlerServer;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public class CountedDrawerMenuGameTests {
    static int slot(int ord){return ProjectTableMenu.drawerMenuSlot(ord);}
    static void add(GameTestHelper h,ProjectTableEntity t,int ord,ItemStack s,int count){
        for(int left=count;left>0;){int n=Math.min(left,s.getMaxStackSize());h.assertTrue(t.depositDrawer(ord+9,s.copyWithCount(n),false).isEmpty(),"setup rejected legal stack");left-=n;}
    }
    @GameTest(template="test_room")
    public static void groupedClicksNeverPutTheReserveOnCursorOrHotbar(GameTestHelper h){
        var fixture=new ProjectTableGameTests.Bench(h);var t=fixture.table;var p=fixture.p;var m=fixture.open(p);
        var key=ProjectTableGameTests.marked(Items.IRON_INGOT,"Yard 7",1);
        add(h,t,0,key,300);var other=fixture.viewer("DrawerTwo");var om=fixture.open(other);om.broadcastChanges();
        h.assertTrue(m.drawerTotal(0)==300 && m.matchingDrawerCount(key)==300 && om.drawerTotal(0)==300 && m.getSlot(slot(0)).getItem().getCount()==64,"group is missing or displayed as an illegal stack");
        m.clicked(slot(0),0,ClickType.PICKUP,p);h.assertTrue(ItemStack.matches(m.getCarried(),key.copyWithCount(64))&&m.drawerTotal(0)==236,"left click did not take legal stack");
        m.clicked(slot(7),1,ClickType.PICKUP,p);h.assertTrue(m.getCarried().getCount()==63&&m.drawerTotal(0)==237&&m.drawerTotal(7)==0,"right deposit failed to merge existing group");
        m.clicked(slot(7),0,ClickType.PICKUP,p);m.clicked(slot(0),1,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().getCount()==32&&m.drawerTotal(0)==268,"empty right click did not take half the visible stack");
        m.clicked(slot(0),0,ClickType.PICKUP,p);m.clicked(slot(0),0,ClickType.QUICK_MOVE,p);
        h.assertTrue(p.getInventory().countItem(Items.IRON_INGOT)==64&&m.drawerTotal(0)==236,"one shift-click emptied multiple stacks");
        int which=-1;for(int i=0;i<9;i++)if(p.getInventory().getItem(i).is(Items.IRON_INGOT))which=i;
        h.assertTrue(which>=0,"shift transfer missed hotbar");m.clicked(slot(0),which,ClickType.SWAP,p);
        h.assertTrue(p.getInventory().getItem(which).isEmpty()&&m.drawerTotal(0)==300,"matching hotbar button failed to store physical goods");
        p.getInventory().setItem(which,new ItemStack(Items.GOLD_INGOT));m.clicked(slot(0),which,ClickType.SWAP,p);
        h.assertTrue(p.getInventory().getItem(which).is(Items.GOLD_INGOT)&&m.drawerTotal(0)==300,"illegal swap discarded a reserve");
        p.getInventory().setItem(which,ItemStack.EMPTY);m.clicked(slot(0),which,ClickType.SWAP,p);
        h.assertTrue(ItemStack.matches(p.getInventory().getItem(which),key.copyWithCount(64))&&m.drawerTotal(0)==236,"empty hotbar received the wrong stack");
        m.clicked(slot(0),1,ClickType.THROW,p);
        var dropped=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(fixture.at).inflate(5)).stream().map(ItemEntity::getItem).filter(v->ItemStack.isSameItemSameComponents(v,key)).toList();
        h.assertTrue(dropped.size()==1&&dropped.getFirst().getCount()==64&&m.drawerTotal(0)==172,"throw did not debit exactly the ground stack");
        om.clicked(slot(0),0,ClickType.PICKUP,other);h.assertTrue(om.getCarried().getCount()==64&&m.drawerTotal(0)==108,"second viewer duplicated goods");
        p.getInventory().setItem(9,new ItemStack(Items.IRON_INGOT,48));m.clicked(37,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(m.drawerTotal(1)==48&&m.matchingDrawerCount(new ItemStack(Items.IRON_INGOT))==48&&m.matchingDrawerCount(key)==108,"shift insertion mixed custom components");
        add(h,t,2,new ItemStack(Items.WOODEN_PICKAXE),5);m.clicked(slot(2),0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().getCount()==1&&m.drawerTotal(2)==4,"unstackable reserve escaped as multiple tools");h.succeed();
    }
    @GameTest(template="test_room")
    public static void groupedDragDoubleClickAndOverflowStayWithinNativeLimits(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var m=b.open(p);
        var k=new ItemStack(Items.COBBLESTONE);add(h,b.table,0,k,ProjectTableEntity.GROUP_LIMIT-3);
        m.setCarried(k.copyWithCount(12));m.clicked(slot(4),0,ClickType.PICKUP,p);
        h.assertTrue(m.drawerTotal(0)==ProjectTableEntity.GROUP_LIMIT&&m.drawerTotal(4)==0&&m.getCarried().getCount()==9,"limit overflow or second exact group");
        m.clicked(slot(5),0,ClickType.PICKUP_ALL,p);
        h.assertTrue(m.getCarried().getCount()==64&&m.drawerTotal(0)==ProjectTableEntity.GROUP_LIMIT-55,"double click failed to fill one native cursor");
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(0,1),ClickType.QUICK_CRAFT,p);
        for(int i=0;i<3;i++)m.clicked(slot(i),AbstractContainerMenu.getQuickcraftMask(1,1),ClickType.QUICK_CRAFT,p);
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,1),ClickType.QUICK_CRAFT,p);
        h.assertTrue(m.getCarried().getCount()==61&&m.drawerTotal(0)==ProjectTableEntity.GROUP_LIMIT-52&&m.drawerTotal(1)==0&&m.drawerTotal(2)==0,"right drag created duplicate groups or lost units");
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(0,0),ClickType.QUICK_CRAFT,p);
        for(int i=0;i<3;i++)m.clicked(slot(i),AbstractContainerMenu.getQuickcraftMask(1,0),ClickType.QUICK_CRAFT,p);
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,0),ClickType.QUICK_CRAFT,p);
        h.assertTrue(m.drawerTotal(0)==ProjectTableEntity.GROUP_LIMIT&&m.getCarried().getCount()==9,"drag discarded overflow or minted goods");
        h.assertTrue(m.canDragTo(m.getSlot(slot(2)))&&m.canDragTo(m.getSlot(1))&&!m.canDragTo(m.getSlot(0)),"native client cannot select drawer/grid drag targets or admits the result preview");
        m.setCarried(new ItemStack(Items.IRON_INGOT,10));
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(0,0),ClickType.QUICK_CRAFT,p);
        m.clicked(slot(2),AbstractContainerMenu.getQuickcraftMask(1,0),ClickType.QUICK_CRAFT,p);
        m.clicked(1,AbstractContainerMenu.getQuickcraftMask(1,0),ClickType.QUICK_CRAFT,p);
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,0),ClickType.QUICK_CRAFT,p);
        h.assertTrue(m.getCarried().isEmpty()&&m.drawerTotal(2)==5&&b.table.getItem(0).getCount()==5,"mixed drag did not divide ten physical units equally between drawer and grid");
        m.setCarried(new ItemStack(Items.IRON_INGOT,2));
        m.clicked(slot(2),AbstractContainerMenu.getQuickcraftMask(1,0),ClickType.QUICK_CRAFT,p);
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,0),ClickType.QUICK_CRAFT,p);
        h.assertTrue(m.getCarried().getCount()==2&&m.drawerTotal(2)==5&&b.table.getItem(0).getCount()==5,"stale drag replay spent goods");h.succeed();
    }
    @GameTest(template="test_room")
    public static void nativeJeiTransfersFromAHiddenGroupAndRollsBackShortRecipes(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var t=b.table;t.installDrawer(false);var m=b.open(p);int far=slot(50),near=slot(2);
        add(h,t,50,new ItemStack(Items.COPPER_INGOT),200);add(h,t,2,new ItemStack(Items.DIAMOND),1);
        var grid=m.slots.subList(1,10);var inv=m.transferInventorySlots();
        var unavailable=List.of(new TransferOperation(far,1),new TransferOperation(near,2),new TransferOperation(near,3));
        boolean paid=BasicRecipeTransferHandlerServer.setItemsWithResult(p,unavailable,grid,inv,false,true);
        h.assertTrue(!paid&&m.drawerTotal(50)==200&&m.drawerTotal(2)==1&&grid.stream().noneMatch(v->v.hasItem()),"JEI rollback lost the hidden reserve or left ingredients on the grid");
        var available=List.of(new TransferOperation(far,1),new TransferOperation(far,2),new TransferOperation(near,3));
        h.assertTrue(BasicRecipeTransferHandlerServer.setItemsWithResult(p,available,grid,inv,false,true)&&m.drawerTotal(50)==198&&m.drawerTotal(2)==0
                &&t.getItem(0).is(Items.COPPER_INGOT)&&t.getItem(1).is(Items.COPPER_INGOT)&&t.getItem(2).is(Items.DIAMOND),"real JEI failed to use two units from the off-page group");h.succeed();
    }
}
