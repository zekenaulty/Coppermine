package dev.mycraft.copperline;

import com.simibubi.create.AllItems;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class OmniMaintenanceGameTests {
    private record Worker(ServerPlayer player,ItemStack belt) {
        ItemStack tool(){return player.getMainHandItem();}
        void add(Item item,int count){
            var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());
            var remaining=BeltContent.insert(stock,new ItemStack(item,count));
            if(!remaining.isEmpty())throw new IllegalStateException("Fixture belt full");
            BeltContent.saveStorage(belt,data,stock,player.registryAccess());
        }
        long count(Item item){return BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(item);}
        boolean pulse(){return OmniMaintenance.repairOnce(player);}
        void mending(){tool().enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING),1);}
    }
    private static Worker worker(GameTestHelper h){return worker(h,OmniToolGameTests.fresh());}
    private static Worker worker(GameTestHelper h,ItemStack base){
        var player=OmniToolGameTests.smith(h);var tool=OmniMaintenance.install(base);
        var belt=new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));BeltContent.identify(belt);
        var data=BeltContent.read(belt);data.putUUID("Tool",OmniTool.id(tool));BeltContent.write(belt,data);
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);player.setItemInHand(InteractionHand.OFF_HAND,belt);
        return new Worker(player,belt);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void wornLinkedToolMendsItsSameIdentityWithoutAwardingExperience(GameTestHelper h){
        var base=OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.MINING,500);
        base.set(DataComponents.CUSTOM_NAME,Component.literal("Copper Companion"));
        var w=worker(h,base);var tool=w.tool();var identity=OmniTool.id(tool);var practice=OmniTool.experience(tool);
        tool.setDamageValue(tool.getMaxDamage()-1);int damage=tool.getDamageValue(),paidRepair=OmniTool.repairPer(tool);
        w.add(Items.COPPER_INGOT,1);
        h.assertTrue(w.pulse()&&!OmniTool.broken(tool)&&tool.getDamageValue()==damage-paidRepair,"worn link did not repair one paid unit");
        h.assertTrue(w.count(Items.COPPER_INGOT)==0&&OmniTool.id(tool).equals(identity)
                &&OmniTool.experience(tool).equals(practice)&&tool.getHoverName().getString().equals("Copper Companion"),"repair lost history or material");
        h.assertTrue(MiningShop.points(w.player)==0&&MiningSkill.marks(w.player)==0&&BuilderSkill.marks(w.player)==0,
                "maintenance awarded currency or player skill");
        h.assertTrue(OmniMaintenance.settings(tool).mode()==OmniMaintenance.Mode.MATERIALS
                &&OmniMaintenance.settings(tool).xpAllowance()==0,"fitting opted into XP");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void anUnlinkedOrUnequippedBeltCannotPayForMaintenance(GameTestHelper h){
        var w=worker(h);w.tool().setDamageValue(100);w.add(Items.COPPER_INGOT,2);
        var data=BeltContent.read(w.belt);data.putUUID("Tool",UUID.randomUUID());BeltContent.write(w.belt,data);
        h.assertTrue(!w.pulse()&&w.tool().getDamageValue()==100&&w.count(Items.COPPER_INGOT)==2,"wrong link consumed stock");
        data.putUUID("Tool",OmniTool.id(w.tool()));BeltContent.write(w.belt,data);
        w.player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);w.player.getInventory().items.set(10,w.belt);
        h.assertTrue(!w.pulse()&&w.count(Items.COPPER_INGOT)==2,"belt in backpack paid as equipped");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void materialReserveIsConservedAcrossNuggetsAndIngots(GameTestHelper h){
        var w=worker(h);w.tool().setDamageValue(100);w.add(Items.COPPER_INGOT,2);w.add(AllItems.COPPER_NUGGET.get(),9);
        OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.MATERIALS,0,0,2);
        for(int i=0;i<9;i++)h.assertTrue(w.pulse(),"free nugget "+i+" was not used");
        h.assertTrue(w.tool().getDamageValue()==55&&w.count(AllItems.COPPER_NUGGET.get())==0&&w.count(Items.COPPER_INGOT)==2,
                "smallest material was not selected or reserve was reduced");
        h.assertTrue(!w.pulse()&&w.count(Items.COPPER_INGOT)==2,"protected material was spent");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void smallWearWaitsForMaterialWithoutSpendingBackupXp(GameTestHelper h){
        var w=worker(h);w.tool().setDamageValue(44);w.add(Items.COPPER_INGOT,1);w.mending();w.player.giveExperiencePoints(200);
        OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.MATERIALS_THEN_XP,0,10,0);
        h.assertTrue(!w.pulse()&&w.tool().getDamageValue()==44&&w.count(Items.COPPER_INGOT)==1&&MiningShop.points(w.player)==200,
                "small wear wasted an ingot or spent XP while waiting for it");
        w.tool().setDamageValue(90);
        h.assertTrue(w.pulse()&&w.tool().getDamageValue()==45&&MiningShop.points(w.player)==200
                &&OmniMaintenance.settings(w.tool()).xpAllowance()==10,"a material pulse also spent XP");
        h.assertTrue(w.pulse()&&w.tool().getDamageValue()==37&&MiningShop.points(w.player)==196
                &&OmniMaintenance.settings(w.tool()).xpAllowance()==6,"explicit backup did not begin when supply ran out");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void portableRepairNeverConsumesAStorageBlock(GameTestHelper h){
        var w=worker(h);w.tool().setDamageValue(179);w.add(Items.COPPER_BLOCK,1);
        h.assertTrue(!w.pulse()&&w.count(Items.COPPER_BLOCK)==1&&w.tool().getDamageValue()==179,
                "portable maintenance destroyed a block's unused repair value");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void nineNuggetsRetainTheWholeIngotValueAcrossSaveReload(GameTestHelper h){
        var base=OmniTool.invest(OmniToolGameTests.fresh(),Items.COPPER_INGOT); // 192 max; one ingot repairs 48, not divisible by nine.
        var w=worker(h,base);w.tool().setDamageValue(100);w.add(AllItems.COPPER_NUGGET.get(),9);
        for(int i=0;i<4;i++)h.assertTrue(w.pulse(),"first nugget batch stalled");
        var lookup=w.player.registryAccess();var restored=ItemStack.parse(lookup,w.tool().save(lookup)).orElseThrow();
        w.player.setItemInHand(InteractionHand.MAIN_HAND,restored);
        for(int i=0;i<5;i++)h.assertTrue(w.pulse(),"restored nugget batch stalled");
        h.assertTrue(w.tool().getDamageValue()==52&&w.count(AllItems.COPPER_NUGGET.get())==0,
                "fractional nugget value was lost or duplicated by reload");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void reforgingRequiresTheNewCoreAndDoesNotConvertOldFractionalCredit(GameTestHelper h){
        var w=worker(h,OmniTool.invest(OmniToolGameTests.fresh(),Items.COPPER_INGOT));
        w.tool().setDamageValue(100);w.add(AllItems.COPPER_NUGGET.get(),9);h.assertTrue(w.pulse(),"copper fixture failed");
        w.tool().set(ToolmakingContent.OMNI_CORE.get(),Items.IRON_INGOT);OmniTool.refresh(w.tool());
        int damage=w.tool().getDamageValue();
        h.assertTrue(!w.pulse()&&w.count(AllItems.COPPER_NUGGET.get())==8,"copper repaired a new iron core");
        w.add(Items.IRON_NUGGET,3);
        for(int i=0;i<3;i++)h.assertTrue(w.pulse(),"matching iron nugget did not repair");
        h.assertTrue(w.tool().getDamageValue()==damage-OmniTool.repairPer(w.tool())*3/9,
                "old copper fractional repair was converted into iron repair");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void xpRequiresMendingAndObeysBothSavingsFloorAndRemainingBudget(GameTestHelper h){
        var w=worker(h);w.tool().setDamageValue(80);w.player.giveExperiencePoints(100);
        OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,95,10,0);
        h.assertTrue(!w.pulse()&&MiningShop.points(w.player)==100,"XP spent without Mending");
        w.mending();h.assertTrue(w.pulse()&&w.pulse()&&!w.pulse(),"savings boundary was not respected");
        h.assertTrue(MiningShop.points(w.player)==95&&w.tool().getDamageValue()==70
                &&OmniMaintenance.settings(w.tool()).xpAllowance()==5,"repair spent past protected balance");
        OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,0,3,0);
        h.assertTrue(w.pulse()&&!w.pulse()&&MiningShop.points(w.player)==92&&w.tool().getDamageValue()==64,
                "repair exceeded the explicit three-point budget");
        var lookup=w.player.registryAccess();w.player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.parse(lookup,w.tool().save(lookup)).orElseThrow());
        h.assertTrue(OmniMaintenance.settings(w.tool()).xpAllowance()==0&&!w.pulse(),"reload renewed the exhausted budget");
        h.assertTrue(!OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,-1,20,0)
                &&OmniMaintenance.settings(w.tool()).xpAllowance()==0,"invalid settings changed the budget");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void xpUsesSpendableBarNotHistoricalTotalAndDoesNotOverpayOneWear(GameTestHelper h){
        var w=worker(h);w.mending();w.tool().setDamageValue(9);
        w.player.setExperienceLevels(0);w.player.setExperiencePoints(1);w.player.totalExperience=500;
        OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,0,100,0);
        h.assertTrue(w.pulse()&&!w.pulse()&&MiningShop.points(w.player)==0&&w.tool().getDamageValue()==7,
                "historical totalExperience was treated as money");
        w.player.giveExperiencePoints(10);w.tool().setDamageValue(1);
        h.assertTrue(!w.pulse()&&MiningShop.points(w.player)==10,"one wear spent a whole two-durability payment");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aTransferredToolCannotSpendItsRecipientsXpWithoutAnExplicitBudget(GameTestHelper h){
        var original=worker(h);original.mending();original.tool().setDamageValue(100);
        original.player.giveExperiencePoints(200);
        h.assertTrue(OmniMaintenance.configure(original.player,original.tool(),OmniMaintenance.Mode.XP,100,12,0)
                &&original.pulse(),"original payer could not authorize its budget");
        var tool=original.tool();int inheritedBudget=OmniMaintenance.settings(tool).xpAllowance();
        var recipient=OmniToolGameTests.smith(h);recipient.giveExperiencePoints(200);
        original.player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        original.player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        recipient.setItemInHand(InteractionHand.MAIN_HAND,tool);
        recipient.setItemInHand(InteractionHand.OFF_HAND,original.belt);
        var received=new Worker(recipient,original.belt);
        int damage=tool.getDamageValue();
        h.assertTrue(!received.pulse()&&tool.getDamageValue()==damage&&MiningShop.points(recipient)==200,
                "a transferred allowance silently charged the recipient");

        h.assertTrue(OmniMaintenance.configure(recipient,tool,OmniMaintenance.Mode.MATERIALS_THEN_XP,90,-1,0)
                &&!OmniMaintenance.xpAuthorized(tool,recipient.getUUID())&&!received.pulse(),
                "editing mode or reserve authorized the untouched inherited XP allowance");
        received.add(Items.COPPER_INGOT,1);
        h.assertTrue(received.pulse()&&MiningShop.points(recipient)==200
                &&OmniMaintenance.settings(tool).xpAllowance()==inheritedBudget,
                "payer protection stopped material repair or spent an inherited XP budget");
        var before=tool.copy();
        h.assertTrue(!OmniMaintenance.configure(recipient,tool,OmniMaintenance.Mode.XP,-1,inheritedBudget,0)
                &&!OmniMaintenance.configure(original.player,tool,OmniMaintenance.Mode.XP,90,inheritedBudget,0)
                &&ItemStack.matches(before,tool),"invalid or unheld configuration changed payment authorization");

        // The amount is unchanged: explicitly assigning it must still authorize this recipient.
        h.assertTrue(OmniMaintenance.configure(recipient,tool,OmniMaintenance.Mode.MATERIALS_THEN_XP,90,inheritedBudget,0)
                &&OmniMaintenance.xpAuthorized(tool,recipient.getUUID())&&received.pulse(),
                "the recipient could not explicitly authorize an unchanged budget amount");
        h.assertTrue(MiningShop.points(recipient)==196&&MiningShop.points(original.player)==196
                &&OmniMaintenance.settings(tool).xpAllowance()==inheritedBudget-4,
                "repair charged the wrong player or renewed the inherited allowance");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void returningAToolAfterAnotherHolderChangesXpTermsRequiresFreshConsent(GameTestHelper h){
        for(boolean changeFloor:new boolean[]{true,false}){
            var original=worker(h);original.mending();original.tool().setDamageValue(80);
            original.player.giveExperiencePoints(200);
            h.assertTrue(OmniMaintenance.configure(original.player,original.tool(),OmniMaintenance.Mode.XP,100,10,0)
                    &&original.pulse(),"original payer did not spend its first authorized pulse");
            var tool=original.tool();int budget=OmniMaintenance.settings(tool).xpAllowance();
            int damage=tool.getDamageValue();long balance=MiningShop.points(original.player);
            var recipient=OmniToolGameTests.smith(h);recipient.giveExperiencePoints(200);
            original.player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            original.player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            recipient.setItemInHand(InteractionHand.MAIN_HAND,tool);
            recipient.setItemInHand(InteractionHand.OFF_HAND,original.belt);
            var received=new Worker(recipient,original.belt);

            h.assertTrue(OmniMaintenance.configure(recipient,tool,OmniMaintenance.Mode.XP,100,-1,2)
                    &&OmniMaintenance.xpAuthorized(tool,original.player.getUUID())
                    &&OmniMaintenance.settings(tool).xpAllowance()==budget&&!received.pulse(),
                    "a material reserve edit revoked the untouched owner's terms, renewed budget or charged the recipient");
            var mode=changeFloor?OmniMaintenance.Mode.XP:OmniMaintenance.Mode.MATERIALS_THEN_XP;
            int floor=changeFloor?0:100;
            h.assertTrue(OmniMaintenance.configure(recipient,tool,mode,floor,-1,2)
                    &&!OmniMaintenance.xpAuthorized(tool,original.player.getUUID())
                    &&!OmniMaintenance.xpAuthorized(tool,recipient.getUUID())
                    &&OmniMaintenance.settings(tool).xpAllowance()==budget&&!received.pulse(),
                    "a different holder's XP terms kept prior payer consent or authorized a new payer");

            recipient.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            recipient.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            original.player.setItemInHand(InteractionHand.MAIN_HAND,tool);
            original.player.setItemInHand(InteractionHand.OFF_HAND,original.belt);
            h.assertTrue(!original.pulse()&&tool.getDamageValue()==damage&&MiningShop.points(original.player)==balance
                    &&MiningShop.points(recipient)==200,"returning the changed tool spent either player's unauthorized XP");
            h.assertTrue(OmniMaintenance.configure(original.player,tool,OmniMaintenance.Mode.XP,0,-1,2)
                    &&!original.pulse(),"an unchanged budget silently restored revoked consent");
            h.assertTrue(OmniMaintenance.configure(original.player,tool,OmniMaintenance.Mode.XP,0,budget,2)
                    &&original.pulse()&&MiningShop.points(original.player)==balance-4
                    &&OmniMaintenance.settings(tool).xpAllowance()==budget-4,
                    "the original owner could not explicitly authorize a new bounded allowance");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void savedPayerConsentSurvivesReloadButLegacyUnownedBudgetsStayDisabled(GameTestHelper h){
        var w=worker(h);w.mending();w.tool().setDamageValue(80);w.player.giveExperiencePoints(100);
        OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,50,7,0);
        var lookup=w.player.registryAccess();
        w.player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.parse(lookup,w.tool().save(lookup)).orElseThrow());
        h.assertTrue(OmniMaintenance.xpAuthorized(w.tool(),w.player.getUUID())&&w.pulse(),
                "native item serialization lost the same player's XP authorization");
        net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA,w.tool(),
                tag->tag.getCompound("OmniMaintenance").remove("XpPayer"));
        var legacy=w.tool().copy();long balance=MiningShop.points(w.player);
        h.assertTrue(!w.pulse()&&ItemStack.matches(legacy,w.tool())&&MiningShop.points(w.player)==balance,
                "a legacy positive budget without payer consent spent currency");
        h.assertTrue(OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,50,-1,1)
                &&!w.pulse()&&!OmniMaintenance.xpAuthorized(w.tool(),w.player.getUUID()),
                "an unrelated settings edit authorized legacy currency spending");
        h.assertTrue(OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.XP,50,3,1)
                &&w.pulse()&&MiningShop.points(w.player)==balance-3,"explicit migration consent did not enable its bounded budget");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void lowRepairRatesBatchNuggetsWithoutLosingFractionsOrProtectedStock(GameTestHelper h){
        double prior=CopperlineConfig.REPAIR_PER_UNIT.get();
        try{
            CopperlineConfig.REPAIR_PER_UNIT.set(.01);
            var w=worker(h);w.tool().setDamageValue(20);
            h.assertTrue(OmniTool.repairPer(w.tool())==2,"low-rate fixture must buy two durability per ingot");
            w.add(AllItems.COPPER_NUGGET.get(),4);
            h.assertTrue(!w.pulse()&&w.count(AllItems.COPPER_NUGGET.get())==4&&w.tool().getDamageValue()==20,
                    "an insufficient batch consumed material without useful repair");
            // A distinct component group forces the batch to combine actual stock from two groups.
            var named=new ItemStack(AllItems.COPPER_NUGGET.get(),5);
            named.set(DataComponents.CUSTOM_NAME,Component.literal("Second nugget batch"));
            var data=BeltContent.read(w.belt);var stock=BeltContent.storage(data,w.player.registryAccess());
            h.assertTrue(BeltContent.insert(stock,named).isEmpty(),"split-group fixture did not fit");
            BeltContent.saveStorage(w.belt,data,stock,w.player.registryAccess());
            h.assertTrue(w.pulse()&&w.count(AllItems.COPPER_NUGGET.get())==4&&w.tool().getDamageValue()==19,
                    "minimum useful batch did not cross material groups correctly");
            var lookup=w.player.registryAccess();
            w.player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.parse(lookup,w.tool().save(lookup)).orElseThrow());
            h.assertTrue(w.pulse()&&w.count(AllItems.COPPER_NUGGET.get())==0&&w.tool().getDamageValue()==18,
                    "nine low-rate nuggets failed to retain their full ingot value through reload");

            w.add(AllItems.COPPER_NUGGET.get(),18);
            OmniMaintenance.configure(w.player,w.tool(),OmniMaintenance.Mode.MATERIALS,0,0,1);
            h.assertTrue(w.pulse()&&w.pulse()&&!w.pulse()&&w.count(AllItems.COPPER_NUGGET.get())==9
                    &&w.tool().getDamageValue()==16,"batch repair crossed its material reserve or lost fractional value");
        }finally{CopperlineConfig.REPAIR_PER_UNIT.set(prior);}
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void copperBenchDiscountIsExplicitAndDoesNotChangeFieldOrLaterCoreRepairs(GameTestHelper h){
        var tool=OmniToolGameTests.fresh();tool.setDamageValue(179);var copper=new ItemStack(Items.COPPER_INGOT,4);
        h.assertTrue(OmniMaintenance.copperBenchRepairCount(tool,copper)==2
                &&OmniMaintenance.copperBenchRepair(tool,copper,1).getDamageValue()==89
                &&OmniMaintenance.copperBenchRepair(tool,copper,2).getDamageValue()==0,"copper bench did not restore half per ingot");
        h.assertTrue(OmniTool.repair(tool,1).getDamageValue()==134,"ordinary repair was changed by bench discount");
        tool.set(ToolmakingContent.OMNI_CORE.get(),Items.IRON_INGOT);OmniTool.refresh(tool);
        h.assertTrue(OmniMaintenance.copperBenchRepairCount(tool,new ItemStack(Items.IRON_INGOT,4))==0,"later core received copper discount");
        var fitted=OmniMaintenance.install(tool);var owner=OmniToolGameTests.smith(h);
        owner.setItemInHand(InteractionHand.MAIN_HAND,fitted);
        OmniMaintenance.configure(owner,fitted,OmniMaintenance.Mode.OFF,500,7,3);
        h.assertTrue(OmniMaintenance.install(fitted).isEmpty()&&OmniMaintenance.settings(fitted).xpAllowance()==7,
                "fitting twice replaced settings or budget");
        h.succeed();
    }
}
