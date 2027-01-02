from pathlib import Path
import os
src=(Path(os.environ['t'])/'WorkshopCatalogGameTests.java').read_text()
header=src[:src.index("public final class WorkshopCatalogGameTests")]
body=src[src.index("    private static TestFunction ornate"):]
body=body.replace('"workshop_private", "builder_pays_for_stacked_decorations"','"qa993_a", "qa993_timeout"').replace('mobile ? 24000 : 6000, 0, true','120, 0, false').replace("var state = e.getPlacedBlock();","if (sentinel == e) visits++; var state = e.getPlacedBlock();")
body=body.replace('s.assign();','''victim = s.player;
                    System.out.println("P993 registered "+state(victim));
                    s.assign();''').replace('.thenIdle(40)', '.thenIdle(900)')
common="""
public final class Isolated993 {
    static net.minecraft.server.level.ServerPlayer victim, online, sibling;
    static Object sentinel;
    static int visits;
    static final String LOT="coppermine:works_lot";
    @SuppressWarnings("unchecked")
    static java.util.Map<java.util.UUID,net.minecraft.server.level.ServerPlayer> index(GameTestHelper h) {
        try {
            var f=net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); f.setAccessible(true);
            return (java.util.Map<java.util.UUID,net.minecraft.server.level.ServerPlayer>)f.get(h.getLevel().getServer().getPlayerList());
        } catch(Exception e){ throw new IllegalStateException(e); }
    }
    static String state(net.minecraft.server.level.ServerPlayer p){
        if(p==null)return "missing";
        var map=(dev.zythis.coppermine.testmixin.PlayerListAccessor)p.server.getPlayerList();
        var id=p.getUUID();
        return "world="+(p.serverLevel().getPlayerByUUID(id)==p)+" advancements="+map.copperline$advancements().containsKey(id)+" stats="+map.copperline$stats().containsKey(id)+" open="+p.connection.getConnection().channel().isOpen();
    }
    static net.minecraft.server.level.ServerPlayer create(GameTestHelper h,String name){
        var p=VillageBoardGameTests.viewer(h.getLevel(),name);
        CommissionRewardGameTests.login(p);
        p.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new net.minecraft.core.BlockPos(5,3,5))));
        h.getLevel().addNewPlayer(p);return p;
    }
    static void observe(GameTestHelper h,String label){
        var level=h.getLevel(); var pos=h.absolutePos(new net.minecraft.core.BlockPos(3,3,3));
        var event=new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(
            net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(),level,pos),
            net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),online);
        visits=0; sentinel=event; net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);sentinel=null;
        System.out.println("P993 "+label+" calls="+visits+" victim "+state(victim)+" sibling "+state(sibling)+" active "+state(online)+" indexed="+(level.getServer().getPlayerList().getPlayer(online.getUUID())==online));
    }
    @GameTestGenerator public static List<TestFunction> qa993(){
        var control=new TestFunction("qa993_a","qa993_sibling",LOT,320,0,true,h->{
            online=create(h,"QAOnline"); index(h).put(online.getUUID(),online);
            sibling=create(h,"QASibling");
            h.runAfterDelay(175,()->{observe(h,"sameBatch");h.succeed();});
        });
        var next=new TestFunction("qa993_b","qa993_next",LOT,80,0,true,h->{
            observe(h,"nextBatch");
            index(h).remove(online.getUUID(),online);
            online.serverLevel().removePlayerImmediately(online, Entity.RemovalReason.DISCARDED);
            online.connection.getConnection().channel().close();
            h.succeed();
        });
        return List.of(ornate(false),control,next);
    }
"""
if "TestResources" in body and os.getenv("extended") == "1":
    source = (Path(os.environ['t']) / "WorkshopSupplyGameTests.java").read_text()
    start = source.index("var table=", source.index("void aPersonalOrderBorrows"))
    supply = source[start:source.index("h.assertTrue(!table.hasModule", start)]
    supply = supply.replace("observer=e->{", "observer=e->{ if (e==activityProbe) activityCalls++;")
    header = header.replace("import java.util.List;", """import java.util.List;
import static dev.zythis.coppermine.AdvancedWorksGameTests.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;""")
    common = common.replace("static int visits;", """
    static int visits, activityCalls;
    static TestResources.Owner finished;
    static final java.util.function.Consumer<ServerStoppingEvent> checkLast=Isolated993::stop;
    static WorkshopActivityEvent activityProbe;
    static net.minecraft.server.level.ServerPlayer success, assertion, exception, last;
    static final String GONE="world=false advancements=false stats=false open=false";
    static final String LIVE="world=true advancements=true stats=true open=true";
    static void stop(ServerStoppingEvent event) {
        NeoForge.EVENT_BUS.unregister(checkLast);
        System.out.println("P993 final "+state(last));
    }""")
    common = common.replace("visits=0;", """
        finished.copperline$endAttempt();
        finished.copperline$endAttempt();
        NeoForge.EVENT_BUS.post(activityProbe);
        System.out.println("P993 "+label+" supplyCalls="+activityCalls+" success "+state(success)+" assertion "+state(assertion)+" exception "+state(exception));
        h.assertTrue(activityCalls==0 && GONE.equals(state(success)) && GONE.equals(state(assertion)) && GONE.equals(state(exception)), "bad cleanup");
        h.assertTrue(LIVE.equals(state(online)) && level.getServer().getPlayerList().getPlayer(online.getUUID())==online, "online control");
        h.assertTrue((label.equals("sameBatch") ? LIVE : GONE).equals(state(sibling)), "sibling control");
        visits=0;""").replace("sentinel=null;", """sentinel=null;
        h.assertTrue(visits==0 && GONE.equals(state(victim)), "veto escaped");""")
    common = common.replace('observe(h,"nextBatch");', '''observe(h,"nextBatch");
            last=create(h,"QALast");
            NeoForge.EVENT_BUS.addListener(checkLast);''')
    common = common.replace("return List.of(ornate(false),control,next);", """
        var fail=new TestFunction("qa993_a","qa993_supply","coppermine:test_room",80,0,false,h->{
            assertion=create(h,"QASupply");
            """ + supply + """
            activityProbe=new WorkshopActivityEvent(h.getLevel(),table.getBlockPos(),press,WorkshopActivityEvent.Kind.STARTED,ItemStack.EMPTY,null,"");
            h.assertTrue(false,"forced assertion after Supply registration");
        });
        var error=new TestFunction("qa993_a","qa993_exception",LOT,80,0,false,h->{
            exception=create(h,"QAException");
            throw new IllegalStateException("forced exception");
        });
        var pass=new TestFunction("qa993_a","qa993_success",LOT,80,0,true,h->{
            success=create(h,"QASuccess");
            finished=(TestResources.Owner)h.testInfo;
            java.util.function.Consumer<WorkshopActivityEvent> count=e->{if(e==activityProbe) activityCalls++;};
            NeoForge.EVENT_BUS.addListener(count);
            var release=TestResources.listener(count);
            release.run();
            release.run();
            h.succeed();
        });
        return List.of(ornate(false),control,pass,fail,error,next);""")
(Path(os.environ["d"])/"fixture"/"Isolated993.java").write_text(header+common+body)
