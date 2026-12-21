package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class HydraulicWashingChamberGameTests {
    static Item item(String path){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("coppermine",path)).orElseThrow();}
    static final String FINE="iron_fines", GRAIN="washed_iron_grain";
    static void motor(ServerLevel l,BlockPos at,Direction d,int rpm){
        l.setBlockAndUpdate(at,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,d));
        ((CreativeMotorBlockEntity)l.getBlockEntity(at)).generatedSpeed.setValue(rpm);
    }
    record NativeRig(DepotBlockEntity depot,List<EncasedFanBlockEntity> fans){
        boolean ready(){
            return fans.stream().allMatch(f->Math.abs(f.getSpeed())==128 && f.getAirFlowDirection()==f.getBlockState().getValue(BlockStateProperties.FACING)
                    && f.getAirCurrent().getTypeAt(3)==AllFanProcessingTypes.SPLASHING);
        }
    }
    static NativeRig rig(ServerLevel l,BlockPos at,List<Direction> sides){
        var fans=new ArrayList<EncasedFanBlockEntity>();l.setBlockAndUpdate(at.below(),AllBlocks.DEPOT.getDefaultState());
        for(var side:sides){
            var facing=side.getOpposite();var liquid=at.relative(side,2);var fan=at.relative(side,3);
            for(var pos:List.of(liquid.below(),liquid.above(),liquid.relative(side.getClockWise()),liquid.relative(side.getCounterClockWise())))l.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(at.relative(side),Blocks.IRON_BARS.defaultBlockState());l.setBlockAndUpdate(fan,AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING,facing));
            l.setBlockAndUpdate(liquid,Blocks.WATER.defaultBlockState());motor(l,at.relative(side,4),facing,128);
            fans.add((EncasedFanBlockEntity)l.getBlockEntity(fan));
        }
        return new NativeRig((DepotBlockEntity)l.getBlockEntity(at.below()),fans);
    }
    static HydraulicWashingChamberEntity chamber(ServerLevel l,BlockPos p){
        l.setBlockAndUpdate(p,FanModuleContent.WASHING_CHAMBER.get().defaultBlockState().setValue(FanModuleBlock.FACING,Direction.NORTH));
        return (HydraulicWashingChamberEntity)l.getBlockEntity(p);
    }
    static IItemHandler port(ServerLevel l,BlockPos p,Direction side){return l.getCapability(Capabilities.ItemHandler.BLOCK,p,side);}
    static boolean is(ItemStack s,Item item,int n){return s.is(item)&&s.getCount()==n;}
    @GameTest(template="test_room",timeoutTicks=500)
    public static void fourIntersectingWaterCurrentsAndChamberMatchOneRealDepotBatch(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,15,3));var single=rig(l,at,List.of(Direction.WEST));
        var four=rig(l,at.above(6),List.of(Direction.WEST,Direction.EAST,Direction.NORTH,Direction.SOUTH));
        var pos=at.above(12);var be=chamber(l,pos);motor(l,pos.west(),Direction.EAST,128);
        be.tank().fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
        long[] times={-1,-1,-1,-1};int n=32;
        h.startSequence().thenWaitUntil(()->h.assertTrue(single.ready()&&four.ready()&&Math.abs(be.getSpeed())==128,"waiting for all five real fan currents and chamber shaft"))
        .thenExecute(()->{
            times[0]=h.getTick();single.depot.setHeldItem(new ItemStack(item(FINE),n));four.depot.setHeldItem(new ItemStack(item(FINE),n));
            h.assertTrue(port(l,pos,Direction.UP).insertItem(0,new ItemStack(item(FINE),n),false).isEmpty(),"top intake refused batch");
            h.assertTrue(be.calculateStressApplied()==four.fans.stream().mapToDouble(f->f.calculateStressApplied()).sum(),"chamber does not load the shaft like four native Encased Fans");
        }).thenWaitUntil(()->{
            if(times[1]==-1 && is(single.depot.getHeldItem(),item(GRAIN),2*n))times[1]=h.getTick()-times[0];
            if(times[2]==-1 && is(four.depot.getHeldItem(),item(GRAIN),2*n))times[2]=h.getTick()-times[0];
            if(times[3]==-1 && is(port(l,pos,Direction.DOWN).extractItem(0,64,true),item(GRAIN),2*n))times[3]=h.getTick()-times[0];
            h.assertTrue(times[1]>=0&&times[2]>=0&&times[3]>=0,"waiting for all three real grain stacks");
        }).thenExecute(()->{
            int cfg=AllConfigs.server().kinetics.fanProcessingTime.get();int ticks=(2*cfg+3+3)/4;
            h.assertTrue(Math.abs(times[1]-(2*cfg+3))<=1 && Math.abs(times[2]-ticks)<=1 && Math.abs(times[3]-times[2])<=1,
                "unexpected time for native one/four and compact four: "+java.util.Arrays.toString(times));
            h.assertTrue(is(port(l,pos,Direction.DOWN).extractItem(0,64,false),item(GRAIN),64) && port(l,pos,Direction.DOWN).getStackInSlot(0).isEmpty() && be.tank().getFluidAmount()==1000,"wrong output, repeat payout or water loss");
            LogUtils.getLogger().info("WASH_REFERENCE batch={} fanRPM=128 nativeOneTicks={} nativeFourTicks={} chamberTicks={} output=64 chamberSU={} nativeFourSU={}",n,times[1],times[2],times[3],128*be.calculateStressApplied(),four.fans.stream().mapToDouble(f->128*f.calculateStressApplied()).sum());
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=650)
    public static void hoppersRespectWaterStoppedDriveAndOneLockedBatch(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,6,3));var be=chamber(l,p);
        l.setBlockAndUpdate(p.above(),Blocks.HOPPER.defaultBlockState());l.setBlockAndUpdate(p.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(p.below(),Blocks.HOPPER.defaultBlockState());
        var feeder=(Container)l.getBlockEntity(p.above());var bin=(Container)l.getBlockEntity(p.below(2));var in=port(l,p,Direction.UP);var out=port(l,p,Direction.DOWN);
        var water=l.getCapability(Capabilities.FluidHandler.BLOCK,p,Direction.NORTH);
        h.assertTrue(port(l,p,Direction.NORTH)==null && in.extractItem(0,5,false).isEmpty() && is(out.insertItem(0,new ItemStack(item(FINE)),false),item(FINE),1) && is(in.insertItem(0,new ItemStack(Items.DIAMOND),false),Items.DIAMOND,1),"invalid top/front/bottom items passed a port");
        water.fill(new FluidStack(Fluids.WATER,999),FluidAction.EXECUTE);motor(l,p.west(),Direction.EAST,64);feeder.setItem(0,new ItemStack(item(FINE),16));
        int[] left={0};
        h.startSequence().thenWaitUntil(()->h.assertTrue(feeder.isEmpty()&&is(in.getStackInSlot(0),item(FINE),16),"waiting for vanilla inlet hopper"))
        .thenIdle(28).thenExecute(()->{
            h.assertTrue(be.getSpeed()!=0 && be.workingStack().isEmpty() && bin.isEmpty(),"a partial water charge washed items");
            water.fill(new FluidStack(Fluids.WATER,1),FluidAction.EXECUTE);
        }).thenWaitUntil(()->h.assertTrue(be.workingStack().getCount()==16 && be.remainingExposures()<115,"first full batch never started"))
        .thenExecute(()->{l.removeBlock(p.west(),false);feeder.setItem(0,new ItemStack(item(FINE),3));})
        .thenIdle(3).thenExecute(()->{left[0]=be.remainingExposures();h.assertTrue(be.getSpeed()==0 && left[0]>0,"no stopped mid-cycle state");})
        .thenIdle(37).thenExecute(()->{
            h.assertTrue(be.remainingExposures()==left[0] && be.workingStack().getCount()==16 && is(in.getStackInSlot(0),item(FINE),3) && bin.isEmpty(),"stationary shaft advanced or later input changed the batch");
            motor(l,p.west(),Direction.EAST,-64);
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(item(GRAIN))==38,"vanilla discharge hopper has not collected both lots"))
        .thenExecute(()->h.assertTrue(be.tank().getFluidAmount()==1000 && be.workingStack().isEmpty() && in.getStackInSlot(0).isEmpty() && out.getStackInSlot(0).isEmpty(),"fuel was consumed or stock persisted after discharge")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=950)
    public static void blockedOutputAndAnUnstartedBatchSurviveOrdinaryPacking(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));var dest=at.south(3);l.setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());
        var be=chamber(l,at);var in=port(l,at,Direction.UP);var out=port(l,at,Direction.DOWN);motor(l,at.west(),Direction.EAST,128);
        be.tank().fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);in.insertItem(0,new ItemStack(item(FINE),64),false);
        var p=CopperlineGameTests.actor(l,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"WashMover"));p.getAbilities().instabuild=false;
        final ItemStack[] parcel={ItemStack.EMPTY};final Direction[] shaft={Direction.EAST};
        h.startSequence().thenWaitUntil(()->h.assertTrue(is(out.getStackInSlot(0),item(GRAIN),64),"waiting for real 128-grain wash"))
        .thenExecute(()->in.insertItem(0,new ItemStack(item(FINE),4),false)).thenIdle(90).thenExecute(()->{
            h.assertTrue(is(in.getStackInSlot(0),item(FINE),4) && be.workingStack().isEmpty() && is(out.extractItem(0,64,true),item(GRAIN),64),"full output failed to preserve queued inputs");
            p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.4);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));h.assertTrue(p.gameMode.destroyBlock(at),"survival pickaxe failed to mine chamber");
            var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5));
            h.assertTrue(drops.size()==1&&drops.getFirst().getItem().is(FanModuleContent.WASHING_CHAMBER.get().asItem())&&drops.getFirst().getItem().has(FanModuleContent.CARGO.get()),"packed chamber spilled, lost or duplicated its stock");
            parcel[0]=drops.getFirst().getItem();drops.getFirst().discard();p.setItemInHand(InteractionHand.MAIN_HAND,parcel[0]);p.setPos(dest.getX()+.5,dest.getY(),dest.getZ()+2);p.setYRot(0);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(dest.below()).add(0,.5,0),Direction.UP,dest.below(),false));
            h.assertTrue(p.getMainHandItem().isEmpty()&&l.getBlockEntity(dest) instanceof HydraulicWashingChamberEntity,"ordinary placement did not restore packed chamber");
            var copy=(HydraulicWashingChamberEntity)l.getBlockEntity(dest);shaft[0]=copy.getBlockState().getValue(FanModuleBlock.FACING).getClockWise();
            var restored=port(l,dest,Direction.DOWN);h.assertTrue(out.extractItem(0,64,false).isEmpty() && is(in.insertItem(0,new ItemStack(item(FINE)),false),item(FINE),1),"stale moved-machine endpoints still transfer items");
            h.assertTrue(copy.getSpeed()==0 && copy.tank().getFluidAmount()==1000 && is(port(l,dest,Direction.UP).getStackInSlot(0),item(FINE),4)
                && is(restored.extractItem(0,64,false),item(GRAIN),64) && is(restored.extractItem(0,64,false),item(GRAIN),64) && restored.extractItem(0,64,false).isEmpty(),"real contents were lost, duplicated or rerolled on relocation");
            motor(l,dest.relative(shaft[0].getOpposite()),shaft[0],128);
        }).thenWaitUntil(()->h.assertTrue(is(port(l,dest,Direction.DOWN).getStackInSlot(0),item(GRAIN),8),"restored four queued fines did not wash once")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=540)
    public static void theNativeByproductRollSurvivesBackpressureAndSaveRead(GameTestHelper h){
        var l=h.getLevel();var pos=h.absolutePos(new BlockPos(3,4,3));var be=chamber(l,pos);
        var raw=BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:crushed_raw_copper"));
        var nugget=BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:copper_nugget"));
        be.tank().fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);motor(l,pos.west(),Direction.EAST,128);
        port(l,pos,Direction.UP).insertItem(0,new ItemStack(raw,16),false);
        var out=port(l,pos,Direction.DOWN);var snapshot=new net.minecraft.nbt.CompoundTag[1];
        h.startSequence().thenWaitUntil(()->h.assertTrue(be.remainingExposures()>0,"no active raw copper batch"))
        .thenExecute(()->l.removeBlock(pos.west(),false)).thenIdle(3).thenExecute(()->{
            var before=be.remainingExposures();var saved=be.saveWithFullMetadata(l.registryAccess());
            be.loadWithComponents(saved,l.registryAccess());
            h.assertTrue(is(be.workingStack(),raw,16)&&be.remainingExposures()==before,"save/read changed frozen batch or partial work");
            motor(l,pos.west(),Direction.EAST,128);
        }).thenWaitUntil(()->h.assertTrue(!out.getStackInSlot(0).isEmpty(),"native raw copper wash has not completed: "+be.getSpeed()+" rpm, water "+be.tank().getFluidAmount()+", remaining "+be.remainingExposures()+", job "+be.workingStack()+", output "+out.getStackInSlot(0)+", removed "+be.isRemoved()))
        .thenExecute(()->{
            snapshot[0]=be.saveWithFullMetadata(l.registryAccess()).getCompound("CopperlineModule").copy();
            for(int i=0;i<12;i++)out.extractItem(0,1,true);
        }).thenIdle(90).thenExecute(()->{
            var saved=be.saveWithFullMetadata(l.registryAccess());
            h.assertTrue(saved.getCompound("CopperlineModule").equals(snapshot[0]),"chance outputs rerolled while blocked or on simulation");
            be.loadWithComponents(saved,l.registryAccess());
            h.assertTrue(be.saveWithFullMetadata(l.registryAccess()).getCompound("CopperlineModule").equals(snapshot[0]),"reload altered a stored roll");
            int expected=0;var all=snapshot[0].getList("Products",net.minecraft.nbt.Tag.TAG_COMPOUND);
            for(var v:all){var s=ItemStack.parseOptional(l.registryAccess(),(net.minecraft.nbt.CompoundTag)v);if(s.is(Items.CLAY_BALL))expected+=s.getCount();}
            int copper=0,clay=0;
            for(int i=0;i<24&&!out.getStackInSlot(0).isEmpty();i++){
                var s=out.extractItem(0,64,false);
                if(s.is(nugget))copper+=s.getCount();else if(s.is(Items.CLAY_BALL))clay+=s.getCount();else h.fail("unexpected washing byproduct "+s);
            }
            h.assertTrue(copper==144 && clay==expected && clay<=16 && out.getStackInSlot(0).isEmpty(),"native 9 copper per item and optional original clay count not conserved");
            LogUtils.getLogger().info("WASH_ROLL nativeCrushedCopper=16 copperNuggets={} clayBeforeReload={} clayAfterReload={} probes=12",copper,expected,clay);
        }).thenSucceed();
    }
}
