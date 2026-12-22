package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.OreAssayMachineGameTests.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class QuarryWheelGameTests {
    static boolean stamped(ItemStack stack){
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if(!stack.is(Items.REDSTONE)||data==null)return false;
        var nbt=data.copyTag();
        return nbt.contains("coppermine:quarry_redstone",Tag.TAG_BYTE)&&nbt.getBoolean("coppermine:quarry_redstone");
    }

    @GameTest(template="test_room",timeoutTicks=45)
    public static void quarryRecipeBelongsOnlyToCobbledDeepslate(GameTestHelper h){
        var grit=id("coppermine:redstone_grit");
        route(h,AllRecipeTypes.CRUSHING,Items.COBBLED_DEEPSLATE,"coppermine:crushing/cobbled_deepslate",250,new Out(grit),new Out(grit,1,.2f),new Out(Items.GRAVEL),new Out(Items.BONE_MEAL,1,.25f));
        // #432 measures a Millstone recipe that lives only in test data (coppermine:test/...). Shipped data still may not.
        h.assertTrue(createMatches(h,AllRecipeTypes.MILLING,Items.COBBLED_DEEPSLATE).stream().allMatch(r->r.id().getPath().startsWith("test/")),"the millstone can quarry");
        h.assertTrue(createMatches(h,AllRecipeTypes.CRUSHING,Items.DEEPSLATE).isEmpty(),"ordinary deepslate unexpectedly gained crushing");
        for(var raw:List.of(Items.IRON_ORE,Items.DEEPSLATE_IRON_ORE,Items.REDSTONE_ORE,Items.DEEPSLATE_REDSTONE_ORE)){
            var recipes=createMatches(h,AllRecipeTypes.CRUSHING,raw);
            h.assertTrue(recipes.size()==1&&recipes.getFirst().id().getNamespace().equals("create"),"ore has conflicting recipe "+raw+" "+recipes);
            var recipe=(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?>)recipes.getFirst().value();
            h.assertTrue(recipe.getRollableResults().stream().noneMatch(o->o.getStack().is(grit)||stamped(o.getStack())),"ore pays quarry output");
        }
        route(h,AllRecipeTypes.MILLING,Items.GRAVEL,"create:milling/gravel",250,new Out(fines("iron")),new Out(Items.FLINT),new Out(id("coppermine:coal_dust"),1,.1875f));
        route(h,AllRecipeTypes.CRUSHING,Items.GRAVEL,"create:crushing/gravel",250,new Out(fines("iron")),new Out(fines("copper")),new Out(fines("zinc")),new Out(id("coppermine:clay_dust")),new Out(Items.FLINT,1,.1f),new Out(Items.CLAY_BALL,1,.05f),new Out(id("coppermine:coal_dust"),1,.7f));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=540)
    public static void poweredQuarryGritMakesOneWorkingRedstoneWire(GameTestHelper h){
        var level=h.getLevel();
        var mid=h.absolutePos(new BlockPos(3,4,3));
        var left=mid.west();var right=mid.east();
        var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        level.setBlockAndUpdate(left,wheel);level.setBlockAndUpdate(right,wheel);
        motor(level,left.south(),Direction.NORTH);motor(level,right.north(),Direction.SOUTH);
        level.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());
        var hopper=(Container)level.getBlockEntity(mid.above());
        var barrel=(Container)level.getBlockEntity(mid.below(2));var grit=id("coppermine:redstone_grit");
        h.startSequence().thenWaitUntil(()->{
            var cs=level.getBlockState(mid);h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(cs)&&cs.getValue(CrushingWheelControllerBlock.VALID)&&cs.getValue(CrushingWheelControllerBlock.FACING)==Direction.DOWN,"waiting for opposed wheels");
        }).thenExecute(()->hopper.setItem(0,new ItemStack(Items.COBBLED_DEEPSLATE,4)))
        .thenWaitUntil(()->h.assertTrue(barrel.countItem(grit)>=4&&barrel.countItem(Items.GRAVEL)==4&&hopper.isEmpty(),"waiting for four real grits and four gravel"))
        .thenExecute(()->{
            int total=0,gritMade=barrel.countItem(grit);var cells=new ArrayList<ItemStack>(); // a second grit comes 20% of the time
            for(int i=0;i<barrel.getContainerSize();i++){
                if(!barrel.getItem(i).is(Items.BONE_MEAL))total+=barrel.getItem(i).getCount(); // crushed deepslate may also roll bone meal
                while(cells.size()<4&&barrel.getItem(i).is(grit))cells.add(barrel.removeItem(i,1));
            }
            h.assertTrue(total==4+gritMade&&hopper.isEmpty()&&cells.size()==4,"unexpected quarry input, byproduct or quantity");
            var grid=CraftingInput.of(2,2,cells);
            var recipes=level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,grid,level);
            h.assertTrue(recipes.size()==1&&recipes.getFirst().id().equals(Copperline.id("quarry_redstone")),"no unique 2x2 grit recipe");
            var dust=recipes.getFirst().value().assemble(grid,level.registryAccess());
            h.assertTrue(dust.getCount()==1&&stamped(dust)&&!stamped(new ItemStack(Items.REDSTONE)),"incorrect stamped redstone");
            var actor=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"SignalBuilder"));
            var wire=mid.south(2).below(2);level.setBlockAndUpdate(wire.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(wire.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(wire.east(),Blocks.REDSTONE_LAMP.defaultBlockState());
            actor.setPos(wire.getX()+.5,wire.getY()+1,wire.getZ()+1.5);
            actor.setItemInHand(InteractionHand.MAIN_HAND,dust);
            var hit=new BlockHitResult(Vec3.atCenterOf(wire.below()).add(0,.5,0),Direction.UP,wire.below(),false);
            var use=dust.useOn(new UseOnContext(actor,InteractionHand.MAIN_HAND,hit));
            h.assertTrue(use.consumesAction()&&actor.getMainHandItem().isEmpty()&&level.getBlockState(wire).is(Blocks.REDSTONE_WIRE),"survival placement did not consume the signed dust");
            h.assertTrue(level.getBlockState(wire).getValue(BlockStateProperties.POWER)==15&&level.getBlockState(wire.east()).getValue(BlockStateProperties.LIT),"placed quarry redstone failed to power an adjacent lamp");
            // Removing the source proves the circuit was wired through the newly placed dust.
            level.setBlockAndUpdate(wire.west(),Blocks.AIR.defaultBlockState());
        }).thenIdle(6).thenExecute(()->{
            var wire=mid.south(2).below(2);h.assertTrue(level.getBlockState(wire).getValue(BlockStateProperties.POWER)==0&&!level.getBlockState(wire.east()).getValue(BlockStateProperties.LIT),"lamp did not turn off when the wire lost power");
        }).thenSucceed();
    }
}
