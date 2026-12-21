package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class HydraulicFlumeGameTests {
    static void channel(ServerLevel l,BlockPos head,Direction downstream,int length) {
        var side=downstream.getClockWise();
        for(int n=-1;n<=length;n++) {
            var pos=head.relative(downstream,n);
            l.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(pos.relative(side),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(pos.relative(side.getOpposite()),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(pos,n<0||n==length?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        }
        l.setBlockAndUpdate(head,Blocks.WATER.defaultBlockState());
    }
    static CompactWaterMillEntity mill(ServerLevel l,BlockPos p,Direction.Axis axis,boolean heavy) {
        l.setBlockAndUpdate(p,(heavy?WaterMillContent.HEAVY:WaterMillContent.STANDARD).get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS,axis));
        return (CompactWaterMillEntity)l.getBlockEntity(p);
    }
    static StressGaugeBlockEntity gaugeX(ServerLevel l,BlockPos p) {
        l.setBlockAndUpdate(p,AllBlocks.STRESSOMETER.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP)
            .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE,true));
        return (StressGaugeBlockEntity)l.getBlockEntity(p);
    }
    static Vec3 flow(ServerLevel l,BlockPos water){return l.getFluidState(water).getFlow(l,water);}

    // Derive expectations from Create's physical reference gearing, not the compact mill's implementation.
    static int expectedRpm(boolean heavy){
        int raw=heavy?4:8,ceiling=AllConfigs.server().kinetics.maxRotationSpeed.get();
        for(int i=0;i<(heavy?6:5)&&raw*2<=ceiling;i++)raw*=2;
        return raw;
    }
    static float expectedSU(boolean heavy){
        return (float)(4*(heavy?4:8)*BlockStressValues.getCapacity(heavy?AllBlocks.LARGE_WATER_WHEEL.get():AllBlocks.WATER_WHEEL.get()));
    }

    @GameTest(template="test_room",timeoutTicks=300)
    public static void stillSourceCrossAndDiagonalCurrentsAreNotDrive(GameTestHelper h) {
        var l=h.getLevel();var origin=h.absolutePos(new BlockPos(3,82,3));
        var still=origin;var spring=origin.above(4);var cross=origin.above(8);var diagonal=origin.above(12);
        channel(l,still.below(),Direction.EAST,1);channel(l,spring.below(),Direction.EAST,5);
        channel(l,cross.below().north(2),Direction.SOUTH,5);
        var corner=diagonal.below().west().north();
        for(int dx=-1;dx<=5;dx++)for(int dz=-1;dz<=5;dz++){
            var cell=corner.offset(dx,0,dz);
            l.setBlockAndUpdate(cell.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(cell,(dx<0||dz<0||dx==5||dz==5)?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        }
        l.setBlockAndUpdate(corner,Blocks.WATER.defaultBlockState());
        var mills=new CompactWaterMillEntity[]{mill(l,still,Direction.Axis.X,false),mill(l,spring,Direction.Axis.X,false),
            mill(l,cross,Direction.Axis.X,true),mill(l,diagonal,Direction.Axis.X,true)};
        h.startSequence().thenIdle(45).thenWaitUntil(()->{
            var s=flow(l,still.below());var p=flow(l,spring.below());var c=flow(l,cross.below());var d=flow(l,diagonal.below());
            h.assertTrue(l.getFluidState(still.below()).isSource()&&s.lengthSqr()==0,"still full spring not present");
            h.assertTrue(l.getFluidState(spring.below()).isSource()&&p.x>.9,"flowing edge of source not present");
            h.assertTrue(!l.getFluidState(cross.below()).isSource()&&c.z>.9&&Math.abs(c.x)<.001,"missing transverse current");
            h.assertTrue(!l.getFluidState(diagonal.below()).isSource()&&d.z>.3&&d.x>.3,"missing diagonal current: "+d);
            for(var mill:mills)h.assertTrue(mill.getGeneratedSpeed()==0&&mill.getSpeed()==0,"an invalid current drove "+mill.getBlockPos());
        }).thenExecute(()->LogUtils.getLogger().info("FLUME: isolated still source, flowing source, transverse and diagonal {} all supplied zero RPM",flow(l,diagonal.below()))).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=420)
    public static void dryAxleBetweenWorkingMillAndGaugeAddsNoCapacity(GameTestHelper h) {
        var l=h.getLevel();var active=h.absolutePos(new BlockPos(3,102,3));var dry=active.east();
        channel(l,active.below().west(2),Direction.EAST,3);
        var passive=mill(l,dry,Direction.Axis.X,true);var gauge=gaugeX(l,dry.east());
        h.startSequence().thenIdle(28).thenExecute(()->{
            h.assertTrue(l.getFluidState(dry.below()).isEmpty()&&passive.getGeneratedSpeed()==0&&passive.getSpeed()==0&&gauge.getNetworkCapacity()==0,"unpowered dry mill supplied power");
            mill(l,active,Direction.Axis.X,false);
        }).thenWaitUntil(()->{
            h.assertTrue(passive.getGeneratedSpeed()==0&&passive.getSpeed()==expectedRpm(false)&&gauge.getSpeed()==expectedRpm(false)&&gauge.getNetworkCapacity()==expectedSU(false),"dry heavy mill did not pass its standard neighbour's exact capacity");
        }).thenExecute(()->l.setBlockAndUpdate(active,Blocks.AIR.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(gauge.getSpeed()==0&&gauge.getNetworkCapacity()==0,"removing the standard mill left phantom generation"))
        .thenExecute(()->LogUtils.getLogger().info("FLUME: dry heavy mill added no capacity to a standard mill, stopped when its neighbour was removed")).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=500)
    public static void twoIndependentlyFedHeavyMillsDriveOpposingCrushersAtFullLoad(GameTestHelper h) {
        var l=h.getLevel();var mid=h.absolutePos(new BlockPos(3,112,3));var left=mid.west();var right=mid.east();
        var first=left.south();var second=right.south();
        channel(l,first.below().south(2),Direction.NORTH,5);channel(l,second.below().north(2),Direction.SOUTH,5);
        var a=mill(l,first,Direction.Axis.Z,true);var b=mill(l,second,Direction.Axis.Z,true);
        var gauge=AllBlocks.STRESSOMETER.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP)
            .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE,false);
        l.setBlockAndUpdate(first.south(),gauge);l.setBlockAndUpdate(second.south(),gauge);
        var ga=(StressGaugeBlockEntity)l.getBlockEntity(first.south());var gb=(StressGaugeBlockEntity)l.getBlockEntity(second.south());
        int rpm=expectedRpm(true);float capacity=expectedSU(true);
        float load=(float)(rpm*BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get()));
        var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(left,wheel);l.setBlockAndUpdate(right,wheel);
        l.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());
        l.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());
        var hopper=(Container)l.getBlockEntity(mid.above());var box=(Container)l.getBlockEntity(mid.below(2));
        var grit=BuiltInRegistries.ITEM.get(Copperline.id("redstone_grit"));
        h.startSequence().thenWaitUntil(()->{
            var cs=l.getBlockState(mid);
            h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(cs)&&cs.getValue(CrushingWheelControllerBlock.VALID)&&cs.getValue(CrushingWheelControllerBlock.FACING)==Direction.DOWN,"opposed powered crushers not ready");
            h.assertTrue(a.getSpeed()==-rpm&&b.getSpeed()==rpm&&ga.getSpeed()==-rpm&&gb.getSpeed()==rpm&&ga.getNetworkCapacity()==capacity&&gb.getNetworkCapacity()==capacity,"incorrect speed or capacity");
            h.assertTrue(ga.getNetworkStress()==load&&gb.getNetworkStress()==load&&!a.isOverStressed()&&!b.isOverStressed(),"not exactly rated load");
        }).thenExecute(()->hopper.setItem(0,new ItemStack(Items.COBBLED_DEEPSLATE)))
        .thenWaitUntil(()->h.assertTrue(box.countItem(grit)>=1&&box.countItem(grit)<=2&&box.countItem(Items.GRAVEL)==1,"waiting for real grit and gravel at full load"))
        .thenExecute(()->LogUtils.getLogger().info("FLUME: two heavy mills drove opposite crushing wheels at {} RPM, {}/{} SU per independent line; one cobbled deepslate produced one grit and one gravel",rpm,load,capacity)).thenSucceed();
    }
}
