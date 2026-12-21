package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class GroupedDrawerUpgradeGameTests {
    @GameTest(template="test_room")
    public static void actualPackedItemFrom020PlacesItsStoredStockOnce(GameTestHelper h) throws java.io.IOException {
        var b=new ProjectTableGameTests.Bench(h);var l=h.getLevel();var dest=b.at.east(2);var floor=dest.below();
        l.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());ItemStack old;
        // Captured from a pickup in a clean 0.20.0 survival world. The fixture contains only the item.
        try(var stream=GroupedDrawerUpgradeGameTests.class.getResourceAsStream("/fixtures/coppermine/project_table_0_20_0.nbt")){
            if(stream==null)throw new IllegalStateException("missing old packed table fixture");
            old=ItemStack.parseOptional(l.registryAccess(),net.minecraft.nbt.NbtIo.readCompressed(stream,net.minecraft.nbt.NbtAccounter.create(1024*1024)));
        }
        h.assertTrue(old.is(ProjectTableContent.ITEM.get())&&old.has(DataComponents.CONTAINER),"corrupt old item");
        b.p.setPos(dest.getX()+.5,dest.getY(),dest.getZ()+1.5);b.p.setItemInHand(InteractionHand.MAIN_HAND,old);
        b.p.gameMode.useItemOn(b.p,l,old,InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false));
        var t=(ProjectTableEntity)l.getBlockEntity(dest);h.assertTrue(t!=null&&b.p.getMainHandItem().isEmpty()&&t.isPinned()&&t.drawerSlots()==54&&t.pattern(4).is(Items.OAK_LOG),"failed to place old packed project");
        var named=ProjectTableGameTests.marked(Items.DIRT,"East tunnel sample",1);
        int plain=0,marked=0,filled=0;for(int n=9;n<t.getContainerSize();n++){var key=t.getItem(n);if(key.isEmpty())continue;filled++;
            if(ItemStack.isSameItemSameComponents(named,key))marked+=t.drawerCount(n);else if(key.is(Items.DIRT))plain+=t.drawerCount(n);}
        h.assertTrue(filled==4&&plain==1745&&marked==7&&t.getItem(4).is(Items.OAK_LOG),"old components were lost, repeated, or mixed together");h.succeed();
    }

    @GameTest(template="test_room")
    public static void largestLegacyDrawerKeepsAllItemsWhenReloadedAndCarried(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var regs=h.getLevel().registryAccess();
        var old=new CompoundTag();var fittings=new CompoundTag();var fit=NonNullList.withSize(8,ItemStack.EMPTY);
        fit.set(0,new ItemStack(ProjectTableContent.PACKED_BARREL_DRAWER.get()));fit.set(1,fit.get(0).copy());ContainerHelper.saveAllItems(fittings,fit,regs);old.put("BarrelDrawerFittings",fittings);
        var stock=NonNullList.withSize(252,ItemStack.EMPTY);
        var dirt=ProjectTableGameTests.marked(Items.DIRT,"Floodplain",1);dirt.set(DataComponents.MAX_STACK_SIZE,99);
        for(int i=9;i<252;i++)stock.set(i,dirt.copyWithCount(99));
        stock.set(4,new ItemStack(Items.OAK_LOG,3));ContainerHelper.saveAllItems(old,stock,regs);
        t.loadCustomOnly(old,regs);int expected=243*99;
        h.assertTrue(t.drawerSlots()==243&&t.drawerCount(9)==expected&&t.getItem(9).getCount()==99,"did not fold every legacy drawer with its original components");
        for(int i=10;i<252;i++)h.assertTrue(t.getItem(i).isEmpty()&&t.drawerCount(i)==0,"legacy duplicate still occupies a category");
        var snapshot=t.saveWithFullMetadata(regs);t.loadWithComponents(snapshot,regs);
        b.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
        h.assertTrue(b.p.gameMode.destroyBlock(b.at),"survival packing denied");var moved=ProjectTableGameTests.pickUpAndPlace(h,b.p,b.at,b.at.east(2),true);
        h.assertTrue(moved.drawerSlots()==243&&moved.drawerCount(9)==expected&&moved.getItem(4).getCount()==3,"placed counted table lost reserve, grid, or fittings");
        var out=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,moved.getBlockPos(),Direction.DOWN);int n=0;ItemStack actual;
        while(!(actual=out.extractItem(0,Integer.MAX_VALUE,false)).isEmpty()){h.assertTrue(ItemStack.isSameItemSameComponents(dirt,actual)&&actual.getCount()<=99,"illegal extracted stack or changed components");n+=actual.getCount();h.assertTrue(n<=expected,"more dirt than entered");}
        h.assertTrue(n==expected&&moved.drawerCount(9)==0&&moved.getItem(9).isEmpty(),"did not pay exact old stock once");
        LogUtils.getLogger().info("DRAWER_MIGRATION recovered {} old component-bearing dirt across nine pages through survival break, replacement and legal withdrawals",n);h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=360)
    public static void hoppersTopUpAFullPageAndWithdrawPastTheFirstStack(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var l=h.getLevel();
        t.setItem(9,new ItemStack(Items.DIRT,64));for(int i=10;i<36;i++)t.setItem(i,ProjectTableGameTests.marked(Items.DIRT,"Sample "+i,64));
        l.setBlockAndUpdate(b.at.above(),Blocks.HOPPER.defaultBlockState());var top=(Container)l.getBlockEntity(b.at.above());top.setItem(0,new ItemStack(Items.DIRT,5));
        h.startSequence().thenWaitUntil(()->h.assertTrue(top.isEmpty()&&t.drawerCount(9)==69,"an actual hopper could not top up dirt with every supply slot occupied"))
        .thenExecute(()->{
            var out=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,Direction.DOWN);
            h.assertTrue(out.extractItem(0,32000,true).getCount()==64&&t.drawerCount(9)==69,"simulation spent stock or produced oversized stack");
            h.assertTrue(out.extractItem(0,32000,false).getCount()==64&&t.drawerCount(9)==5,"drawer did not dispense one normal stack");
            l.setBlockAndUpdate(b.at.below(),Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER,Direction.EAST));
        }).thenWaitUntil(()->h.assertTrue(t.drawerCount(9)==0&&((Container)l.getBlockEntity(b.at.below())).getItem(0).getCount()==5,"hopper did not receive all five remaining plain dirt"))
        .thenSucceed();
    }
}
