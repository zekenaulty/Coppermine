package dev.zythis.coppermine;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import mezz.jei.common.transfer.BasicRecipeTransferHandlerServer;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class CountedDrawerMenuGameTests {
    static int slot(int ord){return ProjectTableMenu.drawerMenuSlot(ord);}
    static void add(GameTestHelper h,ProjectTableEntity t,int ord,ItemStack s,int count){
        StorageMatrixGameTests.room(t,s,count);
        for(int left=count;left>0;){int n=Math.min(left,s.getMaxStackSize());h.assertTrue(t.depositDrawer(ord+9,s.copyWithCount(n),false).isEmpty(),"setup rejected legal stack");left-=n;}
    }
    @GameTest(template="test_room")
    public static void shutdownSavesBothSharedWorkbenchCursorsExactlyOnce(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        checkShutdown(h,b.table,"Project Table");
        var at=b.at.east();
        h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);
        checkShutdown(h,refinery.table(),"Advanced Refinery");
        h.succeed();
    }

    private static List<BeltCursorTransitionGameTests.Viewer> sharedPickups(GameTestHelper h,ProjectTableEntity table,ItemStack stack){
        add(h,table,0,stack,193);
        var at=table.getBlockPos();
        // Connected viewers take the ordinary cursor-return path. A disconnected player drops it.
        var viewers=List.of(new BeltCursorTransitionGameTests.Viewer(h),new BeltCursorTransitionGameTests.Viewer(h));
        for(var player:viewers){
            player.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
            player.containerMenu=new ProjectTableMenu(1,player.getInventory(),table);
            player.containerMenu.broadcastChanges();
        }
        for(var player:viewers){
            player.containerMenu.clicked(slot(0),0,ClickType.PICKUP,player);
            h.assertTrue(ItemStack.matches(player.containerMenu.getCarried(),stack)
                    &&player.getInventory().countItem(stack.getItem())==0,"expected a full stack on each cursor");
        }
        h.assertTrue(table.drawerCount(ProjectTableEntity.GRID)==65,"shared drawer did not debit both pickups");
        return viewers;
    }

    private static ServerPlayer reload(GameTestHelper h,ServerPlayer player){
        return recover(h,player,player.saveWithoutId(new CompoundTag()));
    }

    private static ServerPlayer recover(GameTestHelper h,ServerPlayer player,CompoundTag checkpoint){
        // Keep the same profile and an in-memory connection for native inventory updates.
        var loaded=CopperlineGameTests.actor(h.getLevel(),player.getGameProfile());
        var wire=loaded.connection.getConnection();
        new EmbeddedChannel(wire);
        loaded.connection=new ServerGamePacketListenerImpl(loaded.server,wire,loaded,
                CommonListenerCookie.createInitial(loaded.getGameProfile(),false)){
            @Override public void send(Packet<?> packet){}
        };
        loaded.load(checkpoint);
        loaded.setPos(player.getX(),player.getY(),player.getZ());
        WorkshopCursor.recover(loaded);
        WorkshopCursor.recover(loaded);
        return loaded;
    }

    private static void checkShutdown(GameTestHelper h,ProjectTableEntity table,String host){
        var piles=BuiltInRegistries.ITEM.get(Copperline.id("iron_fines_pile"));
        var stack=ProjectTableGameTests.marked(piles,host,64);
        var at=table.getBlockPos();
        for(var player:sharedPickups(h,table,stack)){
            var menu=player.containerMenu;
            h.assertTrue(ItemStack.matches(menu.getCarried(),stack),host+" closing one viewer disturbed another");
            WorkshopShutdown.close(player);
            WorkshopShutdown.close(player);
            h.assertTrue(player.containerMenu==player.inventoryMenu&&menu.getCarried().isEmpty()
                    &&player.inventoryMenu.getCarried().isEmpty(),host+" kept a cursor outside saved inventory");
            var reloaded=reload(h,player);
            h.assertTrue(reloaded.getInventory().countItem(piles)==64
                    &&reloaded.getInventory().items.stream().anyMatch(item->ItemStack.matches(item,stack)),
                    host+" did not save exactly one intact cursor stack for this viewer");
        }
        h.assertTrue(table.countItem(piles)==65&&table.drawerCount(ProjectTableEntity.GRID)==65
                &&h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(4),
                        drop->drop.getItem().is(piles)).isEmpty(),host+" changed the reserve or spilled a cursor");
    }

    @GameTest(template="test_room")
    public static void sharedRefineryCursorCheckpointTracksOnlyUnspentItems(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,3,3));
        h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var table=((AdvancedRefineryEntity)h.getLevel().getBlockEntity(at)).table();
        var piles=BuiltInRegistries.ITEM.get(Copperline.id("iron_fines_pile"));
        var stack=ProjectTableGameTests.marked(piles,"Refinery checkpoint",64);
        var viewers=sharedPickups(h,table,stack);
        for(var player:viewers){
            ServerPlayer saved=player;
            for(int pass=0;pass<2;pass++){
                saved=reload(h,saved);
                h.assertTrue(saved.getInventory().countItem(piles)==64
                        &&saved.getInventory().items.stream().anyMatch(item->ItemStack.matches(item,stack)),
                        "reopening a checkpoint lost, changed or duplicated a viewer's stack");
            }
            h.assertTrue(ItemStack.matches(player.containerMenu.getCarried(),stack)
                    &&player.getInventory().countItem(piles)==0,"saving changed the live cursor or bag");
        }
        h.assertTrue(table.countItem(piles)==65,"recovery changed the shared reserve");

        // Continue on the original server. Each new save must supersede the earlier cursor.
        var first=viewers.getFirst();
        first.containerMenu.clicked(slot(0),1,ClickType.PICKUP,first);
        h.assertTrue(table.countItem(piles)==66&&reload(h,first).getInventory().countItem(piles)==63,
                "a one-item deposit left the old full stack in the checkpoint");
        first.containerMenu.clicked(slot(0),0,ClickType.PICKUP,first);
        h.assertTrue(first.containerMenu.getCarried().isEmpty()&&table.countItem(piles)==129
                &&reload(h,first).getInventory().countItem(piles)==0,"recovered an already deposited stack");
        var second=viewers.getLast();
        second.closeContainer();
        h.assertTrue(reload(h,second).getInventory().countItem(piles)==64
                &&h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(4),
                        drop->drop.getItem().is(piles)).isEmpty(),"ordinary close replayed or spilled a cursor");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void workshopCheckpointOverflowAndDisconnectEachDropOnce(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var stack=ProjectTableGameTests.marked(Items.COPPER_INGOT,"Overflow checkpoint",64);
        var viewers=sharedPickups(h,b.table,stack);
        var full=viewers.getFirst();
        for(int i=0;i<36;i++)full.getInventory().setItem(i,new ItemStack(Items.GLASS,64));
        var loaded=reload(h,reload(h,full));
        var area=new AABB(b.at).inflate(4);
        var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,area,drop->drop.getItem().is(Items.COPPER_INGOT));
        h.assertTrue(loaded.getInventory().countItem(Items.GLASS)==36*64&&loaded.getInventory().countItem(Items.COPPER_INGOT)==0
                &&drops.size()==1&&ItemStack.matches(drops.getFirst().getItem(),stack),"full bag did not spill one intact stack");

        // Native disconnect saves before menu removal drops the cursor.
        var departing=viewers.getLast();
        departing.disconnect();
        var logout=departing.saveWithoutId(new CompoundTag());
        departing.doCloseContainer();
        var back=recover(h,departing,logout);
        drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,area,drop->drop.getItem().is(Items.COPPER_INGOT));
        h.assertTrue(back.getInventory().countItem(Items.COPPER_INGOT)==0&&b.table.countItem(Items.COPPER_INGOT)==65
                &&drops.size()==2&&drops.stream().allMatch(drop->ItemStack.matches(drop.getItem(),stack)),
                "disconnect duplicated or lost the native drop");
        h.succeed();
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
        var k=new ItemStack(Items.COBBLESTONE);add(h,b.table,0,k,b.table.capacity(k)-3);
        m.setCarried(k.copyWithCount(12));m.clicked(slot(4),0,ClickType.PICKUP,p);
        h.assertTrue(m.drawerTotal(0)==b.table.capacity(k)&&m.drawerTotal(4)==0&&m.getCarried().getCount()==9,"limit overflow or second exact group");
        m.clicked(slot(5),0,ClickType.PICKUP_ALL,p);
        h.assertTrue(m.getCarried().getCount()==64&&m.drawerTotal(0)==b.table.capacity(k)-55,"double click failed to fill one native cursor");
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(0,1),ClickType.QUICK_CRAFT,p);
        for(int i=0;i<3;i++)m.clicked(slot(i),AbstractContainerMenu.getQuickcraftMask(1,1),ClickType.QUICK_CRAFT,p);
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,1),ClickType.QUICK_CRAFT,p);
        h.assertTrue(m.getCarried().getCount()==61&&m.drawerTotal(0)==b.table.capacity(k)-52&&m.drawerTotal(1)==0&&m.drawerTotal(2)==0,"right drag created duplicate groups or lost units");
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(0,0),ClickType.QUICK_CRAFT,p);
        for(int i=0;i<3;i++)m.clicked(slot(i),AbstractContainerMenu.getQuickcraftMask(1,0),ClickType.QUICK_CRAFT,p);
        m.clicked(-999,AbstractContainerMenu.getQuickcraftMask(2,0),ClickType.QUICK_CRAFT,p);
        h.assertTrue(m.drawerTotal(0)==b.table.capacity(k)&&m.getCarried().getCount()==9,"drag discarded overflow or minted goods");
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
