package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MillingGradeGameTests {
    private static Item iron(){return BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:iron_fines"));}
    static Map<Item,Integer> count(IItemHandler port){
        var result=new HashMap<Item,Integer>();if(port!=null)for(int i=0;i<port.getSlots();i++){var s=port.getStackInSlot(i);if(!s.isEmpty())result.merge(s.getItem(),s.getCount(),Integer::sum);}return result;
    }
    static Map<Item,Integer> count(Container c){
        var result=new HashMap<Item,Integer>();for(int i=0;i<c.getContainerSize();i++){var s=c.getItem(i);if(!s.isEmpty())result.merge(s.getItem(),s.getCount(),Integer::sum);}return result;
    }
    static IItemHandler port(ServerLevel l,BlockPos at,Direction side){return l.getCapability(Capabilities.ItemHandler.BLOCK,at,side);}
    static void powered(ServerLevel l,BlockPos at){
        l.setBlockAndUpdate(at.west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        ((CreativeMotorBlockEntity)l.getBlockEntity(at.west())).generatedSpeed.setValue(128);
    }
    private static void grade(GameTestHelper h,int order,Item target,boolean old){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(4,13,4));
        var state=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("coppermine:milling_column")).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH);
        l.setBlockAndUpdate(at,state);var mill=(MillingColumnEntity)l.getBlockEntity(at);powered(l,at);
        var in=port(l,at,Direction.UP);var bottom=port(l,at,Direction.DOWN);
        l.setBlockAndUpdate(at.below(2),Blocks.BARREL.defaultBlockState());var bin=(Container)l.getBlockEntity(at.below(2));
        var seq=h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(mill.getSpeed())==128,"waiting for axle"));
        if(old){
            seq.thenExecute(()->{h.assertTrue(mill.productionOrder()==3&&mill.bottomSample().isEmpty(),"expected old default order with no sample");h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE,2),false).isEmpty(),"old cobble feed");})
                .thenWaitUntil(()->h.assertTrue(count(bottom).getOrDefault(iron(),0)==2&&count(bottom).getOrDefault(Items.FLINT,0)==2,"two earlier real mixed lots not ready"))
                .thenExecute(()->{h.assertTrue(in.insertItem(0,new ItemStack(Items.GRAVEL),false).isEmpty(),"last old gravel input rejected");})
                .thenWaitUntil(()->h.assertTrue(mill.stageWork(0)>0,"old third batch not committed"));
        }
        seq.thenExecute(()->{
            h.assertTrue(mill.setOrder(order)&&mill.bottomSample().isEmpty(),"wrong order or unwanted manual sample");
            h.assertTrue(bin.isEmpty()&&l.isEmptyBlock(at.below()),"old receiver stock would invalidate observation");
            l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());
            h.assertTrue(count(bottom).keySet().stream().allMatch(i->i==target),"cached bottom handler still offers old stock immediately after order "+order+": "+count(bottom));
            h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE,2),false).isEmpty(),"new two-cobble feed rejected");
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(target)==2,"waiting for grade "+order+"; actual barrel "+count(bin)))
        .thenIdle(130).thenExecute(()->{
            var barrel=count(bin);var hopper=count((Container)l.getBlockEntity(at.below()));var rear=count(port(l,at,Direction.SOUTH));
            LogUtils.getLogger().info("MILLING_GRADE order={} previousMixed={} direct hopper={} barrel={} rear={}",order,old,hopper,barrel,rear);
            h.assertTrue(hopper.isEmpty(),"drain did not settle");
            h.assertTrue(barrel.equals(Map.of(target,2)),"contaminated actual barrel "+barrel);
            if(old)h.assertTrue(rear.getOrDefault(iron(),0)==3&&rear.getOrDefault(Items.FLINT,0)==3,"lost stock or paid batch: "+rear);
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1100) public static void cleanTwoPassHopper(GameTestHelper h){grade(h,2,Items.GRAVEL,false);}
    @GameTest(template="test_room",timeoutTicks=1100) public static void cleanGravelOrderHopper(GameTestHelper h){grade(h,MillingColumnEntity.GRAVEL,Items.GRAVEL,false);}
    @GameTest(template="test_room",timeoutTicks=1100) public static void previousMixedStockThenTwoPassHopper(GameTestHelper h){grade(h,2,Items.GRAVEL,true);}
    @GameTest(template="test_room",timeoutTicks=1100) public static void previousMixedStockThenGravelOrderHopper(GameTestHelper h){grade(h,MillingColumnEntity.GRAVEL,Items.GRAVEL,true);}
    @GameTest(template="test_room",timeoutTicks=1100) public static void previousMixedStockThenOnePassHopper(GameTestHelper h){grade(h,1,Items.SAND,true);}
    @GameTest(template="test_room",timeoutTicks=1100) public static void previousMixedStockThenSandOrderHopper(GameTestHelper h){grade(h,MillingColumnEntity.SAND,Items.SAND,true);}
}
