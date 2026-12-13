package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.*;
import static dev.mycraft.copperline.AdvancedWorksGameTests.put;

/** What golems reach besides their workstation: tagged storage and fluid sources (see GolemReach). */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class GolemReachGameTests {
    static ChestBlockEntity chest(GameTestHelper h,BlockPos at){
        h.getLevel().setBlockAndUpdate(at,Blocks.CHEST.defaultBlockState());return (ChestBlockEntity)h.getLevel().getBlockEntity(at);
    }
    static GardenPotEntity cropPot(GameTestHelper h,BlockPos at){
        h.getLevel().setBlockAndUpdate(at,GardenContent.CROP_POT.get().defaultBlockState());return (GardenPotEntity)h.getLevel().getBlockEntity(at);
    }
    static GardenerGolemEntity gardener(GameTestHelper h,ProjectTableEntity t){
        var l=h.getLevel();var at=t.getBlockPos().south();
        l.setBlockAndUpdate(at,GardenContent.GARDENER.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
        RollCrusherGameTests.motor(l,at.south(),Direction.NORTH,256);
        var gardener=(GardenerGolemEntity)l.getBlockEntity(at);
        gardener.configureProduction(ProductionSettings.CONTINUOUS); // These fixtures tend successive crops.
        return gardener;
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void onlyTaggedBlocksAreReachedAndStorageTakesAllOrNothing(GameTestHelper h){
        var l=h.getLevel();var golem=h.absolutePos(new BlockPos(3,2,3));
        var a=chest(h,golem.east());
        l.setBlockAndUpdate(golem.west(),Blocks.FURNACE.defaultBlockState()); // slots, but a machine: never storage
        l.setBlockAndUpdate(golem.above(),Blocks.BARREL.defaultBlockState());
        var reach=GolemReach.around(l,golem,null);
        h.assertTrue(reach.storagePositions().size()==2&&!reach.storagePositions().contains(golem.west()),"reached "+reach.storagePositions());
        // A chest and a barrel hold 54 stacks: 55 must be refused whole, 54 accepted.
        var many=new java.util.ArrayList<ItemStack>();for(int i=0;i<55;i++)many.add(new ItemStack(Items.COBBLESTONE,64));
        h.assertTrue(!reach.putAll(many)&&reach.count(s->true)==0,"an oversized delivery went in part way");
        many.removeLast();
        h.assertTrue(reach.putAll(many)&&reach.count(s->s.is(Items.COBBLESTONE))==54*64,"54 stacks should fit exactly");
        var took=reach.take(s->s.is(Items.COBBLESTONE),100);
        h.assertTrue(took.stream().mapToInt(ItemStack::getCount).sum()==100&&a.countItem(Items.COBBLESTONE)+reach.count(s->true)>0,"take returned "+took);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void anArtisanFetchesWhatItLacksFromAChestBesideIt(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        var c=chest(h,g.getBlockPos().east());
        // Sticks need planks; the chest has only a log, two levels down.
        c.setItem(0,new ItemStack(Items.OAK_LOG,1));
        g.select(new ItemStack(Items.STICK),null);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.STICK)>=4,"waiting for sticks · "+g.status()+" · fetched "+g.fetched());
            h.assertTrue(c.countItem(Items.OAK_LOG)==0&&g.fetched()>=1,"the log should have come from the chest");
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aGardenerWatersPotsFromASpringInReach(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=gardener(h,t);var l=h.getLevel();
        var at=g.getBlockPos();
        l.setBlockAndUpdate(at.west(),StartContent.SPRING.get().defaultBlockState());
        var pot=cropPot(h,at.east());
        pot.setSoil(new ItemStack(Items.SAND));pot.plant(new ItemStack(Items.SUGAR_CANE));
        h.succeedWhen(()->{
            h.assertTrue(pot.water()==GardenPotEntity.WATER_CAPACITY&&pot.canGrow(),"pot not watered from the spring · "+g.status()+" · "+pot.status());
            h.assertTrue(g.waterings()==1,"one bucket is all a pot ever needs: "+g.waterings());
        });
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void aGardenerFetchesSoilAndSeedsFromAChest(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=gardener(h,t);
        var c=chest(h,g.getBlockPos().west());
        c.setItem(0,new ItemStack(Items.DIRT,4));c.setItem(1,new ItemStack(Items.WHEAT_SEEDS,4));
        var pot=cropPot(h,g.getBlockPos().east());
        pot.setLock(new ItemStack(Items.WHEAT_SEEDS));
        h.succeedWhen(()->h.assertTrue(pot.soil().is(Items.DIRT)&&pot.plant().is(Items.WHEAT_SEEDS),"pot not set up from the chest · "+g.status()+" · "+pot.status()));
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aSpringInReachFillsAnEmptyBucketInTheDrawer(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=gardener(h,t);
        h.getLevel().setBlockAndUpdate(g.getBlockPos().west(),StartContent.SPRING.get().defaultBlockState());
        put(t,"minecraft:bucket",1);
        g.fetchFromReach(t,List.of(Ingredient.of(Items.WATER_BUCKET)));
        h.assertTrue(t.countItem(Items.WATER_BUCKET)==1&&t.countItem(Items.BUCKET)==0,"bucket not filled at the spring");
        h.succeed();
    }
}
