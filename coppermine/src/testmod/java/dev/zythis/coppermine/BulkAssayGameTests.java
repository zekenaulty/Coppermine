package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllRecipeTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class BulkAssayGameTests {
    private static final List<String> METALS = List.of("iron","copper","zinc","gold");
    private static Item id(String key) { return OreAssayMachineGameTests.id(key); }
    private static Item ingot(String metal) { return id((metal.equals("zinc")?"create:":"minecraft:")+metal+"_ingot"); }
    private static String path(String metal,boolean washed) { return washed?"washed_"+metal+"_grain":metal+"_fines"; }
    private static CraftingInput single(ItemStack stack) { return CraftingInput.of(1,1,List.of(stack)); }
    private static CraftingInput grid(Item ordinary,ItemStack last) {
        var stacks=new ArrayList<ItemStack>();
        for(int i=0;i<8;i++)stacks.add(new ItemStack(ordinary));
        stacks.add(last);
        return CraftingInput.of(3,3,stacks);
    }
    private static boolean stack(ItemStack stack,Item item,int n) { return stack.is(item)&&stack.getCount()==n; }
    private static ItemStack craft(GameTestHelper h,CraftingInput input,String recipe,Item result,int count) {
        var level=h.getLevel();
        var matches=level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,input,level);
        h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(ResourceLocation.parse("coppermine:"+recipe)),
                "expected only "+recipe+"; matched "+matches.stream().map(RecipeHolder::id).toList());
        var selected=matches.getFirst().value();var out=selected.assemble(input,level.registryAccess());
        h.assertTrue(stack(out,result,count)&&selected.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty),
                "wrong output or extra crafting remainder for "+recipe+": "+out);
        return out;
    }
    private static void rejects(GameTestHelper h,CraftingInput input,String context) {
        var matches=h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING,input,h.getLevel());
        h.assertTrue(matches.isEmpty(),"unexpected recipe for "+context+": "+matches.stream().map(RecipeHolder::id).toList());
    }
    private static <R extends AbstractCookingRecipe> void cook(GameTestHelper h,RecipeType<R> type,
            Item ingredient,String recipe,Item result,int time,float xp) {
        var level=h.getLevel();var input=new SingleRecipeInput(new ItemStack(ingredient));
        var matches=level.getRecipeManager().getRecipesFor(type,input,level);
        h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(ResourceLocation.parse("coppermine:"+recipe)),
                "expected only "+recipe+"; matched "+matches.stream().map(RecipeHolder::id).toList());
        var selected=matches.getFirst().value();
        h.assertTrue(stack(selected.assemble(input,level.registryAccess()),result,1)
                        &&selected.getCookingTime()==time&&Math.abs(selected.getExperience()-xp)<.00001f,
                "wrong result, time or XP on "+recipe);
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void ninePiecesKeepTheirMetalStageAndTotalExperience(GameTestHelper h) {
        for(String metal:METALS) {
            var bar=ingot(metal);var nugget=OreAssayMachineGameTests.nugget(metal);
            var splitBar=single(new ItemStack(bar));
            var level=h.getLevel();
            h.assertTrue(level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,splitBar,level).stream()
                    .anyMatch(r->stack(r.value().assemble(splitBar,level.registryAccess()),nugget,9)),
                    "the "+metal+" ingot does not split into nine matching nuggets");
            for(boolean washed:List.of(false,true)) {
                String piece=path(metal,washed),bundle=piece+"_pile";
                var loose=id("coppermine:"+piece);var pile=id("coppermine:"+bundle);
                var packed=craft(h,grid(loose,new ItemStack(loose)),"packing/"+bundle,pile,1);
                craft(h,single(packed),"unpacking/"+bundle,loose,9);
                rejects(h,single(new ItemStack(loose,9)),"nine loose pieces in one cell");
                rejects(h,grid(loose,ItemStack.EMPTY),"eight matching pieces");
                rejects(h,grid(loose,new ItemStack(id("coppermine:"+path(metal,!washed)))),"mixed processing stages");
                for(String other:METALS)if(!other.equals(metal))
                    rejects(h,grid(loose,new ItemStack(id("coppermine:"+path(other,washed)))),"mixed "+metal+" and "+other);
                cook(h,RecipeType.SMELTING,loose,"smelting/"+piece,nugget,200,.05f);
                cook(h,RecipeType.SMELTING,pile,"smelting/"+bundle,bar,200,9*.05f);
                cook(h,RecipeType.BLASTING,pile,"blasting/"+bundle,bar,100,9*.05f);
            }
            var dry=id("coppermine:"+path(metal,false)+"_pile");var wet=id("coppermine:"+path(metal,true)+"_pile");
            if(metal.equals("zinc"))
                OreAssayMachineGameTests.route(h,AllRecipeTypes.SPLASHING,dry,"coppermine:splashing/"+path(metal,false)+"_pile",
                        -1,new OreAssayMachineGameTests.Out(wet,2,1),new OreAssayMachineGameTests.Out(Items.GUNPOWDER,1,.5f));
            else OreAssayMachineGameTests.route(h,AllRecipeTypes.SPLASHING,dry,"coppermine:splashing/"+path(metal,false)+"_pile",
                    -1,new OreAssayMachineGameTests.Out(wet,2,1));
            h.assertTrue(OreAssayMachineGameTests.createMatches(h,AllRecipeTypes.SPLASHING,wet).isEmpty(),
                    "washed "+metal+" pile can be washed again");
        }
        LogUtils.getLogger().info("BULK_ASSAY_MATRIX metals=4 stages=2 packed=9 unpacked=9 washYield=2 furnaceTicks=200 blastTicks=100 xpPerPile=0.45");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1840)
    public static void pinnedTableFeedsAFurnaceAndOneCoalSmeltsEightPiles(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var level=h.getLevel();var table=bench.table;
        var loose=OreAssayMachineGameTests.fines("iron");var dry=id("coppermine:iron_fines_pile");
        var wet=id("coppermine:washed_zinc_grain_pile");var copper=id("coppermine:washed_copper_grain_pile");
        var menu=bench.open(bench.p);for(int s=0;s<9;s++)bench.item(s,loose,1);
        bench.pin(menu);bench.item(9,loose,64);bench.item(10,loose,8);
        h.assertTrue(table.setSideMode(MachineItemSides.Face.BOTTOM,ProjectTableEntity.PortMode.CRAFTED_OUTPUT),
                "could not set the active Project Table output face");
        var fire=bench.at.below(2);level.setBlockAndUpdate(fire,Blocks.FURNACE.defaultBlockState());
        var furnace=(FurnaceBlockEntity)level.getBlockEntity(fire);furnace.setItem(1,new ItemStack(Items.COAL));
        level.setBlockAndUpdate(bench.at.below(),Blocks.HOPPER.defaultBlockState());
        var hopper=(HopperBlockEntity)level.getBlockEntity(bench.at.below());
        var kiln=IntegratedKilnGameTests.kiln(h,new BlockPos(5,3,3));
        kiln.setItem(IntegratedKilnGameTests.at(IntegratedKilnEntity.INTAKE,0),new ItemStack(wet,9));
        kiln.setItem(IntegratedKilnGameTests.at(IntegratedKilnEntity.FUEL,0),new ItemStack(Items.COAL));
        var blastAt=h.absolutePos(new BlockPos(5,3,5));level.setBlockAndUpdate(blastAt,Blocks.BLAST_FURNACE.defaultBlockState());
        var blast=(BlastFurnaceBlockEntity)level.getBlockEntity(blastAt);
        blast.setItem(0,new ItemStack(copper,9));blast.setItem(1,new ItemStack(Items.COAL));

        h.runAtTickTime(250,()->{
            h.assertTrue(stack(furnace.getItem(2),Items.IRON_INGOT,1),"hopper-fed furnace did not finish its first iron bar: "+furnace.getItem(2));
            h.assertTrue(kiln.countItem(ingot("zinc"))==1,"kiln did not finish the first zinc bar");
            h.assertTrue(stack(blast.getItem(2),Items.COPPER_INGOT,2),"blast furnace did not finish its second copper bar");
        });
        h.runAtTickTime(1740,()->{
            h.assertTrue(table.isPinned()&&table.countItem(loose)==0&&table.bufferedCraft().isEmpty()
                    &&hopper.isEmpty(),"the pinned table and hopper did not account for all 81 loose iron fines");
            h.assertTrue(stack(furnace.getItem(2),Items.IRON_INGOT,8)&&stack(furnace.getItem(0),dry,1)&&furnace.getItem(1).isEmpty(),
                    "one coal in the hopper-fed furnace must leave eight bars and one unpaid pile: "+furnace.getItem(2)+"/"+furnace.getItem(0));
            h.assertTrue(kiln.countItem(ingot("zinc"))==8&&kiln.countItem(wet)==1&&kiln.countItem(Items.COAL)==0&&kiln.furnaceData(0)==0,
                    "one coal in the kiln must leave eight zinc bars and one unpaid pile: bars="+kiln.countItem(ingot("zinc"))+" piles="+kiln.countItem(wet));
            h.assertTrue(stack(blast.getItem(2),Items.COPPER_INGOT,8)&&stack(blast.getItem(0),copper,1)&&blast.getItem(1).isEmpty(),
                    "one coal in the blast furnace must leave eight bars and one unpaid pile");
            LogUtils.getLogger().info("BULK_ASSAY_COAL tableInput=81 pinnedIronPiles=9 furnaceIron=8 kilnZinc=8 blastCopper=8 unheatedPilesPerMachine=1 coalPerMachine=1");
            h.succeed();
        });
    }
}
