package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class HydraulicRegulatorGameTests {
    @GameTest(template="test_room",timeoutTicks=920)
    public static void slowingOneStandardMillUnstallsAndFinishesARealCopperPressStroke(GameTestHelper h){
        var l=h.getLevel();var hub=h.absolutePos(new BlockPos(2,21,3));var gauge=hub.east();var press=hub.east(4);
        HydraulicRigGameTests.flume(l,hub.below().west(2),Direction.EAST,1,5);
        l.setBlockAndUpdate(hub,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        HydraulicRigGameTests.gauge(l,gauge);
        for(int i=2;i<=3;i++)l.setBlockAndUpdate(hub.east(i),AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        l.setBlockAndUpdate(press.below(2),AllBlocks.DEPOT.getDefaultState());
        var depot=(DepotBlockEntity)l.getBlockEntity(press.below(2)); var mill=(CompactWaterMillEntity)l.getBlockEntity(hub);
        var meter=HydraulicRigGameTests.meter(l,gauge);
        var sheet=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("create:copper_sheet")).orElseThrow();
        h.startSequence().thenWaitUntil(()->h.assertTrue(mill.selectedRpm()==256&&meter.getSpeed()==256&&meter.getNetworkCapacity()==1024,"single mill did not start at default 256 RPM / 1024 SU"))
        .thenExecute(()->{
            l.setBlockAndUpdate(press,AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
            depot.setHeldItem(new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(()->h.assertTrue(meter.isOverStressed()&&meter.getNetworkStress()==2048&&meter.getNetworkCapacity()==1024&&meter.getSpeed()==0,"full-speed press must overload the single mill"))
        .thenIdle(35).thenExecute(()->{
            h.assertTrue(depot.getHeldItem().is(Items.COPPER_INGOT)&&depot.getHeldItem().getCount()==1,"stalled press processed or lost its ingot");
            mill.setSelectedRpm(128);
        }).thenWaitUntil(()->h.assertTrue(mill.selectedRpm()==128&&mill.getGeneratedSpeed()==128&&meter.getSpeed()==128&&meter.getNetworkStress()==1024&&meter.getNetworkCapacity()==1024&&!meter.isOverStressed(),"128 RPM did not recover the exact 1024 SU press"))
        .thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(sheet)&&depot.getHeldItem().getCount()==1,"the real press has not stamped the first copper sheet"))
        .thenExecute(()->{
            depot.setHeldItem(ItemStack.EMPTY);mill.setSelectedRpm(64);
        }).thenWaitUntil(()->h.assertTrue(mill.selectedRpm()==64&&meter.getSpeed()==64&&meter.getNetworkStress()==512&&meter.getNetworkCapacity()==1024,"64 RPM must halve the press demand but retain the original water budget"))
        .thenExecute(()->depot.setHeldItem(new ItemStack(Items.COPPER_INGOT)))
        .thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(sheet)&&depot.getHeldItem().getCount()==1,"the 64 RPM press has not finished its second copper sheet"))
        .thenExecute(()->LogUtils.getLogger().info("HYDRAULIC regulator: one mill at 256 RPM stalled the real press (2048/1024 SU); 128 RPM stamped copper (1024/1024 SU); 64 RPM stamped a second ingot (512/1024 SU)."))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=560)
    public static void reverseWaterRetainsItsSignAndTheChosenSettingSurvivesDewatering(GameTestHelper h){
        var l=h.getLevel();var hub=h.absolutePos(new BlockPos(3,29,3));var intake=hub.below();var source=intake.east(2);
        HydraulicRigGameTests.flume(l,source,Direction.WEST,1,6);
        l.setBlockAndUpdate(hub,WaterMillContent.HEAVY.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        HydraulicRigGameTests.gauge(l,hub.east());
        var mill=(CompactWaterMillEntity)l.getBlockEntity(hub);var meter=HydraulicRigGameTests.meter(l,hub.east());
        h.startSequence().thenWaitUntil(()->h.assertTrue(meter.getSpeed()==-256&&meter.getNetworkCapacity()==2048,"westward heavy mill should start at -256 RPM"))
        .thenExecute(()->mill.setSelectedRpm(64))
        .thenWaitUntil(()->h.assertTrue(mill.selectedRpm()==64&&mill.getGeneratedSpeed()==-64&&meter.getSpeed()==-64&&meter.getNetworkCapacity()==2048,"selector reversed water direction or changed capacity"))
        .thenExecute(()->l.setBlockAndUpdate(source,Blocks.AIR.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(mill.selectedRpm()==64&&mill.getGeneratedSpeed()==0&&meter.getSpeed()==0&&meter.getNetworkCapacity()==0,"dry mill retained power or forgot setting"))
        .thenExecute(()->mill.setSelectedRpm(32))
        .thenWaitUntil(()->h.assertTrue(mill.selectedRpm()==32&&meter.getSpeed()==0&&meter.getNetworkCapacity()==0,"parking a different ratio started a dry mill"))
        .thenExecute(()->l.setBlockAndUpdate(source,Blocks.WATER.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(mill.getGeneratedSpeed()==-32&&meter.getSpeed()==-32&&meter.getNetworkCapacity()==2048,"rewetted mill did not start in its retained direction and ratio"))
        .thenExecute(()->LogUtils.getLogger().info("HYDRAULIC regulator: heavy westward flow -256 to -64 RPM at 2048 SU, dry 0 RPM / 0 SU; selected 32 dry then rewetted to -32 RPM / 2048 SU."))
        .thenSucceed();
    }
}
