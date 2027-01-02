package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.zythis.coppermine.testmixin.PlayerListAccessor;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class LoginProfile993 {
    static final com.sun.management.ThreadMXBean thread = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final ArrayList<WeakReference<?>> results = new ArrayList<>();
    static long calls, copied, bytes, start, loginBytes, nanos, full, fullEntries;
    static boolean measuring;
    public static void begin() {
        if(measuring)start=thread.getCurrentThreadAllocatedBytes();
    }
    public static void end(dev.ftb.mods.ftbteams.data.ClientTeamManagerImpl sync){
        if(!measuring)return;
        bytes+=thread.getCurrentThreadAllocatedBytes()-start;
        int n=sync.getTeams().size();
        copied+=n;calls++; if(n>1){full++;fullEntries+=n;}
        results.add(new WeakReference<>(sync));
    }
    static void login(GameTestHelper h,int i,boolean login){
        var player=VillageBoardGameTests.viewer(h.getLevel(),"Probe"+i);
        var teams=(TeamManagerImpl)FTBTeamsAPI.api().getManager();
        if(login){
            measuring=true;long then=System.nanoTime(),begin=thread.getCurrentThreadAllocatedBytes();
            CommissionRewardGameTests.login(player);
            loginBytes+=thread.getCurrentThreadAllocatedBytes()-begin;nanos+=System.nanoTime()-then;measuring=false;
            h.assertTrue(teams.getKnownPlayerTeams().containsKey(player.getUUID()),"no real team");
            teams.playerLoggedOut(player);
            ((EmbeddedChannel)player.connection.getConnection().channel()).finishAndReleaseAll();
        }
        var held=(PlayerListAccessor)player.server.getPlayerList();
        var id=player.getUUID();
        held.copperline$advancements().remove(id).stopListening();
        held.copperline$stats().remove(id);
    }
    static void sample(String label){
        System.gc();
        var teams=(TeamManagerImpl)FTBTeamsAPI.api().getManager();
        long used=ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
        System.out.println("P993FTB "+label+" registry="+teams.getTeams().size()+" known="+teams.getKnownPlayerTeams().size()+
            " calls="+calls+" copies="+copied+" multi="+full+" multiEntries="+fullEntries+" copyBytes="+bytes+" loginBytes="+loginBytes+
            " nanos="+nanos+" heap="+used+" gcCount="+ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(g->g.getCollectionCount()).sum()+
            " reachableCopies="+results.stream().filter(w->w.get()!=null).count()+" limit="+Runtime.getRuntime().maxMemory());
        calls=copied=bytes=loginBytes=nanos=full=fullEntries=0;
    }
    @GameTest(template="test_room")
    public static void loginsProfile993(GameTestHelper h){
        for(int i=0;i<8;i++)login(h,i,true);
        sample("warm8");
        for(int i=0;i<32;i++)login(h,i+8,false);
        sample("noLogin32");
        for(int row=1;row<=4;row++){
            for(int i=0;i<32;i++)login(h,row*32+i,true);
            sample("window"+row);
            h.assertTrue(!results.isEmpty(),"instrument missing");
        }
        h.succeed();
    }
}
