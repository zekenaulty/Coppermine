package dev.zythis.coppermine;

import java.util.List;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniTransmissionGameTests {
    @GameTest(template="test_room",timeoutTicks=600)
    public static void everyOmniInputPowersTheOtherFiveAndShiftsAcrossRedstone(GameTestHelper h) {
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(4,12,4));var sequence=h.startSequence();
        for(var block:List.of(ShiftTransmissionContent.OMNI.get(),ShiftTransmissionContent.OMNI_SHIFT.get())){
            for(var input:Direction.values()){
                var control=input.getAxis()==Direction.Axis.Y?Direction.EAST:Direction.UP;
                sequence.thenExecute(()->{
                    level.setBlockAndUpdate(at,block.defaultBlockState());
                    for(var face:Direction.values())
                        level.setBlockAndUpdate(at.relative(face),AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,face.getAxis()));
                    RollCrusherGameTests.motor(level,at.relative(input),input.getOpposite(),64);
                }).thenIdle(12).thenExecute(()->check(h,at,input,null,false))
                .thenExecute(()->level.setBlockAndUpdate(at.relative(control),Blocks.REDSTONE_BLOCK.defaultBlockState()))
                .thenIdle(12).thenExecute(()->check(h,at,input,control,block==ShiftTransmissionContent.OMNI_SHIFT.get()))
                .thenExecute(()->level.setBlockAndUpdate(at.relative(control),
                        AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,control.getAxis())))
                .thenIdle(12).thenExecute(()->{
                    check(h,at,input,null,false);
                    var drops=Block.getDrops(level.getBlockState(at),level,at,level.getBlockEntity(at));
                    h.assertTrue(drops.size()==1 && drops.getFirst().is(block.asItem()),"omni dropped a planar gearbox");
                    for(var face:Direction.values())level.setBlockAndUpdate(at.relative(face),Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
                }).thenIdle(2);
            }
        }
        sequence.thenSucceed();
    }
    private static void check(GameTestHelper h,BlockPos at,Direction input,Direction occupied,boolean reverse){
        for(var face:Direction.values()){
            if(face==input || face==occupied)continue;
            var output=(KineticBlockEntity)h.getLevel().getBlockEntity(at.relative(face));
            float sign=face.getAxis()==input.getAxis()?-1:face.getAxisDirection()==input.getAxisDirection()?-1:1;
            h.assertTrue(output!=null && Math.abs(output.getSpeed()-64*sign*(reverse?-1:1))<.01,
                    "wrong omni output "+input+" -> "+face+" (reverse="+reverse+")");
        }
    }
    @GameTest(template="test_room")
    public static void omniRecipesPayForBothPlanesAndTheShift(GameTestHelper h){
        var level=h.getLevel();
        var input=CraftingInput.of(2,1,List.of(new ItemStack(AllBlocks.GEARBOX.get()),new ItemStack(AllBlocks.GEARBOX.get())));
        var recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        h.assertTrue(recipe.value().assemble(input,level.registryAccess()).is(ShiftTransmissionContent.OMNI.get().asItem()),"omni gearbox recipe");
        input=CraftingInput.of(2,1,List.of(new ItemStack(ShiftTransmissionContent.OMNI.get()),new ItemStack(AllBlocks.GEARSHIFT.get())));
        recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        h.assertTrue(recipe.value().assemble(input,level.registryAccess()).is(ShiftTransmissionContent.OMNI_SHIFT.get().asItem()),"omni gearshift recipe");
        h.succeed();
    }
}
