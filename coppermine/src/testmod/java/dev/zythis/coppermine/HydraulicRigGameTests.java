package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class HydraulicRigGameTests {
    static void flume(ServerLevel l,BlockPos source,Direction downstream,int width,int length){
        Direction right=downstream.getCounterClockWise();
        for(int n=-1;n<=length;n++)for(int w=-1;w<=width;w++){
            var pos=source.relative(downstream,n).relative(right,w);
            l.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            if(n==-1||n==length||w==-1||w==width)l.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            else l.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        for(int w=0;w<width;w++)l.setBlockAndUpdate(source.relative(right,w),Blocks.WATER.defaultBlockState());
    }
    static void gauge(ServerLevel l,BlockPos pos){
        l.setBlockAndUpdate(pos,AllBlocks.STRESSOMETER.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP)
            .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE,true));
    }
    static StressGaugeBlockEntity meter(ServerLevel l,BlockPos p){return (StressGaugeBlockEntity)l.getBlockEntity(p);}
    static WaterWheelBlockEntity wheel(ServerLevel l,BlockPos p){return (WaterWheelBlockEntity)l.getBlockEntity(p);}
    static void putWheel(ServerLevel l,BlockPos pos,boolean large,boolean flat){
        l.setBlockAndUpdate(pos,large?AllBlocks.LARGE_WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,flat?Direction.Axis.Y:Direction.Axis.X)
            :AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING,flat?Direction.UP:Direction.EAST));
    }
    static void reference(GameTestHelper h,boolean large){
        var l=h.getLevel();var first=h.absolutePos(new BlockPos(1,18,4));
        int rpm=large?4:8;int stages=large?6:5;
        flume(l,first.below(large?2:1).north(3),Direction.SOUTH,4,7);
        for(int i=0;i<4;i++)putWheel(l,first.east(i),large,false);
        var gear=first.east(4);
        for(int i=0;i<stages;i++){
            l.setBlockAndUpdate(gear,AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
            var small=gear.above().relative((i%2==0)?Direction.SOUTH:Direction.NORTH);
            l.setBlockAndUpdate(small,AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
            gear=small.east();
        }
        var out=gear;gauge(l,out);
        h.startSequence().thenWaitUntil(()->{
            for(int i=0;i<4;i++)h.assertTrue(wheel(l,first.east(i))!=null&&Math.abs(wheel(l,first.east(i)).getGeneratedSpeed())==rpm,"wheel "+i+" not driving "+rpm+" RPM");
            var m=meter(l,out);h.assertTrue(Math.abs(m.getSpeed())==256,"real gauge still reads "+m.getSpeed()+" RPM, from "+wheel(l,first).getSpeed());
            float rated=4*rpm*(float)BlockStressValues.getCapacity(large?AllBlocks.LARGE_WATER_WHEEL.get():AllBlocks.WATER_WHEEL.get());
            h.assertTrue(m.getNetworkCapacity()==rated,"physical gauge capacity "+m.getNetworkCapacity()+" expected "+rated);
        }).thenExecute(()->{
            var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),large?"HeavySurvey":"ShaftSurvey"));
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));
            p.setPos(first.getX()+.5,first.getY()+1,first.getZ()+1.5);
            HydraulicCommission.inspect(p,first);
            p.setPos(out.getX()+.5,out.getY()+1,out.getZ()+1.5);
            HydraulicCommission.inspect(p,out);
            h.assertTrue(Copperline.has(p,"hydraulics/first_turn")&&Copperline.has(p,"hydraulics/geared_line")
                 &&Copperline.has(p,"hydraulics/heavy_line")==large,"physical inspection did not award the matching wheel tier");
            var m=meter(l,out);LogUtils.getLogger().info("HYDRAULIC native {}: four {} RPM wheels, {} doubling stages, stressometer {} RPM, {} SU, {} load",
                 large?"large":"standard",rpm,stages,m.getSpeed(),m.getNetworkCapacity(),m.getNetworkStress());
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=380) public static void fourStandardWheelsFiveDoublingsOnRealGauge(GameTestHelper h){reference(h,false);}
    @GameTest(template="test_room",timeoutTicks=380) public static void fourLargeWheelsSixDoublingsOnRealGauge(GameTestHelper h){reference(h,true);}

    @GameTest(template="test_room",timeoutTicks=360)
    public static void flatWheelsNeedTangentialRimFlow(GameTestHelper h){
        var l=h.getLevel();var small=h.absolutePos(new BlockPos(3,34,3));var big=small.above(7);
        for(var pos:new BlockPos[]{small,big}){
            flume(l,pos.below().north(2),Direction.SOUTH,1,5);putWheel(l,pos,pos.equals(big),true);
        }
        h.startSequence().thenIdle(45).thenExecute(()->{
            for(var pos:new BlockPos[]{small,big}){
                h.assertTrue(wheel(l,pos)!=null&&wheel(l,pos).getGeneratedSpeed()==0,"flat wheel was powered from directly beneath its hub");
                var rim=pos.east(pos.equals(big)?2:1);
                // A narrow tangential channel beside the rim. Use glass as its inner wall
                // only outside large-wheel structures. At the hub side the wheel forms the wall.
                for(int z=-3;z<=3;z++){
                    var cell=rim.south(z);
                    l.setBlockAndUpdate(cell.below(),Blocks.STONE.defaultBlockState());
                    l.setBlockAndUpdate(cell.east(),Blocks.STONE.defaultBlockState());
                    if(Math.abs(z)==3)l.setBlockAndUpdate(cell,Blocks.STONE.defaultBlockState());
                    if(!cell.west().equals(pos)&&!(pos.equals(big)&&Math.abs(z)<=1))l.setBlockAndUpdate(cell.west(),Blocks.STONE.defaultBlockState());
                }
                l.setBlockAndUpdate(rim.north(2),Blocks.WATER.defaultBlockState());
            }
        }).thenWaitUntil(()->{
            h.assertTrue(wheel(l,small)!=null&&Math.abs(wheel(l,small).getGeneratedSpeed())==8,"flat standard wheel with rim stream did not run");
            h.assertTrue(wheel(l,big)!=null&&Math.abs(wheel(l,big).getGeneratedSpeed())==4,"flat large wheel with rim stream did not run");
        }).thenExecute(()->LogUtils.getLogger().info("HYDRAULIC flat after tangential current: standard {} RPM, large {} RPM; directly below both hubs produced zero",wheel(l,small).getGeneratedSpeed(),wheel(l,big).getGeneratedSpeed())).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=420)
    public static void compactSeriesSuppliesMeasuredSharedLoadThenOverloadsAndRecovers(GameTestHelper h){
        var l=h.getLevel();var std=h.absolutePos(new BlockPos(2,48,3));var heavy=std.east();
        var source=std.below().west(2);
        flume(l,source,Direction.EAST,1,7);
        l.setBlockAndUpdate(std,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        l.setBlockAndUpdate(heavy,WaterMillContent.HEAVY.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        var out=heavy.east();gauge(l,out);
        var a=(CompactWaterMillEntity)l.getBlockEntity(std);var b=(CompactWaterMillEntity)l.getBlockEntity(heavy);var m=meter(l,out);
        float standard=32*(float)BlockStressValues.getCapacity(AllBlocks.WATER_WHEEL.get());
        float large=16*(float)BlockStressValues.getCapacity(AllBlocks.LARGE_WATER_WHEEL.get());
        float one=256*(float)BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get());int overload=(int)((standard+large)/one)+1;
        h.startSequence().thenWaitUntil(()->h.assertTrue(a.getGeneratedSpeed()==256&&b.getGeneratedSpeed()==256&&m.getNetworkCapacity()==standard+large&&m.getSpeed()==256,"mixed line capacity/speed "+m.getNetworkCapacity()+"/"+m.getSpeed()))
        .thenExecute(()->{for(int i=1;i<overload;i++)l.setBlockAndUpdate(out.east(i),AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));})
        .thenWaitUntil(()->h.assertTrue(m.getNetworkStress()==one*(overload-1)&&m.getSpeed()==256,"stable mixed network load "+m.getNetworkStress()+"/"+m.getNetworkCapacity()))
        .thenExecute(()->l.setBlockAndUpdate(out.east(overload),AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST)))
        .thenWaitUntil(()->h.assertTrue(m.isOverStressed()&&m.getSpeed()==0&&m.getNetworkStress()==one*overload,"overload did not stop real shaft"))
        .thenExecute(()->{LogUtils.getLogger().info("HYDRAULIC compact pair capacity {} SU, {} working presses at {} SU each, adding press {} stalls network",m.getNetworkCapacity(),overload-1,one,overload);for(int i=1;i<=overload;i++)l.setBlockAndUpdate(out.east(i),Blocks.AIR.defaultBlockState());})
        .thenWaitUntil(()->h.assertTrue(m.getSpeed()==256&&!m.isOverStressed(),"network did not recover after unloading"))
        .thenExecute(()->l.setBlockAndUpdate(source,Blocks.AIR.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(a.getGeneratedSpeed()==0&&b.getGeneratedSpeed()==0&&m.getSpeed()==0&&m.getNetworkCapacity()==0,"dry pair kept generating"))
        .thenExecute(()->l.setBlockAndUpdate(source,Blocks.WATER.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(m.getSpeed()==256&&m.getNetworkCapacity()==standard+large,"rewetting did not restart pair")).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=680)
    public static void compactIntakeDistinguishesCrossflowStillAndReverseWhileADryShaftPassesPower(GameTestHelper h){
        var l=h.getLevel();var pos=h.absolutePos(new BlockPos(3,42,3));var intake=pos.below();var out=pos.east();
        flume(l,intake.north(2),Direction.SOUTH,1,5);
        l.setBlockAndUpdate(pos,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        gauge(l,out);var mill=(CompactWaterMillEntity)l.getBlockEntity(pos);var m=meter(l,out);
        h.startSequence().thenIdle(40).thenExecute(()->{
            h.assertTrue(l.getFluidState(intake).getFlow(l,intake).z>.9&&mill.getGeneratedSpeed()==0&&m.getSpeed()==0,"perpendicular water drove the shaft");
            for(var face:Direction.Plane.HORIZONTAL)l.setBlockAndUpdate(intake.relative(face),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(intake,Blocks.WATER.defaultBlockState());
        }).thenIdle(25).thenExecute(()->{
            h.assertTrue(l.getFluidState(intake).isSource()&&mill.getGeneratedSpeed()==0&&m.getNetworkCapacity()==0,"still source drove the shaft");
            flume(l,intake.east(2),Direction.WEST,1,5);
        }).thenWaitUntil(()->h.assertTrue(mill.getGeneratedSpeed()==-256&&m.getSpeed()==-256&&m.getNetworkCapacity()==1024,"westward water did not reverse the standard shaft"))
        .thenExecute(()->l.setBlockAndUpdate(intake.east(2),Blocks.AIR.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(mill.getGeneratedSpeed()==0&&m.getNetworkCapacity()==0,"dry standard mill contributed torque"))
        .thenExecute(()->{
            var shaft=pos.west();
            l.setBlockAndUpdate(shaft,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
            ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)l.getBlockEntity(shaft)).generatedSpeed.setValue(32);
        }).thenWaitUntil(()->h.assertTrue(Math.abs(m.getSpeed())==32&&mill.getGeneratedSpeed()==0,"external 32 RPM drive could not pass through the dry mill"))
        .thenExecute(()->LogUtils.getLogger().info("HYDRAULIC compact intake: transverse and still source 0; westward -256 RPM/1024 SU; dry through-shaft transmitted external {} RPM while generating 0",m.getSpeed())).thenSucceed();
    }
}

