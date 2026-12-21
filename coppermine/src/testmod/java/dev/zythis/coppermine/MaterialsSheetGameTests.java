package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every sheet sold after discovery has a real, one-ingot pressing route before the shop can stock it. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MaterialsSheetGameTests {
    private record Form(String metal,String ingot,String sheet,String recipe){}
    private static final List<Form> FORMS=List.of(
        new Form("copper","minecraft:copper_ingot","create:copper_sheet","create:pressing/copper_ingot"),
        new Form("iron","minecraft:iron_ingot","create:iron_sheet","create:pressing/iron_ingot"),
        new Form("gold","minecraft:gold_ingot","create:golden_sheet","create:pressing/gold_ingot"),
        new Form("brass","create:brass_ingot","create:brass_sheet","create:pressing/brass_ingot"),
        new Form("bronze","coppermine:bronze_ingot","coppermine:bronze_sheet","coppermine:pressing/bronze_sheet"),
        new Form("tin","coppermine:tin_ingot","coppermine:tin_sheet","coppermine:pressing/tin_sheet"),
        new Form("zinc","create:zinc_ingot","coppermine:zinc_sheet","coppermine:pressing/zinc_sheet"),
        new Form("rose_gold","coppermine:rose_gold_ingot","coppermine:rose_gold_sheet","coppermine:pressing/rose_gold_sheet"),
        new Form("steel","coppermine:steel_ingot","coppermine:steel_sheet","coppermine:pressing/steel_sheet"),
        new Form("netherite","minecraft:netherite_ingot","coppermine:netherite_sheet","coppermine:pressing/netherite_sheet"));
    private static Item item(String id){return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));}

    @GameTest(template="test_room",timeoutTicks=20)
    public static void allTenMetalSheetsHaveExactNativePressingRoutes(GameTestHelper h){
        var level=h.getLevel();var manager=level.getRecipeManager();
        var plates=TagKey.create(Registries.ITEM,ResourceLocation.parse("c:plates"));
        for(var form:FORMS){
            var ingot=item(form.ingot());var sheet=item(form.sheet());
            h.assertTrue(ingot!=Items.AIR&&sheet!=Items.AIR,"unregistered metal form: "+form.metal());
            var found=manager.byKey(ResourceLocation.parse(form.recipe()));
            h.assertTrue(found.isPresent()&&found.get().value() instanceof PressingRecipe,"missing native pressing recipe: "+form.recipe());
            var recipe=(PressingRecipe)found.orElseThrow().value();
            h.assertTrue(recipe.getIngredients().size()==1&&recipe.matches(new SingleRecipeInput(new ItemStack(ingot)),level),
                "one matching ingot cannot produce "+form.sheet());
            h.assertTrue(!recipe.matches(new SingleRecipeInput(new ItemStack(Items.COBBLESTONE)),level),"rock matched "+form.recipe());
            var outputs=recipe.getRollableResults();
            h.assertTrue(outputs.size()==1&&outputs.getFirst().getChance()==1f
                &&outputs.getFirst().getStack().is(sheet)&&outputs.getFirst().getStack().getCount()==1,
                "pressing must return exactly one guaranteed sheet: "+form.recipe());
            h.assertTrue(recipe.getFluidIngredients().isEmpty()&&recipe.getFluidResults().isEmpty(),"sheet route acquired a fluid payment: "+form.recipe());
            var sample=new ItemStack(sheet);
            h.assertTrue(sample.is(plates)&&sample.is(TagKey.create(Registries.ITEM,ResourceLocation.parse("c:plates/"+form.metal()))),
                "sheet missing its common plate tags: "+form.sheet());
        }
        h.assertTrue(new ItemStack(MetallurgyContent.NETHERITE_SHEET.get()).has(DataComponents.FIRE_RESISTANT),
            "pressing lost netherite's fire resistance");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void aRealCreatePressMakesAllFiveNewSheets(GameTestHelper h){
        var level=h.getLevel();var depotPos=h.absolutePos(new BlockPos(4,2,3));var pressPos=depotPos.above(2);
        level.setBlockAndUpdate(depotPos,AllBlocks.DEPOT.getDefaultState());
        level.setBlockAndUpdate(pressPos,AllBlocks.MECHANICAL_PRESS.getDefaultState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
        // Only the power source is supplied by the fixture; the real Create press consumes each ordinary ingot.
        OreAssayMachineGameTests.motor(level,pressPos.west(),Direction.EAST);
        var depot=(DepotBlockEntity)level.getBlockEntity(depotPos);
        var press=(KineticBlockEntity)level.getBlockEntity(pressPos);
        var sequence=h.startSequence().thenWaitUntil(()->h.assertTrue(press.getSpeed()!=0,"waiting for the native press drive"));
        for(var form:FORMS.subList(5,FORMS.size())){
            sequence.thenExecute(()->depot.setHeldItem(new ItemStack(item(form.ingot()))))
                .thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(item(form.sheet()))&&depot.getHeldItem().getCount()==1,
                    "waiting for the native press to make one "+form.sheet()+"; depot="+depot.getHeldItem()))
                .thenExecute(()->depot.setHeldItem(ItemStack.EMPTY));
        }
        sequence.thenSucceed();
    }
}
