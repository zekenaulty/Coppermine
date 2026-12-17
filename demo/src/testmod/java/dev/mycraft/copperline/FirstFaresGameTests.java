package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.events.common.TickEvent;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class FirstFaresGameTests {
    static final String CARD="resonance.first_fares";
    static Reward reward(){
        var card=CommissionRewardGameTests.quest(CARD);
        var r=ServerQuestFile.INSTANCE.getReward(CommissionRewardGameTests.stable("reward/"+CARD+"/first_fares_dust"));
        if(r==null || r.isTeamReward() || !r.getQuest().equals(card) || card.getRewards().size()!=1)
            throw new AssertionError("expected one per-player reward on the new card");
        return r;
    }
    static int dust(ServerPlayer p){return p.getInventory().countItem(Items.REDSTONE);}
    static void claim(ServerPlayer p){CommissionRewardGameTests.claim(p,reward());}
    static void click(ServerPlayer p,BlockPos at){
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.4);p.setShiftKeyDown(true);
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false));
    }
    @GameTest(template="test_room",timeoutTicks=240)
    public static void starterDustPaysTwoFreightLegsAndOpensPaidPassage(GameTestHelper h){
        var l=h.getLevel();var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"TicketPost"));
        CommissionRewardGameTests.login(p);
        var team=CommissionRewardGameTests.team(p);var card=CommissionRewardGameTests.quest(CARD);
        claim(p);h.assertTrue(!team.isCompleted(card)&&!team.isRewardClaimed(p.getUUID(),reward())&&dust(p)==0,"new player claimed postage before tuning");
        var home=h.absolutePos(new BlockPos(2,3,3));var field=h.absolutePos(new BlockPos(6,3,3));var landing=home.north();var chunk=new ChunkPos(landing);
        for(var at:List.of(home,field)){
            CopperlineGameTests.station(l,at);l.getBlockEntity(at).getPersistentData().putUUID(Copperline.OWNER,p.getUUID());
        }
        l.setBlockAndUpdate(landing.below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(landing,Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(landing.above(),Blocks.AIR.defaultBlockState());
        boolean ticket=l.setChunkForced(chunk.x,chunk.z,true);
        var d=Copperline.data(p);d.putLong(Copperline.HOME,home.asLong());d.putLong(Copperline.FIELD,field.asLong());d.putBoolean("attuned",true);
        for(String k:List.of(Copperline.ORIGIN,Copperline.KILN,Copperline.SURVEY,Copperline.AGE,Copperline.PRESS,Copperline.TUNED))Copperline.record(p,k);
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.startSequence().thenWaitUntil(()->h.assertTrue(team.isCompleted(card)&&l.areEntitiesLoaded(chunk.toLong()),"waiting for FTB and tracked landing"))
        .thenExecute(()->{try{
            int xp=p.totalExperience;claim(p);claim(p);
            int slot=p.getInventory().findSlotMatchingItem(new ItemStack(Items.REDSTONE));
            h.assertTrue(dust(p)==2 && slot>=0 && team.isRewardClaimed(p.getUUID(),reward()),"claim did not pay two plain dust exactly once");
            var fares=p.getInventory().removeItem(slot,2);p.setItemInHand(InteractionHand.MAIN_HAND,fares);
            h.assertTrue(ItemStack.matches(fares,new ItemStack(Items.REDSTONE,2))&&!p.getAbilities().instabuild,"unexpected stamp, material, count or free ride");
            var origin=(Container)l.getBlockEntity(home);var remote=(Container)l.getBlockEntity(field);
            click(p,home);h.assertTrue(dust(p)==2 && d.getInt("trips")==0,"empty dispatch consumed starter fare");
            origin.setItem(2,new ItemStack(Items.TORCH,4));click(p,home);
            h.assertTrue(dust(p)==1 && origin.isEmpty() && remote.countItem(Items.TORCH)==4 && d.getInt("trips")==1 && !Copperline.has(p,Copperline.RETURN_FREIGHT),"outbound cost, load or unlock incorrect");
            click(p,field);
            h.assertTrue(dust(p)==0 && remote.isEmpty() && origin.countItem(Items.TORCH)==4 && d.getInt("trips")==2 && Copperline.has(p,Copperline.RETURN_FREIGHT),"same four torches did not return on the second earned dust");
            h.assertTrue(!Copperline.has(p,"assay/quarry_postage") && !d.contains("quarryPostageManifest"),"ordinary fare forged a quarry stamp");
            claim(p);h.assertTrue(dust(p)==0 && p.totalExperience==xp,"freight or repeat claim minted starter currency");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.PAPER));click(p,field);
            h.assertTrue(p.position().distanceToSqr(Vec3.atBottomCenterOf(landing))<.00001 && p.getMainHandItem().isEmpty() && Copperline.has(p,"resonance/passage") && d.getInt("rides")==1 && origin.countItem(Items.TORCH)==4,"one player-supplied paper did not take the passenger to the other station");
        }finally{if(ticket)l.setChunkForced(chunk.x,chunk.z,false);}}).thenSucceed();
    }
    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template="test_room",timeoutTicks=180,batch="ftb_party_olderTunedCrewCanEachClaimNewPostageOnce")
    public static void olderTunedCrewCanEachClaimNewPostageOnce(GameTestHelper h)throws Exception {
        var l=h.getLevel();var profile=new GameProfile(UUID.randomUUID(),"OlderPost");
        var oldAdv=l.getServer().getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(profile.getId()+".json");
        Files.createDirectories(oldAdv.getParent());try(var in=CommissionRewardGameTests.fixture("legacy-advancements.json")){Files.copy(in,oldAdv);}
        var p=CopperlineGameTests.actor(l,profile);var mate=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"OtherPost"));
        CommissionRewardGameTests.login(p);CommissionRewardGameTests.login(mate);
        var party=((TeamManagerImpl)FTBTeamsAPI.api().getManager()).createParty(p,"Post-"+p.getUUID().toString().substring(0,8));party.join(mate);
        var t=CommissionRewardGameTests.team(p);
        try(var r=new BufferedReader(new InputStreamReader(CommissionRewardGameTests.fixture("legacy-team.snbt"),StandardCharsets.UTF_8))){
            t.deserializeNBT(SNBT.readLines(r.lines().toList()));t.clearCachedProgress();
        }
        var old=ServerQuestFile.INSTANCE.getReward(CommissionRewardGameTests.COMPASS_ID);
        h.assertTrue(t==CommissionRewardGameTests.team(mate) && t.isRewardClaimed(p.getUUID(),old) && Copperline.has(p,Copperline.TUNED) && !Copperline.has(mate,Copperline.TUNED),"historical team, prior claim or untouched teammate missing");
        h.assertTrue(!t.isRewardClaimed(p.getUUID(),reward())&&!t.isRewardClaimed(mate.getUUID(),reward()),"old claim consumed new reward");
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.startSequence().thenWaitUntil(()->h.assertTrue(t.isCompleted(CommissionRewardGameTests.quest(CARD)),"historical tuning failed to unlock new card"))
        .thenExecute(()->{
            claim(p);claim(p);
            h.assertTrue(dust(p)==2 && dust(mate)==0 && !t.isRewardClaimed(mate.getUUID(),reward()),"first player exhausted mate's personal fare or double-claimed");
            claim(mate);claim(mate);CommissionRewardGameTests.claim(p,old);
            h.assertTrue(dust(mate)==2 && p.getInventory().countItem(Items.COMPASS)==0 && !Copperline.has(mate,Copperline.TUNED) && !Copperline.has(mate,Copperline.RETURN_FREIGHT),"second claim duplicated or improperly granted personal service");
            var copy=new TeamData(t.getTeamId(),ServerQuestFile.INSTANCE);copy.deserializeNBT(t.serializeNBT());
            h.assertTrue(copy.isRewardClaimed(p.getUUID(),reward())&&copy.isRewardClaimed(mate.getUUID(),reward())&&copy.isRewardClaimed(p.getUUID(),old),"one of the three receipts disappeared on save/read");
        }).thenSucceed();
    }
}
