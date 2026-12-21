package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.IItemHandler;

/** Refines physical inputs using the shipped machine, native motors/water mills, hoppers and ordinary survival pickup. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class QuarryRefineryGameTests {
    private static QuarryRefineryEntity install(ServerLevel l, BlockPos at) {
        l.setBlockAndUpdate(at,RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        return (QuarryRefineryEntity)l.getBlockEntity(at);
    }
    private static IItemHandler face(ServerLevel l,BlockPos at,Direction d){return l.getCapability(Capabilities.ItemHandler.BLOCK,at,d);}
    private static CompoundTag work(QuarryRefineryEntity be){return be.saveWithoutMetadata(be.getLevel().registryAccess()).getCompound("CopperlineRefiner").copy();}
    private static void record(Map<Item,Integer> m,ItemStack s){if(!s.isEmpty())m.merge(s.getItem(),s.getCount(),Integer::sum);}
    private static Map<Item,Integer> drain(IItemHandler out){var result=new HashMap<Item,Integer>();for(int i=0;i<out.getSlots();i++)record(result,out.extractItem(i,64,false));return result;}
    private static Map<Item,Integer> inventory(Container bin){var result=new HashMap<Item,Integer>();for(int i=0;i<bin.getContainerSize();i++)record(result,bin.getItem(i));return result;}
    private static Item id(String name){return BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse("coppermine:"+name)).orElseThrow();}
    private static void checkProducts(GameTestHelper h,Map<Item,Integer> goods,int count){
        for(String name:List.of("iron_fines","copper_fines","zinc_fines","clay_dust"))h.assertTrue(goods.getOrDefault(id(name),0)==count,"wrong "+name+" yield: "+goods);
        for(var e:goods.entrySet())h.assertTrue(Set.of(id("iron_fines"),id("copper_fines"),id("zinc_fines"),id("clay_dust"),id("coal_dust"),Items.FLINT,Items.CLAY_BALL).contains(e.getKey())&&e.getValue()<=count,"unexpected product or repeated chance result: "+goods);
    }
    @GameTest(template="test_room",timeoutTicks=2200)
    public static void streamDrivenRefineryPaysAllFourLoadsAndRecovers(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(6,10,5));var block=install(l,at);var mill=at.west(4);
        HydraulicRigGameTests.flume(l,mill.below().west(),Direction.EAST,1,4);
        for(int n=1;n<=3;n++)l.setBlockAndUpdate(at.west(n),AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        l.setBlockAndUpdate(mill,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        var engine=(CompactWaterMillEntity)l.getBlockEntity(mill);engine.setSelectedRpm(32);
        l.setBlockAndUpdate(at.above(),Blocks.HOPPER.defaultBlockState());l.setBlockAndUpdate(at.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());
        var feed=(Container)l.getBlockEntity(at.above());var bin=(Container)l.getBlockEntity(at.below(2));var intake=face(l,at,Direction.UP);var out=face(l,at,Direction.DOWN);
        h.assertTrue(intake!=null&&out!=null&&face(l,at,Direction.NORTH)==null&&out.insertItem(0,new ItemStack(Items.COBBLESTONE),true).getCount()==1,"incorrect external faces");
        double expected=BlockStressValues.getImpact(AllBlocks.MILLSTONE.get())*2+BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get())*2;
        var frozen=new CompoundTag[2];var stages=new boolean[3];
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(block.getSpeed())==32&&engine.networkDemand()==768&&block.calculateStressApplied()==expected,"wet 32 RPM shaft must pay 768 of its 1024 SU"))
        .thenExecute(()->feed.setItem(0,new ItemStack(Items.COBBLESTONE,4)))
        .thenWaitUntil(()->{h.assertTrue(feed.isEmpty()&&block.stageInput(0).is(Items.COBBLESTONE)&&block.workRemaining(0)>15,"wait for actual hopper-fed first pass");stages[0]=true;engine.setSelectedRpm(64);})
        .thenWaitUntil(()->h.assertTrue(block.isOverStressed()&&block.getSpeed()==0&&engine.networkDemand()==1536&&engine.networkBudget()==1024,"64 RPM should overload one standard source"))
        .thenExecute(()->frozen[0]=work(block)).thenIdle(36)
        .thenExecute(()->{h.assertTrue(work(block).equals(frozen[0])&&bin.isEmpty(),"overstressed machinery advanced a batch");l.setBlockAndUpdate(at.south(),Blocks.REDSTONE_BLOCK.defaultBlockState());engine.setSelectedRpm(32);})
        .thenWaitUntil(()->h.assertTrue(block.isPaused()&&Math.abs(block.getSpeed())==32,"redstone must stop processing while the axle still turns"))
        .thenExecute(()->frozen[1]=work(block)).thenIdle(35)
        .thenExecute(()->{h.assertTrue(work(block).equals(frozen[1]),"redstone brake spent work");l.removeBlock(at.south(),false);})
        .thenWaitUntil(()->{
            stages[1]|=block.stageInput(1).is(Items.SAND);stages[2]|=block.stageInput(2).is(Items.GRAVEL);
            h.assertTrue(stages[0]&&stages[1]&&stages[2]&&bin.countItem(id("clay_dust"))==4,"wait for both real intermediates and hopper discharge "+inventory(bin));
        }).thenIdle(110).thenExecute(()->{var goods=inventory(bin);checkProducts(h,goods,4);h.assertTrue(feed.isEmpty()&&drain(out).isEmpty(),"stock unaccounted for at final discharge");LogUtils.getLogger().info("QUARRY_REFINERY water 32RPM load768/1024, 64RPM stalled1536/1024, redstone held, four paid hopper lots {}",goods);}).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=650)
    public static void elapsedWorkTracksTwoNativeMillstonesAndWheels(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,14,2));var refinery=install(l,at);RollCrusherGameTests.motor(l,at.west(),Direction.EAST,64);
        var mills=new MillstoneBlockEntity[2];for(int i=0;i<2;i++){var q=at.offset(2+i*2,0,1);l.setBlockAndUpdate(q,AllBlocks.MILLSTONE.getDefaultState());RollCrusherGameTests.motor(l,q.below(),Direction.UP,64);mills[i]=(MillstoneBlockEntity)l.getBlockEntity(q);}
        var mid=at.offset(3,0,5);var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(mid.east(),wheel);l.setBlockAndUpdate(mid.west(),wheel);RollCrusherGameTests.motor(l,mid.east().south(),Direction.NORTH,64);RollCrusherGameTests.motor(l,mid.west().south(),Direction.NORTH,-64);
        for(int x=-1;x<=1;x++)l.setBlockAndUpdate(mid.offset(x,-1,0),Blocks.STONE.defaultBlockState());
        var start=new long[1];var finish=new long[]{-1,-1};var transfers=new boolean[2];
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(refinery.getSpeed())==64&&Math.abs(mills[0].getSpeed())==64&&Math.abs(mills[1].getSpeed())==64&&AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(l.getBlockState(mid))&&l.getBlockState(mid).getValue(CrushingWheelControllerBlock.VALID),"reference speeds "+refinery.getSpeed()+"/"+mills[0].getSpeed()+"/"+mills[1].getSpeed()+", wheels "+l.getBlockState(mid)+"/"+l.getBlockState(mid.east())))
        .thenExecute(()->{start[0]=h.getTick();h.assertTrue(mills[0].inputInv.insertItem(0,new ItemStack(Items.COBBLESTONE),false).isEmpty()&&face(l,at,Direction.UP).insertItem(0,new ItemStack(Items.COBBLESTONE),false).isEmpty(),"reference or combined inlet refused cobble");})
        .thenWaitUntil(()->{
            var wheels=(CrushingWheelControllerBlockEntity)l.getBlockEntity(mid);
            for(int i=0;i<2;i++)if(!transfers[i])for(int j=0;j<mills[i].outputInv.getSlots();j++){
                var result=mills[i].outputInv.extractItem(j,1,false);if(result.isEmpty())continue;
                h.assertTrue(result.is(i==0?Items.SAND:Items.GRAVEL),"unexpected native intermediate "+result);
                var target=i==0?mills[1].inputInv:wheels.inventory;h.assertTrue(target.insertItem(0,result,false).isEmpty(),"reference transfer refused");transfers[i]=true;break;}
            if(transfers[1]&&wheels.inventory.isEmpty()&&finish[0]<0)finish[0]=h.getTick()-start[0];
            if(!face(l,at,Direction.DOWN).getStackInSlot(0).isEmpty()&&finish[1]<0)finish[1]=h.getTick()-start[0];
            h.assertTrue(finish[0]>=0&&finish[1]>=0,"waiting for reference and refinery "+Arrays.toString(finish));
        }).thenExecute(()->{h.assertTrue(Math.abs(finish[0]-finish[1])<=3,"work diverged from actual native mills+rolls "+Arrays.toString(finish));checkProducts(h,drain(face(l,at,Direction.DOWN)),1);LogUtils.getLogger().info("QUARRY_REFINERY native_open_transfer={} combined={} at64",finish[0],finish[1]);}).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void fullOutletRetainsPaidChanceAndPartialWorkThroughSurvivalMove(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,9,2));var to=at.south(4);var be=install(l,at);var actor=RollCrusherGameTests.actor(l);
        var tag=be.saveWithFullMetadata(l.registryAccess());var full=NonNullList.withSize(9,ItemStack.EMPTY);for(int i=0;i<9;i++)full.set(i,new ItemStack(Items.DIRT,64));var module=tag.getCompound("CopperlineRefiner");ContainerHelper.saveAllItems(module,full,l.registryAccess());be.loadWithComponents(tag,l.registryAccess());
        var in=face(l,at,Direction.UP);var out=face(l,at,Direction.DOWN);h.assertTrue(out.getStackInSlot(0).is(Items.DIRT)&&out.getStackInSlot(8).getCount()==64,"fixture failed to fill physical discharge");
        h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE,5),false).isEmpty(),"unpowered intake failed to buffer stock");
        var unopened=work(be);var saved=new CompoundTag[1];var firstPaid=new HashMap<Item,Integer>();var all=new HashMap<Item,Integer>();
        h.startSequence().thenIdle(22).thenExecute(()->{h.assertTrue(work(be).equals(unopened),"unpowered inlet began work");RollCrusherGameTests.motor(l,at.west(),Direction.EAST,-128);})
        .thenWaitUntil(()->{var t=work(be).getCompound("Stage2");h.assertTrue(!t.getList("Products",Tag.TAG_COMPOUND).isEmpty()&&be.stageInput(0).is(Items.COBBLESTONE),"wait for paid final roll behind full outlet and partial upstream lot");l.removeBlock(at.west(),false);})
        .thenIdle(6).thenExecute(()->{
            saved[0]=work(be);for(var v:saved[0].getCompound("Stage2").getList("Products",Tag.TAG_COMPOUND))record(firstPaid,ItemStack.parseOptional(l.registryAccess(),((CompoundTag)v).getCompound("Stack")));
            checkProducts(h,firstPaid,1);for(int i=0;i<32;i++)h.assertTrue(out.extractItem(i%9,64,true).getCount()==64,"simulated drain lost full slot");
        }).thenIdle(28).thenExecute(()->{
            h.assertTrue(work(be).equals(saved[0]),"chance list or partial work changed with blocked outlet and no power");
            actor.setPos(at.getX()+.5,at.getY(),at.getZ()-1.5);actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));h.assertTrue(actor.gameMode.destroyBlock(at),"survival could not pack");
            var ds=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.45));h.assertTrue(ds.size()==1,"contents spilled or duplicate housing");var kit=ds.getFirst().getItem().copy();ds.getFirst().discard();
            h.assertTrue(kit.getMaxStackSize()==1&&kit.has(FanModuleContent.CARGO.get())&&kit.get(FanModuleContent.CARGO.get()).copyTag().equals(saved[0]),"packed kit differs from paid stock");
            l.setBlockAndUpdate(to.below(),Blocks.STONE.defaultBlockState());actor.setItemInHand(InteractionHand.MAIN_HAND,kit);RollCrusherGameTests.place(actor,to,Direction.NORTH);
            var placed=(QuarryRefineryEntity)l.getBlockEntity(to);h.assertTrue(placed!=null&&work(placed).equals(saved[0])&&in.getSlots()==0&&out.getSlots()==0,"restored inventory or stale capability");
            var stored=placed.saveWithFullMetadata(l.registryAccess());placed.loadWithComponents(stored,l.registryAccess());h.assertTrue(work(placed).equals(saved[0]),"reloading changed paid stock");
            var real=face(l,to,Direction.DOWN);h.assertTrue(drain(real).getOrDefault(Items.DIRT,0)==576,"hidden stock changed on move");RollCrusherGameTests.motor(l,to.west(),Direction.EAST,128);
        }).thenWaitUntil(()->{
            var collected=drain(face(l,to,Direction.DOWN));if(!collected.isEmpty()&&all.isEmpty())h.assertTrue(collected.equals(firstPaid),"the already-rolled chance bundle changed "+collected+" vs "+firstPaid);
            collected.forEach((i,n)->all.merge(i,n,Integer::sum));h.assertTrue(all.getOrDefault(id("clay_dust"),0)==5,"waiting for five complete formerly blocked lots");
        }).thenExecute(()->{checkProducts(h,all,5);LogUtils.getLogger().info("QUARRY_REFINERY paid before packing={} final five lots={}",firstPaid,all);}).thenSucceed();
    }
}

