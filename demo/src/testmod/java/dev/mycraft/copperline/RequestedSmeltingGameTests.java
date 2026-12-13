package dev.mycraft.copperline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class RequestedSmeltingGameTests {
    private static Item item(String id){return AdvancedWorksGameTests.item(id);}
    private static AdvancedRefineryEntity refinery(GameTestHelper h){var e=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);e.cobbleEnabled=e.deepslateEnabled=false;return e;}
    private static void put(ProjectTableEntity t,Item item,int count){hRequire(t.depositDrawer(-1,new ItemStack(item,count),false).isEmpty());}
    private static void hRequire(boolean b){if(!b)throw new IllegalStateException("fixture stock refused");}
    @GameTest(template="test_room",timeoutTicks=1100)
    public static void threeLiveGolemsMakeDiamondWithoutManuallyFiringPelletsOrCookingClay(GameTestHelper h){
        var e=refinery(h);var t=e.table();
        var state=AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING);h.getLevel().setBlockAndUpdate(e.getBlockPos().below(),state);
        BlazeBurnerBlock.tryInsert(state,h.getLevel(),e.getBlockPos().below(),new ItemStack(Items.LAVA_BUCKET),false,false,false);
        var carbon=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);
        var diamond=AdvancedWorksGameTests.golem(h,t,false,Direction.WEST);
        var brass=AdvancedWorksGameTests.golem(h,t,true,Direction.SOUTH);
        carbon.select(new ItemStack(item("mycraft:carbon_pellet")),null);diamond.select(new ItemStack(Items.DIAMOND),null);brass.select(new ItemStack(item("create:brass_ingot")),null);
        put(t,item("mycraft:coal_dust"),64);put(t,Items.FLINT,8);put(t,Items.QUARTZ,1);put(t,Items.COPPER_INGOT,1);put(t,item("create:zinc_ingot"),1);put(t,Items.CLAY_BALL,32);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.DIAMOND)==1&&t.countItem(item("create:brass_ingot"))==2,"waiting for real three-golem line · "+diamond.status());
            h.assertTrue(t.countItem(Items.CLAY_BALL)==32&&t.countItem(Items.BRICK)==0,"unrequested clay cooked");
            h.assertTrue(t.countItem(item("mycraft:carbon_pellet"))==0&&t.countItem(item("mycraft:fired_carbon_pellet"))==0,"overproduced heated intermediates");
            h.assertTrue(t.countItem(item("mycraft:coal_dust"))==0&&t.countItem(Items.FLINT)==0&&t.countItem(Items.QUARTZ)==0,"incorrect diamond payment");
        });
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void brassDemandKeepsWashingDoublingInsteadOfCookingDryFines(GameTestHelper h){
        var e=refinery(h);var t=e.table();var g=AdvancedWorksGameTests.golem(h,t,true,Direction.NORTH);g.select(new ItemStack(item("create:brass_ingot")),null);
        g.configureProduction(ProductionSettings.CONTINUOUS); // This fixture exercises sustained production.

        var state=AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING);h.getLevel().setBlockAndUpdate(e.getBlockPos().below(),state);BlazeBurnerBlock.tryInsert(state,h.getLevel(),e.getBlockPos().below(),new ItemStack(Items.LAVA_BUCKET),false,false,false);
        put(t,item("mycraft:copper_fines_pile"),1);put(t,item("mycraft:zinc_fines_pile"),1);
        h.succeedWhen(()->h.assertTrue(t.countItem(item("create:brass_ingot"))==4,"ingredient preparation bypassed washing or lost doubling"));
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void brickDemandReservesRawClayInTheSameRecipeAndCooksOnlyTheShortfall(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,Items.CLAY_BALL,1);
        var g=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);g.select(new ItemStack(Items.FLOWER_POT),Copperline.id("test/brick_and_raw_clay"));
        h.runAfterDelay(180,()->{
            h.assertTrue(t.countItem(Items.CLAY_BALL)==1&&t.countItem(Items.BRICK)==0,"cooker stole the raw clay required alongside the brick");
            put(t,Items.CLAY_BALL,1);
            h.succeedWhen(()->{h.assertTrue(t.countItem(Items.FLOWER_POT)==1,"requested brick did not feed actual compacting recipe");h.assertTrue(t.countItem(Items.CLAY_BALL)==0&&t.countItem(Items.BRICK)==0,"wrong cooking shortfall or partial recipe payment");});
        });
    }
    @GameTest(template="test_room",timeoutTicks=520)
    public static void cancelledAndUnpoweredOrdersNeverBecomeBlanketSmelting(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,item("mycraft:carbon_pellet"),16);put(t,Items.CLAY_BALL,32);
        var g=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);g.select(new ItemStack(Items.DIAMOND),null);
        h.getLevel().removeBlock(e.getBlockPos().below(),false);
        // No Kindled heat: this golem cannot execute its recipe or request preparation yet.
        h.runAfterDelay(180,()->{
            h.assertTrue(t.countItem(item("mycraft:carbon_pellet"))==16&&t.countItem(Items.CLAY_BALL)==32,"idle recipe triggered blanket cooking");
            g.select(ItemStack.EMPTY,null);put(t,Items.QUARTZ,1);
            var hot=AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING);h.getLevel().setBlockAndUpdate(e.getBlockPos().below(),hot);BlazeBurnerBlock.tryInsert(hot,h.getLevel(),e.getBlockPos().below(),new ItemStack(Items.LAVA_BUCKET),false,false,false);
        });
        h.runAfterDelay(400,()->{h.assertTrue(t.countItem(item("mycraft:carbon_pellet"))==16&&t.countItem(item("mycraft:fired_carbon_pellet"))==0&&t.countItem(Items.BRICK)==0,"cancelled demand lingered");h.succeed();});
    }
    @GameTest(template="test_room",timeoutTicks=1200)
    public static void anOrderFiresWholeStacksForEveryCraftTheStockAllowsInOneBatch(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,Items.RAW_IRON,64);
        var g=AdvancedWorksGameTests.golem(h,t,true,Direction.NORTH);
        g.select(new ItemStack(Items.IRON_BLOCK),net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_block"));
        g.configureProduction(ProductionSettings.CONTINUOUS); // This fixture exercises sustained production.

        // One batch (well under 200 ticks at this speed) fires 63, seven blocks worth; the odd one waits for a later batch.
        h.runAfterDelay(200,()->h.assertTrue(t.countItem(Items.RAW_IRON)<=1,"kiln did not fire the order's whole stock at once · raw "+t.countItem(Items.RAW_IRON)));
        h.succeedWhen(()->{
            h.assertTrue(h.getTick()>200,"wait for the batch check");
            h.assertTrue(t.countItem(Items.IRON_BLOCK)==7&&t.countItem(Items.RAW_IRON)+t.countItem(Items.IRON_INGOT)==1,"waiting for seven blocks · "+g.status());
        });
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void stockOrderFiresOnlyWhatOneDiamondNeeds(GameTestHelper h){
        var e=refinery(h);var table=e.table();var raw=item("mycraft:carbon_pellet");
        var burner=e.getBlockPos().below();
        var heat=AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING);
        h.getLevel().setBlockAndUpdate(burner,heat);
        BlazeBurnerBlock.tryInsert(heat,h.getLevel(),burner,new ItemStack(Items.LAVA_BUCKET),false,false,false);
        var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        press.select(new ItemStack(Items.DIAMOND),null);
        press.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,1));
        put(table,raw,64);put(table,Items.QUARTZ,8);
        h.startSequence().thenWaitUntil(()->h.assertTrue(table.countItem(Items.DIAMOND)==1,"waiting for target diamond: "+press.status()))
            .thenIdle(40).thenExecute(()->h.assertTrue(table.countItem(raw)==56&&table.countItem(Items.QUARTZ)==7
                &&table.countItem(item("mycraft:fired_carbon_pellet"))==0,
                "the helper kiln charged for a future order: "+table.countItem(raw)+" raw pellets remain")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1600)
    public static void differentSmeltsForOneOrderShareTheBatchAndStopAtWhatTheOrderCanUse(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,Items.SAND,16);put(t,Items.RAW_IRON,40);
        var g=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);g.select(new ItemStack(Items.LANTERN),Copperline.id("test/glass_and_iron"));
        g.configureProduction(ProductionSettings.CONTINUOUS); // This fixture exercises sustained production.

        // Sand and iron go in together; iron stops at the sixteen the sand can pair with.
        h.runAfterDelay(200,()->h.assertTrue(t.countItem(Items.SAND)==0&&t.countItem(Items.RAW_IRON)==24,"mixed order was not fired as one sized batch · sand "+t.countItem(Items.SAND)+" raw iron "+t.countItem(Items.RAW_IRON)));
        h.succeedWhen(()->{
            h.assertTrue(h.getTick()>200,"wait for the batch check");
            h.assertTrue(t.countItem(Items.LANTERN)==16&&t.countItem(Items.GLASS)==0&&t.countItem(Items.IRON_INGOT)<=1,"waiting for sixteen lanterns · "+g.status());
        });
    }
    @GameTest(template="test_room",timeoutTicks=60)
    public static void ingredientMatchingHandlesRepeatedAndOverlappingRequirementsWithoutMutatingStock(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,Items.IRON_INGOT,1);put(t,Items.COPPER_INGOT,1);
        var broad=Ingredient.of(Items.COPPER_INGOT,Items.IRON_INGOT);var strict=Ingredient.of(Items.IRON_INGOT);
        h.assertTrue(t.matchingSupplyCount(List.of(broad,strict),ItemStack.EMPTY,List.of())==2,"overlapping matcher lost a valid assignment");
        put(t,Items.CLAY_BALL,1);var needs=List.of(Ingredient.of(Items.BRICK),Ingredient.of(Items.CLAY_BALL));
        h.assertTrue(t.matchingSupplyCount(needs,ItemStack.EMPTY,List.of())==1&&t.matchingSupplyCount(needs,new ItemStack(Items.CLAY_BALL),List.of(new ItemStack(Items.BRICK)))==1,"raw/cooked balance should not improve by consuming the reserved raw ingredient");
        h.assertTrue(t.countItem(Items.IRON_INGOT)==1&&t.countItem(Items.CLAY_BALL)==1,"matching mutated real stock");h.succeed();
    }
}
