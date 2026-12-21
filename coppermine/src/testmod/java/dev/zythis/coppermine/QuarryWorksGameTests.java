package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class QuarryWorksGameTests{
    @GameTest(template="test_room",timeoutTicks=950)
    public static void realGravelWorkSignsTwoIndependentDrawings(GameTestHelper h){
        var l=h.getLevel();var mid=h.absolutePos(new BlockPos(5,5,3));var mill=mid.south(3);var tablePos=mill.east(2);
        var wheels=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(mid.west(),wheels);l.setBlockAndUpdate(mid.east(),wheels);
        OreAssayMachineGameTests.motor(l,mid.west().south(),Direction.NORTH);OreAssayMachineGameTests.motor(l,mid.east().north(),Direction.SOUTH);
        l.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());
        l.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());var feed=(Container)l.getBlockEntity(mid.above());var bin=(Container)l.getBlockEntity(mid.below(2));
        l.setBlockAndUpdate(mill,AllBlocks.MILLSTONE.getDefaultState());OreAssayMachineGameTests.motor(l,mill.below(),Direction.UP);
        var inlet=l.getCapability(Capabilities.ItemHandler.BLOCK,mill,Direction.UP);l.setBlockAndUpdate(tablePos,ProjectTableContent.BLOCK.get().defaultBlockState());
        var table=(ProjectTableEntity)l.getBlockEntity(tablePos);var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"MillReader"));CommissionRewardGameTests.login(p);
        var refinery=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/quarry_refinery")).orElseThrow().value();
        h.assertTrue(refinery.missing(0)==(256|512)&&refinery.missing(256)==512&&refinery.missing(512)==256,"both existing drawings must independently unlock the refinery");
        h.onEachTick(()->dev.architectury.event.events.common.TickEvent.PLAYER_POST.invoker().tick(p));p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.PAPER));
        h.startSequence().thenWaitUntil(()->h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(l.getBlockState(mid))&&l.getBlockState(mid).getValue(CrushingWheelControllerBlock.VALID),"waiting for real wheel pair"))
        .thenExecute(()->{
            for(var a:new BlockPos[]{mill,mid.west(),mid.east()})FanWorksGameTests.click(p,a,Direction.NORTH,true);
            h.assertTrue(!Copperline.has(p,RefinerCommission.MILL)&&!Copperline.has(p,RefinerCommission.ROLLS),"empty machine signed a trial");
            h.assertTrue(inlet.insertItem(0,new ItemStack(Items.SAND),false).isEmpty(),"mill did not accept sand");
        }).thenWaitUntil(()->h.assertTrue(RefinerCommission.marked(l.getBlockEntity(mill)),"powered sand batch did not mark mill"))
        .thenExecute(()->{
            var output=l.getCapability(Capabilities.ItemHandler.BLOCK,mill,Direction.DOWN);ItemStack gravel=ItemStack.EMPTY;
            for(int i=0;i<output.getSlots();i++)if(output.getStackInSlot(i).is(Items.GRAVEL)){gravel=output.extractItem(i,1,false);break;}
            h.assertTrue(gravel.is(Items.GRAVEL),"missing native mill output");feed.setItem(0,gravel);
            FanWorksGameTests.click(p,mill,Direction.NORTH,true);
            h.assertTrue(Copperline.has(p,RefinerCommission.MILL)&&!Copperline.has(p,RefinerCommission.ROLLS),"drawings not independent");
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(OreAssayMachineGameTests.fines("copper"))==1,"waiting for native mixed lot"))
        .thenExecute(()->{
            h.assertTrue(RefinerCommission.marked(l.getBlockEntity(mid.west()))&&RefinerCommission.marked(l.getBlockEntity(mid.east())),"real wheels failed to record the completed gravel batch");
            FanWorksGameTests.click(p,mid.west(),Direction.NORTH,true);h.assertTrue(Copperline.has(p,RefinerCommission.ROLLS)&&p.getMainHandItem().is(Items.PAPER),"roll drawing, or paper, missing");
            ItemStack manufacturedCrusher=ItemStack.EMPTY;
            for(String id:new String[]{"milling_column","paired_roll_crusher","quarry_refinery"}){
                var plan=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/"+id)).orElseThrow().value();
                for(int i=0;i<9;i++){var parts=plan.shape().getIngredients().get(i).getItems();table.setItem(i,parts.length==0?ItemStack.EMPTY:parts[0].copyWithCount(1));}
                if(id.equals("quarry_refinery")){
                    // Put a loaded kit in the actual crafting grid; completing this drawing must never eat freight.
                    var loaded=manufacturedCrusher.copy();
                    var cargo=new net.minecraft.nbt.CompoundTag();
                    cargo.put("Intake",new ItemStack(Items.GRAVEL,47).save(l.registryAccess()));
                    loaded.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(cargo));
                    table.setItem(4,loaded);
                    var blocked=new ProjectTableMenu(47,p.getInventory(),table);p.containerMenu=blocked;
                    h.assertTrue(blocked.getSlot(0).getItem().isEmpty(),"table accepted a loaded Paired Roll Crusher");
                    blocked.clicked(0,0,ClickType.PICKUP,p);
                    h.assertTrue(ItemStack.matches(table.getItem(4),loaded),"blocked project changed the loaded crusher");
                    table.setItem(4,manufacturedCrusher);
                }
                var menu=new ProjectTableMenu(48,p.getInventory(),table);p.containerMenu=menu;
                h.assertTrue(!menu.getSlot(0).getItem().isEmpty(),"no table output "+id);menu.clicked(0,0,ClickType.PICKUP,p);
                if(id.equals("paired_roll_crusher")){manufacturedCrusher=menu.getCarried();menu.setCarried(ItemStack.EMPTY);}
                String receipt=id.equals("milling_column")?"made_column":id.equals("paired_roll_crusher")?"made_crusher":"made_refinery";
                h.assertTrue(Copperline.has(p,"quarry/"+receipt),"table did not sign "+id);
            }
        }).thenWaitUntil(()->h.assertTrue(CommissionRewardGameTests.team(p).isCompleted(CommissionRewardGameTests.quest("quarryworks.made_refinery")),"waiting for refinery FTB credit"))
        .thenExecute(()->{
            CommissionRewardGameTests.claimOnce(h,p,new CommissionRewardGameTests.Supply("quarryworks.mill_trial","quarry_column_chutes",AllBlocks.CHUTE.asItem(),2));
            CommissionRewardGameTests.claimOnce(h,p,new CommissionRewardGameTests.Supply("quarryworks.roll_trial","quarry_roll_gearbox",AllBlocks.GEARBOX.asItem(),1));
            CommissionRewardGameTests.claimOnce(h,p,new CommissionRewardGameTests.Supply("quarryworks.made_refinery","quarry_refinery_hoppers",Items.HOPPER,2));
            LogUtils.getLogger().info("QUARRY_DRAWINGS working mill and wheels; fabricated column, crusher and refinery, rejected full kit; paid two chutes, one gearbox and two hoppers.");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1100)
    public static void twoWaterMillsDriveACompleteCobbleRefinery(GameTestHelper h){
        var l=h.getLevel();var left=h.absolutePos(new BlockPos(5,44,4));var right=left.west();var col=left.above(2);
        var millDrive=col.west(6);var rollDrive=left.east(4);
        for(var at:new BlockPos[]{millDrive,rollDrive})
            HydraulicRigGameTests.flume(l,at.below().west(),Direction.EAST,1,4);
        var waterMill=WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X);
        for(var at:new BlockPos[]{millDrive,rollDrive}){l.setBlockAndUpdate(at,waterMill);((CompactWaterMillEntity)l.getBlockEntity(at)).setSelectedRpm(64);}
        var shafts=AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        var cog=AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        var chain=AllBlocks.ENCASED_CHAIN_DRIVE.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        l.setBlockAndUpdate(left.below(),Blocks.STONE.defaultBlockState());
        var p=RollCrusherGameTests.actor(l);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(RefinerContent.ROLL_CRUSHER.get()));
        RollCrusherGameTests.place(p,left,Direction.NORTH);
        h.assertTrue(l.getBlockEntity(left) instanceof RollCrusherEntity,"single housing placement failed");
        l.setBlockAndUpdate(col,RefinerContent.MILLING_COLUMN.get().defaultBlockState());
        for(int n=1;n<=5;n++)l.setBlockAndUpdate(col.west(n),shafts);
        // A single ordinary straight shaft drives both internal wheels. The adjacent voxel remains available.
        for(int n=1;n<=3;n++)l.setBlockAndUpdate(left.east(n),shafts);
        l.setBlockAndUpdate(right,Blocks.GOLD_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(col.above(),Blocks.HOPPER.defaultBlockState());l.setBlockAndUpdate(col.below(),Blocks.HOPPER.defaultBlockState());
        l.setBlockAndUpdate(left.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(left.below(),Blocks.HOPPER.defaultBlockState());
        var inlet=(Container)l.getBlockEntity(col.above());var bin=(Container)l.getBlockEntity(left.below(2));var column=(MillingColumnEntity)l.getBlockEntity(col);var crusher=(RollCrusherEntity)l.getBlockEntity(left);
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        FanWorksGameTests.click(p,col,Direction.NORTH,true);FanWorksGameTests.click(p,col,Direction.NORTH,true);
        h.assertTrue(column.passes()==2,"two empty-hand shifts should program the gravel order");
        var first=(CompactWaterMillEntity)l.getBlockEntity(millDrive);var second=(CompactWaterMillEntity)l.getBlockEntity(rollDrive);
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(column.getSpeed())==64 && crusher.integrated() && crusher.drive().equals("inward") && l.getBlockState(right).is(Blocks.GOLD_BLOCK),
            "drive not ready; column="+column.getSpeed()+", crusher="+crusher.readout().getString()+", neighboring wall "+l.getBlockState(right)))
        .thenExecute(()->{
            h.assertTrue(first.networkDemand()==768 && second.networkDemand()==1024,"unexpected shaft demand "+first.networkDemand()+"/"+second.networkDemand());
            inlet.setItem(0,new ItemStack(Items.COBBLESTONE,4));
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(OreAssayMachineGameTests.fines("iron"))==4&&bin.countItem(OreAssayMachineGameTests.fines("copper"))==4
                    &&bin.countItem(OreAssayMachineGameTests.fines("zinc"))==4&&bin.countItem(OreAssayMachineGameTests.id("coppermine:clay_dust"))==4,"waiting for four full cobble lots in bottom barrel"))
        .thenExecute(()->LogUtils.getLogger().info("QUARRY_LINE two water mills at 64 RPM, column {} SU and crusher {} SU; four cobble via two passes, hopper, both rolls and collection barrel paid four of each fine and Clay Dust",first.networkDemand(),second.networkDemand())).thenSucceed();
    }
}
