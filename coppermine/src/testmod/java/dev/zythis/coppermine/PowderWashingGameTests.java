package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.kinetics.mixer.MixingRecipe;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.IItemHandler;

/** First-mill powder, actual unheated mixing, and mass-normalized native wash byproducts. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PowderWashingGameTests {
    private static Item item(String id){return OreAssayMachineGameTests.id(id);}
    private static ProcessingRecipe<?,?> recipe(GameTestHelper h,String id){
        var holder=h.getLevel().getRecipeManager().byKey(ResourceLocation.parse(id));
        h.assertTrue(holder.isPresent()&&holder.get().value() instanceof ProcessingRecipe<?,?>,"missing native recipe: "+id);
        return (ProcessingRecipe<?,?>)holder.orElseThrow().value();
    }
    private static double expected(ProcessingRecipe<?,?> recipe,Item item){
        return recipe.getRollableResults().stream().filter(o->o.getStack().is(item))
            .mapToDouble(o->o.getStack().getCount()*(double)o.getChance()).sum();
    }
    private static int total(List<ItemStack> items,Item item){
        return items.stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void projectTableSpendsTwoCharcoalAndOneFlintForEarlyPowder(GameTestHelper h){
        var level=h.getLevel();var manager=level.getRecipeManager();
        var input=CraftingInput.of(2,2,List.of(new ItemStack(Items.CHARCOAL),new ItemStack(Items.CHARCOAL),
            new ItemStack(Items.FLINT),ItemStack.EMPTY));
        var matches=manager.getRecipesFor(RecipeType.CRAFTING,input,level);
        h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(Copperline.id("gunpowder_from_charcoal"))
            &&matches.getFirst().value() instanceof ShapedRecipe,"manual powder must have one shaped route, excluding automatic shapeless mixing");
        var manual=matches.getFirst().value();
        h.assertTrue(ItemStack.matches(manual.assemble(input,level.registryAccess()),new ItemStack(Items.GUNPOWDER))
            &&manual.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty),"manual powder manufactured an extra output or remainder");
        for(var wrong:List.of(Items.COAL,item("coppermine:coal_dust"),Items.COBBLESTONE)){
            var substitute=CraftingInput.of(2,2,List.of(new ItemStack(wrong),new ItemStack(Items.CHARCOAL),
                new ItemStack(Items.FLINT),ItemStack.EMPTY));
            h.assertTrue(!manual.matches(substitute,level),"starter powder accepted a substituted carbon or rock ingredient: "+wrong);
        }
        var bench=new ProjectTableGameTests.Bench(h);var menu=bench.open(bench.p);
        bench.item(0,Items.CHARCOAL,1);bench.item(1,Items.CHARCOAL,1);bench.item(3,Items.FLINT,1);bench.sync(menu);
        bench.normal(menu,bench.p);bench.cursor(menu,Items.GUNPOWDER,1);
        for(int slot:List.of(0,1,3))bench.slot(slot,ItemStack.EMPTY);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=650)
    public static void anUnheatedCreateMixerUsesTheEfficientPowderRecipe(GameTestHelper h){
        var level=h.getLevel();var basinPos=h.absolutePos(new BlockPos(3,2,3));var mixerPos=basinPos.above(2);
        level.setBlockAndUpdate(basinPos.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(basinPos,AllBlocks.BASIN.getDefaultState());
        level.setBlockAndUpdate(mixerPos,AllBlocks.MECHANICAL_MIXER.getDefaultState());
        level.setBlockAndUpdate(mixerPos.east(),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        RollCrusherGameTests.motor(level,mixerPos.east().above(),Direction.DOWN,128);
        var basin=(BasinBlockEntity)level.getBlockEntity(basinPos);
        var mixer=(MechanicalMixerBlockEntity)level.getBlockEntity(mixerPos);
        var efficient=recipe(h,"coppermine:mixing/gunpowder");
        h.assertTrue(efficient instanceof MixingRecipe&&efficient.getRequiredHeat()==HeatCondition.NONE
            &&efficient.getFluidIngredients().isEmpty()&&efficient.getFluidResults().isEmpty(),"starter automation gained a heat or fluid prerequisite");
        var input=basin.getInputInventory();var output=basin.getOutputInventory();
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(mixer.getSpeed())==128,"waiting for the actual mixer drive"))
            .thenExecute(()->{
                h.assertTrue(ItemHandlerHelper.insertItemStacked(input,new ItemStack(Items.CHARCOAL,4),false).isEmpty()
                    &&ItemHandlerHelper.insertItemStacked(input,new ItemStack(Items.FLINT,2),false).isEmpty(),"basin rejected two real powder charges");
            }).thenWaitUntil(()->h.assertTrue(OreAssayMachineGameTests.count(output,Items.GUNPOWDER)==4,
                "unheated mixer did not deliver two powder per charge: "+MillingGradeGameTests.count((IItemHandler)output)))
            .thenIdle(35).thenExecute(()->{
                h.assertTrue(MillingGradeGameTests.count((IItemHandler)input).isEmpty()
                    &&MillingGradeGameTests.count((IItemHandler)output).equals(Map.of(Items.GUNPOWDER,4)),"mixing retained ingredients or paid extra results");
            }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void zincPowderKeepsTheMetalAndTheSameExpectedYieldAcrossPacking(GameTestHelper h){
        var loose=recipe(h,"coppermine:splashing/zinc_fines");var pile=recipe(h,"coppermine:splashing/zinc_fines_pile");
        var nativeZinc=recipe(h,"create:splashing/crushed_raw_zinc");
        var grain=item("coppermine:washed_zinc_grain");var grainPile=item("coppermine:washed_zinc_grain_pile");
        var nugget=item("create:zinc_nugget");
        h.assertTrue(expected(loose,grain)==2&&expected(pile,grainPile)==2,"zinc washing lost its two metal outputs");
        var unpack=h.getLevel().getRecipeManager().byKey(Copperline.id("unpacking/zinc_fines_pile")).orElseThrow();
        var unpackInput=CraftingInput.of(1,1,List.of(new ItemStack(item("coppermine:zinc_fines_pile"))));
        var nine=h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING,unpackInput,h.getLevel());
        h.assertTrue(nine.size()==1&&nine.getFirst().id().equals(unpack.id())
            &&nine.getFirst().value().assemble(unpackInput,h.getLevel().registryAccess()).getCount()==9,"zinc pile no longer represents nine fines");
        double reference=expected(nativeZinc,Items.GUNPOWDER)/expected(nativeZinc,nugget);
        h.assertTrue(Math.abs(expected(loose,Items.GUNPOWDER)/2-reference)<.0000001
            &&Math.abs(expected(pile,Items.GUNPOWDER)/18-reference)<.0000001
            &&Math.abs(9*expected(loose,Items.GUNPOWDER)-expected(pile,Items.GUNPOWDER))<.0000001,
            "packing changes expected powder or powder is not normalized to the native finished-zinc yield");
        for(var entry:List.of(Map.entry(loose,grain),Map.entry(pile,grainPile))){
            var random=RandomSource.create(4061);int hits=0;
            for(int i=0;i<256;i++){
                var products=entry.getKey().rollResults(random);int powder=total(products,Items.GUNPOWDER);
                h.assertTrue(total(products,entry.getValue())==2&&powder<=1
                    &&products.stream().mapToInt(ItemStack::getCount).sum()==2+powder,"native zinc roll lost metal or created an unlisted payout");
                hits+=powder;
            }
            h.assertTrue(hits>0&&hits<256,"private fixed random stream must cover both byproduct outcomes");
        }
        for(var finished:List.of(grain,grainPile,nugget,item("create:zinc_ingot"),Items.GUNPOWDER))
            h.assertTrue(OreAssayMachineGameTests.createMatches(h,AllRecipeTypes.SPLASHING,finished).isEmpty(),"finished output can be rewashed for another payout: "+finished);
        h.succeed();
    }
}
