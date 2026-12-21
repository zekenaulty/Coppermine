package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class GravelCoalGameTests {
    private static Item dust(){return OreAssayMachineGameTests.id("coppermine:coal_dust");}
    private static CraftingInput grid(Item item,int empty,int secondEmpty){
        var cells=new ArrayList<ItemStack>();
        for(int i=0;i<9;i++)cells.add(i==empty||i==secondEmpty?ItemStack.EMPTY:new ItemStack(item));
        return CraftingInput.of(3,3,cells);
    }
    private static int total(List<ItemStack> stacks,Item item){
        return stacks.stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void coalTakesEightSeparateDustAndBothGravelRollOutcomesAreReachable(GameTestHelper h){
        var level=h.getLevel();var manager=level.getRecipeManager();var dust=dust();
        for(int empty=0;empty<9;empty++){
            var input=grid(dust,empty,-1);var matches=manager.getRecipesFor(RecipeType.CRAFTING,input,level);
            h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(ResourceLocation.parse("coppermine:coal_from_dust"))
                    &&matches.getFirst().value() instanceof ShapelessRecipe,"wrong eight-dust recipe with empty cell "+empty);
            var recipe=matches.getFirst().value();var out=recipe.assemble(input,level.registryAccess());
            h.assertTrue(ItemStack.matches(out,new ItemStack(Items.COAL))&&recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty),
                    "eight dust must make one ordinary coal and no remainders");
        }
        for(var wrong:List.of(grid(dust,0,1),CraftingInput.of(1,1,List.of(new ItemStack(dust,8)))))
            h.assertTrue(manager.getRecipesFor(RecipeType.CRAFTING,wrong,level).isEmpty(),"short or one-cell dust grid matched a recipe");
        // A full grid stores all nine dust. Only the eight-cell recipe may make ordinary coal.
        var full=grid(dust,-1,-1);
        var packed=manager.getRecipesFor(RecipeType.CRAFTING,full,level);
        h.assertTrue(packed.size()==1&&packed.getFirst().id().equals(Copperline.id("compression/pack/compressed_coal_dust_1_manual_only"))
                &&ItemStack.matches(packed.getFirst().value().assemble(full,level.registryAccess()),
                    ResourceCompression.compress(new ItemStack(dust))),"nine dust must only make a storage block");
        h.assertTrue(!new ItemStack(dust).is(ItemTags.COALS),"dust satisfies vanilla's coals tag");
        var torch=CraftingInput.of(1,2,List.of(new ItemStack(dust),new ItemStack(Items.STICK)));
        h.assertTrue(manager.getRecipesFor(RecipeType.CRAFTING,torch,level).isEmpty(),"one dust and a stick bypassed coal assembly");
        // Replay Create's exact rolling code with a private random stream. The live world's random state is untouched.
        var matches=OreAssayMachineGameTests.createMatches(h,AllRecipeTypes.MILLING,Items.GRAVEL);
        h.assertTrue(matches.size()==1,"ambiguous gravel milling recipe");
        var mill=(ProcessingRecipe<?,?>)matches.getFirst().value();
        var random=RandomSource.create(1471L);var expected=RandomSource.create(1471L);int hits=0;
        for(int i=0;i<64;i++){
            var result=mill.rollResults(random);int n=total(result,dust);
            h.assertTrue(n==(expected.nextFloat()<=.1875f?1:0)&&total(result,OreAssayMachineGameTests.fines("iron"))==1
                    &&total(result,Items.FLINT)==1&&result.stream().mapToInt(ItemStack::getCount).sum()==2+n,
                    "gravel roll lost its guarantees or changed the single 18.75% roll at sample "+i);
            hits+=n;
        }
        h.assertTrue(hits>0&&hits<64,"fixed test stream must exercise both branches");
        LogUtils.getLogger().info("GRAVEL_COAL_RECIPE dustPerCoal=8 possibleEmptyCells=9 fixedRolls=64 observedFixedDust={}",hits);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1600)
    public static void poweredMillstonesProcess128GravelAndReportTheActualDust(GameTestHelper h){
        var level=h.getLevel();var invs=new ArrayList<IItemHandler>();
        for(int x:List.of(2,5))for(int z:List.of(2,5)){
            var at=h.absolutePos(new BlockPos(x,3,z));level.setBlockAndUpdate(at,AllBlocks.MILLSTONE.getDefaultState());
            OreAssayMachineGameTests.motor(level,at.below(),Direction.UP);
            var inv=level.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.UP);
            h.assertTrue(inv!=null,"Millstone has no item port");
            OreAssayMachineGameTests.insert(h,inv,new ItemStack(Items.GRAVEL,32),32);invs.add(inv);
        }
        h.startSequence().thenWaitUntil(()->{
            for(var inv:invs)h.assertTrue(OreAssayMachineGameTests.count(inv,Items.GRAVEL)==0,"waiting for 32 gravel in each Millstone");
        }).thenExecute(()->{
            int observed=0;var iron=OreAssayMachineGameTests.fines("iron");var dust=dust();
            for(var inv:invs){
                int n=OreAssayMachineGameTests.count(inv,dust),all=0;
                for(int s=0;s<inv.getSlots();s++)all+=inv.getStackInSlot(s).getCount();
                h.assertTrue(OreAssayMachineGameTests.count(inv,iron)==32&&OreAssayMachineGameTests.count(inv,Items.FLINT)==32
                        &&n<=32&&all==64+n,"Millstone changed its guaranteed products, or emitted an unexpected item");
                observed+=n;
            }
            // The count is an observation, never a pass threshold for an independent chance.
            LogUtils.getLogger().info("GRAVEL_COAL_MILL gravel=128 mills=4 ironFines=128 flint=128 observedDust={}",observed);
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=480)
    public static void oneDustCooksExactlyOneOfTwoInputsInTheFurnaceAndKiln(GameTestHelper h){
        var level=h.getLevel();var dust=dust();var fuel=new ItemStack(dust);
        h.assertTrue(fuel.getBurnTime(RecipeType.SMELTING)==200,"one coal dust did not supply 200 furnace fuel ticks");
        h.assertTrue(new ItemStack(Items.COAL).getBurnTime(RecipeType.SMELTING)==1600,
                "crafting eight dust to one coal changed the available furnace fuel");
        var at=h.absolutePos(new BlockPos(2,3,3));level.setBlockAndUpdate(at,Blocks.FURNACE.defaultBlockState());
        var oven=(FurnaceBlockEntity)level.getBlockEntity(at);
        oven.setItem(0,new ItemStack(Items.COBBLESTONE,2));oven.setItem(1,fuel.copy());
        var kiln=IntegratedKilnGameTests.kiln(h,new BlockPos(5,3,3));
        kiln.setItem(IntegratedKilnGameTests.at(IntegratedKilnEntity.INTAKE,0),new ItemStack(Items.COBBLESTONE,2));
        kiln.setItem(IntegratedKilnGameTests.at(IntegratedKilnEntity.FUEL,0),fuel.copy());
        h.runAtTickTime(40,()->{
            h.assertTrue(level.getBlockState(at).getValue(BlockStateProperties.LIT)&&oven.getItem(2).isEmpty(),"regular furnace did not ignite on dust");
            h.assertTrue(kiln.furnaceData(0)>0&&kiln.furnaceData(1)==200&&kiln.countItem(Items.STONE)==0,"integrated kiln did not start a 200-tick fuel charge");
        });
        h.runAtTickTime(440,()->{
            h.assertTrue(!level.getBlockState(at).getValue(BlockStateProperties.LIT)&&oven.countItem(dust)==0
                    &&oven.countItem(Items.COBBLESTONE)==1&&oven.countItem(Items.STONE)==1,"furnace did not stop after exactly one stone");
            h.assertTrue(kiln.furnaceData(0)==0&&kiln.countItem(dust)==0&&kiln.countItem(Items.COBBLESTONE)==1
                    &&kiln.countItem(Items.STONE)==1,"kiln did not stop after exactly one stone");
            LogUtils.getLogger().info("GRAVEL_COAL_FUEL ticks=200 dustPerAppliance=1 cobblePerAppliance=2 furnaceStone=1 kilnStone=1 unspentCobblePerAppliance=1");
            h.succeed();
        });
    }
}
