package dev.zythis.coppermine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Offline-only overlay, installed in a fresh test export. One side per process. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorPairs740 {
    private static final Path root=Path.of("pairs740");
    private static final Path output=root.resolve("pairs.tsv");
    private static final Path source=root.resolve("baseline.tsv");

    private static String id(Item item){return BuiltInRegistries.ITEM.getKey(item).toString();}
    private static void check(boolean ok,String row){if(!ok)throw new AssertionError(row);}
    private static String visual(ItemStack s){
        var state=ArmorAppearance.of(s);
        return String.join("\t",id(s.getItem()),Integer.toString(EquipmentProgress.rank(s)),
            EquipmentProgress.stageName(s),id(Metalwork.core(s)),Integer.toHexString(ArmorAppearance.coreColor(s)),
            String.join(",",state.parts()),ArmorAppearance.texture(s).toString(),
            Integer.toString(s.getDamageValue()),Integer.toString(s.getMaxDamage()));
    }
    private static String encode(GameTestHelper h,String key,ItemStack stack) throws Exception {
        var access=h.getLevel().registryAccess();
        var raw=stack.save(access);
        String before=visual(stack);
        var copy=ItemStack.parse(access,TagParser.parseTag(raw.toString())).orElseThrow();
        check(ItemStack.matches(stack,copy)&&raw.equals(copy.save(access))&&before.equals(visual(copy)),key);
        return key+"\t"+before+"\t"+raw;
    }
    private static ItemStack load(GameTestHelper h,String raw){
        try{return ItemStack.parse(h.getLevel().registryAccess(),TagParser.parseTag(raw)).orElseThrow();}
        catch(Exception e){throw new AssertionError(e);}
    }

    private static List<String> before(GameTestHelper h) throws Exception {
        List<String> rows=new ArrayList<>();
        var types=List.of(EquipmentContent.HELMET.get(),EquipmentContent.CHEST.get(),EquipmentContent.LEGS.get(),EquipmentContent.BOOTS.get());
        var bronze=BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:bronze_ingot"));
        var steel=BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:steel_ingot"));
        var cores=List.of(Items.COPPER_INGOT,bronze,steel,Items.IRON_INGOT,Items.DIAMOND,Items.NETHERITE_INGOT);
        var fit=List.of(EquipmentContent.PLATE.get(),EquipmentContent.LINING.get(),EquipmentContent.DAMPER.get());
        for(int rank:new int[]{2,4,6,9,12})for(var core:cores){
            var spec=OmniMaterial.of(core).core().orElseThrow();
            if(rank<spec.tier()*2)continue;
            for(boolean fitted:List.of(false,true))for(boolean worn:List.of(false,true))for(var type:types){
                String key="r"+rank+"-"+OmniMaterial.of(core).material()+(fitted?"-fit":"-plain")
                    +(worn?"-worn":"-ready")+"-"+id(type).split(":")[1];
                var piece=new ItemStack(type);
                var data=EquipmentProgress.data(piece);
                data.putUUID("Id",new UUID(740,rows.size()+1));
                EquipmentProgress.write(piece,data);
                EquipmentProgress.experience(piece,"Protection",(int)EquipmentProgress.experienceForRank(rank));
                for(int i=0;i<spec.units();i++)piece=EquipmentProgress.plan(piece,new ItemStack(core,64),true).result();
                if(fitted)for(var part:fit.subList(0,Math.min(3,EquipmentProgress.slots(piece))))
                    piece=EquipmentProgress.plan(piece,new ItemStack(part),false).result();
                piece.setDamageValue(worn?piece.getMaxDamage()-1:17);
                check(piece.is(type)&&Metalwork.core(piece)==core&&EquipmentProgress.rank(piece)==rank
                    &&EquipmentProgress.worn(piece)==worn&&EquipmentProgress.usedSlots(piece)==(fitted?Math.min(3,1+rank/3):0),key);
                rows.add(encode(h,key,piece));
            }
        }
        for(String name:List.of("unpaid","iron","steel","prepaid","direct","both","legacy")){
            var piece=load(h,Files.readString(root.resolve(name+".snbt")));
            rows.add(encode(h,"history-"+name,piece));
            if(name.equals("unpaid")){
                EquipmentProgress.experience(piece,"Protection",64);
                check(Metalwork.core(piece)==Items.COPPER_INGOT&&Metalwork.paid(piece,Items.IRON_INGOT)==3,name);
                rows.add(encode(h,"promotion",piece));
            }
        }
        return rows;
    }

    private static List<String> after(GameTestHelper h) throws Exception {
        List<String> rows=new ArrayList<>();
        for(String line:Files.readAllLines(source)){
            String[] cells=line.split("\t");
            var key=cells[0];
            var piece=load(h,cells[10]);
            check(encode(h,key,piece).equals(line),key+" initial load");
            boolean promote=key.equals("promotion");
            var item=promote?Items.IRON_INGOT:Items.GOLD_INGOT;
            int price=promote?3:1;
            var step=ToolmakingMenu.planAtTable(piece,new ItemStack(item,price),null,true,true);
            var result=step.result();
            check(step.materialUse()==price&&!step.givesChange()&&!result.isEmpty()
                &&Metalwork.paid(result,item)==Metalwork.paid(piece,item)+1
                &&EquipmentProgress.units(result)==EquipmentProgress.units(piece)+1
                &&EquipmentProgress.identity(result).equals(EquipmentProgress.identity(piece))
                &&encode(h,key,piece).equals(line),key+" purchase");
            if(promote){
                check(Metalwork.core(result)==Items.IRON_INGOT&&ArmorAppearance.coreColor(result)!=ArmorAppearance.coreColor(piece)
                    &&ArmorAppearance.of(result).equals(ArmorAppearance.of(piece))
                    &&ArmorAppearance.texture(result).equals(ArmorAppearance.texture(piece))
                    &&result.getDamageValue()==piece.getDamageValue(),key);
            }else check(visual(piece).equals(visual(result))&&result.getEnchantmentValue()==piece.getEnchantmentValue()+4,key);
            rows.add(encode(h,key,result));
        }
        return rows;
    }

    @GameTest(template="test_room",batch="foundry_armor_pairs")
    public static void foundryArmorPairs(GameTestHelper h) throws Exception {
        check(Files.isDirectory(root)&&!Files.isSymbolicLink(root)&&!Files.exists(output),"fresh fixture required");
        var rows=Files.exists(source)?after(h):before(h);
        check(rows.size()==440,"pair count "+rows.size());
        Files.write(output,rows,StandardOpenOption.CREATE_NEW);
        h.succeed();
    }
}
