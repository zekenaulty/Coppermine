package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

/** Golems fit, swap and craft the tools their work needs, and craft in batches as large as the stock allows. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class GolemToolingGameTests {
    private static Item item(String id){return AdvancedWorksGameTests.item(id);}
    private static void put(ProjectTableEntity t,Item item,int count){
        if(!t.depositDrawer(-1,new ItemStack(item,count),false).isEmpty())throw new IllegalStateException("fixture stock refused");
    }
    private static void crafting(ArtisanGolemEntity g,Item target,ResourceLocation recipe){
        while(g.mode()!=ArtisanGolemEntity.Mode.CRAFTING)g.nextMode();
        g.select(new ItemStack(target),recipe);
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void anArtisanCraftsAnAxeWhenItHasLogsToStripAndNoTool(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        put(t,Items.OAK_PLANKS,3);put(t,Items.STICK,2);put(t,Items.OAK_LOG,4);
        g.select(new ItemStack(Items.STRIPPED_OAK_LOG),Copperline.id("strip/minecraft/stripped_oak_log"));
        g.configureProduction(ProductionSettings.CONTINUOUS); // This fixture exercises sustained production.
 // not Create's saw cutting
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.STRIPPED_OAK_LOG)==4,"waiting for stripped logs · "+g.status());
            h.assertTrue(g.fittedTool().is(Items.WOODEN_AXE)&&g.fittedTool().getDamageValue()==4,"the crafted axe should be fitted and worn by four logs: "+g.fittedTool());
            h.assertTrue(t.countItem(Items.OAK_PLANKS)==0&&t.countItem(Items.STICK)==0,"axe materials not spent");
        });
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void anArtisanSwapsItsAxeForASawToCutAndKeepsTheAxe(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        g.tool.setStackInSlot(0,new ItemStack(Items.IRON_AXE));
        put(t,item("create:andesite_alloy"),2);t.depositDrawer(-1,AllBlocks.MECHANICAL_SAW.asStack(),false);
        g.select(new ItemStack(item("create:shaft")),ResourceLocation.fromNamespaceAndPath("create","cutting/andesite_alloy"));
        g.configureProduction(ProductionSettings.CONTINUOUS); // This fixture exercises sustained production.

        h.succeedWhen(()->{
            h.assertTrue(t.countItem(item("create:shaft"))==12,"waiting for shafts · "+g.status()+" · mode "+g.mode()+" · "+g.selected());
            h.assertTrue(ArtisanGolemEntity.isSaw(g.fittedTool())&&g.toolChanges()==1,"the saw should be fitted once: "+g.fittedTool());
            h.assertTrue(g.buffer().countItem(Items.IRON_AXE)==1,"the axe it took off should wait in its buffer");
        });
    }

    private static final ResourceLocation ALLOY_CUTTING=ResourceLocation.parse("create:cutting/andesite_alloy");
    private static ItemStack toolWithArbor(GameTestHelper h){
        var fitting=new ItemStack(ToolmakingContent.SAW_ARBOR.get());
        var plan=ToolmakingMenu.plan(OmniToolGameTests.fresh(),fitting,null);
        h.assertTrue(plan.status()==ToolmakingMenu.TREAT&&plan.materialUse()==1,"bench did not fit one Saw Arbor");
        var tool=plan.result();
        h.assertTrue(OmniTool.room(tool)==0&&ToolmakingMenu.plan(tool,fitting,null).status()==ToolmakingMenu.AT_MAX,
                "Saw Arbor must occupy one slot and cap at one");
        return tool;
    }
    @GameTest(template="test_room",timeoutTicks=300)
    public static void artisanWaitsForARealArborAndMendsItFromSharedCoreStock(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        var arbor=toolWithArbor(h);arbor.setDamageValue(arbor.getMaxDamage()-1);
        int repaired=OmniTool.repair(arbor,1).getDamageValue();
        var plain=OmniToolGameTests.fresh();g.tool.setStackInSlot(0,plain.copy());
        var chest=GolemReachGameTests.chest(h,g.getBlockPos().above());
        var shaft=item("create:shaft");var alloy=item("create:andesite_alloy");
        put(t,alloy,2);
        g.select(new ItemStack(shaft),ALLOY_CUTTING);
        g.configureProduction(ProductionSettings.CONTINUOUS); // This fixture exercises sustained production.

        h.startSequence().thenIdle(35).thenExecute(()->{
            h.assertTrue(t.countItem(shaft)==0&&t.countItem(alloy)==2&&g.batches()==0,"plain Omni-Tool cut stock");
            chest.setItem(1,arbor.copy());
            chest.setItem(0,new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(()->h.assertTrue(t.countItem(shaft)==12,"waiting for two cuts · "+g.status()))
          .thenIdle(25).thenExecute(()->{
            var fitted=g.fittedTool();
            h.assertTrue(OmniTool.id(arbor).equals(OmniTool.id(fitted))&&fitted.getDamageValue()==repaired+2,
                    "wrong tool or wear: "+fitted.getDamageValue());
            h.assertTrue(OmniTool.experience(fitted).get(OmniTool.Function.WOODCUTTING)==2&&g.repairs()==1,
                    "expected two paid cuts and one copper repair");
            h.assertTrue(t.countItem(alloy)==0&&chest.getItem(0).isEmpty()&&chest.getItem(1).isEmpty()
                    &&ItemStack.matches(plain,g.buffer().drawerPreview(ProjectTableEntity.GRID)),"repair, alloy or original tool lost");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=400)
    public static void stationCuttingPrefersAReachableSawArborOverTheMountedSaw(GameTestHelper h){
        var station=CoordinatorGameTests.station(h);var t=station.table();
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        var arbor=toolWithArbor(h);var plain=OmniToolGameTests.fresh();
        var chest=GolemReachGameTests.chest(h,g.getBlockPos().above());
        chest.setItem(0,plain.copy());chest.setItem(1,arbor.copy());
        g.tool.setStackInSlot(0,AllBlocks.MECHANICAL_SAW.asStack());
        var shaft=item("create:shaft");put(t,item("create:andesite_alloy"),1);
        h.assertTrue(t.coordinator().add(h.getLevel(),new ItemStack(shaft),ALLOY_CUTTING,true,6,0)>0,"cutting order rejected");
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(shaft)==6,"waiting for crew · "+g.status()+" · "+t.coordinator().orders(station));
            var fitted=g.fittedTool();
            h.assertTrue(OmniTool.id(arbor).equals(OmniTool.id(fitted))&&fitted.getDamageValue()==1
                    &&OmniTool.experience(fitted).get(OmniTool.Function.WOODCUTTING)==1,"wrong wear or XP for one coordinated cut");
            h.assertTrue(ItemStack.matches(chest.getItem(0),plain)&&chest.getItem(1).isEmpty()
                    &&g.buffer().countItem(AllBlocks.MECHANICAL_SAW.get().asItem())==1,"swapped wrong tool or lost mounted saw");
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void anArtisanCraftsAWholeStackInOneBatch(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        put(t,Items.OAK_LOG,16);
        crafting(g,Items.OAK_PLANKS,ResourceLocation.withDefaultNamespace("oak_planks"));
        g.configureProduction(ProductionSettings.CONTINUOUS); // Exercise the existing sustained batch behavior.
        h.succeedWhen(()->{
            h.assertTrue(g.batches()>=1,"waiting for a batch · "+g.status());
            h.assertTrue(g.batches()==1&&g.lastBatch()==16&&t.countItem(Items.OAK_PLANKS)==64&&t.countItem(Items.OAK_LOG)==0,
                "sixteen logs should be one batch of a stack of planks: "+g.batches()+" batches, last "+g.lastBatch()+", planks "+t.countItem(Items.OAK_PLANKS));
        });
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void aSubCraftBatchMakesEnoughForEveryOrderTheStockCanFinish(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        put(t,Items.OAK_LOG,4);
        crafting(g,Items.CHEST,null);
        g.configureProduction(ProductionSettings.CONTINUOUS); // Exercise the existing sustained batch behavior.
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.CHEST)==2,"waiting for two chests · "+g.status());
            h.assertTrue(t.countItem(Items.OAK_LOG)==0&&t.countItem(Items.OAK_PLANKS)==0,"wrong material balance");
            h.assertTrue(g.subCrafts()==4&&g.lastBatch()==2,"planks should be one batch of four, chests one of two: "+g.subCrafts()+" / "+g.lastBatch());
        });
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void aGardenerFitsAHoeFromTheDrawerOrCraftsOne(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=GolemReachGameTests.gardener(h,t);
        var crop=GolemReachGameTests.cropPot(h,g.getBlockPos().east());
        GardenGameTests.sow(crop,new ItemStack(Items.WHEAT_SEEDS));
        put(t,Items.OAK_PLANKS,2);put(t,Items.STICK,2);
        h.succeedWhen(()->{
            h.assertTrue(g.tools.getStackInSlot(GardenerGolemEntity.HOE).is(Items.WOODEN_HOE),"waiting for a crafted hoe · "+g.status());
            h.assertTrue(t.countItem(Items.OAK_PLANKS)==0&&t.countItem(Items.STICK)==0,"hoe materials not spent");
            h.assertTrue(g.tools.getStackInSlot(GardenerGolemEntity.SHEARS).isEmpty(),"no tree pot, so no shears wanted");
        });
    }

    @GameTest(template="test_room",timeoutTicks=300)
    public static void aGardenerTakesSpareShearsFromTheDrawerForItsTreePot(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=GolemReachGameTests.gardener(h,t);
        h.getLevel().setBlockAndUpdate(g.getBlockPos().west(),GardenContent.TREE_POT.get().defaultBlockState());
        var tree=(GardenPotEntity)h.getLevel().getBlockEntity(g.getBlockPos().west());
        tree.setLock(new ItemStack(Items.OAK_SAPLING));
        t.depositDrawer(-1,new ItemStack(Items.SHEARS),false);
        h.succeedWhen(()->{
            h.assertTrue(g.tools.getStackInSlot(GardenerGolemEntity.SHEARS).is(Items.SHEARS),"waiting for shears · "+g.status());
            h.assertTrue(t.countItem(Items.SHEARS)==0,"shears should leave the drawer");
        });
    }
}
