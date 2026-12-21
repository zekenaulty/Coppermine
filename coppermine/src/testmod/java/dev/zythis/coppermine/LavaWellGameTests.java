package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;

/** The Lava Well: a Cobble Crucible over a heat source, drilling and melting at both halves' own pace. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class LavaWellGameTests {
    static ItemStack crucibleWith(CompoundTag cargo){
        var s=new ItemStack(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get());
        if(!cargo.isEmpty())s.set(FanModuleContent.CARGO.get(),CustomData.of(cargo));
        return s;
    }
    static CraftingInput grid(IntegrationPlan plan,ItemStack crucible,ItemStack heat){
        var items=new ArrayList<ItemStack>();
        for(var in:plan.getIngredients()){
            if(in.isEmpty()){items.add(ItemStack.EMPTY);continue;}
            var first=in.getItems()[0];
            items.add(first.is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get())?crucible:in.test(heat)?heat.copy():first.copy());
        }
        return CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),items);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void thePlanCarriesTheCrucibleCoreAndTheHeatSource(GameTestHelper h){
        var l=h.getLevel();var regs=l.registryAccess();
        var plan=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/lava_well")).orElseThrow().value();
        h.assertTrue((plan.missing(0)&IntegrationPlan.Mastery.KILN.bit)!=0,"the well should need the kiln lesson");
        var cored=new CompoundTag();cored.putString("Core","nether");
        var master=new ItemStack(SolarThermalContent.MASTER_HEARTH.get());
        var input=grid(plan,crucibleWith(cored),master);
        h.assertTrue(plan.matches(input,l)&&plan.blockers(Integer.MAX_VALUE,input,regs)==0,"a cored, empty crucible over a hearth was refused");
        var made=plan.assemble(input,regs);
        var at=h.absolutePos(new BlockPos(3,2,3));l.setBlockAndUpdate(at,FirstLavaContent.LAVA_WELL.get().defaultBlockState());
        var well=(LavaWellEntity)l.getBlockEntity(at);well.applyComponentsFromItemStack(made);
        h.assertTrue(well.core()==CrucibleCore.NETHER&&well.heat().equals("coppermine:master_solar_hearth"),"carried "+well.core()+" / "+well.heat());
        var burner=grid(plan,crucibleWith(new CompoundTag()),new ItemStack(AllBlocks.BLAZE_BURNER.asItem()));
        h.assertTrue(plan.matches(burner,l),"a Blaze Burner should be a heat source");
        var stocked=new CompoundTag();var items=new ListTag();var cobble=new CompoundTag();
        cobble.putString("id","minecraft:cobblestone");cobble.putInt("count",5);cobble.putByte("Slot",(byte)0);items.add(cobble);stocked.put("Items",items);
        h.assertTrue((plan.blockers(Integer.MAX_VALUE,grid(plan,crucibleWith(stocked),master),regs)&IntegrationPlan.STORED_CONTENTS)!=0,
                "a crucible with stone in its barrel must be refused, or the stone would vanish");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void theShaftDrillsAndMeltsIntoACauldronBelow(GameTestHelper h){
        var l=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,4,4));
        l.setBlockAndUpdate(at.below(),Blocks.CAULDRON.defaultBlockState());
        l.setBlockAndUpdate(at,FirstLavaContent.LAVA_WELL.get().defaultBlockState().setValue(LavaWellBlock.HORIZONTAL_FACING,Direction.NORTH));
        var well=(LavaWellEntity)l.getBlockEntity(at);
        var setup=new ItemStack(FirstLavaContent.LAVA_WELL_ITEM.get());var tag=new CompoundTag();
        tag.putString("Core","nether");tag.putString("Heat","coppermine:master_solar_hearth");setup.set(FanModuleContent.CARGO.get(),CustomData.of(tag));
        well.applyComponentsFromItemStack(setup);
        RollCrusherGameTests.motor(l,at.west(),Direction.EAST,64);
        double drill=BlockStressValues.getImpact(AllBlocks.MECHANICAL_DRILL.get());
        h.assertTrue(well.calculateStressApplied()==(float)(2*drill),"the well should load the shaft like two drills");
        var tank=l.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.NORTH);
        h.assertTrue(tank!=null&&tank.fill(new FluidStack(Fluids.WATER,1000),IFluidHandler.FluidAction.EXECUTE)==0,"the well must refuse fluid piped in");
        h.succeedWhen(()->{
            h.assertTrue(Math.abs(well.getSpeed())==64,"shaft not turning");
            h.assertTrue(l.getBlockState(at.below()).is(Blocks.LAVA_CAULDRON),"no bucket pushed down yet · "+well.lava()+" mB, "+well.stone()+" stone");
        });
    }

    @GameTest(template="test_room",timeoutTicks=150)
    public static void bottomDriveRunsTheWellAndItsSideShafts(GameTestHelper h){
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,4,4));
        var block=FirstLavaContent.LAVA_WELL.get();
        var state=block.defaultBlockState().setValue(LavaWellBlock.HORIZONTAL_FACING,Direction.EAST);
        level.setBlockAndUpdate(at,state);
        for(var face:Direction.values()){
            boolean port=face==Direction.DOWN || face.getAxis()==Direction.Axis.Z;
            h.assertTrue(block.hasShaftTowards(level,at,state,face)==port,"unexpected shaft configuration on "+face);
        }
        var shaft=AllBlocks.SHAFT.getDefaultState();
        level.setBlockAndUpdate(at.north(),shaft.setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        level.setBlockAndUpdate(at.south(),shaft.setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        level.setBlockAndUpdate(at.above(),shaft.setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        RollCrusherGameTests.motor(level,at.below(),Direction.UP,128);
        var well=(LavaWellEntity)level.getBlockEntity(at);
        h.startSequence().thenWaitUntil(()->{
            h.assertTrue(Math.abs(well.getSpeed())==128 && well.lava()>=125,"bottom drive has not delivered lava");
            for(var pos:java.util.List.of(at.north(),at.south())){
                var output=(KineticBlockEntity)level.getBlockEntity(pos);
                h.assertTrue(output.getSpeed()==well.getSpeed(),"side shaft lost the well's rotation");
            }
            var top=(KineticBlockEntity)level.getBlockEntity(at.above());
            h.assertTrue(top.getSpeed()==0,"top face acquired an unintended drive");
        }).thenExecute(()->level.setBlockAndUpdate(at.below(),Blocks.AIR.defaultBlockState()))
          .thenWaitUntil(()->h.assertTrue(well.getSpeed()==0,"well stayed powered after bottom drive removal"))
          .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void eachHalfKeepsItsOwnPace(GameTestHelper h){
        h.assertTrue(LavaWellEntity.ticksPerBucket(CrucibleCore.NONE,"coppermine:solar_hearth",64)==512,"plain well at 64 RPM");
        h.assertTrue(LavaWellEntity.ticksPerBucket(CrucibleCore.NONE,"coppermine:master_solar_hearth",256)==64,"drill-limited at 256 RPM");
        h.assertTrue(LavaWellEntity.ticksPerBucket(CrucibleCore.NETHER,"coppermine:master_solar_hearth",256)==32,"nether core drills and melts fastest");
        h.assertTrue(LavaWellEntity.ticksPerBucket(CrucibleCore.NONE,"coppermine:solar_hearth",128)==256,"twice the RPM, twice the lava");
        h.assertTrue(LavaWellEntity.ticksPerBucket(CrucibleCore.NONE,"coppermine:concentrated_solar_hearth",64)
                <LavaWellEntity.ticksPerBucket(CrucibleCore.NONE,"coppermine:solar_hearth",64),"a hotter source should melt faster");
        h.succeed();
    }
}
