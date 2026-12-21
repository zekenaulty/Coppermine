package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.utils.Env;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.net.ClaimRewardMessage;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CommissionRewardGameTests {
    static final String BENCH="fieldwork.bench_commission", KILN="fieldwork.kiln_commission", NOTES="resonance.tuning_commission";
    static final long COMPASS_ID=0x526FF64504FD033AL; // published before these commissions
    static long stable(String key){
        try{return ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(("mycraft.quest.v1/"+key).getBytes(StandardCharsets.UTF_8))).getLong()&Long.MAX_VALUE;}
        catch(Exception e){throw new AssertionError(e);}
    }
    record Supply(String card,String key,Item item,int count) {
        Reward reward(){
            Reward r=ServerQuestFile.INSTANCE.getReward(stable("reward/"+card+"/"+key));
            if(r==null || !r.isTeamReward() || !r.getQuest().equals(quest(card)))throw new IllegalStateException("Missing or misplaced team reward "+key);
            return r;
        }
    }
    static final List<Supply> STOCK=List.of(new Supply(BENCH,"bench_commission_barrel",Items.BARREL,1),
            new Supply(BENCH,"bench_commission_copper",Items.COPPER_INGOT,1),new Supply(KILN,"kiln_commission_chests",Items.CHEST,3),
            new Supply(KILN,"kiln_commission_hoppers",Items.HOPPER,3),new Supply(KILN,"kiln_commission_furnace",Items.FURNACE,1),
            new Supply(KILN,"kiln_commission_copper",Items.COPPER_INGOT,2),new Supply(NOTES,"press_commission_notes",Items.PAPER,3));
    static Quest quest(String card){return Objects.requireNonNull(ServerQuestFile.INSTANCE.getQuest(stable("quest/"+card)),card);}
    static TeamData team(ServerPlayer p){return ServerQuestFile.INSTANCE.getTeamData(p).orElseThrow();}
    static void login(ServerPlayer p){
        // FTB inspects the NeoForge connection's negotiated channels even for a local server player.
        // Vanilla GameTestHelper uses an EmbeddedChannel here as well. No socket or remote client is opened.
        var wire=p.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound){/* no GUI at this endpoint */}
        };
        ((TeamManagerImpl)FTBTeamsAPI.api().getManager()).playerLoggedIn(p,p.getUUID(),p.getGameProfile().getName());
    }
    // Same serverbound handler and checks as clicking a reward. Only its transport is replaced; already on the server thread.
    static void claim(ServerPlayer p,Reward reward){
        ClaimRewardMessage.handle(new ClaimRewardMessage(reward.id,false),new NetworkManager.PacketContext(){
            public Player getPlayer(){return p;}
            public void queue(Runnable work){work.run();}
            public Env getEnvironment(){return Env.SERVER;}
            public RegistryAccess registryAccess(){return p.registryAccess();}
        });
    }
    static void claimOnce(GameTestHelper h,ServerPlayer p,Supply supply){
        var reward=supply.reward();var inv=p.getInventory();int old=inv.countItem(supply.item());
        h.assertTrue(team(p).isRewardReadyToClaim(p.getUUID(),reward),"earned reward unavailable: "+supply.key());
        claim(p,reward);claim(p,reward);
        h.assertTrue(inv.countItem(supply.item())==old+supply.count()&&team(p).isRewardClaimed(p.getUUID(),reward),
                "wrong yield or duplicate claim: "+supply.key()+" before="+old+" after="+inv.countItem(supply.item())+" expected="+supply.count()+" claimed="+team(p).isRewardClaimed(p.getUUID(),reward));
    }
    static ItemStack take(ServerPlayer p,Item i){
        int slot=p.getInventory().findSlotMatchingItem(new ItemStack(i));
        if(slot<0)throw new IllegalStateException("Missing earned part "+i);
        return p.getInventory().removeItem(slot,1);
    }
    static void bundle(GameTestHelper h,ServerPlayer p,String card){
        var list=STOCK.stream().filter(s->s.card.equals(card)).toList();
        h.assertTrue(quest(card).getRewards().size()==list.size(),"unaccounted reward in "+card);
        for(var s:list)claimOnce(h,p,s);
    }
    static void buildBench(GameTestHelper h,ServerPlayer p,BlockPos pos){
        var l=h.getLevel();l.setBlockAndUpdate(pos,Blocks.CRAFTING_TABLE.defaultBlockState());
        var bench=new CraftingMenu(5,p.getInventory(),ContainerLevelAccess.create(l,pos));
        p.containerMenu=bench;p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.3);
        // Player's own contribution: two planks and one spare crafting table; only the fittings come from FTB.
        bench.getSlot(2).set(take(p,Items.COPPER_INGOT));bench.getSlot(4).set(new ItemStack(Items.OAK_PLANKS));
        bench.getSlot(5).set(new ItemStack(Items.CRAFTING_TABLE));bench.getSlot(6).set(new ItemStack(Items.OAK_PLANKS));
        bench.getSlot(8).set(take(p,Items.BARREL));bench.broadcastChanges();
        bench.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(bench.getCarried().is(ProjectTableContent.ITEM.get()),"earned fittings did not craft a real Project Table");
        var stack=bench.getCarried();bench.setCarried(ItemStack.EMPTY);p.containerMenu=p.inventoryMenu;
        p.setItemInHand(InteractionHand.MAIN_HAND,stack);p.setShiftKeyDown(true);
        p.gameMode.useItemOn(p,l,stack,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos).add(0,.5,0),Direction.UP,pos,false));
        h.assertTrue(l.getBlockEntity(pos.above()) instanceof ProjectTableEntity &&p.getMainHandItem().isEmpty(),"earned Project Table could not be placed");
    }
    static void buildKiln(GameTestHelper h,ServerPlayer p,BlockPos pos){
        var be=(ProjectTableEntity)h.getLevel().getBlockEntity(pos);
        Item c=Items.CHEST,i=Items.COPPER_INGOT,hop=Items.HOPPER;Item[] pattern={c,hop,c,hop,Items.FURNACE,hop,i,c,i};
        for(int n=0;n<9;n++)be.setItem(n,take(p,pattern[n]));
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.25);
        var menu=new ProjectTableMenu(6,p.getInventory(),be);p.containerMenu=menu;menu.broadcastChanges();menu.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().is(IntegrationContent.KILN_ITEM.get())&&menu.getCarried().getCount()==1&&be.isEmpty()
                &&Copperline.has(p,"integration/made_kiln"),"the nine earned parts failed to fabricate the first machine");
    }
    @GameTest(template="test_room",timeoutTicks=1080)
    public static void firstKilnBuiltFromItsEarnedFtbCommission(GameTestHelper h){
        var l=h.getLevel();var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"KilnPay"));login(p);
        var t=team(p);h.assertTrue(quest("fieldwork.project_table").isVisible(t)&&t.canStartTasks(quest("fieldwork.project_table")),"first table instructions hidden in fresh book");
        for(var s:STOCK){claim(p,s.reward());h.assertTrue(!t.isRewardClaimed(p.getUUID(),s.reward())&&p.getInventory().countItem(s.item())==0,"premature payout "+s.key());}
        var at=h.absolutePos(new BlockPos(2,4,2));var home=at.east(3);var work=at.south(3);
        CopperlineGameTests.station(l,home);CopperlineGameTests.use(p,home,Items.COPPER_INGOT,1);
        l.setBlockAndUpdate(at.below(2),Blocks.CHEST.defaultBlockState());l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));l.setBlockAndUpdate(at,Blocks.FURNACE.defaultBlockState());
        var f=(FurnaceBlockEntity)l.getBlockEntity(at);f.setItem(0,new ItemStack(Items.COBBLESTONE,4));CopperlineGameTests.use(p,at,Items.COPPER_INGOT,1);f.setItem(1,new ItemStack(Items.COAL));
        // Set aside the demonstration tool: every copper ingot in the later fabrication originates in a claim.
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        h.onEachTick(()->{Copperline.tickKiln(p);TickEvent.PLAYER_POST.invoker().tick(p);});
        h.runAtTickTime(24,()->{
            h.assertTrue(t.isCompleted(quest(BENCH))&&!t.isCompleted(quest(KILN)),"origin should enable only the workbench supplies");
            bundle(h,p,BENCH);buildBench(h,p,work);
        });
        h.runAtTickTime(870,()->{
            h.assertTrue(Copperline.has(p,Copperline.KILN)&&t.isCompleted(quest(KILN)),"four hopper-delivered stone did not open commission");
            bundle(h,p,KILN);buildKiln(h,p,work.above());
            h.assertTrue(l.getBlockState(at).is(Blocks.FURNACE)&&l.getBlockState(at.below()).is(Blocks.HOPPER)&&l.getBlockState(at.below(2)).is(Blocks.CHEST),"original witness rig was dismantled");
            h.succeed();
        });
    }
    static InputStream fixture(String filename){return Objects.requireNonNull(CommissionRewardGameTests.class.getResourceAsStream("/commissions/"+filename),filename);}
    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template="test_room",timeoutTicks=120,batch="ftb_party_importedCompassReceiptLeavesNewTeamCommissionsClaimable")
    public static void importedCompassReceiptLeavesNewTeamCommissionsClaimable(GameTestHelper h) throws Exception{
        var l=h.getLevel();var profile=new GameProfile(UUID.randomUUID(),"LegacyPay");
        var path=l.getServer().getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(profile.getId()+".json");
        Files.createDirectories(path.getParent());try(var in=fixture("legacy-advancements.json")){Files.copy(in,path);}
        var p=CopperlineGameTests.actor(l,profile);var mate=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"PayMate"));login(p);login(mate);
        var manager=(TeamManagerImpl)FTBTeamsAPI.api().getManager();
        var party=manager.createParty(p,"Crew-"+profile.getId().toString().substring(0,8));party.join(mate);
        var t=team(p);h.assertTrue(t==team(mate),"test actors did not join the same actual FTB party");
        try(var r=new BufferedReader(new InputStreamReader(fixture("legacy-team.snbt"),StandardCharsets.UTF_8))){
            t.deserializeNBT(SNBT.readLines(r.lines().toList()));t.clearCachedProgress();
        }
        Reward compass=Objects.requireNonNull(ServerQuestFile.INSTANCE.getReward(COMPASS_ID));
        h.assertTrue(Copperline.has(p,Copperline.ORIGIN)&&Copperline.has(p,Copperline.KILN)&&Copperline.has(p,Copperline.PRESS)
                &&t.isCompleted(quest("fieldwork.survey"))&&t.isRewardClaimed(p.getUUID(),compass),"lost legacy personal facts or old compass receipt");
        claim(p,compass);h.assertTrue(p.getInventory().countItem(Items.COMPASS)==0,"old compass reissued");
        for(var s:STOCK)h.assertTrue(!t.isRewardClaimed(p.getUUID(),s.reward()),"legacy claim masked new reward "+s.key());
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.runAtTickTime(32,()->{
            for(String k:List.of(BENCH,KILN,NOTES))bundle(h,p,k);
            for(var s:STOCK){
                claim(mate,s.reward());
                h.assertTrue(t.isRewardClaimed(mate.getUUID(),s.reward())&&mate.getInventory().countItem(s.item())==0,"per-team supply duplicated to second player");
            }
            var before=t.serializeNBT();var reload=new TeamData(t.getTeamId(),ServerQuestFile.INSTANCE);reload.deserializeNBT(before);
            for(var s:STOCK)h.assertTrue(reload.isRewardClaimed(mate.getUUID(),s.reward()),"lost claimed flag on team save/reload");
            h.assertTrue(reload.isRewardClaimed(p.getUUID(),compass)&&p.getInventory().countItem(Items.COPPER_INGOT)==3,"new claims erased original or gave extra copper");
            h.succeed();
        });
    }
}
