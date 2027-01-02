package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorBenefitGameTests {
    private static ItemStack trained(Item type,int iron,int copper){
        var stack=new ItemStack(type);
        EquipmentProgress.experience(stack,"Protection",2304);
        for(int i=0;i<iron+copper;i++)
            stack=EquipmentProgress.plan(stack,new ItemStack(i<iron?Items.IRON_INGOT:Items.COPPER_INGOT,64),true).result();
        return stack;
    }

    private static ItemStack laminated(ItemStack piece){
        for(int i=0;i<3;i++)piece=EquipmentProgress.plan(piece,new ItemStack(EquipmentContent.PLATE.get()),false).result();
        return piece;
    }

    private static void equip(Player wearer,ItemStack piece){
        var slot=((EquipmentContent.Armor)piece.getItem()).getEquipmentSlot();
        wearer.setItemSlot(slot,piece);
        piece.forEachModifier(slot,(key,modifier)->{
            if(key.equals(Attributes.ARMOR))wearer.getAttribute(key).addTransientModifier(modifier);
        });
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void tinyIronStepHasOnePriceOnBothSidesOfAnEquippedThreshold(GameTestHelper h){
        var before=trained(EquipmentContent.CHEST.get(),31,0);
        var original=before.copy();
        var offer=new ItemStack(Items.IRON_INGOT,17);
        var shortfall=ToolmakingMenu.planAtTable(before,offer.copyWithCount(16),null,true,true);
        var one=ToolmakingMenu.planAtTable(before,offer,null,true,true);
        var after=one.result();
        h.assertTrue(shortfall.status()==ToolmakingMenu.NEEDS_MORE&&shortfall.detail()==17&&shortfall.result().isEmpty()
            &&one.materialUse()==17&&before.getMaxDamage()==614&&after.getMaxDamage()==614
            &&Math.abs(EquipmentProgress.armorBonus(after)-EquipmentProgress.armorBonus(before)-.01)<1e-9
            &&EquipmentGuide.comparison(before,after,offer,false).toString().contains("+0.01 "),"lost 17-iron gain");
        var p=new ProjectTableGameTests.Bench(h).p;
        var source=EquippedWorkpiece.Source.CHEST;
        equip(p,before);
        h.assertTrue(EquipmentGuide.effectiveArmor(p,source,before,after).getString().contains("unchanged"),"one-piece rounding");
        equip(p,laminated(trained(EquipmentContent.HELMET.get(),0,0)));
        equip(p,laminated(trained(EquipmentContent.LEGS.get(),12,4)));
        equip(p,laminated(trained(EquipmentContent.BOOTS.get(),0,0)));
        double live=p.getAttributeValue(Attributes.ARMOR);
        h.assertTrue(Math.abs(live-16.994)<1e-6
            &&EquipmentGuide.effectiveArmor(p,source,before,after).getString().contains("16 → 17")
            &&EquipmentGuide.effectiveArmor(p,EquippedWorkpiece.Source.PLACED,before,after).getString().contains("Off body")
            &&live==p.getAttributeValue(Attributes.ARMOR)&&ItemStack.matches(before,original)&&offer.getCount()==17,"equipped projection");
        h.succeed();
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void coreOnlyGapSurvivesAChangeInRankAndWear(GameTestHelper h){
        var bronze=item("coppermine:bronze_ingot");
        var piece=new ItemStack(EquipmentContent.CHEST.get());
        piece.set(DataComponents.MAX_DAMAGE,380);
        piece.setDamageValue(379);
        var offer=new ItemStack(bronze,64);
        var plan=ToolmakingMenu.quote(piece,offer,null,true,true,true);
        var paid=plan.result();
        h.assertTrue(plan.materialUse()==8&&Metalwork.paid(paid,bronze)==4&&EquipmentProgress.units(paid)==0
            &&!EquipmentProgress.data(paid).contains("ArmorGrowth")&&EquipmentGuide.comparison(piece,paid,offer,false)
                .toString().contains("4 core only"),"core-only gains");
        var id=EquipmentProgress.identity(paid);
        EquipmentProgress.experience(paid,"Protection",64);
        var check=paid.copy();
        var lines=new ArrayList<Component>();
        EquipmentGuide.history(paid,lines);
        h.assertTrue(Metalwork.core(paid)==bronze&&EquipmentProgress.plan(paid,offer,true).result().isEmpty()
            &&lines.toString().contains("No stat or core gain")&&ItemStack.matches(check,paid),"paid again before rank 3");
        EquipmentProgress.experience(paid,"Protection",80);
        var fifth=EquipmentProgress.plan(paid,offer,true);
        var access=h.getLevel().registryAccess();
        var upgraded=ItemStack.parse(access,fifth.result().save(access)).orElseThrow();
        h.assertTrue(fifth.materialUse()==3&&Metalwork.paid(upgraded,bronze)==5&&EquipmentProgress.units(upgraded)==1
            &&EquipmentProgress.identity(upgraded).equals(id)&&upgraded.getMaxDamage()==381&&upgraded.getDamageValue()==380
            &&Metalwork.bonus(upgraded).durability()==25,"fifth position must earn round(60 × 0.8^4) and stay worn");
        var repair=EquipmentProgress.plan(upgraded,new ItemStack(bronze),false);
        h.assertTrue(repair.status()==ToolmakingMenu.REPAIR&&repair.result().getDamageValue()==300
            &&Metalwork.paid(repair.result(),bronze)==5,"repair changed investment history");
        h.succeed();
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void accessoriesPassTheOldLimitWithoutChangingPistolsOrTools(GameTestHelper h){
        for(var item:List.of(EquipmentContent.ANKLET.get(),EquipmentContent.LENS.get(),EquipmentContent.HARNESS.get())){
            var gear=new ItemStack(item);
            var data=EquipmentProgress.data(gear);data.putInt("Units",31);EquipmentProgress.write(gear,data);
            EquipmentProgress.refreshDurability(gear);
            var input=new ItemStack(Items.COPPER_INGOT,10);
            var plan=ToolmakingMenu.quote(gear,input,null,true,true,true);
            var out=plan.result();
            h.assertTrue(plan.materialUse()==8&&EquipmentProgress.units(out)==35&&EquipmentProgress.data(out).getInt("Units")==31
                &&Metalwork.bonus(out).legacy()==31&&Metalwork.bonus(out).durability()==71
                &&Metalwork.paid(out,Items.COPPER_INGOT)==4&&EquipmentProgress.plan(out,input,true).materialUse()==3,
                item+" stopped at the old limit or lost its original credits");
        }
        var offer=new ItemStack(Items.COPPER_BLOCK,64);
        var pistol=ToolmakingMenu.quote(new ItemStack(FlintlockContent.PISTOL.get()),offer,null,true,true,true).result();
        var tool=ToolmakingMenu.quote(OmniToolGameTests.fresh(),offer,null,true,true,true).result();
        h.assertTrue(PistolProgression.investments(pistol)>16&&Metalwork.paid(pistol,Items.COPPER_INGOT)==PistolProgression.investments(pistol)
            &&OmniTool.upgrades(tool).units(Items.COPPER_INGOT)>32&&EquipmentProgress.data(tool).isEmpty()
            &&EquipmentProgress.data(pistol).isEmpty(),"armor accounting leaked into tools or pistols");
        h.succeed();
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void capRefusalCostsNothingAndDoesNotBlockAnotherMaterial(GameTestHelper h){
        var gear=trained(EquipmentContent.CHEST.get(),4,0);
        for(int i=0;i<3;i++)gear=EquipmentProgress.plan(gear,new ItemStack(EquipmentContent.PLATE.get()),false).result();
        gear.set(DataComponents.MAX_DAMAGE,2000);
        // A tier IV block reaches the cap in two batches, and the bench returns most of it.
        for(int i=0;i<2;i++)gear=ToolmakingMenu.quote(gear,
            new ItemStack(ResourceCompression.tierItem(Items.IRON_BLOCK,4)),null,true,true,true).result();
        int paid=Metalwork.paid(gear,Items.IRON_INGOT);
        var original=gear.copy();
        var iron=new ItemStack(Items.IRON_BLOCK,64);
        var denied=ToolmakingMenu.quote(gear,iron,null,true,true,true);
        var gold=ToolmakingMenu.planAtTable(gear,new ItemStack(Items.GOLD_INGOT),null,true,true);
        h.assertTrue(EquipmentProgress.armorBonus(gear)==3.75&&paid>256&&denied.result().isEmpty()&&denied.materialUse()==0&&!denied.givesChange()
            &&denied.status()==ToolmakingMenu.NOTHING_TO_DO&&ItemStack.matches(original,gear)&&iron.getCount()==64
            &&gold.materialUse()==1&&gold.result().getEnchantmentValue()==gear.getEnchantmentValue()+4
            &&Metalwork.paid(gold.result(),Items.IRON_INGOT)==paid&&Metalwork.core(gold.result())==Items.IRON_INGOT,
            "post-cap refusal, stored history or independent price");
        h.succeed();
    }
}
