package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ThermalExchangeGameTests {
    static class Rig {
        final ServerLevel l;
        final BlockPos pos;
        final IntegratedKilnEntity kiln;
        final ThermalExchangeEntity exchanger;
        final IFluidHandler valve;
        Rig(GameTestHelper h){
            l=h.getLevel();pos=h.absolutePos(new BlockPos(4,3,4));
            l.setBlockAndUpdate(pos,FanModuleContent.THERMAL_EXCHANGER.get().defaultBlockState().setValue(FanModuleBlock.FACING,Direction.NORTH));
            l.setBlockAndUpdate(pos.above(),IntegrationContent.KILN.get().defaultBlockState());
            kiln=(IntegratedKilnEntity)l.getBlockEntity(pos.above());
            exchanger=(ThermalExchangeEntity)l.getBlockEntity(pos);
            valve=l.getCapability(Capabilities.FluidHandler.BLOCK,pos,Direction.NORTH);
            h.assertTrue(valve!=null&&l.getCapability(Capabilities.FluidHandler.BLOCK,pos,Direction.WEST)==null,"fluid valve only on front");
            power(32);
        }
        void power(int speed){
            l.setBlockAndUpdate(pos.west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
            ((CreativeMotorBlockEntity)l.getBlockEntity(pos.west())).generatedSpeed.setValue(speed);
        }
        void charge(int amount){valve.fill(new FluidStack(Fluids.LAVA,amount),IFluidHandler.FluidAction.EXECUTE);}
        void in(Item item,int n){kiln.setItem(IntegratedKilnEntity.baySlot(0,0),new ItemStack(item,n));}
        void fuel(Item item,int n){kiln.setItem(IntegratedKilnEntity.baySlot(1,0),new ItemStack(item,n));}
        boolean active(){return exchanger.getBlockState().getValue(FanModuleBlock.ACTIVE);}
        boolean lit(){return kiln.getBlockState().getValue(AbstractFurnaceBlock.LIT);}
    }
    private static Item item(String id){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();}
    @GameTest(template="test_room",timeoutTicks=850)
    public static void fanHeatCooksKelpAndCarbonPelletsWithoutFuelAndSurvivesDriveLoss(GameTestHelper h){
        var r=new Rig(h);var k=r.kiln;var raw=item("coppermine:carbon_pellet");var fired=item("coppermine:fired_carbon_pellet");
        k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);r.charge(1000);
        r.in(Items.KELP,2);r.fuel(Items.COAL,1);
        h.startSequence().thenWaitUntil(()->h.assertTrue(k.countItem(Items.DRIED_KELP)==2,"fan heat did not dry both kelp"))
          .thenExecute(()->{h.assertTrue(k.countItem(Items.KELP)==0&&k.countItem(Items.COAL)==1,"kelp consumed fuel or duplicated input");r.in(raw,2);})
          .thenIdle(30).thenExecute(()->r.l.setBlockAndUpdate(r.pos.west(),Blocks.AIR.defaultBlockState()))
          .thenIdle(30).thenExecute(()->{h.assertTrue(k.countItem(fired)==0&&k.countItem(raw)==2,"pellet finished without drive");r.power(64);})
          .thenWaitUntil(()->h.assertTrue(k.countItem(fired)==2,"fan heat did not finish both carbon pellets"))
          .thenExecute(()->{
              h.assertTrue(k.countItem(raw)==0&&k.countItem(Items.COAL)==1&&k.furnaceData(0)==0,"pellet duplicated input or consumed fuel");
              h.assertTrue(r.exchanger.tank().getFluidAmount()==1000,"working lava was consumed");
          }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=650)
    public static void singleFanHeatPaysNoFuelOrXpAndPausesOnDriveLoss(GameTestHelper h){
        var r=new Rig(h);var k=r.kiln;long[] start={0},paused={0};
        k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        r.charge(999);r.in(Items.SAND,2);r.fuel(Items.COAL,1);
        h.startSequence().thenIdle(25).thenExecute(()->{
            h.assertTrue(r.exchanger.getSpeed()!=0&&!r.exchanger.suppliesHeat()&&!r.active()&&k.fanProgress()==0,"partial tank heated a charge");
            h.assertTrue(k.countItem(Items.COAL)==1&&k.furnaceData(0)==0,"mechanical-only lit coal");
            h.assertTrue(r.valve.fill(new FluidStack(Fluids.WATER,1),IFluidHandler.FluidAction.EXECUTE)==0,"lava module accepted water");
            r.charge(1);start[0]=h.getTick();
        }).thenIdle(15).thenExecute(()->{
            h.assertTrue(r.active()&&r.lit()&&k.fanProgress()>5&&k.countItem(Items.GLASS)==0,"vents, lit kiln, and timed charge disagree");
            r.l.setBlockAndUpdate(r.pos.west(),Blocks.AIR.defaultBlockState());
        }).thenIdle(6).thenExecute(()->{
            h.assertTrue(!r.active()&&!r.lit()&&r.exchanger.getSpeed()==0,"unpowered exchanger stayed lit");
            paused[0]=k.fanProgress();
            var saved=k.saveWithFullMetadata(r.l.registryAccess());
            var copy=(IntegratedKilnEntity)BlockEntity.loadStatic(k.getBlockPos(),k.getBlockState(),saved,r.l.registryAccess());
            h.assertTrue(copy!=null&&copy.heatMode()==k.heatMode()&&copy.fanProgress()==paused[0]&&copy.countItem(Items.SAND)==2,
                    "configured running job did not survive the kiln's packing/save data");
        }).thenIdle(24).thenExecute(()->{
            h.assertTrue(k.fanProgress()==paused[0]&&k.countItem(Items.SAND)==2,"stopped shaft progressed or ate stock");
            start[0]=h.getTick();r.power(128);
        }).thenWaitUntil(()->h.assertTrue(k.countItem(Items.GLASS)==2,"no powered batch after reattaching shaft"))
          .thenExecute(()->{
            long resumed=h.getTick()-start[0];
            h.assertTrue(resumed>=KilnFanHeat.ticks()-paused[0]-1&&resumed<=KilnFanHeat.ticks()-paused[0]+5,"single fan timing changed with RPM: "+resumed);
            h.assertTrue(k.countItem(Items.SAND)==0&&k.countItem(Items.COAL)==1&&r.exchanger.tank().getFluidAmount()==1000,"material/medium balance after the batch");
            h.assertTrue(k.saveWithoutMetadata(r.l.registryAccess()).getCompound("RecipesUsed").isEmpty(),"mechanical result minted furnace XP");
            LogUtils.getLogger().info("THERMAL_EXCHANGE singleChargeTicks={} resumedTicks={} priorWork={} lava={} coal={}",KilnFanHeat.ticks(),resumed,paused[0],r.exchanger.tank().getFluidAmount(),k.countItem(Items.COAL));
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=900)
    public static void sourceChangesKeepPaidHeatAndCommitAChargeOnlyOnce(GameTestHelper h){
        var r=new Rig(h);var k=r.kiln;int[] heat={0},progress={0};
        r.in(Items.SAND,2);r.fuel(Items.COAL,1);
        h.startSequence().thenIdle(45).thenExecute(()->{
            h.assertTrue(k.heatMode()==IntegratedKilnEntity.HeatMode.AUTO&&k.furnaceData(2)>25&&k.furnaceData(0)>0,"legacy Auto did not fall back to vanilla fuel");
            heat[0]=k.furnaceData(0);progress[0]=k.furnaceData(2);r.charge(1000);
        }).thenIdle(20).thenExecute(()->{
            h.assertTrue(r.active()&&k.furnaceData(0)==heat[0]&&k.furnaceData(2)==progress[0]&&k.fanProgress()>5,"already-paid fuel/cook timer drained under mechanical heat");
        }).thenWaitUntil(()->h.assertTrue(k.countItem(Items.GLASS)==2,"waiting for the lane charge and bay stock to finish as one batch"))
          .thenExecute(()->{
            h.assertTrue(k.furnaceData(2)==0&&k.furnaceData(0)==heat[0]&&k.countItem(Items.SAND)==0,"mechanical batch did not clear the paid lane charge");
            k.setHeatMode(IntegratedKilnEntity.HeatMode.FUEL_ONLY);r.in(Items.SAND,1);
        }).thenIdle(150).thenExecute(()->h.assertTrue(k.countItem(Items.GLASS)==2&&k.countItem(Items.SAND)==1&&!r.active(),"old progress applied twice; fuel mode vent lit"))
          .thenWaitUntil(()->h.assertTrue(k.countItem(Items.GLASS)==3,"waiting for genuine furnace recipe"))
          .thenExecute(()->h.assertTrue(k.countItem(Items.SAND)==0&&k.saveWithoutMetadata(r.l.registryAccess()).getCompound("RecipesUsed").getInt("minecraft:glass")==1,"fuel recipe/XP bank not exactly once")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=800)
    public static void blockedOutputsAndNonRecipesNeverDestroyStock(GameTestHelper h){
        var r=new Rig(h);var k=r.kiln;r.charge(1000);k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        var metal=item("coppermine:washed_zinc_grain_pile");var zinc=item("create:zinc_ingot");
        r.in(metal,1);r.fuel(Items.COAL,2);
        h.startSequence().thenWaitUntil(()->h.assertTrue(k.fanProgress()>=10,"zinc pile did not begin"))
         .thenExecute(()->{
            for(int i=0;i<k.capacity();i++)k.setItem(IntegratedKilnEntity.baySlot(2,i),new ItemStack(Items.BRICKS,64));
         }).thenIdle(KilnFanHeat.ticks()+10).thenExecute(()->{
            h.assertTrue(k.countItem(metal)==1&&k.countItem(zinc)==0&&!r.active(),"backpressure lost a charge or ignored a completely full output");
            k.setItem(IntegratedKilnEntity.baySlot(2,7),ItemStack.EMPTY);
         }).thenWaitUntil(()->h.assertTrue(k.countItem(zinc)==1,"opening output did not release one zinc ingot"))
         .thenExecute(()->{r.in(Items.BEEF,2);k.setItem(IntegratedKilnEntity.baySlot(0,1),new ItemStack(Items.DIAMOND));})
         .thenIdle(KilnFanHeat.ticks()+10).thenExecute(()->{
             h.assertTrue(k.countItem(Items.BEEF)==2&&k.countItem(Items.DIAMOND)==1&&k.countItem(Items.COOKED_BEEF)==0&&k.countItem(Items.COAL)==2,"blocked output cooked or burned stock/fuel");
             k.setItem(IntegratedKilnEntity.baySlot(2,6),ItemStack.EMPTY);k.setHeatMode(IntegratedKilnEntity.HeatMode.AUTO);
         }).thenWaitUntil(()->h.assertTrue(k.countItem(Items.COOKED_BEEF)==2,"Auto did not use fan heat for ordinary food"))
         .thenExecute(()->h.assertTrue(k.countItem(Items.DIAMOND)==1&&k.countItem(Items.COAL)==2&&k.furnaceData(0)==0,"fan cooking consumed backup fuel or unrelated stock")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void packedHeatSelectionAndPartialChargeSurvivePlacement(GameTestHelper h){
        var r=new Rig(h);var k=r.kiln;var level=r.l;var from=k.getBlockPos();var destination=from.south(2);
        level.setBlockAndUpdate(destination.below(),Blocks.STONE.defaultBlockState());
        var p=CopperlineGameTests.actor(level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"ThermalKeeper"));p.setShiftKeyDown(false);
        p.setPos(from.getX()+.5,from.getY(),from.getZ()+1.5);
        var menu=new IntegratedKilnMenu(5,p.getInventory(),k);p.containerMenu=menu;
        int mechanical=IntegratedKilnMenu.HEAT_BASE+IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY.ordinal();
        p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        h.assertTrue(!menu.clickMenuButton(p,mechanical)&&k.heatMode()==IntegratedKilnEntity.HeatMode.AUTO,"adventure set heat mode");
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        h.assertTrue(menu.clickMenuButton(p,mechanical)&&menu.heatMode()==2,"survival operator could not choose mechanical heat");
        p.containerMenu=p.inventoryMenu;
        h.assertTrue(!menu.clickMenuButton(p,IntegratedKilnMenu.HEAT_BASE),"closed menu still changed the machine");
        r.in(Items.SAND,1);r.fuel(Items.COAL,1);r.charge(1000);
        int[] progress={0};var restored=new IntegratedKilnEntity[1];
        h.startSequence().thenWaitUntil(()->h.assertTrue(k.fanProgress()>20,"waiting for charge before packing")).thenExecute(()->{
            progress[0]=k.fanProgress();p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(from),"could not mine the partial batch");
            var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(from).inflate(1.25));
            h.assertTrue(drops.size()==1&&PackedWorkshop.isPacked(drops.getFirst().getItem()),"hot stock did not pack into one machine");
            var parcel=drops.getFirst().getItem();drops.getFirst().discard();p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,parcel);
            p.setPos(destination.getX()+.5,destination.getY(),destination.getZ()+1.5);
            p.gameMode.useItemOn(p,level,parcel,net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(
                    net.minecraft.world.phys.Vec3.atCenterOf(destination.below()).add(0,.5,0),Direction.UP,destination.below(),false));
            restored[0]=(IntegratedKilnEntity)level.getBlockEntity(destination);
            h.assertTrue(p.getMainHandItem().isEmpty()&&restored[0]!=null&&restored[0].heatMode()==IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY
                &&restored[0].fanProgress()==progress[0]&&restored[0].countItem(Items.SAND)==1,"placement lost heat setting, charge or paid work");
        }).thenIdle(25).thenExecute(()->{
            h.assertTrue(restored[0].fanProgress()==progress[0]&&!restored[0].getBlockState().getValue(AbstractFurnaceBlock.LIT)
                    &&!r.active()&&restored[0].countItem(Items.COAL)==1,"relocation fabricated heat or burned backup coal");
            var ex=destination.below();level.setBlockAndUpdate(ex,FanModuleContent.THERMAL_EXCHANGER.get().defaultBlockState().setValue(FanModuleBlock.FACING,Direction.NORTH));
            ((ThermalExchangeEntity)level.getBlockEntity(ex)).tank().fill(new FluidStack(Fluids.LAVA,1000),IFluidHandler.FluidAction.EXECUTE);
            level.setBlockAndUpdate(ex.west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        }).thenWaitUntil(()->h.assertTrue(restored[0].countItem(Items.GLASS)==1,"packed work did not resume"))
          .thenExecute(()->h.assertTrue(restored[0].countItem(Items.SAND)==0&&restored[0].countItem(Items.COAL)==1,"moved charge or backup fuel duplicated")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=60)
    public static void mechanicalEligibilityIncludesOrdinaryFoodAndPackFurnaceRecipes(GameTestHelper h){
        var level=h.getLevel();
        for(var metal:new String[]{"iron","copper","zinc","gold"})for(var id:new String[]{metal+"_fines","washed_"+metal+"_grain"})
            for(var pile:new String[]{"","_pile"}){
                var job=KilnFanHeat.find(level,new ItemStack(item("coppermine:"+id+pile)));
                h.assertTrue(job!=null&&job.recipe().getPath().equals("smelting/"+id+pile),"assay eligibility "+id+pile);
            }
        for(var bad:new Item[]{Items.BOOK,Items.GLASS,Items.DIAMOND})h.assertTrue(KilnFanHeat.find(level,new ItemStack(bad))==null,"non-recipe input "+bad);
        for(var food:new Item[]{Items.KELP,Items.PORKCHOP,Items.COD})h.assertTrue(KilnFanHeat.find(level,new ItemStack(food))!=null,"ordinary furnace food was rejected "+food);
        var pellet=KilnFanHeat.find(level,new ItemStack(item("coppermine:carbon_pellet")));
        h.assertTrue(pellet!=null&&pellet.output().is(item("coppermine:fired_carbon_pellet")),"carbon pellet was rejected");
        var stone=KilnFanHeat.find(level,new ItemStack(Items.COBBLESTONE));
        h.assertTrue(stone!=null&&stone.output().is(Items.STONE),"safe vanilla stone unavailable");
        h.succeed();
    }
}

