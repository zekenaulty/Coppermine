package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorCoreRankGameTests {
    private static OmniMaterial custom(OmniMaterial iron,int tier,int durability){
        var spec=iron.core().orElseThrow();
        var core=new OmniMaterial.Core(tier,spec.incorrectFor(),spec.durability(),spec.speed(),spec.attack(),
            spec.enchantability(),1,spec.miningLevel());
        return new OmniMaterial(iron.material(),iron.color(),durability,0,0,0,0,0,Optional.empty(),Optional.of(core));
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void unreachableArmorTiersNeverSellOrPromiseCoreProgress(GameTestHelper h){
        var materials=BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP);
        var iron=Items.IRON_INGOT;
        var key=BuiltInRegistries.ITEM.getResourceKey(iron).orElseThrow();
        var original=materials.get(key);
        var piece=new ItemStack(EquipmentContent.CHEST.get());
        EquipmentProgress.experience(piece,"Protection",2304);
        var before=piece.copy();
        var tender=new ItemStack(iron,1);
        // Synchronous on the server thread. Restore the one changed mapping before yielding.
        try{
            for(int tier:new int[]{7,Integer.MAX_VALUE}){
                materials.put(key,custom(original,tier,0));
                var denied=ToolmakingMenu.quote(piece,tender,null,true,true,true);
                h.assertTrue(!Metalwork.candidate(piece,iron)&&denied.status()==ToolmakingMenu.NOTHING_TO_DO
                    &&denied.result().isEmpty()&&denied.materialUse()==0&&!denied.givesChange()
                    &&ItemStack.matches(piece,before)&&tender.getCount()==1,"unreachable core charged at tier "+tier);

                materials.put(key,custom(original,tier,1));
                var step=ToolmakingMenu.planAtTable(piece,tender,null,true,true);
                var paid=step.result();
                h.assertTrue(step.status()==ToolmakingMenu.INVEST&&step.materialUse()==1&&Metalwork.paid(paid,iron)==1
                    &&EquipmentProgress.units(paid)==1&&paid.getMaxDamage()==piece.getMaxDamage()+2,"missing real gain");
                EquipmentProgress.experience(paid,"Travel",1);
                var lines=new ArrayList<Component>();
                EquipmentGuide.history(paid,lines);
                h.assertTrue(EquipmentProgress.coreTier(paid)==0&&Metalwork.core(paid)==Items.COPPER_INGOT
                    &&!lines.toString().contains("core • Iron paid")
                    &&!EquipmentGuide.comparison(piece,paid,tender,false).toString().contains("Core needs")
                    &&!EquipmentGuide.material(tender,piece).toString().contains("Iron core"),
                    "unreachable promotion advertised or granted at tier "+tier);
            }
            // The highest reachable tier still admits a core-only payment, with no free stat credit.
            materials.put(key,custom(original,6,0));
            var last=ToolmakingMenu.planAtTable(piece,tender,null,true,true);
            h.assertTrue(last.status()==ToolmakingMenu.REFORGE&&Metalwork.core(last.result())==iron
                &&EquipmentProgress.coreTier(last.result())==6&&EquipmentProgress.units(last.result())==0
                &&Metalwork.paid(last.result(),iron)==1,"rank 12 must reach tier 6");
        }finally{
            materials.put(key,original);
        }
        h.succeed();
    }
}
