package dev.zythis.coppermine;

import java.util.*;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Operator home previews and Wilds relocation commands. */
@EventBusSubscriber(modid="coppermine")
final class HomeClone {
    private static final TicketType<ChunkPos> TICKET=TicketType.create("coppermine_home_clone",Comparator.comparingLong(ChunkPos::toLong),1400);
    private static Job job;
    /** A checked move waiting for its player to confirm it. Nothing has been searched, loaded or changed yet. */
    record Asked(HubContent.Homestead address,int down,int up,int deadline) {}
    private static final Map<UUID,Asked> ASKED=new HashMap<>();
    static final int CONFIRM_TICKS=1200;
    @SubscribeEvent static void commands(RegisterCommandsEvent e) {
        var home=Commands.literal("home").requires(s->s.hasPermission(2));
        for(boolean move:new boolean[]{false,true}){
            var literal=Commands.literal(move?"move":"preview").executes(ctx->start(ctx.getSource().getPlayerOrException(),24,24,move,false));
            if(move)literal.then(Commands.literal("confirm").executes(ctx->confirm(ctx.getSource().getPlayerOrException())));
            var up=Commands.argument("up",IntegerArgumentType.integer(12,128))
                .executes(ctx->start(ctx.getSource().getPlayerOrException(),IntegerArgumentType.getInteger(ctx,"down"),IntegerArgumentType.getInteger(ctx,"up"),move,false));
            home.then(literal.then(Commands.argument("down",IntegerArgumentType.integer(19,127)).then(up)));
        }
        home.then(Commands.literal("revert").executes(ctx->HomeRelocation.startRevert(ctx.getSource().getPlayerOrException(),false))
            .then(Commands.literal("confirm").executes(ctx->HomeRelocation.startRevert(ctx.getSource().getPlayerOrException(),true))));
        e.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("rtp").then(home)));
    }
    static void ask(ServerPlayer p,HubContent.Homestead address,int down,int up,int now) {
        ASKED.put(p.getUUID(),new Asked(address,down,up,now+CONFIRM_TICKS));
    }
    /** The clickable answer under a question that waits {@link #CONFIRM_TICKS}. */
    static void offer(ServerPlayer p,String label,String command) {
        p.sendSystemMessage(Component.empty().append(Component.literal(label).withStyle(s->s.withColor(ChatFormatting.GOLD).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,command))))
            .append(Component.literal("  Nothing changes until you click this or run "+command+" within a minute.").withStyle(ChatFormatting.GRAY)));
    }
    /** The move this player was asked about, once, unless it has expired. */
    static Optional<Asked> answer(ServerPlayer p) {
        return Optional.ofNullable(ASKED.remove(p.getUUID())).filter(a->p.server.getTickCount()<=a.deadline());
    }
    private static int confirm(ServerPlayer p) {
        var asked=answer(p);
        if(asked.isEmpty()){
            Copperline.say(p,"There is no base move to confirm, or it waited longer than a minute. Run /coppermine rtp home move first.");return 0;
        }
        var kind=HubContent.Home.of(p.serverLevel().dimension());
        if(kind==null || !asked.get().address().equals(HubContent.Registry.of(p.server).get(HubContent.owner(p),kind))){
            Copperline.say(p,"Your home or team has changed since you asked. Run /coppermine rtp home move again.");return 0;
        }
        return start(p,asked.get().down(),asked.get().up(),true,true);
    }
    private static int start(ServerPlayer p,int down,int up,boolean move,boolean confirmed) {
        var level=p.serverLevel();
        var kind=HubContent.Home.of(level.dimension());
        var home=kind==null?null:HubContent.Registry.of(p.server).get(HubContent.owner(p),kind);
        if(job!=null || home==null || !p.blockPosition().closerThan(home.origin(),32) || (kind!=HubContent.Home.WILDS && !(level.getChunkSource().getGenerator() instanceof FlatLevelSource))
            || !FTBChunksAPI.api().isManagerLoaded()) {
            Copperline.say(p,home==null ? "Your team needs a home in this world first."
                : "Stand within 32 blocks of your base at "+home.origin().toShortString()+" with claims ready and no other preview running.");return 0;
        }
        if(kind==HubContent.Home.WILDS && HomeRelocation.reverting(p.server,HubContent.owner(p))){
            Copperline.say(p,"Wait for your base to finish moving back first.");return 0;
        }
        var origin=home.origin();
        int radius=kind==HubContent.Home.SKY || kind==HubContent.Home.OCEAN?64:24;
        var min=origin.offset(-radius,-down,-radius);
        var max=origin.offset(radius-1,up,radius-1);
        if(min.getY()<level.getMinBuildHeight() || max.getY()>=level.getMaxBuildHeight()
            || 4L*radius*radius*(down+up+1)>1048576L) {Copperline.say(p,"Clone volume exceeds limits.");return 0;}
        if(!home.arrivalInside(min,max)){
            Copperline.say(p,"Use /coppermine home set inside the base first. The arrival, floor and headroom must fit within "
                +min.toShortString()+" through "+max.toShortString()+".");return 0;
        }
        if(move && kind==HubContent.Home.WILDS){
            var refusal=HomeRelocation.refusalBeforeSearch(level,HubContent.owner(p),min,max);
            if(refusal.isPresent()){Copperline.say(p,"Wilds base move not started: "+refusal.get()+".");return 0;}
            if(!confirmed){
                if(NearbyWildsHomes.status(p).isPresent()){Copperline.say(p,"A Wilds search for your team is already running.");return 0;}
                ask(p,home,down,up,p.server.getTickCount());
                Copperline.say(p,"Move your whole base? Everything from "+min.toShortString()+" to "+max.toShortString()
                    +" goes at least 3,000 blocks away, with its claims, your home and any teammates standing in it."
                    +" You can undo it"+(HomeRelocation.hasRecord(p.server,HubContent.owner(p))?", but you can no longer undo your last move.":"."));
                offer(p,"[Move base]","/coppermine rtp home move confirm");
                return 1;
            }
        }
        if(kind==HubContent.Home.WILDS)return NearbyWildsHomes.requestClone(p,home,min,max,move)?1:0;
        if(move){Copperline.say(p,"Moving a whole base is available for Wilds homes.");return 0;}
        job=new Job(p,home,min,max);
        Copperline.say(p,"Preparing a test clone. Original home and claims will remain unchanged.");
        return 1;
    }
    private static final class Job {
        final ServerPlayer player;
        final ServerLevel level;
        final HubContent.Homestead address;
        final UUID owner;
        final BlockPos origin,min,max;
        final long deadline;
        final List<ChunkPos> tickets=new ArrayList<>();
        BlockPos target;
        int requested,attempts;
        Job(ServerPlayer p,HubContent.Homestead address,BlockPos min,BlockPos max) {
            this.address=address;owner=HubContent.owner(p);
            player=p;level=p.serverLevel();this.origin=address.origin();this.min=min;this.max=max;deadline=level.getGameTime()+1200;
        }
        void addChunks(BlockPos a,BlockPos b) {
            for(int z=a.getZ()>>4;z<=b.getZ()>>4;z++)for(int x=a.getX()>>4;x<=b.getX()>>4;x++){
                var pos=new ChunkPos(x,z);if(!tickets.contains(pos))tickets.add(pos);
            }
        }
        void release() {
            for(int i=0;i<requested;i++){var pos=tickets.get(i);level.getChunkSource().removeRegionTicket(TICKET,pos,2,pos);}
            tickets.clear();requested=0;target=null;
        }
        boolean advance() {
            if(level.getServer().getPlayerList().getPlayer(player.getUUID())!=player || player.serverLevel()!=level || !player.isAlive())return true;
            if(!player.hasPermissions(2) || player.isSpectator() || !owner.equals(HubContent.owner(player))
                    || !address.equals(HubContent.Registry.of(player.server).get(owner,address.home()))){
                Copperline.say(player,"Preview cancelled because permission, team or home address changed.");return true;
            }
            if(level.getGameTime()>deadline || (target==null && attempts>=24)){Copperline.say(player,"No safe clone destination found.");return true;}
            if(target==null){
                attempts++;
                double angle=level.random.nextDouble()*Math.PI*2;
                double radius=Math.sqrt(3000.0*3000+level.random.nextDouble()*(10000.0*10000-3000.0*3000));
                var sample=origin.offset((int)Math.round(Math.cos(angle)*radius),0,(int)Math.round(Math.sin(angle)*radius));
                var site=ExplorationSites.nearest(level,sample,ExplorationSites.Type.VILLAGE);
                // Search near the predicted village, not over its existing structures.
                if(site.isPresent())sample=site.get().atY(origin.getY()).offset(128,0,0);
                var delta=sample.subtract(origin);
                target=origin.offset((delta.getX()>>4)<<4,0,(delta.getZ()>>4)<<4);
                var shift=target.subtract(origin);
                var a=min.offset(shift);var b=max.offset(shift);
                if(!inRange(origin,target)
                    || !level.getWorldBorder().isWithinBounds(a) || !level.getWorldBorder().isWithinBounds(b)){target=null;return false;}
                addChunks(a,b);
                for(var pos:tickets)if(FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level,pos.getMiddleBlockPosition(origin.getY())))!=null){release();return false;}
                addChunks(min,max);
            }
            int end=Math.min(requested+4,tickets.size());
            while(requested<end){var pos=tickets.get(requested++);level.getChunkSource().addRegionTicket(TICKET,pos,2,pos);}
            if(requested<tickets.size())return false;
            for(var pos:tickets)if(level.getChunkSource().getChunkNow(pos.x,pos.z)==null || !level.areEntitiesLoaded(pos.toLong()))return false;
            var shift=target.subtract(origin);var a=min.offset(shift);var b=max.offset(shift);
            if(!isolated(level,target,player) || !pristine(a,b)){release();return false;}
            var refusal=cloneBlocks(level,min,max,origin,target);
            if(refusal.isPresent()){Copperline.say(player,"Preview stopped. "+refusal.get());return true;}
            var arrival=address.arrivalAt(target);
            if(!HubContent.safeHome(level,arrival)){Copperline.say(player,"Clone pasted but arrival is obstructed. Original home unchanged.");return true;}
            player.teleportTo(level,arrival.getX()+.5,arrival.getY(),arrival.getZ()+.5,player.getYRot(),player.getXRot());
            Copperline.say(player,"Test clone created. Your original home and respawn are unchanged.");return true;
        }
        boolean pristine(BlockPos a,BlockPos b){
            if(!FTBChunksAPI.api().isManagerLoaded())return false;
            for(int z=a.getZ()>>4;z<=b.getZ()>>4;z++)for(int x=a.getX()>>4;x<=b.getX()>>4;x++){
                var pos=new ChunkPos(x,z);var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null || FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level,pos.getMiddleBlockPosition(origin.getY())))!=null
                    || chunk.getAllStarts().values().stream().anyMatch(s->s!=null&&s.isValid())
                    || chunk.getAllReferences().values().stream().anyMatch(r->!r.isEmpty()))return false;
            }
            if(!level.getEntities((Entity)null,new AABB(a.getX(),a.getY(),a.getZ(),b.getX()+1,b.getY()+1,b.getZ()+1),e->!e.isRemoved()).isEmpty())return false;
            var flat=(FlatLevelSource)level.getChunkSource().getGenerator();
            var baseline=new net.minecraft.world.level.block.state.BlockState[level.getHeight()];
            Arrays.fill(baseline,Blocks.AIR.defaultBlockState());
            int offset=0;
            for(var layer:flat.settings().getLayersInfo()){
                int end=(int)Math.min(baseline.length,(long)offset+layer.getHeight());
                Arrays.fill(baseline,offset,end,layer.getBlockState());offset=end;if(offset==baseline.length)break;
            }
            var ocean=OceanFloor.forWorld(flat,level.dimension(),level.getChunkSource().randomState());
            if(ocean!=null){
                for(int z=a.getZ()>>4;z<=b.getZ()>>4;z++)for(int x=a.getX()>>4;x<=b.getX()>>4;x++){
                    var chunk=level.getChunkSource().getChunkNow(x,z);
                    if(chunk==null || !ocean.pristine(chunk,a,b,baseline))return false;
                }
                return true;
            }
            for(var pos:BlockPos.betweenClosed(a,b))if(!level.getBlockState(pos).equals(baseline[pos.getY()-level.getMinBuildHeight()]))return false;
            return true;
        }
    }
    static boolean inRange(BlockPos origin,BlockPos target){
        long dx=(long)target.getX()-origin.getX(),dz=(long)target.getZ()-origin.getZ();
        return dx*dx+dz*dz>=3000L*3000 && dx*dx+dz*dz<=10000L*10000;
    }
    static boolean isolated(ServerLevel level,BlockPos target,ServerPlayer requester){
        for(var p:level.players())if(p!=requester && p.blockPosition().closerThan(target,512))return false;
        return HubContent.Registry.of(level.getServer()).homeClearance(HubContent.Home.of(level.dimension()),target,512);
    }
    static Optional<String> cloneBlocks(ServerLevel level,BlockPos min,BlockPos max,BlockPos origin,BlockPos target){
        var refusal=HomeLinks.refusal(level,min,max);
        if(refusal.isPresent())return refusal;
        // Use the same cuboid, address translation and WorldEdit copy session as the eventual move.
        HomeRelocation.Region.capture(level,min,max).place(level,min.offset(target.subtract(origin)));
        return Optional.empty();
    }
    @SubscribeEvent static void tick(ServerTickEvent.Post e){
        if(job==null)return;
        try{if(!job.advance())return;}catch(RuntimeException ex){com.mojang.logging.LogUtils.getLogger().error("Home clone failed",ex);Copperline.say(job.player,"Clone failed; original home unchanged.");}
        job.release();job=null;
    }
    @SubscribeEvent static void stop(ServerStoppingEvent e){ASKED.clear();if(job!=null){job.release();job=null;}}
}
