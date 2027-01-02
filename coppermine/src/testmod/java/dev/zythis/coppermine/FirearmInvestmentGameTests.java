package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

/**
 * Per-material investment on both firearms (#899). The legacy items are real saves: main at 916379af, before the change,
 * bought every step through the Equipment planner and recorded the stats it reported in {@code main-stats.snbt}. Only the
 * starting ledgers of {@code untyped} and {@code offset} are synthetic, for the still older formats main could only read.
 * The recorded reloads were moved to the faster curve of #998. Every other stat is as main reported it.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FirearmInvestmentGameTests {
    private static final String BATCH="firearm_investment", COPPER="minecraft:copper_ingot", IRON="minecraft:iron_ingot";
    private static final List<String> GUNS=List.of("pistol","shotgun");
    private static final List<String> SAVES=List.of("untyped","copper","mixed","prepaid","offset");

    private static CompoundTag resource(String name){
        String path="/fixtures/coppermine/firearm-899/"+name+".snbt";
        try(var in=FirearmInvestmentGameTests.class.getResourceAsStream(path)){
            if(in==null)throw new AssertionError("missing "+path);
            return TagParser.parseTag(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }catch(IOException|CommandSyntaxException ex){throw new AssertionError(path,ex);}
    }
    private static ItemStack saved(GameTestHelper h,String name){
        var tag=resource(name);
        var gun=ItemStack.parse(h.getLevel().registryAccess(),tag.copy()).orElseThrow();
        h.assertTrue(tag.equals(gun.save(h.getLevel().registryAccess()))&&PistolProgression.is(gun)
            &&PistolProgression.shotgun(gun)==name.startsWith("shotgun"),name+" changed on first load");
        return gun;
    }
    private static ItemStack reload(GameTestHelper h,ItemStack gun,String label){
        var access=h.getLevel().registryAccess();
        var raw=gun.save(access);
        var loaded=ItemStack.parse(access,raw.copy()).orElseThrow();
        h.assertTrue(raw.equals(loaded.save(access))&&ItemStack.matches(gun,loaded)&&stats(gun).equals(stats(loaded)),label+" changed on reload");
        return loaded;
    }
    private static ItemStack fresh(String gun,int hits){
        var stack=new ItemStack(gun.equals("shotgun")?FlintlockContent.SHOTGUN.get():FlintlockContent.PISTOL.get());
        PistolProgression.identify(stack);PistolProgression.refresh(stack);
        train(stack,hits);
        return stack;
    }
    private static void train(ItemStack gun,int hits){for(int i=0;i<hits;i++)PistolProgression.onConfirmedHit(gun,1);}
    private static CompoundTag stats(ItemStack gun){
        var t=new CompoundTag();
        t.putFloat("damage",PistolProgression.damage(gun));t.putInt("max",gun.getMaxDamage());t.putInt("enchant",gun.getEnchantmentValue());
        t.putInt("reload",PistolProgression.reloadTicks(gun));t.putInt("rank",PistolProgression.rank(gun));t.putInt("tier",PistolProgression.tier(gun));
        return t;
    }
    private static ToolmakingMenu.Plan step(ItemStack gun,Item metal,int count){
        return ToolmakingMenu.planAtTable(gun,new ItemStack(metal,count),null,true,true);
    }
    private static int[] credits(ItemStack gun,Item metal){
        return ArmorInvestments.credits(PistolProgression.data(gun)).getIntArray(BuiltInRegistries.ITEM.getKey(metal).toString());
    }
    private static String lines(ItemStack gun){
        var lines=new ArrayList<Component>();
        EquipmentGuide.history(gun,lines);
        return String.join("\n",lines.stream().map(Component::getString).toList());
    }
    private static String quote(ItemStack before,ToolmakingMenu.Plan plan,ItemStack offer){
        return String.join("\n",EquipmentGuide.comparison(before,plan.result(),offer,false).stream().map(Component::getString).toList());
    }
    /** Everything on the gun except the payment, the credit and what they derive. */
    private static void kept(GameTestHelper h,ItemStack before,ItemStack after,String label){
        for(var type:List.of(DataComponents.CUSTOM_NAME,DataComponents.ENCHANTMENTS,DataComponents.CHARGED_PROJECTILES,DataComponents.DAMAGE))
            h.assertTrue(Objects.equals(before.get(type),after.get(type)),label+" changed "+type);
        var was=DriveBattery.data(before);var now=DriveBattery.data(after);
        was.remove("FlintlockProgress");now.remove("FlintlockProgress");
        h.assertTrue(was.equals(now),label+" changed other item data");
        was=PistolProgression.data(before);now=PistolProgression.data(after);
        // Frozen: the original record is evidence of earned stats and is never rewritten.
        for(String key:List.of("Id","Practice","Fittings","Treatments","CopperInvestments","MetalBonuses","MetalOffsets"))
            h.assertTrue(Objects.equals(was.get(key),now.get(key)),label+" rewrote "+key);
    }

    @GameTest(template="test_room",batch=BATCH)
    public static void everyMaterialStillGrantsItsBonusPastTheOldLimitOnBothGuns(GameTestHelper h){
        var materials=BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP);
        h.assertTrue(materials.size()>=14,"material fixture shrank to "+materials.size());
        for(String kind:GUNS)for(String state:List.of("fresh","untyped","copper"))for(var entry:materials.entrySet()){
            var metal=BuiltInRegistries.ITEM.get(entry.getKey());
            var m=entry.getValue();
            String label=kind+" "+state+" "+entry.getKey().location();
            var gun=state.equals("fresh")?fresh(kind,0):saved(h,kind+"-"+state);
            var original=gun.copy();
            int old=state.equals("fresh")?0:16;
            int paid=state.equals("copper")&&metal==Items.COPPER_INGOT?16:0;
            int price=paid==16?9:1;
            double weight=Math.pow(.8,paid);
            // Copper on the capped copper gun rounds with the 16 steps it already earned.
            double base=state.equals("copper")?OmniTool.falloff(16):0;
            var plan=step(gun,metal,price);
            var out=plan.result();
            h.assertTrue(!out.isEmpty()&&plan.materialUse()==price&&!plan.givesChange()&&ItemStack.matches(original,gun),
                label+" refused with "+plan.status()+" or changed its input");
            if(price>1)h.assertTrue(step(gun,metal,price-1).status()==ToolmakingMenu.NEEDS_MORE,label+" accepted a short payment");
            h.assertTrue(PistolProgression.investments(out)==old+1&&Metalwork.paid(out,metal)==paid+1
                &&Arrays.equals(credits(out,metal),new int[]{paid,paid+1}),label+" credit");
            // Tier, rank and base damage are unchanged at rank 0, so every difference is this one step.
            h.assertTrue(PistolProgression.tier(out)==0&&Math.abs(PistolProgression.damage(out)-PistolProgression.damage(gun)-m.damage()*weight)<1e-5
                &&out.getMaxDamage()-gun.getMaxDamage()==Math.round(24*base+2*m.durability()*weight)-Math.round(24*base)
                &&out.getEnchantmentValue()-gun.getEnchantmentValue()==Math.round(base+m.enchantability()*weight)-Math.round(base)
                &&PistolProgression.reloadTicks(out)==PistolProgression.reloadTicks(gun),label+" wrong gain "+stats(gun)+" -> "+stats(out));
            var text=quote(gun,plan,new ItemStack(metal,price));
            h.assertTrue(text.contains("Stat investments "+(old+1))&&text.contains("Damage  ")&&!text.contains("/16")&&!text.contains("core only"),
                label+" comparison "+text);
            kept(h,gun,reload(h,out,label),label);
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH)
    public static void savedGunsKeepTheirStatsAndResumeAtTheNextUnpaidStep(GameTestHelper h){
        var measured=resource("main-stats");
        for(String kind:GUNS)for(String state:SAVES){
            String label=kind+"-"+state;
            var gun=saved(h,label);
            var raw=gun.copy();
            h.assertTrue(stats(gun).equals(measured.getCompound(label)),label+" stats moved from "+measured.getCompound(label)+" to "+stats(gun));
            lines(gun);
            var refreshed=gun.copy();PistolProgression.refresh(refreshed);
            h.assertTrue(ItemStack.matches(raw,gun)&&ItemStack.matches(raw,refreshed)&&!PistolProgression.data(gun).contains("ArmorCredits"),
                label+" was rewritten by inspection or refresh");

            // mixed: three iron gains, then a core-only fourth. prepaid: three core-only diamonds. offset: two old core units, one gain.
            var metal=state.equals("prepaid")?Items.DIAMOND:state.equals("untyped")||state.equals("copper")?Items.COPPER_INGOT:Items.IRON_INGOT;
            int paid=switch(state){case "copper"->16;case "mixed"->4;case "prepaid","offset"->3;default->0;};
            h.assertTrue(Metalwork.paid(gun,metal)==paid&&PistolProgression.investments(gun)==(state.equals("offset")?5:16),label+" ledger");
            int price=Metalwork.cost(paid);
            var out=reload(h,step(gun,metal,price).result(),label);
            double gain=OmniMaterial.of(metal).damage()*Math.pow(.8,paid);
            h.assertTrue(Math.abs(PistolProgression.damage(out)-PistolProgression.damage(gun)-gain)<1e-5
                &&Arrays.equals(credits(out,metal),new int[]{paid,paid+1})&&Metalwork.bonus(out).legacy()==Metalwork.bonus(gun).legacy(),
                label+" resumed at the wrong step: "+(PistolProgression.damage(out)-PistolProgression.damage(gun))+" for "+gain);
            h.assertTrue(PistolProgression.coreItem(out)==PistolProgression.coreItem(gun),label+" changed core");
            kept(h,gun,out,label);
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH)
    public static void prepaidCoresPromoteOnceWithoutASecondStatCredit(GameTestHelper h){
        for(String kind:GUNS){
            // Paid under the old limit, before the gun had the rank.
            var gun=saved(h,kind+"-prepaid");
            h.assertTrue(lines(gun).contains("Diamond 3 paid • Core paid, needs rank 5 • Next cost 3"),kind+" pending core text\n"+lines(gun));
            double material=Metalwork.bonus(gun).damage();
            train(gun,100);
            h.assertTrue(PistolProgression.rank(gun)==5&&PistolProgression.coreItem(gun)==Items.DIAMOND
                &&Metalwork.bonus(gun).damage()==(float)material&&PistolProgression.investments(gun)==16
                &&Math.abs(PistolProgression.damage(gun)-17-material)<1e-5,kind+" promotion credited old core payments as stats");

            // Fresh gun: payments bought before the rank count once for stats and once toward the core.
            gun=fresh(kind,0);
            int[] prices={1,2,2,3};
            for(int i=0;i<4;i++){
                var plan=step(gun,Items.IRON_INGOT,64);
                h.assertTrue(plan.materialUse()==prices[i]&&plan.status()==(i<3?ToolmakingMenu.PISTOL_CORE_INVEST:ToolmakingMenu.PISTOL_CORE_RANK),
                    kind+" iron step "+i+" status "+plan.status());
                gun=plan.result();
            }
            gun=step(gun,Items.IRON_INGOT,3).result();
            h.assertTrue(PistolProgression.tier(gun)==0&&Metalwork.paid(gun,Items.IRON_INGOT)==5&&PistolProgression.investments(gun)==5,kind+" waiting core blocked its own metal");
            var before=Metalwork.bonus(gun);
            train(gun,16);
            h.assertTrue(PistolProgression.coreItem(gun)==Items.IRON_INGOT&&Metalwork.bonus(gun).equals(before)&&PistolProgression.investments(gun)==5
                &&Math.abs(PistolProgression.damage(gun)-13.4-.25*OmniTool.falloff(5))<1e-5,kind+" iron promotion changed its credits");

            // Climb the rest of the ladder past the old 16 total. A paid core never steps down.
            train(gun,180);
            for(var metal:new Item[]{item("coppermine:bronze_ingot"),item("coppermine:steel_ingot"),Items.DIAMOND,Items.NETHERITE_INGOT}){
                int units=OmniMaterial.of(metal).core().orElseThrow().units();
                for(int i=0;i<units+3;i++){
                    var was=gun;
                    var plan=step(gun,metal,64);
                    gun=plan.result();
                    h.assertTrue(plan.status()==(i<units-1?ToolmakingMenu.PISTOL_CORE_INVEST:i==units-1?ToolmakingMenu.REFORGE:ToolmakingMenu.INVEST)
                        &&(PistolProgression.coreItem(gun)==metal)==(i>=units-1)&&PistolProgression.damage(gun)>PistolProgression.damage(was),
                        kind+" "+metal+" step "+i+" status "+plan.status());
                }
            }
            double expected=18+PistolProgression.rank(gun)/5.0+.25*OmniTool.falloff(5)+.2*OmniTool.falloff(7)+.35*OmniTool.falloff(7)
                +.4*OmniTool.falloff(6)+.5*OmniTool.falloff(4);
            h.assertTrue(PistolProgression.investments(gun)==29&&Math.abs(PistolProgression.damage(gun)-expected)<1e-4
                &&step(gun,Items.IRON_INGOT,64).status()==ToolmakingMenu.INVEST&&PistolProgression.coreItem(step(gun,Items.IRON_INGOT,64).result())==Items.NETHERITE_INGOT,
                kind+" finished ladder "+stats(gun)+" expected "+expected);
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH)
    public static void eachMetalRunsOutAloneAndShiftChargesExactlyTheSameSteps(GameTestHelper h){
        for(String kind:GUNS){
            var b=new ProjectTableGameTests.Bench(h);
            b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
            var bag=b.p.getInventory();
            var menu=new ToolmakingMenu(7,bag,b.table);
            b.p.containerMenu=menu;
            var gun=saved(h,kind+"-copper");
            var first=gun;
            for(var metal:List.of(Items.COPPER_INGOT,Items.IRON_INGOT)){
                var block=metal==Items.COPPER_INGOT?Items.COPPER_BLOCK:Items.IRON_BLOCK;
                var tender=new ItemStack(ResourceCompression.tierItem(block,3)); // 9^3 blocks, 6,561 ingots
                long value=Metalwork.payment(tender).value(),spent=0;
                var expected=gun;
                int start=Metalwork.paid(gun,metal),steps=0;
                while(true){
                    int price=Metalwork.cost(start+steps);
                    var next=ToolmakingMenu.quote(expected,new ItemStack(block,64),null,true,true,false);
                    if(next.result().isEmpty()){
                        h.assertTrue(next.status()==ToolmakingMenu.NOTHING_TO_DO&&next.materialUse()==0&&!next.givesChange(),kind+" stop "+next.status());
                        break;
                    }
                    h.assertTrue(next.materialUse()*9L-next.change()==price&&Metalwork.improved(expected,next.result()),kind+" paid for nothing at "+steps);
                    expected=next.result();spent+=price;steps++;
                }
                h.assertTrue(steps>16&&steps<ToolmakingMenu.ARMOR_BATCH&&lines(expected).contains("No stat or core gain"),kind+" took "+steps+" steps of "+metal);

                menu.getSlot(ToolmakingMenu.TOOL).set(gun.copy());
                menu.getSlot(ToolmakingMenu.MATERIAL).set(tender.copy());
                if(menu.canChooseCoreWork())menu.clickMenuButton(b.p,ToolmakingMenu.CHOOSE_INVEST);
                h.assertTrue(menu.cost(true)==1&&menu.change(true)==value-spent&&ItemStack.matches(expected,menu.preview(true)),
                    kind+" Shift quote differs from single steps of "+metal);
                int buy=menu.action(true);
                h.assertTrue(menu.clickMenuButton(b.p,buy)&&!menu.clickMenuButton(b.p,buy)
                    &&!menu.getSlot(ToolmakingMenu.TOOL).hasItem()&&!menu.getSlot(ToolmakingMenu.MATERIAL).hasItem(),kind+" settlement or replay");
                int slot=bag.findSlotMatchingItem(expected);
                h.assertTrue(slot>=0&&bag.countItem(gun.getItem())==1,kind+" missing or duplicate gun");
                gun=reload(h,bag.removeItemNoUpdate(slot),kind);
                long back=0;
                for(var stack:bag.items)if(!stack.isEmpty()){
                    var pay=Metalwork.payment(stack);
                    h.assertTrue(pay!=null&&pay.item()==metal,kind+" returned "+stack);
                    back+=pay.value()*stack.getCount();
                }
                h.assertTrue(back==value-spent,kind+" lost or created metal: "+back+" of "+(value-spent));
                bag.clearContent();
            }
            // Finishing iron leaves the finished copper alone, and neither can be charged again.
            h.assertTrue(PistolProgression.investments(gun)==credits(gun,Items.COPPER_INGOT)[1]+credits(gun,Items.IRON_INGOT)[1],kind+" total");
            menu.getSlot(ToolmakingMenu.TOOL).set(gun.copy());
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_BLOCK,64));
            if(menu.canChooseCoreWork())menu.clickMenuButton(b.p,ToolmakingMenu.CHOOSE_INVEST);
            h.assertTrue(menu.status()==ToolmakingMenu.NOTHING_TO_DO&&menu.preview().isEmpty()&&menu.preview(true).isEmpty()
                &&!menu.clickMenuButton(b.p,menu.action(true))&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==64
                &&ItemStack.matches(gun,menu.getSlot(ToolmakingMenu.TOOL).getItem()),kind+" recharged finished copper");
            h.assertTrue(!step(gun,Items.GOLD_INGOT,1).result().isEmpty(),kind+" finished metals blocked gold");
            kept(h,first,gun,kind);
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH)
    public static void everyMetalFinishedStaysFiniteAndNoQuoteNamesAHitLimit(GameTestHelper h){
        for(String kind:GUNS){
            var gun=fresh(kind,400);
            // Rank 10, barrel, two Honed levels and netherite: with every metal finished, six close pellets pass the old 64 limit (#998).
            gun=ToolmakingMenu.planAtTable(gun,new ItemStack(FlintlockContent.BARREL.get()),null,false,true).result();
            gun=ToolmakingMenu.quote(gun,new ItemStack(com.simibubi.create.AllItems.POLISHED_ROSE_QUARTZ.get(),4),null,true,true,true).result();
            var metals=new ArrayList<Item>();
            BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP).keySet().stream().sorted().forEach(k->metals.add(BuiltInRegistries.ITEM.get(k)));
            // Ending on netherite keeps every earlier metal affordable and shows the last comparison near the ceiling.
            metals.remove(Items.NETHERITE_INGOT);metals.add(Items.NETHERITE_INGOT);
            double ceiling=0;
            String last="";
            for(var metal:metals){
                ceiling+=5*OmniMaterial.of(metal).damage();
                var offer=new ItemStack(metal,ToolmakingMenu.QUOTE_UNITS);
                var plan=ToolmakingMenu.quote(gun,offer,null,true,true,true);
                h.assertTrue(!plan.result().isEmpty(),kind+" "+metal+" blocked by earlier metals: "+plan.status());
                last=quote(gun,plan,offer);
                gun=plan.result();
            }
            float material=Metalwork.bonus(gun).damage();
            h.assertTrue(material>ceiling-.01&&material<=ceiling+1e-4,
                kind+" material damage "+material+" of "+ceiling);
            h.assertTrue(!last.contains("damage limit"),kind+" still quotes a hit limit\n"+last);
            reload(h,gun,kind);
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH)
    public static void aMaterialReloadInvalidatesAnOldFirearmQuote(GameTestHelper h){
        var materials=BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP);
        var key=BuiltInRegistries.ITEM.getResourceKey(Items.COPPER_INGOT).orElseThrow();
        var copper=materials.get(key);
        var changed=new OmniMaterial(copper.material(),copper.color(),copper.durability(),copper.speed(),copper.enchantability(),
            .3f,copper.armor(),copper.toughness(),copper.trait(),copper.core());
        for(String kind:GUNS){
            var b=new ProjectTableGameTests.Bench(h);
            b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
            var menu=new ToolmakingMenu(7,b.p.getInventory(),b.table);
            b.p.containerMenu=menu;
            var gun=saved(h,kind+"-copper");
            menu.getSlot(ToolmakingMenu.TOOL).set(gun.copy());
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,8));
            int stale=menu.action(true);
            try{
                materials.put(key,changed);
                h.assertTrue(!menu.clickMenuButton(b.p,stale)&&ItemStack.matches(gun,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                    &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8,kind+" sold an outdated quote");
                int now=menu.action(true);
                h.assertTrue(now!=stale&&menu.clickMenuButton(b.p,now),kind+" did not requote");
            }finally{materials.put(key,copper);}
        }
        h.succeed();
    }

    @GameTest(template="works_lot",timeoutTicks=100,batch=BATCH)
    public static void aCappedSaveFiresItsOldRoundAndReloadsAfterNewInvestment(GameTestHelper h){
        for(String kind:GUNS){
            boolean shotgun=kind.equals("shotgun");
            var gun=saved(h,kind+"-mixed");
            int rounds=FlintlockPistol.rounds(gun),reload=PistolProgression.reloadTicks(gun);
            float before=PistolProgression.damage(gun);
            h.assertTrue(rounds==(shotgun?2:1),kind+" loaded fixture");
            gun=step(gun,Items.GOLD_INGOT,1).result();
            gun=step(gun,item("coppermine:steel_ingot"),1).result();
            h.assertTrue(FlintlockPistol.rounds(gun)==rounds&&PistolProgression.reloadTicks(gun)==reload
                &&Math.abs(PistolProgression.damage(gun)-before-.47)<1e-5,kind+" investment changed the chamber, reload or damage");
            // Fitting rules stay apart on a gun past the old limit.
            var foreign=shotgun?FlintlockContent.MAGAZINE.get():FlintlockContent.DOUBLE_BARREL.get();
            h.assertTrue(PistolProgression.plan(gun,new ItemStack(foreign),false).status()==ToolmakingMenu.PISTOL_WRONG_GUN,kind+" fitting rules");

            var player=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Investor"+(shotgun?"2":"1")));
            var at=h.absolutePos(new BlockPos(shotgun?18:6,2,1));
            player.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
            player.setShiftKeyDown(false);player.setNoGravity(true);player.setGameMode(GameType.SURVIVAL);player.setYRot(0);player.setXRot(0);
            player.setItemInHand(InteractionHand.MAIN_HAND,gun);
            player.getInventory().setItem(1,new ItemStack(FlintlockContent.CARTRIDGE.get(),2));
            var zombie=EntityType.ZOMBIE.create(h.getLevel());
            zombie.setPos(at.getX()+.5,at.getY(),at.getZ()+3.5);
            zombie.setNoAi(true);zombie.setNoGravity(true);zombie.setPersistenceRequired();
            zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);zombie.setHealth(200);
            h.assertTrue(h.getLevel().addFreshEntity(zombie),"target");
            for(int i=0;i<FlintlockPistol.SHOT_ANIMATION_TICKS;i++)player.getCooldowns().tick();
            float expected=(PistolProgression.damage(gun)+FlintlockRound.IRON.bonus)*(shotgun?ClockworkShotgun.PELLETS*ClockworkShotgun.PELLET_SHARE:1);
            h.assertTrue(player.gameMode.useItem(player,player.level(),gun,InteractionHand.MAIN_HAND).consumesAction(),kind+" did not fire");
            for(var shot:h.getLevel().getEntitiesOfClass(FlintlockShot.class,player.getBoundingBox().inflate(6)))
                for(int i=0;i<20&&!shot.isRemoved();i++)shot.tick();
            h.assertTrue(Math.abs(200-zombie.getHealth()-expected)<.01&&FlintlockPistol.rounds(gun)==rounds-1
                &&gun.getDamageValue()-123<=1&&player.getInventory().getItem(1).getCount()==2,
                kind+" shot dealt "+(200-zombie.getHealth())+" of "+expected+", rounds "+FlintlockPistol.rounds(gun));

            // An ordinary timed reload seats one paid round at the unchanged speed.
            zombie.discard();
            player.setShiftKeyDown(shotgun);
            for(int i=0;i<FlintlockPistol.SHOT_ANIMATION_TICKS;i++)player.getCooldowns().tick();
            player.gameMode.useItem(player,player.level(),gun,InteractionHand.MAIN_HAND);
            h.assertTrue(player.isUsingItem(),kind+" reload did not start");
            for(int i=0;i<reload;i++)player.doTick();
            player.releaseUsingItem();
            h.assertTrue(FlintlockPistol.rounds(gun)==rounds&&player.getInventory().getItem(1).getCount()==1,kind+" reload after investment");
        }
        h.succeed();
    }
}
