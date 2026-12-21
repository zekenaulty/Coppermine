package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class FanWorksGameTests {
    static void click(ServerPlayer p,BlockPos pos,Direction face,boolean sneak){
        var v=Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        p.setPos(v.x+face.getStepX(),pos.getY(),v.z+face.getStepZ());p.setShiftKeyDown(sneak);
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(v,face,pos,false));
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void manualBucketsFillAndDrainOnlyTheFront(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"WaterFitter"));
        for(boolean hot:new boolean[]{false,true}){
            l.setBlockAndUpdate(at,(hot?FanModuleContent.THERMAL_EXCHANGER.get():FanModuleContent.WASHING_CHAMBER.get()).defaultBlockState());
            var tank=((FanModuleEntity)l.getBlockEntity(at)).tank();
            Item right=hot?Items.LAVA_BUCKET:Items.WATER_BUCKET,wrong=hot?Items.WATER_BUCKET:Items.LAVA_BUCKET;
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(wrong));click(p,at,Direction.NORTH,false);
            h.assertTrue(p.getMainHandItem().is(wrong)&&tank.isEmpty()&&l.getFluidState(at.north()).isEmpty(),"wrong bucket accepted or spilled");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(right));click(p,at,Direction.WEST,false);
            h.assertTrue(tank.isEmpty()&&p.getMainHandItem().is(right),"side accepted the bucket");
            click(p,at,Direction.NORTH,false);h.assertTrue(tank.getFluidAmount()==1000 &&p.getMainHandItem().is(Items.BUCKET),"matching bucket did not charge the module");
            var prior=l.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.NORTH);var facing=l.getBlockState(at).setValue(FanModuleBlock.FACING,Direction.EAST);l.setBlockAndUpdate(at,facing);
            h.assertTrue(prior.drain(1000,FluidAction.EXECUTE).isEmpty() && tank.getFluidAmount()==1000,"stale port could withdraw the full tank");
            for(var d:Direction.values())h.assertTrue((l.getCapability(Capabilities.FluidHandler.BLOCK,at,d)!=null)==(d==Direction.EAST),"wrong rotated port "+d);
            click(p,at,Direction.EAST,false);h.assertTrue(tank.isEmpty()&&p.getMainHandItem().is(right),"bucket did not recover the medium");
            l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        }h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=800)
    public static void realPumpAndPipesChargeAndDrainBothMedia(GameTestHelper h){
        var l=h.getLevel();var source=h.absolutePos(new BlockPos(3,15,1));var pump=source.south(2);var target=pump.south(2);
        var straight=AllBlocks.FLUID_PIPE.getDefaultState().setValue(PipeBlock.NORTH,true).setValue(PipeBlock.SOUTH,true);
        l.setBlockAndUpdate(source,AllBlocks.FLUID_TANK.getDefaultState());
        l.setBlockAndUpdate(target,FanModuleContent.WASHING_CHAMBER.get().defaultBlockState());
        l.setBlockAndUpdate(source.south(),straight);l.setBlockAndUpdate(target.north(),straight);
        l.setBlockAndUpdate(pump,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        l.setBlockAndUpdate(pump.east(),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        OreAssayMachineGameTests.motor(l,pump.east().north(),Direction.SOUTH);
        var origin=l.getCapability(Capabilities.FluidHandler.BLOCK,source,Direction.SOUTH);
        var sequence=h.startSequence();
        for(boolean hot:new boolean[]{false,true}){
            Fluid fluid=hot?Fluids.LAVA:Fluids.WATER;
            sequence.thenExecute(()->{
                l.setBlockAndUpdate(target,(hot?FanModuleContent.THERMAL_EXCHANGER.get():FanModuleContent.WASHING_CHAMBER.get()).defaultBlockState());
                l.setBlockAndUpdate(pump,l.getBlockState(pump).setValue(BlockStateProperties.FACING,Direction.SOUTH));
                h.assertTrue(origin.fill(new FluidStack(fluid,1000),FluidAction.EXECUTE)==1000,"failed to prime real Create tank");
            }).thenWaitUntil(()->h.assertTrue(((FanModuleEntity)l.getBlockEntity(target)).mediumReady(),"pump has not filled "+fluid+" at RPM "+((PumpBlockEntity)l.getBlockEntity(pump)).getSpeed()+" source="+origin.getFluidInTank(0)))
            .thenExecute(()->l.setBlockAndUpdate(pump,l.getBlockState(pump).setValue(BlockStateProperties.FACING,Direction.NORTH)))
            .thenWaitUntil(()->h.assertTrue(origin.getFluidInTank(0).getAmount()==1000&&((FanModuleEntity)l.getBlockEntity(target)).tank().isEmpty(),"reversed pump has not recovered all medium"))
            .thenExecute(()->h.assertTrue(origin.drain(1000,FluidAction.EXECUTE).is(fluid),"pump recovered the wrong medium"));
        }sequence.thenExecute(()->LogUtils.getLogger().info("FAN_PORTS Create pump moved and recovered one full bucket of each medium through two pipes")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void nativeDepotWorkSignsTwoDrawingsAndPaysForUsefulFittings(GameTestHelper h){
        var l=h.getLevel();var wet=new BulkAssayFanGameTests.Lane(h,2,false);var hot=new BulkAssayFanGameTests.Lane(h,5,true);
        var wd=wet.depot(4);var hd=hot.depot(4);var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"GlassFitter"));
        CommissionRewardGameTests.login(p);h.onEachTick(()->dev.architectury.event.events.common.TickEvent.PLAYER_POST.invoker().tick(p));var at=h.absolutePos(new BlockPos(3,6,4));l.setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());
        var table=(ProjectTableEntity)l.getBlockEntity(at);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.PAPER));
        h.startSequence().thenWaitUntil(()->h.assertTrue(wet.ready()&&hot.ready(),"wait for native fans"))
        .thenExecute(()->{
            wd.setHeldItem(new ItemStack(OreAssayMachineGameTests.id("coppermine:washed_iron_grain"),2));hd.setHeldItem(new ItemStack(Items.GLASS));
            click(p,wd.getBlockPos(),Direction.NORTH,true);click(p,hd.getBlockPos(),Direction.SOUTH,true);
            h.assertTrue(!Copperline.has(p,FanCommission.WET)&&!Copperline.has(p,FanCommission.HOT),"old goods forged a drawing");
            wd.setHeldItem(new ItemStack(OreAssayMachineGameTests.id("coppermine:iron_fines")));hd.setHeldItem(new ItemStack(Items.SAND));
        }).thenWaitUntil(()->h.assertTrue(wd.getHeldItem().getCount()==2&&hd.getHeldItem().is(Items.GLASS),"wait for actual sand and fines to finish"))
        .thenExecute(()->{
            wd.setHeldItem(ItemStack.EMPTY);hd.setHeldItem(ItemStack.EMPTY);
            click(p,wd.getBlockPos(),Direction.NORTH,true);click(p,hd.getBlockPos(),Direction.SOUTH,true);
            h.assertTrue(Copperline.has(p,FanCommission.WET)&&Copperline.has(p,FanCommission.HOT)&&p.getMainHandItem().is(Items.PAPER),"both enduring depot marks should sign with the same sheet");
            for(boolean hotPlan:new boolean[]{false,true}){
                var recipe=l.getRecipeManager().byKey(Copperline.id("integration/"+(hotPlan?"thermal_exchanger":"hydraulic_washing_chamber"))).orElseThrow();
                var plan=(IntegrationPlan)recipe.value();
                for(int i=0;i<9;i++)table.setItem(i,plan.shape().getIngredients().get(i).getItems()[0].copyWithCount(1));
                var menu=new ProjectTableMenu(56,p.getInventory(),table);p.containerMenu=menu;
                if(hotPlan){h.assertTrue(menu.getSlot(0).getItem().isEmpty(),"exchanger bypassed kiln trial");Copperline.record(p,Copperline.KILN);menu=new ProjectTableMenu(57,p.getInventory(),table);p.containerMenu=menu;}
                h.assertTrue(menu.getSlot(0).getItem().is(plan.shape().getResultItem(l.registryAccess()).getItem()),"expected table drawing "+hotPlan);
                menu.clicked(0,0,ClickType.PICKUP,p);
                h.assertTrue(Copperline.has(p,"fanworks/"+(hotPlan?"made_exchanger":"made_chamber")),"craft not signed "+hotPlan);
            }
        }).thenWaitUntil(()->h.assertTrue(CommissionRewardGameTests.team(p).isCompleted(CommissionRewardGameTests.quest("fanworks.wash_trial")) && CommissionRewardGameTests.team(p).isCompleted(CommissionRewardGameTests.quest("fanworks.lava_trial")),"wait for FTB player tick to credit both native advancements")).thenExecute(()->{
            for(var id:new String[]{"water","hot"}){
                var rw=new CommissionRewardGameTests.Supply("fanworks."+(id.equals("water")?"wash":"lava")+"_trial","fan_"+id+"_pipes",AllBlocks.FLUID_PIPE.asItem(),2);
                CommissionRewardGameTests.claimOnce(h,p,rw);
            }
            h.assertTrue(p.getInventory().countItem(AllBlocks.FLUID_PIPE.asItem())==4,"expected two fittings for each machine");
            LogUtils.getLogger().info("FAN_TRIALS two authentic conversions, paper read after clearing depots, two gated fabrications, four earned pipes");
        }).thenSucceed();
    }
}
