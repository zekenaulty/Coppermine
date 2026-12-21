package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FabricationKnowledgeGameTests {
    @GameTest(template="test_room",timeoutTicks=80)
    public static void oldFabricationReceiptsRecoverLostTrialFlagsAndKeepBothRefineryAndGolemRecipesCraftable(GameTestHelper h){
        var pos=h.absolutePos(new BlockPos(3,2,3));h.getLevel().setBlockAndUpdate(pos,ProjectTableContent.BLOCK.get().defaultBlockState());var table=(ProjectTableEntity)h.getLevel().getBlockEntity(pos);
        var p=IntegratedKilnGameTests.actor(h,pos);var fresh=IntegratedKilnGameTests.actor(h,pos.east());
        Copperline.record(p,"quarry/made_advanced_refinery");Copperline.record(p,"quarry/made_refinery_works");Copperline.record(p,"quarry/made_press_golem");
        Copperline.data(p).remove("FabricationKnowledge"); // A pre-upgrade save has receipts but no permanent knowledge field.
        for(String id:List.of("advanced_refinery","refinery_works","mixer_golem","press_golem")){
            var plan=(IntegrationPlan)h.getLevel().getRecipeManager().byKey(Copperline.id("integration/"+id)).orElseThrow().value();
            table.clearContent();var ingredients=plan.getIngredients();for(int i=0;i<ingredients.size();i++)if(!ingredients.get(i).isEmpty())table.setItem(i%plan.shape().getWidth()+3*(i/plan.shape().getWidth()),ingredients.get(i).getItems()[0].copyWithCount(1));
            h.assertTrue(ProjectCrafting.plan(p,table)!=null,"previous maker lost blueprint "+id);
            h.assertTrue(ProjectCrafting.plan(fresh,table)==null,"unearned knowledge leaked to a fresh player");
        }
        var permanent=Copperline.data(p).getInt("FabricationKnowledge");h.assertTrue(permanent!=0,"knowledge was not persisted");
        for(var mastery:IntegrationPlan.Mastery.values()){
            var fact=p.server.getAdvancements().get(Copperline.id(mastery.advancement));if(fact!=null)p.getAdvancements().revoke(fact,"witnessed");
        }
        for(String id:List.of("advanced_refinery","refinery_works","press_golem")){var fact=p.server.getAdvancements().get(Copperline.id("quarry/made_"+id));p.getAdvancements().revoke(fact,"witnessed");}
        h.assertTrue(IntegrationPlan.Mastery.earned(p)==permanent,"live advancement changes erased learned fabrication");h.succeed();
    }
    static IntegrationPlan plan(GameTestHelper h,String id){
        return (IntegrationPlan)h.getLevel().getRecipeManager().byKey(Copperline.id("integration/"+id)).orElseThrow().value();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void theFirstGardenerGolemTeachesGolemworkNotThePress(GameTestHelper h){
        var p=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(3,2,3)));
        int golem=IntegrationPlan.Mastery.GOLEMWORK.bit;
        for(String id:List.of("press_golem","mixer_golem","artisan_golem"))
            h.assertTrue(plan(h,id).missing(IntegrationPlan.Mastery.PRESS.bit)==golem,id+" should need golemwork and only golemwork");
        h.assertTrue(plan(h,"kiln_liner").missing(IntegrationPlan.Mastery.KILN.bit)==0,"the liner should open on the kiln lesson alone");
        Copperline.record(p,Copperline.PRESS);
        h.assertTrue(!IntegrationPlan.Mastery.GOLEMWORK.in(IntegrationPlan.Mastery.earned(p)),"the press lesson still teaches golemwork");
        Copperline.record(p,"quarry/made_gardener_golem");
        h.assertTrue(IntegrationPlan.Mastery.GOLEMWORK.in(IntegrationPlan.Mastery.earned(p)),"a gardener golem did not teach golemwork");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void aStrongerWaterMillCountsAsTheMillsBeneathIt(GameTestHelper h){
        var p=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(3,2,3)));
        Copperline.record(p,"hydraulics/heavy_mill");IntegrationPlan.creditLesserMills(p);
        h.assertTrue(Copperline.has(p,"hydraulics/compact_mill"),"a heavy mill did not count as a compact mill");
        h.assertTrue(!Copperline.has(p,"hydraulics/advanced_compact_mill"),"a heavy mill should not seal compact mills");
        var fresh=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(4,2,3)));
        Copperline.record(fresh,"hydraulics/industrial_heavy_mill");IntegrationPlan.creditLesserMills(fresh);
        for(String m:List.of("advanced_heavy_mill","heavy_mill","compact_mill"))h.assertTrue(Copperline.has(fresh,"hydraulics/"+m),"industrial heavy mill did not credit "+m);
        h.assertTrue(!Copperline.has(fresh,"hydraulics/advanced_compact_mill")&&!Copperline.has(fresh,"hydraulics/industrial_compact_mill"),"the heavy line credited the sealed compact line");
        h.succeed();
    }
}
