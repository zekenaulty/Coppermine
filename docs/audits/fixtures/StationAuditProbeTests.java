package dev.mycraft.copperline;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("station_probe") @PrefixGameTestTemplate(false)
public class StationAuditProbeTests {
    @GameTest(template="test_room")
    public static void coldReloadRetainsNestedPreparation(GameTestHelper h) {
        var l = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var original = AdvancedWorksGameTests.golem(h,table,true,Direction.NORTH);
        AdvancedWorksGameTests.put(table,"minecraft:oak_log",1);
        var order = List.of(Ingredient.of(Items.STICK));
        var starting = original.prepare(table, order, 128, false);
        var saved = original.saveWithFullMetadata(l.registryAccess());
        h.assertTrue("minecraft:oak_planks".equals(saved.getString("PrepRecipe")), "fixture chose " + saved.getString("PrepRecipe") + " · " + starting);
        var restored = new ProcessGolemEntity(original.getBlockPos(), original.getBlockState());
        restored.setLevel(l);
        restored.loadWithComponents(saved, l.registryAccess());
        var resumed = restored.prepare(table, order, 1000000, false);
        int restoredPlanks = table.countItem(Items.OAK_PLANKS);
        int restoredLogs = table.countItem(Items.OAK_LOG);
        String control = restoredPlanks==0 ? original.prepare(table, order, 1000000, false) : "already committed after reload";
        h.assertTrue(restoredPlanks==4 && restoredLogs==0, "saved="+saved.getString("PrepRecipe")+"; resumed="+resumed+"; restored planks="+restoredPlanks+" logs="+restoredLogs+"; same inputs live control="+control+"; after control planks="+table.countItem(Items.OAK_PLANKS));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void seventeenPositionKilnPreservesRawClay(GameTestHelper h) {
        var l=h.getLevel(); var plant=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        var table=plant.table(); var g=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        g.configureProduction(new ProductionSettings(ProductionPolicy.CONTINUOUS,1));
        var at=plant.getBlockPos().below();
        var state=AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,BlazeBurnerBlock.HeatLevel.SMOULDERING);
        l.setBlockAndUpdate(at,state);
        BlazeBurnerBlock.tryInsert(l.getBlockState(at),l,at,new ItemStack(Items.LAVA_BUCKET),false,false,false);
        AdvancedWorksGameTests.put(table,"minecraft:clay_ball",2);
        AdvancedWorksGameTests.put(table,"minecraft:dirt",15);
        var order=new ArrayList<Ingredient>();
        order.add(Ingredient.of(Items.BRICK)); order.add(Ingredient.of(Items.CLAY_BALL));
        for(int i=0;i<15;i++)order.add(Ingredient.of(Items.DIRT));
        h.runAfterDelay(25,()->{
            h.assertTrue(g.resolveWorkstation()==plant && g.getSpeed()!=0 && plant.getSpeed()!=0, "fixture missing lease or drive");
            var wait=g.prepare(plant,order,128,false);
            h.assertTrue(wait!=null && wait.contains("kiln"), "fixture never requested brick: "+wait);
            plant.tick();
            int raw=table.countItem(Items.CLAY_BALL);
            h.assertTrue(raw==1, "17-position order needs raw clay + brick + 15 dirt; drawer raw="+raw+" from two clay; kiln stacks="+plant.kilnStacks()+"; worker="+wait);
            h.succeed();
        });
    }
}
