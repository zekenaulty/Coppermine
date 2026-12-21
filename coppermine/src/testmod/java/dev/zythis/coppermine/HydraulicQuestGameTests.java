package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import static dev.zythis.coppermine.OreAssayMachineGameTests.id;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class HydraulicQuestGameTests {
    @GameTest(template="test_room",timeoutTicks=100)
    public static void hydraulicPlansConsumeFourWheelsAndTheMatchingTrainOnlyAtAQualifiedTable(GameTestHelper h){
        var l=h.getLevel();var pos=h.absolutePos(new BlockPos(3,3,3));
        l.setBlockAndUpdate(pos,ProjectTableContent.BLOCK.get().defaultBlockState());
        var table=(ProjectTableEntity)l.getBlockEntity(pos);
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"GearFitter"));
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.5);
        var menu=new ProjectTableMenu(4,p.getInventory(),table);p.containerMenu=menu;
        var steps=h.startSequence();
        for(boolean heavy:new boolean[]{false,true}){
            String wheel=heavy?"large_water_wheel":"water_wheel";
            String mastery=heavy?HydraulicCommission.HEAVY:HydraulicCommission.GEARED;
            String product=heavy?"heavy_water_mill":"compact_water_mill";
            steps.thenExecute(()->{
                var layout=new ArrayList<ItemStack>(9);
                for(String s:List.of("create:shaft","create:"+wheel,"create:shaft","create:"+wheel,
                        "coppermine:"+(heavy?"six":"five")+"_stage_gear_train","create:"+wheel,"create:andesite_casing","create:"+wheel,"create:gearbox")){
                    var stack=new ItemStack(id(s));table.setItem(layout.size(),stack);layout.add(stack);
                }
                h.assertTrue(l.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,CraftingInput.of(3,3,layout),l).isEmpty(),"ordinary workbench exposed "+product);
                menu.broadcastChanges();
                menu.clicked(0,0,ClickType.PICKUP,p);
                h.assertTrue(menu.getCarried().isEmpty()&&table.countItem(id("create:"+wheel))==4&&menu.missingMastery()!=0,"unearned plan or wrong tier usable");
                Copperline.record(p,mastery);
            // An open table relearns its viewer's knowledge once per tick.
            }).thenIdle(1).thenExecute(()->{
                menu.broadcastChanges();
                menu.clicked(0,0,ClickType.PICKUP,p);
                h.assertTrue(menu.getCarried().is(id("coppermine:"+product))&&menu.getCarried().getCount()==1&&table.isEmpty()
                    &&Copperline.has(p,"hydraulics/"+(heavy?"heavy_mill":"compact_mill")),"fabrication failed or didn't consume its entire bill");
                menu.setCarried(ItemStack.EMPTY);
            });
        }
        steps.thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=100)
    public static void unloadedShaftsDoNotInvalidateACensusButUnknownGeneratorsDo(GameTestHelper h){
        // Exercise Create's own partial-network restoration, the same operation used when chunks reload.
        var l=h.getLevel();var g=h.absolutePos(new BlockPos(2,4,3));
        HydraulicRigGameTests.gauge(l,g);OreAssayMachineGameTests.motor(l,g.west(),Direction.EAST);
        var meter=HydraulicRigGameTests.meter(l,g);
        h.startSequence().thenWaitUntil(()->h.assertTrue(HydraulicCommission.running(meter),"waiting for network"))
        .thenExecute(()->{
            var net=meter.getOrCreateNetwork();
            net.initFromTE(0,0,48);
            h.assertTrue(HydraulicCommission.sourcesVisible(meter),"48 unloaded passive shafts hid the bank");
            net.initFromTE(512,0,48);
            h.assertTrue(!HydraulicCommission.sourcesVisible(meter),"unaccounted remote generator passed");
            net.initFromTE(0,0,0);
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=320)
    public static void realCompactPoweredSandSurvivesUnloadingTheOutput(GameTestHelper h){
        var l=h.getLevel();var src=h.absolutePos(new BlockPos(3,5,3));
        HydraulicRigGameTests.flume(l,src.below().west(2),Direction.EAST,1,5);
        var drive=src.east();var m=drive.above();
        l.setBlockAndUpdate(src,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        l.setBlockAndUpdate(drive,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        l.setBlockAndUpdate(m,AllBlocks.MILLSTONE.getDefaultState());
        var mill=(MillstoneBlockEntity)l.getBlockEntity(m);
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Glassworker"));
        p.setPos(m.getX()+.5,m.getY(),m.getZ()+1.5);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(mill.getSpeed())==256,"gearbox hasn't driven millstone at 256; "+mill.getSpeed()))
        .thenExecute(()->{
            mill.outputInv.setStackInSlot(0,new ItemStack(Items.SAND));HydraulicCommission.inspect(p,m);
            h.assertTrue(!Copperline.has(p,HydraulicCommission.FIELD_WORK),"planted output credited");mill.outputInv.setStackInSlot(0,ItemStack.EMPTY);
            mill.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        }).thenWaitUntil(()->h.assertTrue(HydraulicCommission.hasSample(mill),"no compact-driven cobble to sand operation recorded"))
        .thenExecute(()->{
            h.assertTrue(mill.inputInv.getStackInSlot(0).isEmpty()&&mill.outputInv.extractItem(0,1,false).is(Items.SAND),"wrong actual product");
            Copperline.inspect(p,m,InteractionHand.MAIN_HAND);
            h.assertTrue(Copperline.has(p,HydraulicCommission.FIELD_WORK),"extracting completed output prevented receipt");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=320)
    public static void aSealedHeavyMillMillingSandToGravelSignsTheFieldWork(GameTestHelper h){
        var l=h.getLevel();var src=h.absolutePos(new BlockPos(3,3,3));var drive=src.east();var m=drive.above();
        l.setBlockAndUpdate(src,WaterMillContent.ADVANCED_HEAVY.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        l.setBlockAndUpdate(drive,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        l.setBlockAndUpdate(m,AllBlocks.MILLSTONE.getDefaultState());
        var mill=(MillstoneBlockEntity)l.getBlockEntity(m);
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Sealer"));
        p.setPos(m.getX()+.5,m.getY(),m.getZ()+1.5);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));
        h.startSequence().thenWaitUntil(()->h.assertTrue(mill.getSpeed()!=0,"sealed mill hasn't driven the millstone"))
        .thenExecute(()->{
            h.assertTrue(HydraulicCommission.powerProblem(mill)==null,"a sealed heavy mill was refused: "+HydraulicCommission.powerProblem(mill));
            HydraulicCommission.inspect(p,m);h.assertTrue(!Copperline.has(p,HydraulicCommission.FIELD_WORK),"credited before any batch");
            mill.inputInv.setStackInSlot(0,new ItemStack(Items.SAND));
        }).thenWaitUntil(()->h.assertTrue(HydraulicCommission.hasSample(mill),"sand to gravel on a sealed mill was not recorded"))
        .thenExecute(()->{
            HydraulicCommission.inspect(p,m);
            h.assertTrue(Copperline.has(p,HydraulicCommission.FIELD_WORK),"a finished batch on a sealed heavy mill did not sign the field work");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=200)
    public static void motorPoweredGaugeAndMillstoneCannotWriteWaterReceipts(GameTestHelper h){
        var l=h.getLevel();var g=h.absolutePos(new BlockPos(3,5,3));var m=g.above(4);
        HydraulicRigGameTests.gauge(l,g);OreAssayMachineGameTests.motor(l,g.west(),Direction.EAST).generatedSpeed.setValue(256);
        l.setBlockAndUpdate(m,AllBlocks.MILLSTONE.getDefaultState());OreAssayMachineGameTests.motor(l,m.below(),Direction.UP);
        var mill=(MillstoneBlockEntity)l.getBlockEntity(m);mill.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Dynamo"));
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));
        h.startSequence().thenWaitUntil(()->h.assertTrue(mill.outputInv.getStackInSlot(0).is(Items.SAND)&&Math.abs(HydraulicRigGameTests.meter(l,g).getSpeed())==256,"wait for motor sand and full-speed dial"))
        .thenExecute(()->{
            HydraulicCommission.inspect(p,m);HydraulicCommission.inspect(p,g);
            h.assertTrue(!HydraulicCommission.hasSample(mill)&&!Copperline.has(p,HydraulicCommission.FIELD_WORK)
                &&!Copperline.has(p,HydraulicCommission.GEARED),"creative motor credited as hydraulic power");
        }).thenSucceed();
    }
}
