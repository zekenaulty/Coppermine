package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorInvestmentAppearanceGameTests {
    private static void check(GameTestHelper h,ItemStack piece,ArmorAppearance.State expected,Item core) {
        h.assertTrue(!piece.isEmpty(),"missing armor for "+expected+" and "+core);
        var access=h.getLevel().registryAccess();
        var loaded=ItemStack.parse(access,piece.save(access)).orElseThrow();
        for(var stack:List.of(piece,loaded)){
            h.assertTrue(stack.is(piece.getItem())&&stack.getDamageValue()==(expected.worn()?stack.getMaxDamage()-1:17)
                &&ArmorAppearance.of(stack).equals(expected)
                &&ArmorAppearance.texture(stack).getPath().equals("textures/models/armor/clockwork_"+expected.tier()+".png")
                &&Metalwork.core(stack)==core&&ArmorAppearance.coreColor(stack)==(0xff000000|OmniMaterial.of(core).color()),
                piece.getItem()+" lost "+expected+" or "+core+" tint"+(stack==loaded?" after reload":""));
        }
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void armorInvestmentsPreserveTheEarnedModelAndOnlyPromotionChangesTint(GameTestHelper h) {
        var cores=List.of(item("coppermine:bronze_ingot"),Items.IRON_INGOT,item("coppermine:steel_ingot"),Items.DIAMOND,Items.NETHERITE_INGOT);
        var fittings=List.of(EquipmentContent.PLATE.get(),EquipmentContent.LINING.get(),EquipmentContent.DAMPER.get());
        for(var type:List.of(EquipmentContent.HELMET.get(),EquipmentContent.CHEST.get(),EquipmentContent.LEGS.get(),EquipmentContent.BOOTS.get())){
            for(int tier=0;tier<cores.size();tier++){
                // Synthetic legacy piece at the old limit. Rank two permits promotion within Mark I.
                var base=new ItemStack(type);
                var data=EquipmentProgress.data(base);data.putInt("Units",32);EquipmentProgress.write(base,data);
                EquipmentProgress.experience(base,"Protection",(int)EquipmentProgress.experienceForRank(Math.max(2,3*tier)));
                for(var fitting:fittings.subList(0,Math.min(3,tier+1)))
                    base=EquipmentProgress.plan(base,new ItemStack(fitting),false).result();
                var core=cores.get(tier);
                int need=OmniMaterial.of(core).core().orElseThrow().units();
                for(boolean worn:new boolean[]{false,true}){
                    var piece=base.copy();
                    piece.setDamageValue(worn?piece.getMaxDamage()-1:17);
                    var state=new ArmorAppearance.State(tier,1,tier>=1?1:0,tier>=2?1:0,worn);
                    check(h,piece,state,Items.COPPER_INGOT);
                    for(int paid=1;paid<=need;paid++){
                        piece=EquipmentProgress.plan(piece,new ItemStack(core,64),true).result();
                        check(h,piece,state,paid==need?core:Items.COPPER_INGOT);
                    }
                    var gain=EquipmentProgress.plan(piece,new ItemStack(Items.COPPER_INGOT),true);
                    h.assertTrue(gain.materialUse()==1&&gain.result().getMaxDamage()>piece.getMaxDamage(),"no ordinary post-limit gain");
                    check(h,gain.result(),state,core);
                }
            }
        }
        h.succeed();
    }
}
