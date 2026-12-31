package dev.zythis.coppermine;
import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.Date;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.CommissionRewardGameTests.*;
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class Dispatch935Tests {
    private static ServerPlayer actor(GameTestHelper h,String name){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        login(p);
        var at=h.absolutePos(new net.minecraft.core.BlockPos(2,3,2));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        return p;
    }
    @GameTest(template="test_room",batch="dispatch935")
    public static void dispatchOptionalRewardsAndShop(GameTestHelper h) throws Exception{
        var p=actor(h,"TrialA");var mate=actor(h,"TrialB");
        var party=((TeamManagerImpl)FTBTeamsAPI.api().getManager()).createParty(p,"Works-"+p.getUUID().toString().substring(0,8));
        party.join(mate);
        h.assertTrue(team(p)==team(mate),"party setup");
        for(String id:new String[]{"refinery_works","advanced_refinery"}){
            var offer=MiningShop.STOCK.stream().filter(o->o.id().equals(id)).findFirst().orElseThrow();
            var made="quarry/made_"+id;
            h.assertTrue(!Copperline.has(p,made)&&offer.denial(p,IndustrialProfile.NORMAL)!=null,id+" available before manufacture");
            Copperline.record(p,made);
            h.assertTrue(offer.denial(p,IndustrialProfile.NORMAL)==null && offer.denial(mate,IndustrialProfile.NORMAL)!=null,id+" wrong maker");
            h.assertTrue(offer.denial(p,IndustrialProfile.EXPERT)!=null && offer.denial(p,IndustrialProfile.EXTREME)!=null,id+" in hard shop");
        }
        h.assertTrue(!Copperline.has(p,"quarry/crusher_grit")&&!Copperline.has(p,"quarry/quarry_fines"),"manufacture signed a run");
        for (Supply supply:new Supply[]{new Supply("quarryworks.crusher_grit","quarry_grit_redstone",Items.REDSTONE,4),
                new Supply("quarryworks.quarry_fines","quarry_fines_mesh",BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:iron_mesh")),1)}){
            var r=supply.reward();
            var a=supply.count()==4?p:mate;
            var b=a==p?mate:p;
            var item=supply.item();
            claim(a,r);
            h.assertTrue(a.getInventory().countItem(item)==0 && !team(a).isRewardClaimed(a.getUUID(),r),"unearned "+supply.key());
            team(a).setCompleted(r.getQuest().id,new Date());
            h.assertTrue(team(a).isRewardReadyToClaim(a.getUUID(),r),"unavailable "+supply.key());
            claim(a,r);claim(a,r);claim(b,r);
            h.assertTrue(a.getInventory().countItem(item)==supply.count()&&b.getInventory().countItem(item)==0&&team(a).isRewardClaimed(b.getUUID(),r),"team "+supply.key());
        }
        h.succeed();
    }
}
