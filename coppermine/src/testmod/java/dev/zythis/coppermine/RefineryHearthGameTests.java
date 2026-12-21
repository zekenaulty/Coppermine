package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryHearthGameTests {
    @GameTest(template="test_room",timeoutTicks=500)
    public static void lavaCanFireTheKilnWithoutBypassingBasinHeatProgression(GameTestHelper h){
        var p=AdvancedWorksGameTests.plant(h,new BlockPos(4,4,4),64);var level=h.getLevel();
        level.setBlockAndUpdate(p.getBlockPos().below(),Blocks.LAVA.defaultBlockState());p.cobbleEnabled=p.deepslateEnabled=p.refiningEnabled=false;
        var mixer=AdvancedWorksGameTests.golem(h,p.table(),true,Direction.NORTH);
        AdvancedWorksGameTests.put(p.table(),"minecraft:copper_ingot",1);AdvancedWorksGameTests.put(p.table(),"create:zinc_ingot",1);
        var brass=AdvancedWorksGameTests.item("create:brass_ingot");mixer.select(new ItemStack(brass),null);p.trayIn.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        h.startSequence().thenWaitUntil(()->h.assertTrue(p.trayOut.getStackInSlot(0).is(Items.STONE),"lava did not fire the fan kiln"))
        .thenIdle(80).thenExecute(()->{
            h.assertTrue(p.table().countItem(brass)==0&&p.table().countItem(Items.COPPER_INGOT)==1,"lava bypassed the basin heat lesson");
            p.installHearth(new ItemStack(SolarThermalContent.HEARTH.get()));
        }).thenWaitUntil(()->h.assertTrue(p.table().countItem(brass)==2,"installed hearth failed to restore actual basin heat")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void kilnRequiresRealHeatAndInternalHearthTakesPriority(GameTestHelper h){
        var p=AdvancedWorksGameTests.plant(h,new BlockPos(3,4,3),128);var level=h.getLevel();p.hearth.remove();level.removeBlock(p.getBlockPos().below(),false);
        p.cobbleEnabled=p.deepslateEnabled=p.refiningEnabled=false;p.trayIn.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        h.startSequence().thenIdle(80).thenExecute(()->{
            h.assertTrue(p.trayIn.getStackInSlot(0).is(Items.COBBLESTONE)&&p.trayOut.getStackInSlot(0).isEmpty(),"unheated kiln consumed or smelted stock");
            level.setBlockAndUpdate(p.getBlockPos().below(),SolarThermalContent.HEARTH.get().defaultBlockState());
        }).thenWaitUntil(()->h.assertTrue(p.trayOut.getStackInSlot(0).is(Items.STONE),"external hearth did not fire kiln"))
        .thenExecute(()->{
            var hearth=new ItemStack(SolarThermalContent.HEARTH.get());var data=new CompoundTag();data.putString("Cap","smouldering");data.putLong("StoredJoules",100000);hearth.set(FanModuleContent.CARGO.get(),CustomData.of(data));
            h.assertTrue(p.installHearth(hearth),"failed to install paid hearth");p.trayIn.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        }).thenIdle(80).thenExecute(()->{
            h.assertTrue(p.workshopHeat()==HeatLevel.SMOULDERING&&p.trayOut.getStackInSlot(0).getCount()==1,"external heat bypassed internal cap");
            var returned=p.hearth.remove();var cargo=returned.get(FanModuleContent.CARGO.get()).copyTag();
            h.assertTrue(cargo.getString("Cap").equals("smouldering")&&cargo.getLong("StoredJoules")>=100000,"eject lost cap or stored heat");
        }).thenWaitUntil(()->h.assertTrue(p.trayOut.getStackInSlot(0).getCount()==2,"removing internal hearth did not restore external heat"))
        .thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void aPackedInternalHearthFiresTheKilnAndHeatedGolemWithTheBottomFree(GameTestHelper h){
        var p=AdvancedWorksGameTests.plant(h,new BlockPos(4,4,4),64);var level=h.getLevel();p.hearth.remove();level.removeBlock(p.getBlockPos().below(),false);
        var kit=new ItemStack(SolarThermalContent.CONCENTRATED_HEARTH.get());var data=new CompoundTag();data.putLong("StoredJoules",765432);data.putString("Cap","kindled");kit.set(FanModuleContent.CARGO.get(),CustomData.of(data));
        p.installHearth(kit);p.cobbleEnabled=p.deepslateEnabled=p.refiningEnabled=false;
        var cargo=new ItemStack(AdvancedWorksContent.REFINERY.get());cargo.applyComponents(p.collectComponents());
        var pos=p.getBlockPos();level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());level.setBlockAndUpdate(pos,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var restored=(AdvancedRefineryEntity)level.getBlockEntity(pos);restored.applyComponentsFromItemStack(cargo);
        h.assertTrue(restored.hearth.sample().is(SolarThermalContent.CONCENTRATED_HEARTH.get().asItem())&&restored.hearth.storedJoules()==765432,"packed hearth or heat lost");
        var mixer=AdvancedWorksGameTests.golem(h,restored.table(),true,Direction.NORTH);
        AdvancedWorksGameTests.put(restored.table(),"minecraft:copper_ingot",1);AdvancedWorksGameTests.put(restored.table(),"create:zinc_ingot",1);
        mixer.select(new ItemStack(AdvancedWorksGameTests.item("create:brass_ingot")),null);restored.trayIn.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        h.succeedWhen(()->{
            h.assertTrue(level.getBlockState(pos.below()).isAir(),"bottom port occupied by a fixture heat source");
            h.assertTrue(restored.table().countItem(AdvancedWorksGameTests.item("create:brass_ingot"))==2&&restored.trayOut.getStackInSlot(0).is(Items.STONE),"shared internal heat did not run kiln and golem: "+mixer.status());
        });
    }
    @GameTest(template="test_room",timeoutTicks=150)
    public static void installedHeatSharesTheConduitBudgetInsteadOfDuplicatingIt(GameTestHelper h){
        var p=AdvancedWorksGameTests.plant(h,new BlockPos(2,3,3),32);var level=h.getLevel();var at=p.getBlockPos();level.removeBlock(at.below(),false);p.installHearth(new ItemStack(SolarThermalContent.HEARTH.get()));
        level.setBlockAndUpdate(at.east(),SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(at.east(2),SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        var receiver=(SolarHeatReceiverEntity)level.getBlockEntity(at.east(2));
        h.startSequence().thenWaitUntil(()->h.assertTrue(p.workshopHeat()==HeatLevel.SMOULDERING&&receiver.heatLevel()==HeatLevel.SMOULDERING,"10 kW was duplicated across two receivers"))
        .thenExecute(()->{p.hearth.remove();p.installHearth(new ItemStack(SolarThermalContent.CONCENTRATED_HEARTH.get()));})
        .thenWaitUntil(()->h.assertTrue(p.workshopHeat()==HeatLevel.KINDLED&&receiver.heatLevel()==HeatLevel.KINDLED,"40 kW did not supply both receivers at 9 kW each"))
        .thenExecute(()->level.setBlockAndUpdate(at.north(),Blocks.REDSTONE_BLOCK.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(p.workshopHeat()==HeatLevel.NONE&&p.hearth.isHoldingReserve(),"redstone did not pause internal heat and reserve"))
        .thenSucceed();
    }
}
