package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.gametest.*;

/**
 * Regressions from the golem crafting audit (docs/audits/golem-crafting-audit-2026-12-13.md) and its implementation
 * review (PR #27). Each case drives a worker's real preparation entry point and compares against a live control.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class GolemCraftingRegressionGameTests {

    // ---------------- a nested preparation survives save/load and packing ----------------

    /** A stick order with only a log supplied: the golem prepares logs -> planks, a step two levels below the root. */
    private static ProcessGolemEntity nestedPreparation(GameTestHelper h,ProjectTableEntity table){
        var golem=AdvancedWorksGameTests.golem(h,table,true,Direction.NORTH);
        AdvancedWorksGameTests.put(table,"minecraft:oak_log",1);
        var status=golem.prepare(table,List.of(Ingredient.of(Items.STICK)),128,false);
        h.assertTrue(golem.preparing().is(Items.OAK_PLANKS),"fixture should prepare planks first · "+status);
        return golem;
    }
    private static void assertFourPlanks(GameTestHelper h,ProjectTableEntity table,String which,String status){
        h.assertTrue(table.countItem(Items.OAK_PLANKS)==4&&table.countItem(Items.OAK_LOG)==0,
            which+": planks="+table.countItem(Items.OAK_PLANKS)+" logs="+table.countItem(Items.OAK_LOG)+" · "+status);
    }

    @GameTest(template="test_room")
    public static void changedProfileReplansUnpaidNestedDemandBeforeSpending(GameTestHelper h){
        var l=h.getLevel();
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var original=nestedPreparation(h,table);
        var saved=original.saveWithFullMetadata(l.registryAccess());
        var profile=IndustrialProfile.active(l.getServer());
        h.assertTrue(saved.getString("PrepProfile").equals(profile.id()),"missing preparation profile");
        // Simulate a save from a different profile. The planks recipe still exists, but the new
        // parent requires a diamond. Paying against the saved stick demand would waste the log.
        saved.putString("PrepProfile",profile==IndustrialProfile.EASY?"normal":"easy");
        var restored=new ProcessGolemEntity(original.getBlockPos(),original.getBlockState());
        restored.setLevel(l);
        restored.loadWithComponents(saved,l.registryAccess());
        restored.prepare(table,List.of(Ingredient.of(Items.DIAMOND)),1_000_000,false);
        h.assertTrue(restored.preparing().isEmpty() && restored.subCrafts()==0
                && table.countItem(Items.OAK_LOG)==1 && table.countItem(Items.OAK_PLANKS)==0,
                "stale nested demand spent the saved log");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void aReloadedGolemFinishesItsNestedPreparation(GameTestHelper h){
        var l=h.getLevel();
        // Live control: the same order and inputs, never interrupted.
        var controlTable=WorkshopPlanningGameTests.table(h,new BlockPos(1,2,3));
        var control=nestedPreparation(h,controlTable);
        assertFourPlanks(h,controlTable,"live control",control.prepare(controlTable,List.of(Ingredient.of(Items.STICK)),1_000_000,false));

        var table=WorkshopPlanningGameTests.table(h,new BlockPos(5,2,3));
        var original=nestedPreparation(h,table);
        var saved=original.saveWithFullMetadata(l.registryAccess());
        var restored=new ProcessGolemEntity(original.getBlockPos(),original.getBlockState());
        restored.setLevel(l);
        restored.loadWithComponents(saved,l.registryAccess());
        h.assertTrue(restored.preparing().is(Items.OAK_PLANKS),"reload dropped the preparation");
        var resumed=restored.prepare(table,List.of(Ingredient.of(Items.STICK)),1_000_000,false);
        assertFourPlanks(h,table,"after reload",resumed);
        h.assertTrue(restored.subCrafts()==control.subCrafts(),"sub-crafts "+restored.subCrafts()+" vs control "+control.subCrafts());
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void aPackedGolemFinishesItsNestedPreparation(GameTestHelper h){
        var l=h.getLevel();
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var original=nestedPreparation(h,table);
        var packed=original.collectComponents();
        var restored=new ProcessGolemEntity(original.getBlockPos(),original.getBlockState());
        restored.setLevel(l);
        restored.applyComponents(packed,DataComponentPatch.EMPTY);
        h.assertTrue(restored.preparing().is(Items.OAK_PLANKS),"packing dropped the preparation");
        assertFourPlanks(h,table,"after packing",restored.prepare(table,List.of(Ingredient.of(Items.STICK)),1_000_000,false));
        h.succeed();
    }

    /** The saved golem, with its preparation attributed to a station job whose order id is {@code order}. */
    private static ProcessGolemEntity reloadOwnedBy(GameTestHelper h,ProcessGolemEntity original,long order){
        var l=h.getLevel();
        var saved=original.saveWithFullMetadata(l.registryAccess());
        saved.put("StationJob",new WorkshopCoordinator.Job(java.util.UUID.randomUUID(),order,new ItemStack(Items.STICK),
            Copperline.id("workshop/supply"),true,1,0,1).save(l.registryAccess()));
        var restored=new ProcessGolemEntity(original.getBlockPos(),original.getBlockState());
        restored.setLevel(l);
        restored.loadWithComponents(saved,l.registryAccess());
        return restored;
    }

    @GameTest(template="test_room")
    public static void aPreparationForATransientSupplyRequestIsDroppedOnLoad(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var original=nestedPreparation(h,table);
        // Control: a board order is restored with its preparation.
        var kept=reloadOwnedBy(h,original,5);
        h.assertTrue(kept.stationJob()!=null&&kept.preparing().is(Items.OAK_PLANKS),"a board order's preparation should survive loading");
        // A supply request is never restored, so a preparation made for it must not pay for some later order.
        var orphan=reloadOwnedBy(h,original,-1);
        h.assertTrue(orphan.stationJob()==null&&orphan.preparing().isEmpty(),"orphaned preparation kept: "+orphan.preparing());
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void aBrokenStationEndsAnUnpaidJobAndItsPreparation(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var original=nestedPreparation(h,table);
        var restored=reloadOwnedBy(h,original,5);
        h.getLevel().removeBlock(table.getBlockPos(),false);
        restored.checkStationDispatch(null);
        h.assertTrue(restored.stationJob()==null&&restored.preparing().isEmpty(),
            "a job for a broken station lingered: job="+restored.stationJob()+" preparing="+restored.preparing());
        h.succeed();
    }

    // ---------------- the kiln protects raw stock the order needs, at any demand length ----------------

    /**
     * An order needing one brick, one raw clay ball and {@code filler} dirt, with two clay balls in stock. Exactly one
     * clay may fire; the other is the order's raw position. 16 positions is the control that already worked.
     */
    private static void kilnKeepsRawClay(GameTestHelper h,int filler){
        var l=h.getLevel();var plant=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        var table=plant.table();var g=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        g.configureProduction(new ProductionSettings(ProductionPolicy.CONTINUOUS,1));
        var at=plant.getBlockPos().below();
        l.setBlockAndUpdate(at,AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,BlazeBurnerBlock.HeatLevel.SMOULDERING));
        BlazeBurnerBlock.tryInsert(l.getBlockState(at),l,at,new ItemStack(Items.LAVA_BUCKET),false,false,false);
        AdvancedWorksGameTests.put(table,"minecraft:clay_ball",2);
        for(int left=filler;left>0;left-=64)AdvancedWorksGameTests.put(table,"minecraft:dirt",Math.min(64,left));
        var order=new ArrayList<Ingredient>();
        order.add(Ingredient.of(Items.BRICK));order.add(Ingredient.of(Items.CLAY_BALL));
        for(int i=0;i<filler;i++)order.add(Ingredient.of(Items.DIRT));
        h.runAfterDelay(25,()->{
            h.assertTrue(g.resolveWorkstation()==plant&&g.getSpeed()!=0&&plant.getSpeed()!=0,"fixture missing lease or drive");
            var wait=g.prepare(plant,order,128,false);
            h.assertTrue(wait!=null&&wait.contains("kiln"),"fixture never requested a brick: "+wait);
            plant.tick();
            int raw=table.countItem(Items.CLAY_BALL);
            h.assertTrue(raw==1&&plant.kilnItems()==1,order.size()+"-position order: drawer raw clay="+raw
                +" (want 1), kiln items="+plant.kilnItems()+" (want 1) · "+wait);
            h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void sixteenPositionKilnOrderKeepsRawClay(GameTestHelper h){kilnKeepsRawClay(h,14);}

    @GameTest(template="test_room",timeoutTicks=100)
    public static void seventeenPositionKilnOrderKeepsRawClay(GameTestHelper h){kilnKeepsRawClay(h,15);}

    @GameTest(template="test_room",timeoutTicks=100)
    public static void eightyOnePositionKilnOrderKeepsRawClay(GameTestHelper h){kilnKeepsRawClay(h,79);}
}
