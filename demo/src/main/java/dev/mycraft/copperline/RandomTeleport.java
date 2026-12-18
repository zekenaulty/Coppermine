package dev.mycraft.copperline;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Bounded, same-world random travel. Never constructs a landing site. */
@EventBusSubscriber(modid="mycraft")
public final class RandomTeleport {
    private RandomTeleport() {}
    static final int MIN_DISTANCE=256, MAX_DISTANCE=2048, ATTEMPTS=24, COOLDOWN=20*30;
    private static final java.util.Map<java.util.UUID, Search> pending=new java.util.LinkedHashMap<>();
    private static Loading loading;
    private record Loading(Search search, BlockPos column, java.util.concurrent.CompletableFuture<?> future, long started) {}
    private record Search(ServerPlayer player, ServerLevel level, BlockPos origin, boolean underground, int attempts) {}

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("copperline")
            .then(Commands.literal("rtp").executes(c -> travel(c.getSource().getPlayerOrException()))
                .then(Commands.literal("cancel").executes(c -> cancel(c.getSource().getPlayerOrException())))));
    }

    static int cancel(ServerPlayer player) {
        boolean removed=pending.remove(player.getUUID())!=null;
        if (loading!=null && loading.search().player()==player && loading.search().attempts()<ATTEMPTS) {
            var s=loading.search();
            loading=new Loading(new Search(s.player(),s.level(),s.origin(),s.underground(),ATTEMPTS),loading.column(),loading.future(),loading.started());
            removed=true;
        }
        player.sendSystemMessage(Component.literal(removed?"Random teleport cancelled.":"No random teleport pending."));
        return removed?1:0;
    }

    static boolean supported(ServerLevel level) {
        return !HubContent.isHub(level) &&
            (level.dimension()==Level.OVERWORLD || HubContent.Home.of(level.dimension())!=null);
    }

    static boolean safe(ServerLevel level, BlockPos feet) {
        if (feet.getY()<=level.getMinBuildHeight() || feet.getY()>=level.getMaxBuildHeight()-1
            || !level.getWorldBorder().isWithinBounds(feet)) return false;
        var floor=feet.below();
        var state=level.getBlockState(floor);
        if (!state.isFaceSturdy(level,floor,Direction.UP) || !state.getFluidState().isEmpty()
            || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
            || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
            || state.is(Blocks.BEDROCK) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.POINTED_DRIPSTONE)
            || state.is(net.minecraft.tags.BlockTags.LEAVES)) return false;
        // Air-only landing cells conservatively exclude fire, berries, powder snow and portals.
        return level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir();
    }

    static BlockPos findColumn(ServerLevel level, int x, int z, int nearY, boolean underground) {
        var column=new BlockPos(x,nearY,z);
        if (!level.getWorldBorder().isWithinBounds(column) || level.getChunkSource().getChunkNow(x>>4,z>>4)==null) return null;
        if (!underground) {
            var feet=new BlockPos(x,level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
            return safe(level,feet)?feet:null;
        }
        // Stone worlds have a solid roof; look for an existing cavity near the player's elevation.
        for (int d=0;d<=24;d++) {
            var above=column.above(d);
            if (safe(level,above)) return above;
            if (d>0 && safe(level,column.below(d))) return column.below(d);
        }
        return null;
    }

    static int travel(ServerPlayer player) {
        var level=player.serverLevel();
        if (!supported(level) || player.isSpectator() || player.isPassenger() || player.isSleeping()) {
            player.sendSystemMessage(Component.literal("Random teleport is unavailable here or in your current state."));
            return 0;
        }
        if (pending.containsKey(player.getUUID()) || loading!=null && loading.search().player().getUUID().equals(player.getUUID()) && loading.search().attempts()<ATTEMPTS) {
            player.sendSystemMessage(Component.literal("Already searching for a random destination."));
            return 0;
        }
        var data=Copperline.data(player);
        long now=level.getGameTime();
        long last=data.getLong("RandomTeleportAttempt");
        if (data.contains("RandomTeleportAttempt") && now>=last && now-last<COOLDOWN) {
            player.sendSystemMessage(Component.literal("Random teleport is cooling down: "+((COOLDOWN-(now-last)+19)/20)+" seconds remaining."));
            return 0;
        }
        data.putLong("RandomTeleportAttempt",now);
        var origin=player.blockPosition();
        boolean underground=HubContent.Home.of(level.dimension())==HubContent.Home.STONE
            || WorldStarts.kindOf(level)==WorldStarts.Kind.STONE;
        pending.put(player.getUUID(),new Search(player,level,origin,underground,0));
        player.sendSystemMessage(Component.literal("Searching for a safe random destination..."));
        return 1;
    }

    // One outstanding vanilla chunk future globally. Never join or block the server tick.
    @SubscribeEvent static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (loading!=null) {
            if (!loading.future().isDone()) {
                // Do not launch another generation while the vanilla request is still outstanding.
                // Expire the player's request without cancelling a shared vanilla chunk future.
                if (event.getServer().getTickCount()-loading.started()>20*60 && loading.search().attempts()<ATTEMPTS && valid(event,loading.search())) {
                    var player=loading.search().player();
                    player.sendSystemMessage(Component.literal("Random teleport terrain search timed out."));
                    loading=new Loading(new Search(player,loading.search().level(),loading.search().origin(),loading.search().underground(),ATTEMPTS),loading.column(),loading.future(),loading.started());
                }
                return;
            }
            var completed=loading;
            loading=null;
            var search=completed.search();
            if (!valid(event,search) || search.attempts()>=ATTEMPTS) return;
            if (!completed.future().isCompletedExceptionally() && !completed.future().isCancelled()
                && land(search,completed.column())) return;
            retry(search);
            return;
        }
        if (event.getServer().getTickCount()%20!=0 || pending.isEmpty()) return;
        var iterator=pending.entrySet().iterator();
        var search=iterator.next().getValue();
        iterator.remove();
        if (!valid(event,search)) return;
        var level=search.level();
        double angle=level.random.nextDouble()*Math.PI*2;
        double radius=Math.sqrt(MIN_DISTANCE*(double)MIN_DISTANCE+
            level.random.nextDouble()*(MAX_DISTANCE*(double)MAX_DISTANCE-MIN_DISTANCE*(double)MIN_DISTANCE));
        int x=search.origin().getX()+(int)Math.round(Math.cos(angle)*radius);
        int z=search.origin().getZ()+(int)Math.round(Math.sin(angle)*radius);
        var column=new BlockPos(x,search.origin().getY(),z);
        var kind=ExplorationSites.terrainEnvironment(level.getChunkSource().getGenerator(),level.getSeed());
        if (kind==WorldStarts.Kind.SKY || kind==WorldStarts.Kind.OCEAN || kind==WorldStarts.Kind.STONE) {
            // Use the same native landform placement predictions as the survey navigator.
            // Never teleport solely on a prediction; the actual loaded terrain must pass safety checks.
            var site=ExplorationSites.nearest(level,column,ExplorationSites.Type.LANDFORM);
            if (site.isPresent()) {
                var at=site.get();
                long dx=(long)at.getX()-search.origin().getX(), dz=(long)at.getZ()-search.origin().getZ();
                if (dx*dx+dz*dz>=MIN_DISTANCE*MIN_DISTANCE && dx*dx+dz*dz<=MAX_DISTANCE*MAX_DISTANCE)
                    column=new BlockPos(at.getX(),search.origin().getY(),at.getZ());
            }
        }
        if (!level.getWorldBorder().isWithinBounds(column)) { retry(search); return; }
        if (level.getChunkSource().getChunkNow(column.getX()>>4,column.getZ()>>4)!=null) {
            if (!land(search,column)) retry(search);
            return;
        }
        var future=level.getChunkSource().getChunkFuture(column.getX()>>4,column.getZ()>>4,
            net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
        loading=new Loading(search,column,future,event.getServer().getTickCount());
    }

    private static boolean valid(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event, Search search) {
        var player=search.player();
        return event.getServer().getPlayerList().getPlayer(player.getUUID())==player
            && player.serverLevel()==search.level() && player.isAlive() && !player.isSpectator()
            && !player.isPassenger() && !player.isSleeping();
    }

    private static boolean land(Search search, BlockPos column) {
        var level=search.level();
        var player=search.player();
        // Only inspect the completed chunk. Nearby columns improve the chance of a dry landing.
        for (int i=0;i<16;i++) {
            int x=i==0?column.getX():(column.getX()&~15)+level.random.nextInt(16);
            int z=i==0?column.getZ():(column.getZ()&~15)+level.random.nextInt(16);
            long dx=(long)x-search.origin().getX(),dz=(long)z-search.origin().getZ();
            if(dx*dx+dz*dz<MIN_DISTANCE*MIN_DISTANCE || dx*dx+dz*dz>MAX_DISTANCE*MAX_DISTANCE) continue;
            var feet=findColumn(level,x,z,column.getY(),search.underground());
            if (feet==null || !IntegrationContent.mayModify(player,feet,InteractionHand.MAIN_HAND) || !safe(level,feet)) continue;
            player.teleportTo(level,feet.getX()+.5,feet.getY(),feet.getZ()+.5,player.getYRot(),player.getXRot());
            player.fallDistance=0;
            Copperline.data(player).putLong("RandomTeleportAttempt",level.getGameTime());
            player.sendSystemMessage(Component.literal("Teleported to "+feet.getX()+", "+feet.getY()+", "+feet.getZ()+"."));
            return true;
        }
        return false;
    }

    private static void retry(Search search) {
        var player=search.player();
        if (search.attempts()+1<ATTEMPTS) pending.put(player.getUUID(),new Search(player,search.level(),search.origin(),search.underground(),search.attempts()+1));
        else {
            Copperline.data(player).putLong("RandomTeleportAttempt",search.level().getGameTime());
            player.sendSystemMessage(Component.literal("No safe random destination found. Try again after 30 seconds."));
        }
    }

    @SubscribeEvent static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        pending.clear();
        loading=null;
    }
}
