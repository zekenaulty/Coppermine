package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A gate reserves one new address. Travel and publication wait for a verified, inhabited home. */
@EventBusSubscriber(modid="coppermine")
final class VillageLandfall {
    private static final TicketType<ChunkPos> TICKET=TicketType.create("coppermine_landfall",
        Comparator.comparingLong(ChunkPos::toLong),1400);
    private record Key(UUID owner,HubContent.Home home) {}
    private record Arrival(ServerLevel source,BlockPos at) {}
    private static final Map<MinecraftServer,Map<Key,VillageLandfall>> JOBS=new WeakHashMap<>();
    private final Map<UUID,Arrival> waiting=new HashMap<>();
    private final ServerLevel level;
    private final Key key;
    private final BlockPos spawn;
    private final NearbyVillagePlacement.Plan plan;
    private final long deadline;
    private int requested;

    private VillageLandfall(ServerLevel level,Key key,int index) {
        this.key=key;
        this.level=level;
        spawn=HubContent.plot(index);
        plan=NearbyVillagePlacement.commons(level,spawn,key.home.kind);
        deadline=level.getGameTime()+1200;
    }

    static boolean request(ServerPlayer player,ServerLevel level,HubContent.Home home) {
        var owner=NearbyVillages.owner(player);
        if(owner.isEmpty() || !FTBChunksAPI.api().isManagerLoaded() || NearbyVillages.environment(level)!=home.kind) {
            Copperline.say(player,"Waiting for team, claim and island data. Try the gate again shortly.");
            return false;
        }
        var jobs=JOBS.computeIfAbsent(player.server,s->new LinkedHashMap<>());
        var key=new Key(owner.get(),home);
        var job=jobs.get(key);
        if(job==null) {
            int index=HubContent.Registry.of(player.server).reservePlot(home);
            if(index<0 || index>=HubContent.ROW*3600) return false;
            job=new VillageLandfall(level,key,index);
            jobs.put(key,job);
        }
        if(job.waiting.putIfAbsent(player.getUUID(),new Arrival(player.serverLevel(),player.blockPosition()))==null)
            Copperline.say(player,"Preparing your village. Stay near this gate until the square is ready.");
        return true;
    }

    // Called only during initial construction, after the reusable workshop has laid its paths.
    static void connect(ServerLevel level,BlockPos spawn) {
        for(int x=1;x<=2;x++) for(int z=-18;z<=-5;z++) {
            if(x==1 && z>=-8 && z<=-6) continue;
            var at=spawn.offset(x,0,z);
            level.setBlock(at.below(),Blocks.STONE_BRICKS.defaultBlockState(),2);
            for(int y=0;y<=2;y++) level.setBlock(at.above(y),Blocks.AIR.defaultBlockState(),2);
        }
    }

    private void tell(String text) {
        for(var id:waiting.keySet()) {
            var player=level.getServer().getPlayerList().getPlayer(id);
            if(player!=null) Copperline.say(player,text);
        }
    }

    private boolean advance() {
        var server=level.getServer();
        waiting.entrySet().removeIf(e->{
            var player=server.getPlayerList().getPlayer(e.getKey());
            return player==null || !player.isAlive() || player.isRemoved() || player.serverLevel()!=e.getValue().source
                || !player.blockPosition().closerThan(e.getValue().at,12)
                || NearbyVillages.owner(player).filter(key.owner::equals).isEmpty()
                || HubContent.homeOf(player,key.home)!=null;
        });
        if(waiting.isEmpty()) return true;
        if(level.getGameTime()>deadline) {
            tell("The village could not load in time. Try the gate again.");
            return true;
        }
        int end=Math.min(requested+4,plan.chunks().size());
        while(requested<end) {
            var pos=plan.chunks().get(requested++);
            level.getChunkSource().addRegionTicket(TICKET,pos,2,pos);
        }
        if(requested<plan.chunks().size() || !FTBChunksAPI.api().isManagerLoaded()) return false;
        for(var pos:plan.chunks()) if(level.getChunkSource().getChunkNow(pos.x,pos.z)==null
                || !level.areEntitiesLoaded(pos.toLong())) return false;
        var reason=NearbyVillagePlacement.obstruction(level,plan,pos->FTBChunksAPI.api().getManager()
            .getChunk(new ChunkDimPos(level,pos.getMiddleBlockPosition(spawn.getY())))==null);
        if(!reason.isEmpty()) {
            tell("Village plot unavailable. "+reason+". The gate can reserve another plot.");
            return true;
        }
        var party=HubContent.Founders.current(server.getPlayerList().getPlayer(waiting.keySet().iterator().next()))
            .filter(founders->key.owner.equals(founders.owner()));
        if(party.isEmpty())return false;
        NearbyVillagePlacement.place(level,plan);
        HubContent.found(level,spawn,key.home);
        connect(level,spawn);
        if(!HubContent.safeHome(level,spawn) || NearbyVillageLookup.existing(level,spawn).filter(spawn.below()::equals).isEmpty()) {
            tell("The new landing could not be verified. Travel cancelled.");
            return true;
        }
        if(!HubContent.Registry.of(server).settle(level,party.get(),key.home,spawn)){
            tell("The starter barrel could not be verified. Travel cancelled.");
            return true;
        }
        var nearby=NearbyVillages.registry(level);
        nearby.request(key.owner,spawn);
        nearby.complete(key.owner,spawn.below(),true);
        for(var id:waiting.keySet()) HubContent.goHome(server.getPlayerList().getPlayer(id),key.home,false);
        return true;
    }

    private void release() {
        for(int i=0;i<requested;i++) {
            var pos=plan.chunks().get(i);
            level.getChunkSource().removeRegionTicket(TICKET,pos,2,pos);
        }
    }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        var jobs=JOBS.get(event.getServer());
        if(jobs==null || jobs.isEmpty()) return;
        var iter=jobs.values().iterator();
        var job=iter.next();
        try {
            if(!job.advance()) return;
        } catch(RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Village founding failed at {}",job.spawn,failure);
            job.tell("Village setup stopped. Your previous home remains available.");
        }
        job.release();
        iter.remove();
    }

    @SubscribeEvent static void stop(ServerStoppingEvent event) {
        var jobs=JOBS.remove(event.getServer());
        if(jobs!=null) jobs.values().forEach(VillageLandfall::release);
    }
}
