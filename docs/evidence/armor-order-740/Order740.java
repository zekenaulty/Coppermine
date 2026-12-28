package dev.zythis.coppermine;

import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.EquipmentProgress.*;
import static dev.zythis.coppermine.ToolmakingMenu.*;

/** Offline GameTest overlay, installed only in a clean export of the pinned candidate. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class Order740 {
    static final Path ROOT=Path.of("order740");
    static final List<String> ROWS=new ArrayList<>();
    static final List<String> STATES=new ArrayList<>();
    static final List<Item> ALL=new ArrayList<>();
    static String route;
    static UUID id;
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(route+" "+why);}
    static String key(Item item){return BuiltInRegistries.ITEM.getKey(item).toString();}
    static Item item(String name){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name)).orElseThrow();}
    static ItemStack reload(GameTestHelper h,ItemStack s){
        var access=h.getLevel().registryAccess();
        var tag=s.save(access);
        var out=ItemStack.parse(access,tag.copy()).orElseThrow();
        check(id.equals(data(out).getUUID("Id"))&&ItemStack.matches(s,out)&&tag.equals(out.save(access)),"reload");
        return out;
    }
    static void save(GameTestHelper h,String label,ItemStack s){
        var raw=NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE,s.save(h.getLevel().registryAccess()));
        STATES.add(route+"\t"+label+"\t"+raw);
    }
    static ItemStack prepare(GameTestHelper h,String origin){
        if(origin.equals("prepaid")||origin.equals("both")){
            var s=ArmorHistoryGameTests.fixture(h,origin);
            id=data(s).getUUID("Id");
            save(h,"historic",s);
            var old=Metalwork.history(s);
            for(int n:new int[]{64,192,2048}){
                experience(s,"Protection",n);
                s=reload(h,s);
                check(Metalwork.history(s).equals(old)&&units(s)==32,"paid twice");
                save(h,"rank"+rank(s),s);
            }
            return s;
        }
        var s=new ItemStack(EquipmentContent.CHEST.get());
        id=new UUID(740,7401);
        var tag=data(s);tag.putUUID("Id",id);write(s,tag);
        experience(s,"Protection",2304);
        var mixed=new ArrayList<Item>();
        for(String pair:List.of("minecraft:iron_ingot 4","minecraft:diamond 3","coppermine:steel_ingot 2",
                "minecraft:netherite_ingot 1","minecraft:copper_ingot 4","coppermine:tin_ingot 4",
                "create:andesite_alloy 4","coppermine:rose_gold_ingot 4","create:brass_ingot 4","create:zinc_ingot 2")){
            String[] parts=pair.split(" ");
            mixed.addAll(Collections.nCopies(Integer.parseInt(parts[1]),item(parts[0])));
        }
        if(origin.equals("fullreverse"))Collections.reverse(mixed);
        for(var metal:mixed)s=offer(s,metal,0,false);
        check(units(s)==32&&s.getMaxDamage()==1299,"mixed");
        return reload(h,s);
    }
    static void refused(Plan step,int why){
        check(step.result().isEmpty()&&step.status()==why&&step.materialUse()==0&&!step.givesChange(),"refusal "+step.status());
    }
    // Compare a Shift offer with legal consecutive singles from the same stock on a copy.
    // Commit only one step to a cyclic path, or exactly the quoted result to a Shift path.
    static ItemStack offer(ItemStack s,Item metal,int pass,boolean shift){
        int before=Metalwork.paid(s,metal);
        check(rank(s)==12&&!s.isDamaged()&&before<126,"fixture");
        var stock=new ItemStack(metal,64);
        var copy=s.copy();
        var bulk=quote(s,stock,null,true,true,true);
        ItemStack cursor=s,first=s;
        int count=0,left=64,price=1+(before+1)/2;
        while(left>0){
            var part=new ItemStack(metal,left);
            var old=cursor.copy();
            var one=planAtTable(cursor,part,null,true,true);
            int paid=before+count;
            int cost=1+(paid+1)/2;
            check(ItemStack.matches(old,cursor)&&part.getCount()==left,"mutated");
            if(one.result().isEmpty()){
                check(one.status()==NOTHING_TO_DO||one.status()==NEEDS_MORE&&left<cost,"stop "+one.status());
                refused(one,one.status());
                break;
            }
            var next=one.result();
            boolean core=Metalwork.candidate(cursor,metal)&&paid<OmniMaterial.of(metal).core().orElseThrow().units();
            check(left>=cost&&one.materialUse()==cost&&!one.givesChange()&&id.equals(data(next).getUUID("Id"))
                &&Metalwork.paid(next,metal)==paid+1&&(Metalwork.improved(cursor,next)||core),"single "+key(metal));
            if(count==0)first=next;
            count++;left-=cost;cursor=next;
        }
        check(ItemStack.matches(copy,s)&&stock.getCount()==64,"changed offer");
        if(count==0)refused(bulk,NOTHING_TO_DO);
        else check(bulk.materialUse()==64-left&&!bulk.givesChange()&&ItemStack.matches(cursor,bulk.result()),"Shift");
        var result=shift&&count>0?bulk.result():first;
        int spent=count==0?0:shift?64-left:price;
        var b=Metalwork.bonus(result);
        ROWS.add(String.join(" ",route,""+pass,""+ALL.indexOf(metal),""+before,""+count,""+(64-left),
            ""+spent,""+units(result),""+result.getMaxDamage(),""+result.getEnchantmentValue(),""+b.armor(),
            ""+b.toughness(),""+armorBonus(result),""+toughnessBonus(result),""+coreTier(result)));
        return result;
    }
    static void exercise(GameTestHelper h,String origin,boolean shift){
        route=origin+(shift?"-shift":"-single");
        ItemStack s=prepare(h,origin);
        save(h,"start",s);
        var order=new ArrayList<>(ALL);
        if(origin.contains("reverse"))Collections.reverse(order);
        for(int round=1;round<=64;round++){
            var before=s.copy();
            for(Item metal:order)s=offer(s,metal,round,shift);
            s=reload(h,s);
            if(!ItemStack.matches(before,s))continue;
            save(h,"end",s);
            Collections.reverse(order);
            for(int n=0;n<2;n++){
                for(Item metal:order)s=offer(s,metal,-1-n,shift);
                s=reload(h,s);
                check(ItemStack.matches(s,before),"renewed after stop");
                Collections.reverse(order);
            }
            save(h,"rechecked",s);
            return;
        }
        throw new AssertionError("unbounded");
    }
    @GameTest(template="test_room",batch="foundry_armor_order",timeoutTicks=240)
    public static void compareOrders(GameTestHelper h) throws Exception {
        check(Files.isDirectory(ROOT)&&!Files.isSymbolicLink(ROOT)&&!Files.exists(ROOT.resolve("turns.rows")),"export");
        check(CopperlineConfig.investBaseCost()==1&&CopperlineConfig.investCostGrowth()==.5
            &&CopperlineConfig.investFalloff()==.8&&CopperlineConfig.gearArmorCap()==2,"terms");
        BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP).keySet().stream().map(k->item(k.location().toString()))
            .sorted(Comparator.comparing(Order740::key)).forEach(ALL::add);
        check(ALL.size()==14,"material list "+ALL.size());
        for(String name:List.of("forward","reverse","fullreverse","prepaid","both"))
            for(boolean shift:new boolean[]{false,true})exercise(h,name,shift);
        Files.write(ROOT.resolve("materials.txt"),ALL.stream().map(Order740::key).toList(),StandardOpenOption.CREATE_NEW);
        Files.write(ROOT.resolve("states.tsv"),STATES,StandardOpenOption.CREATE_NEW);
        Files.write(ROOT.resolve("turns.rows"),ROWS,StandardOpenOption.CREATE_NEW);
        h.succeed();
    }
}
