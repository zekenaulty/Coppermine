package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

/** What golems reach besides their workstation: tagged storage and fluid sources (see GolemReach). */
@GameTestHolder("coppermine")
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
        return (GardenerGolemEntity)l.getBlockEntity(at);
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

    private static ArtisanGolemMenu inspect(GameTestHelper h, ArtisanGolemEntity artisan) {
        var player = VillageBoardGameTests.viewer(h.getLevel(), "Inspector");
        player.setPos(artisan.getBlockPos().west().getBottomCenter());
        var menu = new ArtisanGolemMenu(1, player.getInventory(), artisan);
        player.containerMenu = menu;
        return menu;
    }

    @GameTest(template="test_room", timeoutTicks=240)
    public static void artisanPickupReportNamesOnlyTheAcceptedSourceAndExpires(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        artisan.select(new ItemStack(CoordinatorContent.LEDGER.get()), null);
        var menu = inspect(h, artisan);
        var at = artisan.getBlockPos().east().above();
        h.getLevel().setBlockAndUpdate(at, AllBlocks.DEPOT.getDefaultState());
        var depot = (DepotBlockEntity) h.getLevel().getBlockEntity(at);
        var brass = new ItemStack(AllItems.BRASS_INGOT.get());
        brass.set(DataComponents.CUSTOM_NAME, Component.literal("private ingot"));
        depot.setHeldItem(brass);
        var other = chest(h, artisan.getBlockPos().east());
        other.setItem(0, new ItemStack(Items.APPLE));
        h.assertTrue(artisan.fetchFromReach(table, List.of(Ingredient.of(brass.getItem()))) == 1
                && depot.getHeldItem().isEmpty() && table.physicalSupply(brass) == 1, "wrong direct transfer");
        menu.broadcastChanges();
        var lines = menu.workReport();
        h.assertTrue(lines.getFirst().getString().contains("Order Ledger")
                && lines.getLast().getString().equals("Last direct pickup · Brass Ingot from Depot")
                && artisan.workReport().size() + 1 == lines.size(), "unexpected inspected report " + lines);
        h.assertTrue(inspect(h, artisan).workReport().equals(lines), "reopening lost the observation");
        h.runAfterDelay(201, () -> {
            menu.broadcastChanges();
            h.assertTrue(menu.workReport().equals(artisan.workReport()), "pickup lingered");
            h.succeed();
        });
    }

    @GameTest(template="test_room", timeoutTicks=30)
    public static void artisanPickupReportUsesLastPortEvenWhenStacksMerge(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var at = artisan.getBlockPos().east();
        var first = chest(h, at);
        first.setItem(0, new ItemStack(Items.IRON_INGOT));
        h.getLevel().setBlockAndUpdate(at.above(), AllBlocks.DEPOT.getDefaultState());
        var last = (DepotBlockEntity) h.getLevel().getBlockEntity(at.above());
        last.setHeldItem(new ItemStack(Items.IRON_INGOT));
        var iron = Ingredient.of(Items.IRON_INGOT);
        h.assertTrue(artisan.fetchFromReach(table, List.of(iron, iron)) == 2 && first.isEmpty()
                && last.getHeldItem().isEmpty() && table.countItem(Items.IRON_INGOT) == 2, "expected both ports");
        var menu = inspect(h, artisan);
        h.assertTrue(menu.workReport().getLast().getString().equals("Last direct pickup · Iron Ingot from Depot"),
                "lost the source when combining stacks");
        var distant = VillageBoardGameTests.viewer(h.getLevel(), "Away");
        distant.setPos(at.east(16).getBottomCenter());
        var invalid = new ArtisanGolemMenu(2, distant.getInventory(), artisan);
        h.assertTrue(!invalid.stillValid(distant) && invalid.workReport().equals(artisan.workReport()), "invalid viewer saw pickup");
        artisan.select(ItemStack.EMPTY, null);
        menu.broadcastChanges();
        h.assertTrue(menu.workReport().equals(artisan.workReport()), "cleared order kept pickup");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=30)
    public static void artisanPickupReportOmitsReturnedStock(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var store = chest(h, artisan.getBlockPos().east());
        // The chest returns to the first free slot. A move from 8 to 0 proves the rejection path ran.
        store.setItem(8, new ItemStack(Items.IRON_INGOT));
        for (int i = 0; i < table.drawerSlots(); i++) {
            var filler = new ItemStack(Items.PAPER);
            filler.set(DataComponents.CUSTOM_NAME, Component.literal("group " + i));
            table.depositDrawer(-1, filler, false);
        }
        h.assertTrue(table.occupiedDrawerGroups() == table.drawerSlots(), "drawer did not fill");
        h.assertTrue(artisan.fetchFromReach(table, List.of(Ingredient.of(Items.IRON_INGOT))) == 0
                && store.getItem(0).is(Items.IRON_INGOT) && store.getItem(8).isEmpty()
                && store.countItem(Items.IRON_INGOT) == 1 && table.countItem(Items.IRON_INGOT) == 0, "return failed");
        h.assertTrue(inspect(h, artisan).workReport().equals(artisan.workReport()), "reported returned item");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=80)
    public static void artisanPickupReportOmitsConduitDelivery(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var menu = inspect(h, artisan);
        var at = table.getBlockPos().east();
        var source = chest(h, at.east());
        source.setItem(0, new ItemStack(AllItems.BRASS_SHEET.get()));
        h.getLevel().setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var conduit = (CopperlineConduitEntity) h.getLevel().getBlockEntity(at);
        conduit.port(ConduitDomain.ITEM, Direction.EAST).extract = true;
        conduit.port(ConduitDomain.ITEM, Direction.WEST).insert = true;
        conduit.portsChanged();
        h.runAfterDelay(42, () -> {
            menu.broadcastChanges();
            h.assertTrue(source.isEmpty() && table.countItem(AllItems.BRASS_SHEET.get()) == 1, "sheet not delivered");
            h.assertTrue(artisan.fetched() == 0 && menu.workReport().equals(artisan.workReport()), "reported conduit delivery");
            h.succeed();
        });
    }
}
