package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.*;
import static dev.mycraft.copperline.AdvancedWorksGameTests.put;

/** Crop and Tree Pots, the Gardener Golem, and bone meal from crushed deepslate. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class GardenGameTests {
    static GardenPotEntity pot(GameTestHelper h,BlockPos rel,boolean tree){
        var at=h.absolutePos(rel);h.getLevel().setBlockAndUpdate(at,(tree?GardenContent.TREE_POT:GardenContent.CROP_POT).get().defaultBlockState());
        return (GardenPotEntity)h.getLevel().getBlockEntity(at);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void crushingDeepslateSometimesGivesBoneMeal(GameTestHelper h){
        var l=h.getLevel();
        var recipe=l.getRecipeManager().getAllRecipesFor(AllRecipeTypes.CRUSHING.getType()).stream()
            .filter(r->r.value() instanceof ProcessingRecipe<?,?> p&&p.getIngredients().getFirst().test(new ItemStack(Items.COBBLED_DEEPSLATE))).findFirst().orElseThrow();
        int meal=0;
        for(int i=0;i<1000;i++)for(var s:((ProcessingRecipe<?,?>)recipe.value()).rollResults(l.random))if(s.is(Items.BONE_MEAL))meal+=s.getCount();
        h.assertTrue(meal>180&&meal<320,"expected about 25% bone meal from 1,000 cobbled deepslate, got "+meal);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aCropPotGrowsHarvestsAndKeepsItsSeed(GameTestHelper h){
        var p=pot(h,new BlockPos(3,2,3),false);
        h.assertTrue(!p.accepts(new ItemStack(Items.OAK_SAPLING))&&p.accepts(new ItemStack(Items.WHEAT_SEEDS)),"crop pot accepts the wrong plants");
        h.assertTrue(p.plant(new ItemStack(Items.WHEAT_SEEDS))&&!p.ready(),"could not plant wheat");
        for(int i=0;i<4;i++)p.boneMeal();
        h.assertTrue(p.ready(),"four bone meal should ripen a crop");
        var drops=p.rollHarvest(h.getLevel());
        h.assertTrue(drops.stream().anyMatch(s->s.is(Items.WHEAT)),"no wheat in "+drops);
        p.harvested();
        h.assertTrue(p.planted()&&!p.ready()&&p.plant().is(Items.WHEAT_SEEDS),"pot should keep its seed for the next crop");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aTreePotYieldsLogsAndLeafDrops(GameTestHelper h){
        var p=pot(h,new BlockPos(3,2,3),true);
        h.assertTrue(!p.accepts(new ItemStack(Items.WHEAT_SEEDS))&&p.plant(new ItemStack(Items.BIRCH_SAPLING)),"tree pot refused a sapling");
        for(int i=0;i<6;i++)p.boneMeal();
        var drops=p.rollHarvest(h.getLevel());
        int logs=drops.stream().filter(s->s.is(Items.BIRCH_LOG)).mapToInt(ItemStack::getCount).sum();
        h.assertTrue(logs>=4&&logs<=6,"birch logs: "+logs+" in "+drops);
        h.assertTrue(drops.stream().noneMatch(s->s.is(Items.BIRCH_LEAVES)),"leaves dropped themselves without shears");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=800)
    public static void aGardenerTendsItsPotsAndCompostsOnlySurplus(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var l=h.getLevel();
        var at=t.getBlockPos().south();
        l.setBlockAndUpdate(at,GardenContent.GARDENER.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
        RollCrusherGameTests.motor(l,at.south(),Direction.NORTH,256);
        var g=(GardenerGolemEntity)l.getBlockEntity(at);
        var crop=pot(h,new BlockPos(2,2,4),false);var tree=pot(h,new BlockPos(4,2,4),true);
        put(t,"minecraft:wheat_seeds",2);put(t,"minecraft:oak_sapling",1);put(t,"minecraft:bone_meal",20);
        put(t,"minecraft:gravel",2);put(t,"minecraft:kelp",64);put(t,"minecraft:kelp",8);
        h.succeedWhen(()->{
            h.assertTrue(g.pots().size()==2,"gardener sees "+g.pots().size()+" pots");
            h.assertTrue(t.countItem(Items.OAK_LOG)>=4&&t.countItem(Items.WHEAT)>=1,"waiting for a harvest of each · "+g.status()+" · crop "+crop.plant()+" "+crop.growth()+" tree "+tree.plant()+" "+tree.growth()+" · seeds "+t.countItem(Items.WHEAT_SEEDS)+" sapling "+t.countItem(Items.OAK_SAPLING)+" meal "+t.countItem(Items.BONE_MEAL)+" plantings "+g.plantings()+" harvests "+g.harvests()+" logs "+t.countItem(Items.OAK_LOG)+" wheat "+t.countItem(Items.WHEAT));
            h.assertTrue(t.countItem(Items.DIRT)==1&&t.countItem(Items.KELP)==GardenerGolemEntity.RESERVE&&t.countItem(Items.GRAVEL)==1,
                "compost should take exactly the 8 surplus kelp and one gravel: dirt "+t.countItem(Items.DIRT)+", kelp "+t.countItem(Items.KELP));
            // The planted sapling stays; any saplings in the drawer are leaf drops from the tree harvests.
            h.assertTrue(crop.planted()&&tree.planted()&&tree.plant().is(Items.OAK_SAPLING),"pots should stay planted");
            h.assertTrue(g.boosts()>=10,"bone meal not used: "+g.boosts());
        });
    }
}
