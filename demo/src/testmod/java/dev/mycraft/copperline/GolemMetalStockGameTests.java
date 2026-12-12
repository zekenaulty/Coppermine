package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.mycraft.copperline.AdvancedWorksGameTests.item;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class GolemMetalStockGameTests {
    @GameTest(template="test_room",timeoutTicks=250)
    public static void explicitWorkerIngotOrdersKeepVanillaAndCopperlineBlocks(GameTestHelper h){
        var sl=h.getLevel();
        var left=WorkshopPlanningGameTests.table(h,new BlockPos(2,2,2));
        var right=WorkshopPlanningGameTests.table(h,new BlockPos(6,2,5));
        var artisan=ArtisanGolemGameTests.artisan(h,left,Direction.NORTH);
        var mixer=AdvancedWorksGameTests.golem(h,right,true,Direction.NORTH);
        var bronze=item("mycraft:bronze_block");var ingot=item("mycraft:bronze_ingot");
        left.depositDrawer(-1,new ItemStack(Items.IRON_BLOCK),false);
        right.depositDrawer(-1,new ItemStack(bronze),false);
        for(var block:List.of(Items.IRON_BLOCK,bronze)){
            var result=block==bronze?ingot:Items.IRON_INGOT;
            var grid=CraftingInput.of(1,1,List.of(new ItemStack(block)));
            var manual=sl.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,grid,sl).orElseThrow();
            h.assertTrue(manual.value().assemble(grid,sl.registryAccess()).getCount()==9,"manual unpacking should work");
            h.assertTrue(WorkshopPlanner.producer(sl,manual.id())==null,"planner kept the reverse packing recipe");
            if(block==bronze){
                mixer.select(new ItemStack(result),manual.id());
                h.assertTrue(mixer.recipes().stream().noneMatch(r->r.id().equals(manual.id())),"mixer offered manual unpacking");
            }else{
                artisan.select(new ItemStack(result),manual.id());
                h.assertTrue(!artisan.recipes().contains(manual.id()),"artisan offered manual unpacking");
            }
        }
        h.assertTrue(!WorkshopMetalStock.unpacking(sl,new ItemStack(Items.IRON_ORE),new ItemStack(Items.IRON_INGOT))
            &&!WorkshopMetalStock.unpacking(sl,new ItemStack(Items.RAW_IRON_BLOCK),new ItemStack(Items.IRON_INGOT)),
            "ore and raw-metal blocks are distinct from finished-metal storage");
        var packing=WorkshopPlanner.producersFor(sl,bronze);
        h.assertTrue(packing.stream().anyMatch(p->p.inputs().size()==9&&p.inputs().getFirst().test(new ItemStack(ingot))),"forward metal packing disappeared");
        h.runAfterDelay(120,()->{
            h.assertTrue(left.countItem(Items.IRON_BLOCK)==1&&right.countItem(bronze)==1,"worker spent a reserved block");
            h.assertTrue(left.countItem(Items.IRON_INGOT)==0&&right.countItem(ingot)==0,"recovered metal from storage");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=650)
    public static void aSheetOrderUsesNuggetsAndPreservesTheReserveBlock(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var press=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);
        var sheet=item("create:iron_sheet");t.depositDrawer(-1,new ItemStack(Items.IRON_BLOCK),false);
        press.select(new ItemStack(sheet),null);
        h.runAfterDelay(90,()->{
            h.assertTrue(t.countItem(Items.IRON_BLOCK)==1&&t.countItem(sheet)==0,"recursive sheet plan spent a storage block");
            h.assertTrue(press.status().contains("reserve"),"missing reserved-metal explanation: "+press.status());
            t.depositDrawer(-1,new ItemStack(Items.IRON_NUGGET,9),false);
            h.succeedWhen(()->h.assertTrue(t.countItem(sheet)==1&&t.countItem(Items.IRON_BLOCK)==1&&t.countItem(Items.IRON_NUGGET)==0,
                "ordinary nugget to ingot to sheet route failed: "+press.status()));
        });
    }
}
