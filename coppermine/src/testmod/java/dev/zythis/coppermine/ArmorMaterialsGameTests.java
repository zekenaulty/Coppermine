package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorMaterialsGameTests {
    @GameTest(template="test_room",batch="armor_investment")
    public static void everyUsefulArmorMaterialGetsItsOwnFirstStep(GameTestHelper h) {
        var missing=new HashSet<>(List.of("copper","tin","bronze","iron","gold","steel","rose_gold",
            "zinc","brass","andesite","quartz","amethyst","diamond","netherite"));
        // Untyped legacy units reach the old limit without claiming any material's first payment.
        var legacy=new ItemStack(EquipmentContent.CHEST.get());
        var data=EquipmentProgress.data(legacy);data.putInt("Units",32);EquipmentProgress.write(legacy,data);
        EquipmentProgress.refreshDurability(legacy);
        for(var item:BuiltInRegistries.ITEM){
            var m=OmniMaterial.of(item);
            if(m==null||(m.durability()<=0&&m.enchantability()<=0&&m.armor()<=0&&m.toughness()<=0))continue;
            missing.remove(m.material());
            // The first of four steps toward 0.08. Diamond and netherite climb two and three steps at a time.
            double first=.02*(m.material().equals("netherite")?3:m.material().equals("diamond")?2:1);
            for(var before:List.of(new ItemStack(EquipmentContent.CHEST.get()),legacy.copy())){
                var original=before.copy();
                var quote=ToolmakingMenu.planAtTable(before,new ItemStack(item),null,true,true);
                var after=quote.result();
                h.assertTrue(ItemStack.matches(before,original)&&!after.isEmpty()&&quote.materialUse()==1&&!quote.givesChange()
                    &&Metalwork.history(after).equals(Map.of(item,1))&&Metalwork.core(after)==Items.COPPER_INGOT
                    &&after.getMaxDamage()-before.getMaxDamage()==2*m.durability()
                    &&after.getEnchantmentValue()-before.getEnchantmentValue()==m.enchantability()
                    &&Math.abs(EquipmentProgress.armorBonus(after)-EquipmentProgress.armorBonus(before)-first*m.armor())<1e-6
                    &&Math.abs(EquipmentProgress.toughnessBonus(after)-first*m.toughness())<1e-6,
                    item+" first step at "+Metalwork.bonus(before).legacy()+" legacy units");
            }
        }
        h.assertTrue(missing.isEmpty(),"missing useful armor materials "+missing);
        h.succeed();
    }

    private static ItemStack buy(GameTestHelper h,ItemStack piece,Item metal,int cost,int paid) {
        var plan=ToolmakingMenu.quote(piece,new ItemStack(metal,cost),null,true,true,true);
        var out=plan.result();
        h.assertTrue(plan.materialUse()==cost&&!plan.givesChange()&&Metalwork.paid(out,metal)==paid
            &&out.getMaxDamage()>piece.getMaxDamage()&&Metalwork.core(out)==Metalwork.core(piece),
            metal+" failed to earn stats independently of the core");
        return out;
    }

    private static ItemStack train(GameTestHelper h,ItemStack piece,int rank,Item expected) {
        var access=h.getLevel().registryAccess();
        var loaded=ItemStack.parse(access,piece.save(access)).orElseThrow();
        EquipmentProgress.experience(loaded,"Protection",(int)(16L*rank*rank-EquipmentProgress.totalExperience(loaded)-1));
        h.assertTrue(Metalwork.core(loaded)==Metalwork.core(piece),expected+" promoted early");
        EquipmentProgress.experience(loaded,"Protection",1);
        h.assertTrue(Metalwork.core(loaded)==expected&&Metalwork.history(loaded).equals(Metalwork.history(piece)),
            "wrong prepaid core or extra payment at rank "+rank+" for "+expected);
        return loaded;
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void postLimitCoreTiesUseSortedIdsOnlyUntilPromotion(GameTestHelper h) {
        var steel=item("coppermine:steel_ingot");
        var bronze=item("coppermine:bronze_ingot");
        var ironPaid=buy(h,ArmorHistoryGameTests.fixture(h,"unpaid"),Items.IRON_INGOT,3,4);
        var steelPaid=buy(h,ironPaid,steel,8,4);
        var allPaid=buy(h,steelPaid,bronze,8,4);
        var history=new java.util.ArrayList<net.minecraft.network.chat.Component>();
        EquipmentGuide.history(allPaid,history);
        h.assertTrue(history.toString().contains("Rank 2 core • Bronze paid")&&!history.toString().contains("Rank 2 core • Steel")
            &&EquipmentGuide.comparison(ironPaid,steelPaid,new ItemStack(steel,8),false).toString().contains("Rank 2 core • Steel paid"),
            "pending core must match training order");
        // Equal tiers resolve by sorted resource id at training, even in reverse purchase order.
        var ironCore=train(h,ironPaid,2,Items.IRON_INGOT);
        train(h,steelPaid,2,steel);
        train(h,allPaid,2,bronze);
        var later=buy(h,buy(h,ironCore,steel,8,4),bronze,8,4);
        h.assertTrue(Metalwork.history(later).equals(Metalwork.history(allPaid))&&Metalwork.core(later)==Items.IRON_INGOT,
            "later same-tier stat purchases displaced earned iron");
        var higher=buy(h,buy(h,later,Items.DIAMOND,5,3),Items.NETHERITE_INGOT,1,1);
        train(h,train(h,higher,4,Items.DIAMOND),6,Items.NETHERITE_INGOT);
        h.succeed();
    }
}
