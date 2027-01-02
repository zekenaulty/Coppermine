package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorHistoryGameTests {
    private static final String IRON="minecraft:iron_ingot", STEEL="coppermine:steel_ingot", DIAMOND="minecraft:diamond";

    // Boot A, #740 at ec75be7fc9b593b65bd22e98dd6c90325f54a2f0, docs/evidence/armor-history-740/receipts/items.
    static ItemStack fixture(GameTestHelper h,String name) {
        String path="/fixtures/coppermine/armor-740/"+name+".snbt";
        try(var in=ArmorHistoryGameTests.class.getResourceAsStream(path)){
            if(in==null)throw new AssertionError("missing "+path);
            var tag=TagParser.parseTag(new String(in.readAllBytes(),StandardCharsets.UTF_8));
            var access=h.getLevel().registryAccess();
            var piece=ItemStack.parse(access,tag.copy()).orElseThrow();
            h.assertTrue(tag.equals(piece.save(access))&&piece.is(EquipmentContent.CHEST.get())
                &&piece.getCount()==1,name+" changed on first load");
            return piece;
        }catch(IOException|CommandSyntaxException ex){throw new AssertionError(path,ex);}
    }

    private static ItemStack reload(GameTestHelper h,ItemStack piece,String name) {
        var access=h.getLevel().registryAccess();
        var raw=piece.save(access);
        var loaded=ItemStack.parse(access,raw.copy()).orElseThrow();
        h.assertTrue(raw.equals(loaded.save(access))&&ItemStack.matches(piece,loaded),name+" changed on reload");
        return loaded;
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void historicalCorePaymentsNeverBecomeFreeStatSteps(GameTestHelper h) {
        var ids=new HashSet<UUID>();
        var access=h.getLevel().registryAccess();
        for(String name:List.of("unpaid","iron","steel","prepaid","direct","both","legacy")){
            var piece=fixture(h,name);
            var raw=piece.save(access);
            var old=EquipmentProgress.data(piece);
            boolean legacy=name.equals("legacy"),iron=legacy||name.equals("iron")||name.equals("both");
            boolean diamond=name.equals("prepaid")||name.equals("both");
            int max=legacy?615:605;
            double armor=legacy?.54:.61;
            var paid=new CompoundTag();
            paid.putInt("coppermine:tin_ingot",10);
            paid.putInt("create:zinc_ingot",10);
            paid.putInt("create:brass_ingot",9);
            var typed=paid.copy();
            typed.putInt(IRON,legacy?2:3);
            paid.putInt(IRON,iron?4:3);
            if(diamond)paid.putInt(DIAMOND,3);
            if(name.equals("steel"))paid.putInt(STEEL,4);
            h.assertTrue(old.hasUUID("Id")&&ids.add(old.getUUID("Id"))&&old.getInt("Units")==32
                &&old.getCompound("Investments").equals(paid)&&old.getCompound("MetalBonuses").equals(typed)
                &&old.getCompound("MetalOffsets").getInt(IRON)==(legacy?1:0),name+" original ledgers");
            h.assertTrue(Metalwork.bonus(piece).legacy()==(legacy?1:0)&&piece.getMaxDamage()==max
                &&Math.abs(EquipmentProgress.armorBonus(piece)-armor)<1e-6&&EquipmentProgress.toughnessBonus(piece)==0
                &&piece.getEnchantmentValue()==30&&Metalwork.core(piece)==Items.COPPER_INGOT,name+" original stats");

            var offer=new ItemStack(Items.IRON_INGOT,3);
            var quote=ToolmakingMenu.planAtTable(piece,offer,null,false,true);
            h.assertTrue(raw.equals(piece.save(access))&&offer.getCount()==3,name+" quote mutated inputs");
            if(iron){
                // The fourth iron purchase was core-only. The fifth earns the curve from 4 to 5, never 3 to 4 or both.
                h.assertTrue(!quote.result().isEmpty()&&quote.materialUse()==3&&!quote.givesChange(),name+" fifth price");
                var upgraded=reload(h,quote.result(),name);
                var now=EquipmentProgress.data(upgraded);
                var next=paid.copy();
                next.putInt(IRON,5);
                h.assertTrue(now.getCompound("Investments").equals(next)&&Metalwork.paid(upgraded,Items.IRON_INGOT)==5
                    &&now.getUUID("Id").equals(old.getUUID("Id"))&&now.getCompound("MetalOffsets").equals(old.getCompound("MetalOffsets"))
                    &&Metalwork.bonus(upgraded).legacy()==(legacy?1:0),name+" lost history or identity");
                h.assertTrue(Math.abs(EquipmentProgress.armorBonus(upgraded)-armor-.25*.03)<1e-6
                    &&upgraded.getMaxDamage()==max+13&&upgraded.getEnchantmentValue()==30
                    &&EquipmentProgress.toughnessBonus(upgraded)==0,name+" wrong repeat or retroactive credit");
            }

            // Independently train the original. Only practice, earned core and rank durability may change.
            var trained=piece.copy();
            var expected=old.copy();
            for(int rank:new int[]{2,4}){
                EquipmentProgress.experience(trained,"Travel",rank==2?64:192);
                trained=reload(h,trained,name);
                int tier=diamond&&rank==4?2:iron||name.equals("steel")?1:0;
                expected.putLong("Travel",16L*rank*rank);
                expected.putInt("TravelRemainder",0);
                if(tier>0){
                    expected.putInt("CoreTier",tier);
                    expected.putString("Core",tier==2?DIAMOND:iron?IRON:STEEL);
                }
                h.assertTrue(EquipmentProgress.data(trained).equals(expected)&&EquipmentProgress.rank(trained)==rank
                    &&trained.getMaxDamage()==max+12*rank&&trained.getEnchantmentValue()==30
                    &&Math.abs(EquipmentProgress.armorBonus(trained)-armor-.05*rank)<1e-6
                    &&Math.abs(EquipmentProgress.toughnessBonus(trained)-.4*tier)<1e-6,name+" rank "+rank+" rewrote history");
            }
            h.assertTrue(raw.equals(piece.save(access)),name+" altered original");
        }
        h.succeed();
    }
}
