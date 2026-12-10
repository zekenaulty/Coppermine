package dev.mycraft.copperline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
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
}
