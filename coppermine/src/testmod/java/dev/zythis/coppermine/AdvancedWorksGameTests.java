package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class AdvancedWorksGameTests {
    static Item item(String id){return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));}
    static AdvancedRefineryEntity plant(GameTestHelper h,BlockPos relative,int rpm){
        var at=h.absolutePos(relative);var l=h.getLevel();l.setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var e=(AdvancedRefineryEntity)l.getBlockEntity(at);e.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);e.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
        l.setBlockAndUpdate(at.below(),SolarThermalContent.HEARTH.get().defaultBlockState());RollCrusherGameTests.motor(l,at.west(),Direction.EAST,rpm);return e;
    }
    static void put(ProjectTableEntity table,String id,int count){StorageMatrixGameTests.room(table,new ItemStack(item(id)),count);var rem=table.depositDrawer(-1,new ItemStack(item(id),count),false);if(!rem.isEmpty())throw new IllegalStateException("fixture drawer full");}
    @GameTest(template="test_room",timeoutTicks=1200)
    public static void twoSourcesMeshSlotsProduceFinishedResourcesAndPreserveGrid(GameTestHelper h){
        var e=plant(h,new BlockPos(3,2,3),128);var t=e.table();
        for(int i=0;i<3;i++)h.assertTrue(e.meshes.insertItem(i,RefineryMesh.values()[i+1].sample(),false).isEmpty(),"mesh slot refused its own weave");
        h.assertTrue(!e.meshes.insertItem(1,RefineryMesh.FIBER.sample(),true).isEmpty(),"wrong mesh accepted");
        t.setItem(0,new ItemStack(Items.OAK_PLANKS));t.setPinned(true);t.installDrawer(false);
        h.succeedWhen(()->{
            for(var id:List.of("minecraft:iron_ingot","minecraft:copper_ingot","create:zinc_ingot","minecraft:redstone","minecraft:glowstone_dust","minecraft:quartz"))h.assertTrue(t.countItem(item(id))>0,"waiting for live line output "+id+" · "+e.status());
            h.assertTrue(t.getItem(0).is(Items.OAK_PLANKS)&&t.isPinned()&&t.drawerSlots()==54,"shared craft grid or upgrade was altered");
            h.assertTrue(e.water.getFluidAmount()==1000&&e.lava.getFluidAmount()==1000,"operating media consumed");
            for(int i=0;i<3;i++)h.assertTrue(e.meshes.getStackInSlot(i).getCount()==1,"mesh consumed");
        });
    }
    @GameTest(template="test_room",timeoutTicks=1800)
    public static void packingWashingDoublesGoldAndMetalsAndHigherRpmSmeltsFaster(GameTestHelper h){
        var slow=plant(h,new BlockPos(2,2,2),32);var fast=plant(h,new BlockPos(6,2,5),128);
        for(var e:List.of(slow,fast)){e.cobbleEnabled=false;e.deepslateEnabled=false;for(var metal:List.of("iron","copper","zinc","gold"))put(e.table(),"coppermine:"+metal+"_fines",9);}
        long[] finished={-1,-1};
        h.onEachTick(()->{if(finished[0]<0&&slow.table().countItem(Items.GOLD_INGOT)==2)finished[0]=h.getTick();if(finished[1]<0&&fast.table().countItem(Items.GOLD_INGOT)==2)finished[1]=h.getTick();});
        h.succeedWhen(()->{
            h.assertTrue(finished[0]>0&&finished[1]>0,"waiting for both real thermal lines");h.assertTrue(finished[1]<finished[0],"RPM failed to improve complete processing time");
            for(var e:List.of(slow,fast))for(var id:List.of("minecraft:iron_ingot","minecraft:copper_ingot","create:zinc_ingot","minecraft:gold_ingot"))h.assertTrue(e.table().countItem(item(id))==2,"washing payout should be exactly two "+id);
        });
    }
    @GameTest(template="test_room",timeoutTicks=700)
    public static void packedRefineryRetainsSharedStorageFittingsMeshesFluidsAndPendingWork(GameTestHelper h){
        var e=plant(h,new BlockPos(3,2,3),128);e.table().installDrawer(true);put(e.table(),"coppermine:gold_fines",9);e.table().setItem(0,new ItemStack(Items.STICK));e.table().setPinned(true);
        e.table().setSideMode(MachineItemSides.Face.LEFT,ProjectTableEntity.PortMode.INPUT);e.meshes.insertItem(1,RefineryMesh.COPPER.sample(),false);
        h.runAfterDelay(35,()->{
            var oldPort=e.fluidPort();var at=e.getBlockPos();var kit=new ItemStack(AdvancedWorksContent.REFINERY.get());kit.applyComponents(e.collectComponents());
            h.assertTrue(kit.getMaxStackSize()==1,"packed refinery stacked");h.getLevel().setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
            h.assertTrue(e.table().isRemoved(),"retained table handle survived host destruction");
            h.assertTrue(oldPort.getTanks()==0&&oldPort.drain(1000,FluidAction.EXECUTE).isEmpty(),"old pipe handle drained packed lava/water");
            h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());var restored=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);restored.applyComponentsFromItemStack(kit);
            h.assertTrue(restored.table().isPinned()&&restored.table().getItem(0).is(Items.STICK)&&restored.table().drawerSlots()==135,"workbench state lost");
            h.assertTrue(restored.meshes.getStackInSlot(1).is(RefinerContent.COPPER_MESH.get())&&restored.water.getFluidAmount()==1000&&restored.lava.getFluidAmount()==1000,"parts or operating media lost");
            h.assertTrue(restored.table().sideMode(MachineItemSides.Face.LEFT)==ProjectTableEntity.PortMode.INPUT,"side config lost");
            h.succeedWhen(()->h.assertTrue(restored.table().countItem(Items.GOLD_INGOT)==2,"paid wash/heat work failed to resume exactly once"));
        });
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void completeSupplyOrderIsAtomicAcrossOverlappingIngredientsAndFullOutputs(GameTestHelper h){
        var e=plant(h,new BlockPos(3,2,3),64);e.cobbleEnabled=e.deepslateEnabled=e.refiningEnabled=false;var t=e.table();
        put(t,"minecraft:iron_ingot",1);put(t,"minecraft:copper_ingot",1);
        var both=Ingredient.of(Items.IRON_INGOT,Items.COPPER_INGOT);var iron=Ingredient.of(Items.IRON_INGOT);
        h.assertTrue(t.transformSupply(List.of(both,iron),List.of(new ItemStack(Items.DIAMOND)),true),"overlapping order not reservable");h.assertTrue(t.countItem(Items.IRON_INGOT)==1,"simulation paid stock");
        h.assertTrue(t.transformSupply(List.of(both,iron),List.of(new ItemStack(Items.DIAMOND)),false),"valid atomic order failed");h.assertTrue(t.countItem(Items.IRON_INGOT)==0&&t.countItem(Items.COPPER_INGOT)==0&&t.countItem(Items.DIAMOND)==1,"order did not commit once");
        h.assertTrue(!t.transformSupply(List.of(iron),List.of(new ItemStack(Items.DIAMOND)),false)&&t.countItem(Items.DIAMOND)==1,"missing input minted output");
        t.clearContent();for(int i=0;i<27;i++){var s=new ItemStack(Items.BOOK,64);s.set(DataComponents.CUSTOM_NAME,Component.literal("Full "+i));t.setItem(ProjectTableEntity.GRID+i,s);}
        h.assertTrue(!t.transformSupply(List.of(Ingredient.of(Items.BOOK)),List.of(new ItemStack(Items.DIAMOND)),false),"full drawer accepted a new group");h.assertTrue(t.countItem(Items.BOOK)==27*64,"blocked transaction spent stock");h.succeed();
    }
    static ProcessGolemEntity golem(GameTestHelper h,ProjectTableEntity table,boolean mixer,Direction face){
        var at=table.getBlockPos().relative(face.getOpposite());var l=h.getLevel();l.setBlockAndUpdate(at,(mixer?ProcessGolemContent.MIXER.get():ProcessGolemContent.PRESS.get()).defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,face));
        RollCrusherGameTests.motor(l,at.relative(face.getOpposite()),face,128);return (ProcessGolemEntity)l.getBlockEntity(at);
    }
    @GameTest(template="test_room",timeoutTicks=400)
    public static void mixerAndPressShareRefineryAndRunNativeHeatedAndDepotRecipes(GameTestHelper h){
        var plant=plant(h,new BlockPos(4,3,4),64);plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;var t=plant.table();
        h.getLevel().setBlockAndUpdate(t.getBlockPos().below(),AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING));
        BlazeBurnerBlock.tryInsert(h.getLevel().getBlockState(t.getBlockPos().below()),h.getLevel(),t.getBlockPos().below(),new ItemStack(Items.LAVA_BUCKET),false,false,false);
        var mixer=golem(h,t,true,Direction.NORTH);var press=golem(h,t,false,Direction.WEST);
        put(t,"minecraft:copper_ingot",1);put(t,"create:zinc_ingot",1);put(t,"minecraft:iron_ingot",1);
        mixer.select(new ItemStack(item("create:brass_ingot")),null);press.select(new ItemStack(item("create:iron_sheet")),null);
        h.succeedWhen(()->{h.assertTrue(t.countItem(item("create:brass_ingot"))==2&&t.countItem(item("create:iron_sheet"))==1,"native golem recipes incomplete · "+mixer.status()+" / "+press.status());h.assertTrue(plant.activeWorkerLeases().size()==2,"shared refinery did not admit both workers");});
    }
    @GameTest(template="test_room",timeoutTicks=400)
    public static void pressWaitsForCompleteEightToOneBatchAndPreservesOutstandingOutput(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,2,3));h.getLevel().setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());var t=(ProjectTableEntity)h.getLevel().getBlockEntity(at);
        var g=golem(h,t,false,Direction.NORTH);put(t,"minecraft:flint",64);g.select(new ItemStack(item("coppermine:carbon_pellet")),null);
        h.runAfterDelay(50,()->{
            h.assertTrue(t.countItem(Items.FLINT)==64,"incomplete ratio order consumed flint");
            var readout=g.workReport();
            String text=readout.stream().map(net.minecraft.network.chat.Component::getString).collect(java.util.stream.Collectors.joining(" "));
            h.assertTrue(text.contains("Carbon Pellet")&&text.contains("8 × Coal Dust")&&text.contains(t.getBlockPos().toShortString())
                    &&text.contains("Waiting ")&&!text.contains("Waiting 0s"),"missing order, shortage, location or elapsed wait: "+text);
            long since=g.saveCustomOnly(h.getLevel().registryAccess()).getLong("WaitStarted");
            h.assertTrue(since>0&&since<h.getLevel().getGameTime()-20,"wait timer restarted while polling for coal dust");
            put(t,"coppermine:coal_dust",8);
            h.succeedWhen(()->{h.assertTrue(t.countItem(item("coppermine:carbon_pellet"))==1,"press did not complete native 8:1 basin order · "+g.status());h.assertTrue(t.countItem(Items.FLINT)==63&&t.countItem(item("coppermine:coal_dust"))==0,"incorrect recipe ratio");});
        });
    }
    @GameTest(template="test_room",timeoutTicks=450)
    public static void paidPressOrderSurvivesFullDrawerPowerLossAndPacking(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,2,3));h.getLevel().setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());var t=(ProjectTableEntity)h.getLevel().getBlockEntity(at);
        var g=golem(h,t,false,Direction.NORTH);put(t,"minecraft:flint",64);put(t,"coppermine:coal_dust",8);g.tank.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);g.select(new ItemStack(item("coppermine:carbon_pellet")),null);
        final ProcessGolemEntity[] restored={null};
        h.startSequence().thenWaitUntil(()->h.assertTrue(g.progress()>0,"waiting for a paid press charge")).thenExecute(()->{
            for(int i=1;i<27;i++){var s=new ItemStack(Items.BOOK,64);s.set(DataComponents.CUSTOM_NAME,Component.literal("Blocked "+i));t.setItem(ProjectTableEntity.GRID+i,s);}
        }).thenWaitUntil(()->h.assertTrue(g.progress()==1000&&t.countItem(item("coppermine:carbon_pellet"))==0,"waiting for held finished output")).thenExecute(()->{
            var pos=g.getBlockPos();var kit=new ItemStack(ProcessGolemContent.PRESS.get());kit.applyComponents(g.collectComponents());h.assertTrue(kit.getMaxStackSize()==1,"paid golem stacked");
            h.getLevel().setBlockAndUpdate(pos.south(),Blocks.AIR.defaultBlockState());h.getLevel().setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            h.getLevel().setBlockAndUpdate(pos,ProcessGolemContent.PRESS.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
            restored[0]=(ProcessGolemEntity)h.getLevel().getBlockEntity(pos);restored[0].applyComponentsFromItemStack(kit);h.assertTrue(restored[0].tank.getFluidAmount()==1000,"packed basin fluid lost");
        }).thenIdle(30).thenExecute(()->{
            h.assertTrue(t.countItem(item("coppermine:carbon_pellet"))==0&&t.countItem(Items.FLINT)==63,"power loss changed paid stock");
            for(int i=1;i<27;i++)t.removeItemNoUpdate(ProjectTableEntity.GRID+i);
            RollCrusherGameTests.motor(h.getLevel(),restored[0].getBlockPos().south(),Direction.NORTH,128);
        }).thenWaitUntil(()->h.assertTrue(t.countItem(item("coppermine:carbon_pellet"))==1&&restored[0].batches()==1,"packed paid output did not resume once")).thenExecute(()->h.assertTrue(t.countItem(Items.FLINT)==63&&t.countItem(item("coppermine:coal_dust"))==0,"packed order paid twice")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=700)
    public static void fullSharedDrawerBackpressuresBothCruciblesAndReleasesWithoutRerolls(GameTestHelper h){
        var e=plant(h,new BlockPos(3,2,3),128);var t=e.table();
        for(int i=0;i<27;i++){var s=new ItemStack(Items.BOOK,64);s.set(DataComponents.CUSTOM_NAME,Component.literal("Full "+i));t.setItem(ProjectTableEntity.GRID+i,s);}
        h.runAfterDelay(300,()->{
            h.assertTrue(e.sourceCharges()==2,"blocked source generated more than its one held charge per crucible");
            h.assertTrue(t.countItem(Items.BOOK)==1728,"source overwrote shared stock");
            for(int i=0;i<12;i++)t.removeItemNoUpdate(ProjectTableEntity.GRID+i);
            h.succeedWhen(()->h.assertTrue(e.sourceCharges()>2&&t.countItem(item("coppermine:iron_fines"))>0,"source did not release retained products and restart"));
        });
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void realSurvivalBreakAndPlacementRetainRefineryAndEmptyResetReturnsParts(GameTestHelper h){
        var e=plant(h,new BlockPos(3,2,3),64);e.cobbleEnabled=e.deepslateEnabled=e.refiningEnabled=false;
        var at=e.getBlockPos();var t=e.table();put(t,"minecraft:diamond",17);t.setItem(0,new ItemStack(Items.OAK_LOG));t.setPinned(true);t.installDrawer(false);e.meshes.setStackInSlot(0,RefineryMesh.FIBER.sample());
        var p=IntegratedKilnGameTests.actor(h,at);p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(p.gameMode.destroyBlock(at),"real survival break failed");
        var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(at).inflate(2),it->it.getItem().is(AdvancedWorksContent.REFINERY_ITEM.get()));
        h.assertTrue(drops.size()==1,"break must return exactly one refinery");var kit=drops.getFirst().getItem().copy();drops.getFirst().discard();p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,kit);
        var dest=at.east(3);h.getLevel().setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());p.setPos(dest.getX()+.5,dest.getY(),dest.getZ()+1.5);
        p.gameMode.useItemOn(p,h.getLevel(),kit,net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(dest.below()),Direction.UP,dest.below(),false));
        var restored=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(dest);h.assertTrue(restored!=null,"real block-item placement failed");
        h.assertTrue(restored.table().countItem(Items.DIAMOND)==17&&restored.table().isPinned()&&restored.table().getItem(0).is(Items.OAK_LOG)&&restored.table().drawerSlots()==54,"ordinary breaking lost shared inventory or recipe");
        h.assertTrue(restored.water.getFluidAmount()==1000&&restored.lava.getFluidAmount()==1000&&restored.meshes.getStackInSlot(0).is(RefinerContent.FIBER_MESH.get()),"ordinary breaking lost fluids or mesh");
        h.assertTrue(!restored.canResetMachine(),"occupied machine may reset");restored.table().clearContent();restored.water.drain(1000,FluidAction.EXECUTE);restored.lava.drain(1000,FluidAction.EXECUTE);
        restored.resetMachine(p);h.assertTrue(restored.isFactoryDefault()&&p.getInventory().countItem(ProjectTableContent.BARREL_DRAWER.get())==1&&p.getInventory().countItem(RefinerContent.FIBER_MESH.get())==1,"empty reset did not return real fitted parts");
        var plain=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());plain.applyComponents(restored.collectComponents());h.assertTrue(plain.getMaxStackSize()==64,"reset factory-default refinery did not stack");h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void fabricationPlansPreserveFullComponentCostAndRejectPackedParts(GameTestHelper h){
        var l=h.getLevel();
        for(String id:List.of("refinery_works","advanced_refinery","mixer_golem","press_golem")){
            var holder=l.getRecipeManager().byKey(Copperline.id("integration/"+id)).orElseThrow();h.assertTrue(holder.value() instanceof IntegrationPlan,"missing guarded fabrication plan "+id);
            var r=(IntegrationPlan)holder.value();var items=new ArrayList<ItemStack>();for(var in:r.getIngredients())items.add(in.isEmpty()?ItemStack.EMPTY:in.getItems()[0].copy());
            var input=CraftingInput.of(r.shape().getWidth(),r.shape().getHeight(),items);h.assertTrue(r.matches(input,l),"plan does not match its actual components");
            var packed=items.stream().filter(s->!s.isEmpty()).findFirst().orElseThrow();packed.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(new net.minecraft.nbt.CompoundTag()));
            h.assertTrue((r.blockers(Integer.MAX_VALUE,input,l.registryAccess())&IntegrationPlan.STORED_CONTENTS)!=0,"packed constituent could lose its inventory");
        }h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void theRefineryPassesRotationOutOfItsSidesAndBottomButNotItsTop(GameTestHelper h){
        var e=plant(h,new BlockPos(3,3,3),64);var l=h.getLevel();var at=e.getBlockPos(); // powered from the west
        var shaft=com.simibubi.create.AllBlocks.SHAFT.getDefaultState();
        var axis=com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock.AXIS;
        var faces=java.util.List.of(Direction.EAST,Direction.NORTH,Direction.SOUTH,Direction.DOWN);
        for(var d:faces)l.setBlockAndUpdate(at.relative(d),shaft.setValue(axis,d.getAxis()));
        l.setBlockAndUpdate(at.above(),shaft.setValue(axis,Direction.Axis.Y));
        h.runAfterDelay(40,()->{
            for(var d:faces){
                var be=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)l.getBlockEntity(at.relative(d));
                h.assertTrue(Math.abs(be.getSpeed())==64,"no rotation out of the "+d+" face: "+be.getSpeed());
            }
            var top=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)l.getBlockEntity(at.above());
            h.assertTrue(top.getSpeed()==0,"rotation leaked out of the top, where drops are caught: "+top.getSpeed());
            h.succeed();
        });
    }
}
