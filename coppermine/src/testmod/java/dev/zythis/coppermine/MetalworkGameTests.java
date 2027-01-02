package dev.zythis.coppermine;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MetalworkGameTests {
    private static Item item(String name){return BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:"+name));}
    private static ItemStack armor(){return new ItemStack(EquipmentContent.CHEST.get());}
    private static ToolmakingMenu.Plan bulk(ItemStack gear,Item item,int count){
        return ToolmakingMenu.quote(gear,new ItemStack(item,count),null,true,true,true);
    }
    @GameTest(template="test_room")
    public static void bronzeQuoteMatchesCoreAndBladeHistory(GameTestHelper h){
        var bronze=item("bronze_ingot");
        var tool=OmniToolGameTests.fresh();tool.setDamageValue(43);
        h.assertTrue(EquipmentGuide.durability(tool).getString().equals("Durability 137 / 180"),"live durability");
        tool.setDamageValue(179);
        h.assertTrue(EquipmentGuide.worn(tool).getString().equals("Worn out • Repair with copper"),"wrong core hint");
        tool.setDamageValue(0);OmniTool.grant(tool,OmniTool.Function.MINING,90,null,h.getLevel().random);
        tool=bulk(tool,bronze,5).result();
        var input=new ItemStack(bronze,3);
        var fourth=ToolmakingMenu.planAtTable(tool,input,null,false,true);
        var after=fourth.result();
        h.assertTrue(OmniTool.upgrades(tool).units(bronze)==3&&fourth.materialUse()==3&&after.getMaxDamage()==509
            &&OmniTool.core(after)==bronze&&OmniTool.traits(after).contains(OmniMaterial.Trait.ENDURING),"fourth bronze preview");
        var quote=EquipmentGuide.comparison(tool,after,input,false).toString();
        h.assertTrue(quote.contains("3/4 bronze")&&quote.contains("Bronze core")&&quote.contains("unlocks")&&quote.contains("509"),"missing comparison "+quote);
        var blade=OmniTool.treat(after,OmniTreatment.Treatment.CLOCKWORK_BLADE);
        h.assertTrue(OmniTool.attack(after)==3&&Math.abs(OmniTool.attack(blade)-3-.2*OmniTool.falloff(4))<.0001
            &&OmniTool.attack(OmniTool.invest(blade,Items.IRON_INGOT))>OmniTool.attack(blade),"material damage not gated by Clockwork Blade");
        var iron=bulk(OmniToolGameTests.fresh(),Items.IRON_INGOT,1).result();
        h.assertTrue(Math.abs(OmniTool.baseSpeed(iron)-4.7)<.0001,"iron is flat speed");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void paidCoresRemainAvailableBeyondStatCaps(GameTestHelper h){
        var armor=armor();var id=EquipmentProgress.identity(armor);
        var data=EquipmentProgress.data(armor);data.putInt("Units",32);EquipmentProgress.write(armor,data);
        // A preserved custom capacity above every bronze gain isolates a genuine core-only payment.
        armor.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE,2000);
        var plan=bulk(armor,item("bronze_block"),64);
        var paid=plan.result();
        h.assertTrue(plan.materialUse()==1&&plan.change()==1&&Metalwork.change(new ItemStack(item("bronze_block")),plan.change()).getFirst().is(item("bronze_ingot"))
            &&EquipmentProgress.units(paid)==32&&paid.getMaxDamage()==armor.getMaxDamage()
            &&EquipmentProgress.coreTier(paid)==0&&Metalwork.paid(paid,item("bronze_ingot"))==4,"core-only overpayment");
        h.assertTrue(bulk(paid,item("bronze_ingot"),64).result().isEmpty(),"recharged a prepaid core");
        h.assertTrue(!Metalwork.candidate(paid,Items.IRON_INGOT)
            &&EquipmentProgress.armorBonus(bulk(paid,Items.IRON_INGOT,1).result())>EquipmentProgress.armorBonus(paid),
            "same-tier iron should buy an armor gain without another core path");
        EquipmentProgress.experience(paid,"Travel",64);
        h.assertTrue(EquipmentProgress.coreTier(paid)==1&&EquipmentProgress.identity(paid).equals(id),"paid armor core or identity lost");
        var pistol=bulk(new ItemStack(FlintlockContent.PISTOL.get()),Items.COPPER_BLOCK,64).result();
        var upgrade=bulk(pistol,Items.IRON_BLOCK,64);
        // #899: iron earns its own stats after copper, and its first four units still count toward the core.
        int copper=PistolProgression.investments(pistol),iron=PistolProgression.metal(upgrade.result(),Items.IRON_INGOT);
        h.assertTrue(copper>16&&iron>4&&PistolProgression.investments(upgrade.result())==copper+iron
            &&PistolProgression.metal(upgrade.result(),Items.COPPER_INGOT)==copper&&PistolProgression.tier(upgrade.result())==0
            &&upgrade.result().getMaxDamage()==512+Math.round(24*OmniTool.falloff(copper)+30*OmniTool.falloff(iron)),
            "pistol metals did not develop independently");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void rolesAndCappedFittingsUseEffectiveStats(GameTestHelper h){
        var bronze=bulk(armor(),item("bronze_ingot"),1).result();
        var iron=bulk(armor(),Items.IRON_INGOT,1).result();
        var steel=bulk(armor(),item("steel_ingot"),1).result();
        var gold=bulk(armor(),item("rose_gold_ingot"),1).result();
        h.assertTrue(bronze.getMaxDamage()==armor().getMaxDamage()+60&&Math.abs(EquipmentProgress.armorBonus(iron)-.005)<1e-6
            &&Math.abs(EquipmentProgress.toughnessBonus(steel)-.004)<1e-6&&gold.getEnchantmentValue()==armor().getEnchantmentValue()+6,"distinct armor roles");
        var armor=armor();EquipmentProgress.experience(armor,"Protection",2304);
        armor=bulk(armor,Items.COPPER_BLOCK,1).result();
        var ironBlocks=ResourceCompression.tierItem(Items.IRON_BLOCK,4);
        for(int i=0;i<2;i++)armor=bulk(armor,ironBlocks,1).result();
        var fitting=new ItemStack(EquipmentContent.PLATE.get(),3);
        var partial=ToolmakingMenu.quote(armor,fitting,null,false,true,true);
        h.assertTrue(partial.materialUse()==1&&EquipmentProgress.armorBonus(partial.result())==3.75
            &&EquipmentProgress.armorBonus(armor)>3.5&&EquipmentProgress.plan(partial.result(),fitting,false).result().isEmpty(),
            "laminate must allow the partial gain, then stop at cap");
        var gem=bulk(OmniToolGameTests.fresh(),Items.AMETHYST_BLOCK,64);
        h.assertTrue(!gem.result().isEmpty()&&gem.materialUse()<64&&bulk(gem.result(),Items.AMETHYST_SHARD,64).result().isEmpty(),
            "rounded enchantability spent on a zero change");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void materialDetailsAgreeWithBlockPricesAndBulkResults(GameTestHelper h){
        var tool=OmniToolGameTests.fresh();
        var hints=EquipmentGuide.material(new ItemStack(Items.IRON_BLOCK),tool).toString();
        h.assertTrue(hints.contains("+0.20 speed")&&hints.contains("1, 2, 2, 3")&&hints.contains("80%")
            &&hints.contains("8 items")&&hints.contains("Mining 3")&&hints.contains("Toolmaking Module"),"incorrect Shift / JEI stats "+hints);
        var iron=ToolmakingMenu.quote(tool,new ItemStack(Items.IRON_BLOCK),null,true,true,true);
        h.assertTrue(iron.materialUse()==1&&iron.change()==1&&OmniTool.upgrades(iron.result()).units(Items.IRON_INGOT)==4,
            "block did not cover the first four units with one item left");
        h.assertTrue(ToolmakingMenu.planAtTable(tool,new ItemStack(Items.IRON_BLOCK),null,true,false).result().isEmpty()
            &&Metalwork.payment(new ItemStack(Items.CUT_COPPER))==null,"block bypassed eligibility");
        var chest=armor();
        EquipmentProgress.experience(chest,"Travel",64);
        var next=bulk(chest,item("bronze_block"),1).result();
        next.setDamageValue(81);
        var fix=ToolmakingMenu.planAtTable(next,new ItemStack(item("bronze_block")),null,false,false);
        h.assertTrue(fix.status()==ToolmakingMenu.REPAIR&&fix.change()==7&&fix.result().getDamageValue()==0
            &&next.getDamageValue()==81&&Metalwork.paid(fix.result(),item("bronze_ingot"))==4,"core repair changed paid units or spent excess");
        var pistol=new ItemStack(FlintlockContent.PISTOL.get());
        var haste=bulk(pistol,Items.REDSTONE,64);
        h.assertTrue(haste.materialUse()==32&&PistolProgression.treated(haste.result())==2&&PistolProgression.reloadTicks(haste.result())==29,
            "batch treatment costs or slot limits");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void legacyArmorKeepsItsBonusAndRepeatCurve(GameTestHelper h){
        var chest=armor();
        var data=EquipmentProgress.data(chest);
        data.putInt("Units",1);
        var invested=new net.minecraft.nbt.CompoundTag();
        invested.putInt("minecraft:iron_ingot",1);
        data.put("Investments",invested);
        EquipmentProgress.write(chest,data);
        EquipmentProgress.refreshDurability(chest);
        var result=bulk(chest,Items.IRON_INGOT,2).result();
        h.assertTrue(chest.getMaxDamage()==360&&result.getMaxDamage()==384&&Metalwork.paid(result,Items.IRON_INGOT)==2
            &&Math.abs(EquipmentProgress.armorBonus(result)-.185)<.00001,"earlier payment was lost or repeat received a full first bonus");
        h.succeed();
    }
}
