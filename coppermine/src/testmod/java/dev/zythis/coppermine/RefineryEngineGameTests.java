package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RefineryEngineGameTests {
    private static AdvancedRefineryEntity plant(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(3,3,3));
        h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        return (AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);
    }

    private static ItemStack mill(int tier) {
        return new ItemStack(WaterMillContent.ALL.get(tier+2).get());
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aSealedEngineMillsRealStockAndItsLoadCanBeRecovered(GameTestHelper h){
        var p=plant(h);var l=h.getLevel();var shaft=p.getBlockPos().east();
        l.setBlockAndUpdate(shaft,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        l.setBlockAndUpdate(shaft.above(),AllBlocks.MILLSTONE.getDefaultState());
        var stone=(MillstoneBlockEntity)l.getBlockEntity(shaft.above());
        var source=mill(0);source.set(MillGearing.OUTPUT_RPM.get(),32);
        float budget=CompactWaterMillEntity.ratedCapacity(WaterMillTier.ADVANCED_COMPACT);
        h.assertTrue(p.installEngine(source),"sealed engine rejected");
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(stone.getSpeed())==32&&p.networkLoad()>0&&p.networkBudget()==budget,
                "waiting for internal drive and its real load: "+stone.getSpeed()+" / "+p.networkLoad()+" / "+p.networkBudget()))
        .thenExecute(()->stone.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE)))
        .thenWaitUntil(()->h.assertTrue(stone.outputInv.getStackInSlot(0).is(Items.SAND),"engine failed to power cobble milling"))
        .thenExecute(()->h.assertTrue(p.setEngineControls(true,false,256),"failed to shift"))
        .thenWaitUntil(()->h.assertTrue(p.isOverStressed()&&stone.getSpeed()==0&&p.networkLoad()>budget,
                "an overloaded drive kept running: "+p.networkLoad()+" / "+p.networkBudget()))
        .thenExecute(()->h.assertTrue(p.installEngine(mill(3)),"reinforcing the stalled network failed"))
        .thenWaitUntil(()->h.assertTrue(!p.isOverStressed()&&Math.abs(stone.getSpeed())==256
                &&p.networkBudget()==budget+CompactWaterMillEntity.ratedCapacity(WaterMillTier.INDUSTRIAL_HEAVY),
                "same-RPM capacity addition failed to wake the millstone: "+stone.getSpeed()+" / "+p.networkBudget()))
        .thenExecute(()->{h.assertTrue(p.removeEngine(3).is(mill(3).getItem()),"wrong mill extracted");p.setEngineControls(true,true,32);})
        .thenWaitUntil(()->h.assertTrue(p.getSpeed()==-32&&Math.abs(stone.getSpeed())==32&&p.networkBudget()==budget,
                "lower reverse gear failed to restore operation"))
        .thenExecute(()->p.setEngineControls(false,false,32))
        .thenWaitUntil(()->h.assertTrue(stone.getSpeed()==0&&p.getGeneratedSpeed()==0,"a disengaged rack supplied power"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=320)
    public static void liveOpposingDriveKeepsItsShaftWhenAnEngineIsInstalled(GameTestHelper h){
        var p=plant(h);var l=h.getLevel();var at=p.getBlockPos();var motor=at.west();
        RollCrusherGameTests.motor(l,motor,Direction.EAST,-64);
        var source=mill(3);source.set(MillGearing.OUTPUT_RPM.get(),32);
        h.startSequence().thenWaitUntil(()->h.assertTrue(p.getSpeed()==-64,"external motor not driving the bench"))
        .thenExecute(()->h.assertTrue(p.installEngine(source),"valid mill refused on a powered bench"))
        .thenIdle(35)
        .thenExecute(()->{
            h.assertTrue(l.getBlockEntity(at)==p&&AllBlocks.CREATIVE_MOTOR.has(l.getBlockState(motor))&&p.getSpeed()==-64
                    &&p.getGeneratedSpeed()==0,"opposing input broke the drive or allowed the rack to fight it");
            l.setBlockAndUpdate(motor,Blocks.AIR.defaultBlockState());
        }).thenWaitUntil(()->h.assertTrue(p.getGeneratedSpeed()==32&&p.getSpeed()==32,"clutch did not re-engage on disconnection"))
        .thenExecute(()->h.assertTrue(ItemStack.matches(p.removeEngine(3),source),"removed mill did not retain its standalone gear"))
        .thenWaitUntil(()->h.assertTrue(p.getSpeed()==0&&p.getGeneratedSpeed()==0,"empty rack kept spinning"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void engineRacksRespectEachLimitAndTravelWithThePackedRefinery(GameTestHelper h){
        var p=plant(h);var l=h.getLevel();var pos=p.getBlockPos();
        for(var block:new CompactWaterMillBlock[]{WaterMillContent.STANDARD.get(),WaterMillContent.HEAVY.get()})
            h.assertTrue(!p.installEngine(new ItemStack(block)),"an open water mill entered a sealed rack");
        var original=mill(1);original.set(DataComponents.CUSTOM_NAME,Component.literal("South sluice"));
        original.set(MillGearing.OUTPUT_RPM.get(),64);original.set(MillGearing.REVERSED.get(),true);
        h.assertTrue(p.installEngine(original)&&p.engines.selectedRpm()==64&&p.engines.reversed(),"first mill lost its controls");
        h.assertTrue(!p.setEngineControls(true,false,33),"fractional gearing accepted");
        for(int tier=0;tier<4;tier++){
            for(int n=p.engines.count(tier);n<15;n++)h.assertTrue(p.installEngine(mill(tier)),"slot below cap rejected");
            var last=mill(tier);last.set(DataComponents.CUSTOM_NAME,Component.literal("Rack "+tier+" sixteenth"));
            h.assertTrue(p.installEngine(last)&&!p.installEngine(mill(tier))&&p.engines.count(tier)==16,"sixteen-slot limit violated");
        }
        h.assertTrue(p.setEngineControls(false,false,16),"clutch setting did not apply");
        var item=new ItemStack(AdvancedWorksContent.REFINERY.get());item.applyComponents(p.collectComponents());
        h.assertTrue(item.getMaxStackSize()==1,"loaded rack stacked as a new machine");
        var saved=p.saveWithoutMetadata(l.registryAccess());
        l.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(pos,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var restored=(AdvancedRefineryEntity)l.getBlockEntity(pos);restored.loadWithComponents(saved,l.registryAccess());
        h.assertTrue(restored.engines.count(3)==16&&!restored.engines.enabled()&&restored.engines.selectedRpm()==16,"world reload lost racks");
        l.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(pos,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var carried=(AdvancedRefineryEntity)l.getBlockEntity(pos);carried.applyComponentsFromItemStack(item);
        h.assertTrue(!carried.engines.enabled()&&!carried.engines.reversed()&&carried.engines.selectedRpm()==16,"packed controls lost");
        for(int tier=0;tier<4;tier++){
            var last=carried.removeEngine(tier);
            h.assertTrue(last.is(mill(tier).getItem())&&last.getHoverName().getString().equals("Rack "+tier+" sixteenth"),"top rack mill lost its components");
            for(int i=14;i>=0;i--){
                var taken=carried.removeEngine(tier);
                h.assertTrue(taken.is(mill(tier).getItem())&&taken.getCount()==1,"lost a packed mill");
                if(tier==1&&i==0)h.assertTrue(ItemStack.matches(taken,original),"individual regulator settings lost");
            }
            h.assertTrue(carried.removeEngine(tier).isEmpty(),"a seventeenth mill was recovered");
        }
        h.assertTrue(carried.engines.empty()&&carried.engines.enabled()&&!carried.engines.reversed(),"last engine left stale settings");
        h.succeed();
    }
}
