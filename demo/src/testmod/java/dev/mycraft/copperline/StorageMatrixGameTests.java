package dev.mycraft.copperline;

import io.netty.buffer.Unpooled;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.*;

/** Drawer depth: four stacks per slot, deepened without limit by fed Storage Matrices; older overfull slots are kept. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class StorageMatrixGameTests {
    /** Fixtures: feed tier I matrices until one slot of {@code s} has room for {@code more}. */
    static void room(ProjectTableEntity t,ItemStack s,int more){
        long have=0;for(int i=0;i<t.drawerSlots();i++)if(ItemStack.isSameItemSameComponents(t.drawerPreview(ProjectTableEntity.GRID+i),s))have+=t.drawerCount(ProjectTableEntity.GRID+i);
        while(t.capacity(s)<have+more)t.feedMatrices(new ItemStack(ProjectTableContent.STORAGE_MATRIX.get()));
    }
    private static ItemStack cobble(int n){return new ItemStack(Items.COBBLESTONE,n);}
    private static void fill(ProjectTableEntity t,ItemStack type,int count){
        var types=new ItemStack[ProjectTableEntity.GRID+t.drawerSlots()];var counts=new int[types.length];
        types[ProjectTableEntity.GRID]=type.copyWithCount(1);counts[ProjectTableEntity.GRID]=count;t.commitCounted(types,counts,null);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aPlainSlotHoldsFourStacksOfWhateverItHolds(GameTestHelper h){
        var t=new ProjectTableGameTests.Bench(h).table;
        h.assertTrue(t.stacksPerSlot()==4&&t.capacity(cobble(1))==256&&t.capacity(new ItemStack(Items.ENDER_PEARL))==64&&t.capacity(new ItemStack(Items.IRON_PICKAXE))==4,"base capacity is not four stacks");
        int stored=0;for(int i=0;i<5;i++){var left=t.depositDrawer(-1,cobble(64),false);stored+=64-left.getCount();}
        h.assertTrue(stored==256&&t.countItem(Items.COBBLESTONE)==256,"a slot took more or less than four stacks: "+stored);
        var port=new ProjectTableItemPort(t,Direction.NORTH);
        h.assertTrue(port.insertItem(1,cobble(1),false).getCount()==1&&t.countItem(Items.COBBLESTONE)==256,"a full type spilled into a second slot through the item port");
        h.assertTrue(t.depositDrawer(-1,new ItemStack(Items.DIRT,64),false).isEmpty(),"a different type was refused room");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void fedMatricesDeepenEverySlotAndComeBackOnReset(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;
        var tiers=ProjectTableContent.MATRICES;
        h.assertTrue(tiers.get(1).get().stacks==6*tiers.get(0).get().stacks&&tiers.get(3).get().stacks==864,"tiers are not x6 apart");
        var held=new ItemStack(ProjectTableContent.STORAGE_MATRIX.get(),3);
        h.assertTrue(t.feedMatrices(held)==3&&t.stacksPerSlot()==16&&t.capacity(cobble(1))==1024,"three tier I matrices did not add twelve stacks");
        t.feedMatrices(new ItemStack(ProjectTableContent.PRECISION_STORAGE_MATRIX.get(),2));
        h.assertTrue(t.stacksPerSlot()==16+1728&&!t.isFactoryDefault(),"precision matrices did not add 864 stacks each");
        var refund=StorageMatrixItem.refund(1040);
        h.assertTrue(refund.size()==4&&refund.get(0).is(ProjectTableContent.PRECISION_STORAGE_MATRIX.get())&&refund.get(3).is(ProjectTableContent.STORAGE_MATRIX.get())&&refund.get(3).getCount()==2,"refund is not the fewest matrices");
        int before=b.p.getInventory().countItem(ProjectTableContent.PRECISION_STORAGE_MATRIX.get());
        t.resetMachine(b.p);
        h.assertTrue(t.stacksPerSlot()==4&&b.p.getInventory().countItem(ProjectTableContent.PRECISION_STORAGE_MATRIX.get())==before+2
            &&b.p.getInventory().countItem(ProjectTableContent.STORAGE_MATRIX.get())==3,"reset lost or minted matrices");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void anOlderOverfullSlotKeepsEveryItemButTakesNoMore(GameTestHelper h){
        var t=new ProjectTableGameTests.Bench(h).table;var l=h.getLevel();
        fill(t,cobble(1),32_000); // what a 0.36 table could hold
        var copy=new ProjectTableEntity(t.getBlockPos(),t.getBlockState());
        copy.loadWithComponents(t.saveWithoutMetadata(l.registryAccess()),l.registryAccess());
        h.assertTrue(copy.drawerCount(ProjectTableEntity.GRID)==32_000,"an overfull slot did not load whole");
        h.assertTrue(!t.depositDrawer(-1,cobble(1),false).isEmpty()&&t.countItem(Items.COBBLESTONE)==32_000,"an overfull slot accepted more");
        h.assertTrue(t.withdrawDrawer(ProjectTableEntity.GRID,64,false).getCount()==64&&t.drawerCount(ProjectTableEntity.GRID)==31_936,"an overfull slot could not be drawn down");
        t.feedMatrices(new ItemStack(ProjectTableContent.BRASS_STORAGE_MATRIX.get(),4)); // 4 + 576 stacks = 37,120 cobble
        h.assertTrue(t.depositDrawer(-1,cobble(64),false).isEmpty()&&t.drawerCount(ProjectTableEntity.GRID)==32_000,"matrices did not reopen the slot");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void countsAndDepthPastSixteenBitsReachTheClientWhole(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var l=h.getLevel();
        t.feedMatrices(new ItemStack(ProjectTableContent.PRECISION_STORAGE_MATRIX.get(),64));
        t.feedMatrices(new ItemStack(ProjectTableContent.PRECISION_STORAGE_MATRIX.get(),36)); // 86,404 stacks
        fill(t,cobble(1),1_000_000);
        var server=b.open(b.p);
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),l.registryAccess());buf.writeBlockPos(t.getBlockPos());
        var client=new ProjectTableMenu(1,b.p.getInventory(),buf);
        // The real packet carries each data value as a short.
        server.setSynchronizer(new ContainerSynchronizer(){
            public void sendInitialData(AbstractContainerMenu m,NonNullList<ItemStack> items,ItemStack carried,int[] data){
                for(int i=0;i<items.size();i++)client.getSlot(i).set(items.get(i));for(int i=0;i<data.length;i++)client.setData(i,(short)data[i]);
            }
            public void sendSlotChange(AbstractContainerMenu m,int slot,ItemStack s){client.getSlot(slot).set(s);}
            public void sendCarriedChange(AbstractContainerMenu m,ItemStack s){}
            public void sendDataChange(AbstractContainerMenu m,int id,int value){client.setData(id,(short)value);}
        });
        server.sendAllDataToRemote();
        h.assertTrue(client.drawerTotal(0)==1_000_000,"client saw "+client.drawerTotal(0)+" instead of 1,000,000");
        h.assertTrue(client.stacksPerSlot()==86_404&&client.capacityFor(cobble(1))==86_404*64,"client depth wrong: "+client.stacksPerSlot());
        t.withdrawDrawer(ProjectTableEntity.GRID,64,false);server.broadcastChanges();
        h.assertTrue(client.drawerTotal(0)==999_936,"an update past 16 bits arrived torn: "+client.drawerTotal(0));
        b.p.containerMenu=b.p.inventoryMenu;h.succeed();
    }
}
