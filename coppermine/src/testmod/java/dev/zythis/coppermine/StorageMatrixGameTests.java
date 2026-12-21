package dev.zythis.coppermine;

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

/** Drawer depth: four stacks per slot, deepened by graded Storage Matrices; older overfull slots are kept. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class StorageMatrixGameTests {
    /** Fixtures: fill matrix grades until one slot of {@code s} has room for {@code more}. */
    static void room(ProjectTableEntity t,ItemStack s,int more){
        long have=0;for(int i=0;i<t.drawerSlots();i++)if(ItemStack.isSameItemSameComponents(t.drawerPreview(ProjectTableEntity.GRID+i),s))have+=t.drawerCount(ProjectTableEntity.GRID+i);
        for(var entry:ProjectTableContent.MATRICES){
            if(t.capacity(s)>=have+more)return;
            t.feedMatrices(new ItemStack(entry.get(),StorageMatrixItem.sockets(entry.get().tier)));
        }
        if(t.capacity(s)<have+more)throw new IllegalArgumentException("Fixture exceeds matrix capacity");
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
        h.assertTrue(t.feedMatrices(new ItemStack(ProjectTableContent.PRECISION_STORAGE_MATRIX.get(),2))==0,"accepted precision before its prerequisite");
        h.assertTrue(t.feedMatrices(held)==1&&t.feedMatrices(held)==0,"accepted excess of the first grade");
        var andesite=ProjectTableContent.ANDESITE_STORAGE_MATRIX.get();
        h.assertTrue(t.feedMatrices(new ItemStack(andesite,2))==2&&t.capacity(cobble(1))==4352,"partial second grade wrong");
        t.resetMachine(b.p);
        h.assertTrue(t.stacksPerSlot()==4&&b.p.getInventory().countItem(andesite)==2
            &&b.p.getInventory().countItem(ProjectTableContent.STORAGE_MATRIX.get())==4,"reset lost or promoted matrices");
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
        room(t,cobble(1),64);
        h.assertTrue(t.depositDrawer(-1,cobble(64),false).isEmpty()&&t.drawerCount(ProjectTableEntity.GRID)==32_000,"matrices did not reopen the slot");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void countsAndDepthPastSixteenBitsReachTheClientWhole(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var l=h.getLevel();
        for(var entry:ProjectTableContent.MATRICES)h.assertTrue(t.feedMatrices(new ItemStack(entry.get(),64))==StorageMatrixItem.sockets(entry.get().tier),"wrong socket count");
        h.assertTrue(t.capacity(cobble(1))==1_032_088_832,"incorrect terminal capacity");
        fill(t,cobble(1),1_032_088_828);
        var port=new ProjectTableItemPort(t,Direction.NORTH);
        h.assertTrue(port.insertItem(1,cobble(64),true).getCount()==60&&t.countItem(Items.COBBLESTONE)==1_032_088_828,"simulation mutated deep storage");
        h.assertTrue(port.insertItem(1,cobble(64),false).getCount()==60&&t.feedMatrices(new ItemStack(ProjectTableContent.INDUSTRIAL_STORAGE_MATRIX.get()))==0,"overflow at the final grade");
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
        // Exact counts travel in their own payload (#250); hand each one to the client as its handler would.
        server.countSink=u->client.readCounts(u.ordinals(),u.counts());
        server.sendAllDataToRemote();
        h.assertTrue(client.drawerTotal(0)==1_032_088_832,"client saw "+client.drawerTotal(0)+" instead of 1,032,088,832");
        h.assertTrue(client.stacksPerSlot()==16_126_388&&client.capacityFor(cobble(1))==1_032_088_832,"client depth wrong: "+client.stacksPerSlot());
        t.withdrawDrawer(ProjectTableEntity.GRID,64,false);server.broadcastChanges();
        h.assertTrue(client.drawerTotal(0)==1_032_088_768,"an update past 16 bits arrived torn: "+client.drawerTotal(0));
        b.p.containerMenu=b.p.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aLegacyMatrixCreditCarriesThroughAFabricationAndRefundsOnlyOnce(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var regs=h.getLevel().registryAccess();
        var old=t.saveWithoutMetadata(regs);
        old.putLong("MatrixStacks",2*864+3*4);
        t.loadWithComponents(old,regs);
        h.assertTrue(t.stacksPerSlot()==1744&&t.nextMatrixTier()==3,"old paid depth was recomputed");
        var precision=ProjectTableContent.PRECISION_STORAGE_MATRIX.get();
        h.assertTrue(t.feedMatrices(new ItemStack(precision,64))==3,"partial old grade did not carry into its tier");
        var shared=RefineryUpgrade.combine(regs,t.saveCustomOnly(regs),java.util.List.of()).orElseThrow();
        var copy=new ProjectTableEntity(t.getBlockPos(),t.getBlockState());
        copy.loadWithComponents(shared,regs);
        h.assertTrue(t.stacksPerSlot()==copy.stacksPerSlot()&&copy.nextMatrixTier()==4,"conversion lost matrix state");
        copy.resetMachine(b.p);
        copy.resetMachine(b.p);
        h.assertTrue(b.p.getInventory().countItem(precision)==5&&b.p.getInventory().countItem(ProjectTableContent.STORAGE_MATRIX.get())==3,"old and fitted grades refunded incorrectly");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void multipleBillionItemVariantsStillReportUsableStock(GameTestHelper h){
        var t=new ProjectTableGameTests.Bench(h).table;
        var types=new ItemStack[ProjectTableEntity.GRID+t.drawerSlots()];var counts=new int[types.length];
        for(int i=0;i<3;i++){
            var sample=cobble(1);sample.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Quarry "+i));
            int slot=ProjectTableEntity.GRID+i;types[slot]=sample;counts[slot]=1_032_088_832;
        }
        t.commitCounted(types,counts,null);
        var old=t.saveCustomOnly(h.getLevel().registryAccess());old.putLong("MatrixStacks",Long.MAX_VALUE);
        t.loadWithComponents(old,h.getLevel().registryAccess());
        h.assertTrue(t.capacity(cobble(1))==1_032_088_832&&t.countItem(Items.COBBLESTONE)==Integer.MAX_VALUE,"integer overflow in depth or item counts");
        h.assertTrue(t.withdrawDrawer(ProjectTableEntity.GRID,64,false).getCount()==64&&t.drawerCount(ProjectTableEntity.GRID)==1_032_088_768,"deep stock was lost during load");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theLateMatrixGradesCraftFromSpareMatricesAndRealCogCores(GameTestHelper h){
        var level=h.getLevel();
        var corners=java.util.List.of("coppermine:steel_ingot","coppermine:rose_gold_ingot","minecraft:amethyst_block","minecraft:diamond_block","coppermine:steel_block");
        int[] cores={0,1,2,3,3};
        for(int i=0;i<corners.size();i++){
            var outer=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(corners.get(i)));
            var previous=ProjectTableContent.MATRICES.get(i+3).get();
            var core=AdvancedWorksContent.COG_CORES.get(cores[i]).get();
            var cells=new java.util.ArrayList<ItemStack>();
            for(int slot=0;slot<9;slot++)cells.add(new ItemStack(slot==4?core:slot%2==0?outer:previous));
            var input=net.minecraft.world.item.crafting.CraftingInput.of(3,3,cells);
            var recipe=level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,level).orElseThrow();
            var output=recipe.value().assemble(input,level.registryAccess());
            h.assertTrue(output.getCount()==1&&output.is(ProjectTableContent.MATRICES.get(i+4).get()),"wrong result for matrix grade "+(i+5));
        }
        h.succeed();
    }
}
