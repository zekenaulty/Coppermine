package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class WorkshopSupplyGameTests {
    @GameTest(template="test_room",timeoutTicks=400)
    public static void anIngotOrderCannotFundItsOwnNuggets(GameTestHelper h) {
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var mixer=golem(h,table,true,Direction.NORTH);
        put(table,"minecraft:iron_ingot",1);
        mixer.select(new ItemStack(Items.IRON_INGOT),ResourceLocation.parse("minecraft:iron_ingot_from_nuggets"));
        mixer.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,2));
        h.runAfterDelay(100,()->{
            h.assertTrue(table.countItem(Items.IRON_INGOT)==1 && table.countItem(Items.IRON_NUGGET)==0
                    && mixer.batches()==0 && mixer.subCrafts()==0,"ingot order recycled its existing stock");
            put(table,"minecraft:iron_nugget",9);
        });
        h.runAfterDelay(280,()->{
            h.assertTrue(table.countItem(Items.IRON_INGOT)==2 && table.countItem(Items.IRON_NUGGET)==0
                    && mixer.batches()==1,"independent loose nuggets did not consolidate once");
            h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=550)
    public static void aPersonalOrderBorrowsAnIdlePressAtAnOrdinaryTable(GameTestHelper h) {
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var mixer=golem(h,table,true,Direction.NORTH);
        var press=golem(h,table,false,Direction.SOUTH);
        var activity=new java.util.EnumMap<WorkshopActivityEvent.Kind,Integer>(WorkshopActivityEvent.Kind.class);
        java.util.function.Consumer<WorkshopActivityEvent> observer=e->{
            if(e.level()==h.getLevel() && e.station().equals(table.getBlockPos()))
                activity.merge(e.kind(),1,Integer::sum);
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(observer);
        var releaseObserver = TestResources.listener(observer);
        h.assertTrue(!table.hasModule(StationModule.COORDINATOR),"fixture requires an ordinary table");
        put(table,"create:andesite_alloy",2);put(table,"minecraft:iron_ingot",5);
        var whisk=item("create:whisk");
        mixer.select(new ItemStack(whisk),ResourceLocation.parse("create:crafting/kinetics/whisk"));
        mixer.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,1));
        h.runAfterDelay(400,()->{
            releaseObserver.run();
            h.assertTrue(table.countItem(whisk)==1 && table.countItem(Items.IRON_INGOT)==0
                    && table.countItem(item("create:iron_sheet"))==0 && press.batches()==5,
                    "shared material request failed or overproduced: "+mixer.status()+" / "+press.status());
            h.assertTrue(press.target().isEmpty(),"help overwrote the idle worker's personal settings");
            h.assertTrue(activity.getOrDefault(WorkshopActivityEvent.Kind.SUPPLY_REQUESTED,0)>=1
                    && activity.getOrDefault(WorkshopActivityEvent.Kind.STARTED,0)==6
                    && activity.getOrDefault(WorkshopActivityEvent.Kind.COMPLETED,0)==6,
                    "workstation activity missed a paid start or delivered completion: "+activity);
            h.succeed();
        });
    }

    @GameTest(template="test_room")
    public static void anAutomaticAlloyTargetSelectsMixingFirst(GameTestHelper h) {
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var artisan=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var bronze=new ItemStack(item("coppermine:bronze_ingot"));
        artisan.select(bronze,null);
        h.assertTrue(artisan.mode()==ArtisanGolemEntity.Mode.PROCESS
                && artisan.selected().equals(Copperline.id("mixing/bronze_ingot")),"automatic alloy selected a packing recipe");
        h.assertTrue(WorkshopCoordinator.variants(h.getLevel(),bronze).getFirst().equals(artisan.selected()),
                "station and personal orders disagree on automatic alloy priority");
        h.succeed();
    }
}
