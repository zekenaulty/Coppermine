package dev.zythis.coppermine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ToolmakingMenu.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class AccessoryInvestmentGameTests {
    private static List<Item> accessories(){
        return List.of(EquipmentContent.HARNESS.get(),EquipmentContent.ANKLET.get(),EquipmentContent.LENS.get());
    }

    private static ItemStack reload(GameTestHelper h,ItemStack piece){
        var access=h.getLevel().registryAccess();
        var loaded=ItemStack.parse(access,piece.save(access)).orElseThrow();
        h.assertTrue(ItemStack.matches(piece,loaded),"components changed on reload for "+piece);
        return loaded;
    }

    private static void refused(GameTestHelper h,ItemStack piece,Item metal){
        var original=piece.copy();
        var offer=new ItemStack(metal,64);
        for(boolean bulk:new boolean[]{false,true}){
            var plan=quote(piece,offer,null,true,true,bulk);
            h.assertTrue(plan.status()==NOTHING_TO_DO&&plan.result().isEmpty()&&plan.materialUse()==0&&!plan.givesChange()
                &&ItemStack.matches(piece,original)&&offer.getCount()==64,"charged an ineffective "+metal+" step on "+piece);
        }
    }

    /** Unedited ItemStack saves produced by the original #954 base, with 35 real planner payments each. */
    @GameTest(template="test_room",batch="accessory_investment")
    public static void cappedOriginalAccessoriesKeepTheirPricesAndCoreOnlyGaps(GameTestHelper h) throws Exception{
        var access=h.getLevel().registryAccess();
        var bronze=AdvancedWorksGameTests.item("coppermine:bronze_ingot");
        for(var item:accessories()){
            var name=BuiltInRegistries.ITEM.getKey(item).getPath();
            String path="/fixtures/coppermine/accessory-954/"+name+".snbt";
            CompoundTag raw;
            try(var in=AccessoryInvestmentGameTests.class.getResourceAsStream(path)){
                if(in==null)throw new AssertionError(path);
                raw=TagParser.parseTag(new String(in.readAllBytes(),StandardCharsets.UTF_8));
            }
            var piece=ItemStack.parse(access,raw.copy()).orElseThrow();
            var lines=new ArrayList<Component>();
            EquipmentProgress.tooltip(piece,lines);
            EquipmentGuide.history(piece,lines);
            var next=planAtTable(piece,new ItemStack(bronze),null,true,true);
            h.assertTrue(piece.is(item)&&piece.getMaxDamage()==562&&EquipmentProgress.units(piece)==32&&next.materialUse()==1
                &&planAtTable(piece,new ItemStack(Items.IRON_INGOT,8),null,true,true).detail()==9
                &&raw.equals(piece.save(access)),name+" changed on inspection, or lost the old prices");
            var updated=reload(h,next.result());
            h.assertTrue(updated.getMaxDamage()==622&&EquipmentProgress.units(updated)==33&&Metalwork.paid(updated,bronze)==1
                &&Metalwork.paid(updated,Items.IRON_INGOT)==16&&Metalwork.paid(updated,Items.COPPER_INGOT)==16
                &&Metalwork.paid(updated,Items.DIAMOND)==3,name+" old gains or payments lost");
            EquipmentProgress.experience(updated,"Protection",244);
            var diamond=planAtTable(reload(h,updated),new ItemStack(Items.DIAMOND,3),null,true,true);
            var result=reload(h,diamond.result());
            h.assertTrue(Metalwork.core(result)==Items.DIAMOND&&diamond.materialUse()==3&&result.getMaxDamage()==711
                &&EquipmentProgress.units(result)==34&&Metalwork.paid(result,Items.DIAMOND)==4
                &&Arrays.equals(ArmorInvestments.credits(EquipmentProgress.data(result)).getIntArray("minecraft:diamond"),new int[]{3,4})
                &&EquipmentProgress.identity(result).equals(EquipmentProgress.identity(piece))&&EquipmentProgress.fitted(result,"lining")==1
                &&result.isEnchanted()&&result.getDamageValue()==49&&DriveBattery.charge(result)==DriveBattery.charge(piece),
                name+" paid diamond core, old charge or position four changed");
        }
        h.succeed();
    }

    private static void paymentHover(GameTestHelper h){
        for(boolean details:new boolean[]{false,true}){
            for(Item item:List.of(Items.IRON_INGOT,Items.IRON_BLOCK)){
                var lines=EquipmentGuide.materialHover(new ItemStack(item),details).stream().map(Component::getString).toList();
                String hover=String.join("\n",lines);
                for(String name:List.of("Omni-Tool","Clockwork armor","Flintlock","Shotgun","Rotor Harness","Spring Anklet","Survey Lens","Equipment"))
                    h.assertTrue(hover.contains(name),item+" missing "+name);
                h.assertTrue(!hover.contains("16")&&!hover.contains("/32"),"stale shared limit");
                if(details)h.assertTrue(hover.contains("1 block = 9 items")==(item==Items.IRON_BLOCK)
                    &&hover.contains("Omni-Tool • +15 durability")&&hover.contains("+0.005 armor")&&hover.contains("Up to +2.9 armor")&&hover.contains("+0.25 damage")
                    &&lines.get(lines.indexOf("Rotor Harness, Spring Anklet, Survey Lens")+1).strip().equals("+30 durability"),
                    "payment conversion or first gains changed");
            }
            var gold=EquipmentGuide.materialHover(new ItemStack(Items.GOLD_INGOT),details).toString();
            h.assertTrue(gold.contains("No accessory gain")&&!gold.contains("Harness"),"gold offered to accessories");
        }
        var bronze=new ItemStack(AdvancedWorksGameTests.item("coppermine:bronze_ingot"));
        h.assertTrue(EquipmentGuide.materialHover(bronze,true).toString().contains("Core rank • Armor & accessories 2 • Guns 3"),
            "different core ranks lost");
        h.assertTrue(EquipmentGuide.materialHover(new ItemStack(Items.NETHERITE_INGOT),true).toString().contains("1 unit (1 item)"),
            "single-unit core cost lost");
    }

    @GameTest(template="test_room",batch="accessory_investment")
    public static void bothOrdersReachTheLastRoundedGainAndThenSwitch(GameTestHelper h){
        paymentHover(h);
        for(var item:accessories())for(boolean copperFirst:new boolean[]{true,false}){
            var piece=new ItemStack(item);
            var untouched=piece.copy();
            var lines=new ArrayList<Component>();
            EquipmentProgress.tooltip(piece,lines);
            EquipmentGuide.history(piece,lines);
            h.assertTrue(!lines.toString().contains("/32")&&ItemStack.matches(untouched,piece),"inspection wrote fresh gear");
            var info=EquipmentGuide.material(new ItemStack(Items.IRON_INGOT),piece).toString();
            h.assertTrue(info.contains("+30 durability")&&!info.contains(" armor")&&!info.contains("toughness"),"wrong accessory benefits");
            refused(h,piece,Items.GOLD_INGOT); // Gold offers enchantability and damage, neither applies here.
            h.assertTrue(planAtTable(piece,new ItemStack(Items.IRON_INGOT),null,true,false).status()==NEEDS_MODULE
                &&planAtTable(piece,new ItemStack(Items.COPPER_INGOT),null,true,false).materialUse()==1,"module gating");
            double durability=0;
            for(boolean copper:new boolean[]{copperFirst,!copperFirst}){
                Item metal=copper?Items.COPPER_INGOT:Items.IRON_INGOT;
                int steps=copperFirst?(copper?16:18):17;
                int cost=0;
                var batch=quote(piece,new ItemStack(copper?Items.COPPER_BLOCK:Items.IRON_BLOCK,16),null,true,true,true);
                for(int i=0;i<steps;i++){
                    int price=1+(i+1)/2;
                    var step=planAtTable(piece,new ItemStack(metal,price),null,true,true);
                    durability+=(copper?24:30)*Math.pow(.8,i);
                    h.assertTrue(step.materialUse()==price&&step.result().getMaxDamage()==300+Math.round(durability)
                        &&step.result().getMaxDamage()>piece.getMaxDamage()&&Metalwork.paid(step.result(),metal)==i+1,
                        item+" step "+i+" of "+metal);
                    piece=step.result();
                    cost+=price;
                }
                h.assertTrue(batch.materialUse()*9-batch.change()==cost&&batch.result().getMaxDamage()==piece.getMaxDamage()
                    &&Metalwork.history(batch.result()).equals(Metalwork.history(piece)),"bulk diverged from singles");
                piece=reload(h,piece);
                refused(h,piece,metal);
            }
            h.assertTrue(piece.getMaxDamage()==564&&EquipmentProgress.units(piece)==34,"lost a metal across 32");
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch="accessory_investment")
    public static void legacyOffsetsAndPrepaymentsSurviveInspectionAndPromotion(GameTestHelper h){
        for(var item:accessories()){
            // Staged old ledger. Thirty untyped credits include two early copper payments.
            // Copper positions 2 and 3 earned typed gains. Four iron core payments earned none.
            var piece=new ItemStack(item);
            var data=new CompoundTag();
            data.putInt("Units",32);
            var payments=new CompoundTag();
            payments.putInt("minecraft:copper_ingot",4);
            payments.putInt("minecraft:iron_ingot",4);
            data.put("Investments",payments);
            for(var field:List.of("MetalOffsets","MetalBonuses")){
                var copper=new CompoundTag();
                copper.putInt("minecraft:copper_ingot",2);
                data.put(field,copper);
            }
            data.putLong("Travel",12);
            data.putLong("Protection",3);
            EquipmentProgress.write(piece,data);
            EquipmentProgress.refreshDurability(piece);
            piece=EquipmentProgress.plan(piece,new ItemStack(EquipmentContent.LINING.get()),false).result();
            piece.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING),1);
            piece.setDamageValue(57);
            if(item==EquipmentContent.HARNESS.get())DriveBattery.receive(piece,913);
            piece=reload(h,piece);
            var original=piece.copy();
            var lines=new ArrayList<Component>();
            EquipmentProgress.tooltip(piece,lines);
            EquipmentGuide.history(piece,lines);
            var shortfall=planAtTable(piece,new ItemStack(Items.IRON_INGOT,2),null,true,true);
            var next=planAtTable(piece,new ItemStack(Items.IRON_INGOT,3),null,true,true);
            h.assertTrue(ItemStack.matches(original,piece)&&!EquipmentProgress.data(piece).contains("ArmorCredits")
                &&piece.getMaxDamage()==547&&lines.toString().contains("Rank 2 core")&&lines.toString().contains("Next cost 3")
                &&shortfall.status()==NEEDS_MORE&&shortfall.detail()==3&&next.materialUse()==3,item+" legacy read or price");
            piece=reload(h,next.result());
            var now=EquipmentProgress.data(piece);
            for(var key:List.of("Id","Units","MetalOffsets","MetalBonuses","Fittings","Travel","Protection"))
                h.assertTrue(now.get(key).equals(EquipmentProgress.data(original).get(key)),item+" changed "+key);
            h.assertTrue(piece.getMaxDamage()==559&&Metalwork.bonus(piece).legacy()==30&&EquipmentProgress.units(piece)==33
                &&Arrays.equals(ArmorInvestments.credits(now).getIntArray("minecraft:iron_ingot"),new int[]{4,5})
                &&Metalwork.paid(piece,Items.COPPER_INGOT)==4&&Metalwork.core(piece)==Items.COPPER_INGOT,item+" retroactive credit");
            EquipmentProgress.experience(piece,"Protection",49);
            piece=reload(h,piece);
            h.assertTrue(EquipmentProgress.rank(piece)==2&&Metalwork.core(piece)==Items.IRON_INGOT&&Metalwork.paid(piece,Items.IRON_INGOT)==5
                &&piece.getMaxDamage()==583&&piece.getDamageValue()==57&&piece.getEnchantments().equals(original.getEnchantments())
                &&DriveBattery.charge(piece)==DriveBattery.charge(original)&&EquipmentProgress.units(piece)==33,item+" promotion changed payment or wear");
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch="accessory_investment")
    public static void coreOnlyNeverBuysArmorOrRepairsAWornAccessory(GameTestHelper h){
        for(var item:accessories()){
            var piece=new ItemStack(item);
            piece.set(DataComponents.MAX_DAMAGE,380);
            piece.setDamageValue(379);
            var iron=new ItemStack(Items.IRON_BLOCK);
            var batch=quote(piece,iron,null,true,true,true);
            var paid=reload(h,batch.result());
            h.assertTrue(batch.materialUse()==1&&batch.change()==1&&Metalwork.paid(paid,Items.IRON_INGOT)==4
                &&EquipmentProgress.units(paid)==0&&!EquipmentProgress.data(paid).contains("ArmorCredits")
                &&EquipmentGuide.comparison(piece,paid,iron,false).toString().contains("4 core only"),item+" false stat credit");
            refused(h,paid,Items.IRON_INGOT);
            refused(h,paid,AdvancedWorksGameTests.item("coppermine:bronze_ingot"));
            EquipmentProgress.experience(paid,"Travel",64);
            paid=reload(h,paid);
            h.assertTrue(Metalwork.core(paid)==Items.IRON_INGOT&&EquipmentProgress.units(paid)==0,"paid core not promoted");
            refused(h,paid,Items.IRON_INGOT);
            EquipmentProgress.experience(paid,"Travel",512);
            var fifth=planAtTable(paid,new ItemStack(Items.IRON_INGOT,3),null,true,true);
            h.assertTrue(fifth.materialUse()==3&&fifth.result().getMaxDamage()==384&&EquipmentProgress.worn(fifth.result())
                &&EquipmentProgress.units(fifth.result())==1&&Metalwork.bonus(fifth.result()).durability()==12,item+" fifth payment");
        }
        h.succeed();
    }

    private static void checkAbility(GameTestHelper h,ServerPlayer p,ItemStack piece){
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        if(piece.is(EquipmentContent.HARNESS.get())){
            p.setItemSlot(EquipmentSlot.CHEST,piece);
            h.assertTrue(FlightHarness.start(p)&&DriveBattery.charge(piece)==968,"engagement or startup debit");
            FlightHarness.controls(p,ClockworkChopper.RISE);
            FlightHarness.tick(new PlayerTickEvent.Post(p));
            h.assertTrue(p.getAbilities().mayfly&&p.getDeltaMovement().y>0
                &&DriveBattery.charge(piece)==968-CopperlineConfig.flightCost(),"flight effect or charge");
            p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
            FlightHarness.tick(new PlayerTickEvent.Post(p));
            h.assertTrue(!FlightHarness.active(p)&&!p.getAbilities().mayfly,"flight left on");
        }else if(piece.is(EquipmentContent.ANKLET.get())){
            double step=p.getAttributeValue(Attributes.STEP_HEIGHT),speed=p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            p.setItemSlot(EquipmentSlot.OFFHAND,piece);
            p.tickCount=10;
            EquipmentSkills.accessoryTick(new PlayerTickEvent.Post(p));
            h.assertTrue(Math.abs(p.getAttributeValue(Attributes.STEP_HEIGHT)-step-.5)<1e-6
                &&Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)-speed-.025)<1e-6,"anklet effect");
            p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            EquipmentSkills.accessoryTick(new PlayerTickEvent.Post(p));
            h.assertTrue(p.getAttributeValue(Attributes.STEP_HEIGHT)==step&&p.getAttributeValue(Attributes.MOVEMENT_SPEED)==speed,"anklet left on");
        }else{
            var pos=h.absolutePos(new BlockPos(2,2,2));
            int xp=p.totalExperience;
            h.assertTrue(ExplorationSkill.discover(p,ExplorationSites.Type.LANDFORM,pos,"Control")&&p.totalExperience==xp+8,"unassisted survey");
            p.setItemSlot(EquipmentSlot.OFFHAND,piece);
            h.assertTrue(ExplorationSkill.discover(p,ExplorationSites.Type.LANDFORM,pos.east(),"Lens")&&p.totalExperience==xp+18
                &&!ExplorationSkill.discover(p,ExplorationSites.Type.LANDFORM,pos.east(),"Revisit")&&p.totalExperience==xp+18,"survey effect");
        }
    }

    private static void purchase(GameTestHelper h,Item item){
        var b=new ProjectTableGameTests.Bench(h);
        var p=b.p;
        h.assertTrue(b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
        var piece=new ItemStack(item);
        var data=new CompoundTag();
        data.putInt("Units",32);
        EquipmentProgress.write(piece,data);
        EquipmentProgress.refreshDurability(piece);
        boolean harness=item==EquipmentContent.HARNESS.get();
        if(harness)DriveBattery.receive(piece,1000);
        piece.setDamageValue(26);
        var control=piece.copy();
        p.setItemSlot(harness?EquipmentSlot.CHEST:EquipmentSlot.OFFHAND,piece);
        var source=harness?EquippedWorkpiece.Source.CHEST:EquippedWorkpiece.Source.OFF_HAND;
        var menu=new ToolmakingMenu(7,p.getInventory(),b.table);
        p.containerMenu=menu;
        menu.broadcastChanges();
        h.assertTrue(menu.clickMenuButton(p,SELECT_TARGET_BASE+source.ordinal()),"select "+item);
        menu.getSlot(MATERIAL).set(new ItemStack(Items.IRON_BLOCK,2));
        for(boolean bulk:new boolean[]{false,true}){
            var preview=menu.preview(bulk).copy();
            int action=menu.action(bulk);
            h.assertTrue(menu.cost(bulk)==1&&menu.change(bulk)==(bulk?2:8)&&menu.changeNuggets(bulk)==0
                &&preview.getMaxDamage()==(bulk?615:556)&&EquipmentProgress.units(preview)==(bulk?36:33),"single or batch quote");
            h.assertTrue(menu.clickMenuButton(p,action)&&!menu.clickMenuButton(p,action)
                &&source.stack(p)==piece&&ItemStack.matches(piece,preview)&&piece.getDamageValue()==26
                &&DriveBattery.charge(piece)==DriveBattery.charge(control)&&p.getInventory().countItem(Items.IRON_INGOT)==(bulk?10:8)
                &&menu.getSlot(MATERIAL).getItem().getCount()==(bulk?0:1),"settlement, change or replay");
        }
        var original=piece.copy();
        menu.getSlot(MATERIAL).set(new ItemStack(Items.GOLD_BLOCK));
        h.assertTrue(menu.status()==NOTHING_TO_DO&&!menu.clickMenuButton(p,menu.action(true))
            &&!menu.clickMenuButton(p,menu.action(false))&&menu.getSlot(MATERIAL).getItem().getCount()==1
            &&ItemStack.matches(original,piece)&&p.getInventory().countItem(Items.IRON_INGOT)==10,"refusal took payment");
        // Match capacity on the pre-change control. Rank, wear, charge and active core are identical.
        control.set(DataComponents.MAX_DAMAGE,piece.getMaxDamage());
        checkAbility(h,b.viewer("Control"),control);
        checkAbility(h,b.viewer("Invested"),reload(h,reload(h,piece)));
        h.succeed();
    }

    @GameTest(template="test_room",batch="accessory_investment")
    public static void rotorHarnessPurchasesAndFlight(GameTestHelper h){purchase(h,EquipmentContent.HARNESS.get());}

    @GameTest(template="test_room",batch="accessory_investment")
    public static void springAnkletPurchasesAndStep(GameTestHelper h){purchase(h,EquipmentContent.ANKLET.get());}

    @GameTest(template="test_room",batch="accessory_investment")
    public static void surveyLensPurchasesAndDiscovery(GameTestHelper h){purchase(h,EquipmentContent.LENS.get());}
}
