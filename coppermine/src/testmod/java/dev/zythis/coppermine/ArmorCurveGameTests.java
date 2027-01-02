package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

/** The #1007 armor curve: what each compressed block buys, what older pieces keep, and what real hits take. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorCurveGameTests {
    private static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);

    private static Item pieceFor(EquipmentSlot slot){
        return switch(slot){
            case HEAD->EquipmentContent.HELMET.get();
            case CHEST->EquipmentContent.CHEST.get();
            case LEGS->EquipmentContent.LEGS.get();
            default->EquipmentContent.BOOTS.get();
        };
    }
    /** Shift-buys with one block of this tier until the bench stops, paying only for what each batch used. */
    private static ItemStack spend(ItemStack piece,Item block,int tier){
        long left=Metalwork.payment(new ItemStack(ResourceCompression.tierItem(block,tier))).value();
        for(int batch=0;batch<4&&left>0;batch++){
            // Offer no more than the remaining value, in the same family.
            ItemStack best=null;
            for(var part:Metalwork.change(new ItemStack(block),left))if(best==null||value(part)>value(best))best=part;
            var plan=ToolmakingMenu.quote(piece,best,null,true,true,true);
            if(plan.result().isEmpty())return piece;
            left-=Metalwork.payment(best).value()*plan.materialUse()-plan.change();
            piece=plan.result();
        }
        return piece;
    }
    private static long value(ItemStack stack){return Metalwork.payment(stack).value()*stack.getCount();}

    @GameTest(template="test_room",batch="armor_investment")
    public static void eachCompressionTierBuysARisingShareOfTheCurve(GameTestHelper h){
        int[] steps={4,16,52,160};
        double[] weights={.08,.44,1.88,8.36};
        double last=0,slope=0;
        for(int tier=0;tier<4;tier++){
            var offer=new ItemStack(ResourceCompression.tierItem(Items.IRON_BLOCK,tier));
            var plan=ToolmakingMenu.quote(new ItemStack(EquipmentContent.CHEST.get()),offer,null,true,true,true);
            double armor=EquipmentProgress.armorBonus(plan.result());
            h.assertTrue(plan.materialUse()==1&&plan.change()==1&&Metalwork.paid(plan.result(),Items.IRON_INGOT)==steps[tier]
                &&Math.abs(armor-.25*weights[tier])<1e-6,"tier "+tier+" block bought "+Metalwork.paid(plan.result(),Items.IRON_INGOT)+" steps, "+armor);
            double per=(armor-last)/(steps[tier]-(tier==0?0:steps[tier-1]));
            h.assertTrue(per>slope,"steps stopped growing at tier "+tier);
            last=armor;slope=per;
        }
        // The long tail ends at one tier IV block, across the 256-step batch limit, and then refuses for free.
        var whole=spend(new ItemStack(EquipmentContent.CHEST.get()),Items.IRON_BLOCK,4);
        var more=ToolmakingMenu.quote(whole,new ItemStack(Items.IRON_BLOCK,64),null,true,true,true);
        h.assertTrue(Metalwork.paid(whole,Items.IRON_INGOT)==484&&Math.abs(EquipmentProgress.armorBonus(whole)-2.9)<1e-6
            &&more.result().isEmpty()&&more.status()==ToolmakingMenu.NOTHING_TO_DO&&more.materialUse()==0,"tier IV finish");
        h.succeed();
    }

    /** The reported helmet: Mark II, iron core, 229 defense and 218 exploration XP. Payment history is assumed uninterrupted. */
    private static ItemStack reportedHelmet(){
        var helmet=new ItemStack(EquipmentContent.HELMET.get());
        var data=EquipmentProgress.data(helmet);
        data.putLong("Protection",229);data.putLong("Travel",218);
        var paid=new CompoundTag();var credits=new CompoundTag();
        Map.of("minecraft:copper_ingot",76,"minecraft:iron_ingot",48,"create:zinc_ingot",15,"minecraft:quartz",1)
            .forEach((id,count)->{paid.putInt(id,count);credits.putIntArray(id,new int[]{0,count});});
        data.put("Investments",paid);data.put("ArmorCredits",credits);
        EquipmentProgress.write(helmet,data);
        EquipmentProgress.promoteEarnedCore(helmet);EquipmentProgress.refreshDurability(helmet);
        return helmet;
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void armorEarnedEarlierKeepsItsValueAndContinuesFromItsPaidStep(GameTestHelper h){
        var helmet=reportedHelmet();
        var access=h.getLevel().registryAccess();
        var raw=helmet.save(access);
        h.assertTrue(EquipmentProgress.rank(helmet)==5&&EquipmentProgress.units(helmet)==140&&Metalwork.core(helmet)==Items.IRON_INGOT
            &&helmet.getMaxDamage()==608&&helmet.getEnchantmentValue()==28
            &&Math.abs(EquipmentProgress.armorBonus(helmet)-1.75)<1e-4&&Math.abs(EquipmentProgress.toughnessBonus(helmet)-.4)<1e-6,
            "reported helmet lost earned stats: "+helmet.getMaxDamage()+" durability, "+helmet.getEnchantmentValue()+" enchantability, +"
                +EquipmentProgress.armorBonus(helmet));
        var lines=new ArrayList<Component>();
        EquipmentGuide.history(helmet,lines);EquipmentProgress.tooltip(helmet,lines);
        String text=String.join("\n",lines.stream().map(Component::getString).toList());
        for(var expected:List.of("2 base + 1.75/3.75 bonus","About 1,520 spent","About 624 spent","Next cost 25 → +0.01 armor","Next cost 39 → +0.003 armor","No stat or core gain"))
            h.assertTrue(text.contains(expected),"missing '"+expected+"' in\n"+text);
        h.assertTrue(raw.equals(helmet.save(access)),"inspection edited the piece");

        var next=ToolmakingMenu.planAtTable(helmet,new ItemStack(Items.IRON_INGOT,25),null,true,true);
        var loaded=ItemStack.parse(access,next.result().save(access)).orElseThrow();
        var data=EquipmentProgress.data(loaded);
        h.assertTrue(next.materialUse()==25&&Math.abs(EquipmentProgress.armorBonus(loaded)-EquipmentProgress.armorBonus(helmet)-.01)<1e-6
            &&java.util.Arrays.equals(ArmorInvestments.credits(data).getIntArray("minecraft:iron_ingot"),new int[]{0,48})
            &&java.util.Arrays.equals(ArmorInvestments.growth(data).getIntArray("minecraft:iron_ingot"),new int[]{48,49})
            &&EquipmentProgress.units(loaded)==141,"step 49 must use its own position once");
        // Zinc adds no armor. Its durability ran out before and still costs nothing.
        h.assertTrue(ToolmakingMenu.quote(helmet,new ItemStack(item("create:zinc_ingot"),64),null,true,true,true).result().isEmpty(),"zinc reopened");
        h.succeed();
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void brokenMilestonesNeverReplaceTheCurve(GameTestHelper h){
        h.assertTrue(ArmorCurve.parse(ArmorCurve.DEFAULT)!=null&&ArmorCurve.parse(List.of()).weight(50)==0,"valid curves");
        for(var bad:List.of(List.of("4:1","4:2"),List.of("9:1","4:2"),List.of("4:2","9:1"),List.of("4:1","9:1"),List.of("4"),List.of("x:1"),List.of("4:NaN")))
            h.assertTrue(ArmorCurve.parse(bad)==null,"accepted "+bad);
        var before=List.copyOf(CopperlineConfig.armorMilestones());
        var chest=new ItemStack(EquipmentContent.CHEST.get());
        var terms=ArmorInvestments.terms(chest,new ItemStack(Items.IRON_INGOT));
        try{
            CopperlineConfig.ARMOR_MILESTONES.set(List.of("10:5"));
            h.assertTrue(!terms.equals(ArmorInvestments.terms(chest,new ItemStack(Items.IRON_INGOT))),"an open quote survived a new curve");
            var one=ToolmakingMenu.planAtTable(chest,new ItemStack(Items.IRON_INGOT),null,true,true).result();
            h.assertTrue(Math.abs(EquipmentProgress.armorBonus(one)-.125)<1e-6,"custom curve ignored");
            CopperlineConfig.ARMOR_MILESTONES.set(List.of("9:5","4:6"));
            h.assertTrue(Math.abs(EquipmentProgress.armorBonus(one)-.005)<1e-6,"bad curve must fall back to the default");
        }finally{CopperlineConfig.ARMOR_MILESTONES.set(before);}
        h.assertTrue(terms.equals(ArmorInvestments.terms(chest,new ItemStack(Items.IRON_INGOT))),"curve not restored");
        h.succeed();
    }

    private record Suit(String name,int rank,int plates,int iron,int steel,int copper,int diamond,int netherite){
        ItemStack piece(EquipmentSlot slot){
            var stack=new ItemStack(pieceFor(slot));
            EquipmentProgress.experience(stack,"Protection",(int)EquipmentProgress.experienceForRank(rank));
            for(int i=0;i<plates;i++)stack=EquipmentProgress.plan(stack,new ItemStack(EquipmentContent.PLATE.get()),false).result();
            if(iron>=0)stack=spend(stack,Items.IRON_BLOCK,iron);
            if(steel>=0)stack=spend(stack,item("coppermine:steel_block"),steel);
            if(copper>=0)stack=spend(stack,Items.COPPER_BLOCK,copper);
            if(diamond>=0)stack=spend(stack,Items.DIAMOND_BLOCK,diamond);
            if(netherite>=0)stack=spend(stack,Items.NETHERITE_BLOCK,netherite);
            return stack;
        }
    }
    // Compression tier of each metal spent on every piece. -1 buys none.
    private static final List<Suit> SUITS=List.of(
        new Suit("starter",0,0,-1,-1,-1,-1,-1),new Suit("one block",2,0,0,-1,-1,-1,-1),
        new Suit("tier II",8,1,2,2,2,-1,-1),new Suit("industrial",12,2,3,3,-1,-1,-1),new Suit("endgame",12,3,3,3,3,1,1));

    private static ServerPlayer wearer(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"ArmorCurve"));
        p.setGameMode(GameType.SURVIVAL);p.setNoGravity(true);
        var at=h.absolutePos(new BlockPos(3,4,3));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);p.setHealth(100);
        return p;
    }
    private static void wear(ServerPlayer p,Map<EquipmentSlot,ItemStack> pieces){
        for(var slot:SLOTS){
            var old=p.getItemBySlot(slot);
            if(!old.isEmpty())old.forEachModifier(slot,(key,m)->{var a=p.getAttribute(key);if(a!=null)a.removeModifier(m.id());});
            p.setItemSlot(slot,pieces.get(slot));
            pieces.get(slot).forEachModifier(slot,(key,m)->{var a=p.getAttribute(key);if(a!=null)a.addOrUpdateTransientModifier(m);});
        }
    }

    /** Real hits through the server's damage pipeline. The log lines are the live table for #1007. */
    @GameTest(template="test_room",batch="armor_investment")
    public static void investmentPastAFullBarSurvivesMoreHeavyHits(GameTestHelper h){
        var p=wearer(h);
        // Let the native spawn protection run out.
        for(int i=0;i<61;i++)p.tick();
        var mob=EntityType.ZOMBIE.create(h.getLevel());
        mob.setPos(p.position().add(1,0,0));mob.setNoAi(true);
        var source=h.getLevel().damageSources().mobAttack(mob);
        var taken=new java.util.HashMap<String,double[]>();
        int[] hits={4,10,20,30,50};
        for(var suit:SUITS){
            var pieces=new java.util.EnumMap<EquipmentSlot,ItemStack>(EquipmentSlot.class);
            for(var slot:SLOTS)pieces.put(slot,suit.piece(slot));
            var row=new double[hits.length];
            int wear=0;
            for(int i=0;i<hits.length;i++){
                var fresh=new java.util.EnumMap<EquipmentSlot,ItemStack>(EquipmentSlot.class);
                pieces.forEach((slot,stack)->fresh.put(slot,stack.copy()));
                wear(p,fresh);
                p.setHealth(100);p.invulnerableTime=0;
                h.assertTrue(p.hurt(source,hits[i]),"hit "+hits[i]+" did not land on "+suit.name());
                row[i]=100-p.getHealth();
                double expected=EquipmentGuide.taken(hits[i],p.getArmorValue(),p.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
                h.assertTrue(Math.abs(row[i]-expected)<.01,suit.name()+" took "+row[i]+" of "+hits[i]+", preview says "+expected);
                if(hits[i]==30)wear=fresh.get(EquipmentSlot.CHEST).getDamageValue();
            }
            taken.put(suit.name(),row);
            LogUtils.getLogger().info("ARMOR_CURVE {} armor={} toughness={} taken 4/10/20/30/50={} chest wear at 30={}",suit.name(),
                String.format(Locale.ROOT,"%.2f",p.getAttributeValue(Attributes.ARMOR)),
                String.format(Locale.ROOT,"%.2f",p.getAttributeValue(Attributes.ARMOR_TOUGHNESS)),
                java.util.Arrays.stream(row).mapToObj(v->String.format(Locale.ROOT,"%.2f",v)).toList(),wear);
        }
        double industrial=taken.get("industrial")[3],end=taken.get("endgame")[3],starter=taken.get("starter")[3];
        // Both suits show a full bar. A 20-health player survives one 30-damage hit in the first and three in the second.
        h.assertTrue(p.getArmorValue()==27&&starter>20&&Math.ceil(20/end)>Math.ceil(20/industrial)
            &&end>=6-.01,"late investment did not change hits survived: "+industrial+" then "+end);
        h.succeed();
    }
}
