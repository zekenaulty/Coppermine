package dev.mycraft.copperline;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Bounded, same-world random travel. Never constructs a landing site. */
@EventBusSubscriber(modid="mycraft")
public final class RandomTeleport {
    private RandomTeleport() {}
    static final int MIN_DISTANCE=256, MAX_DISTANCE=2048, ATTEMPTS=24, COOLDOWN=20*5;
    static final int TIMEOUT = 20 * 60;
    private static final Requests requests = new Requests();

    record Search(ServerPlayer player, ServerLevel level, BlockPos origin, boolean underground,
                  int attempts, int started) {}
    record Loading(Search search, BlockPos column, CompletableFuture<?> future) {}

    /** One player per queue entry, including the player waiting for terrain. */
    static final class Requests {
        private final LinkedHashMap<UUID, Search> pending = new LinkedHashMap<>();
        private Loading loading;

        boolean add(Search search) {
            return pending.putIfAbsent(search.player().getUUID(), search) == null;
        }

        boolean remove(ServerPlayer player) {
            var search = pending.get(player.getUUID());
            if (search == null || search.player() != player) return false;
            pending.remove(player.getUUID());
            // Keep the vanilla future as the generation limit, without retaining the player
            // or delivering a stale destination to a new request from the same UUID.
            if (loading != null && loading.search() == search)
                loading = new Loading(null, null, loading.future());
            return true;
        }

        void expire(int now) {
            // A stalled chunk must not leave later players queued indefinitely.
            for (var search : java.util.List.copyOf(pending.values())) {
                if (now - search.started() < TIMEOUT) continue;
                remove(search.player());
                search.player().sendSystemMessage(Component.literal("Random teleport search timed out."));
            }
        }

        void await(Search search, BlockPos column, CompletableFuture<?> future) {
            loading = new Loading(search, column, future);
        }

        Loading completed() {
            if (loading == null || !loading.future().isDone()) return null;
            var done = loading;
            loading = null;
            if (done.search() == null) return null;
            pending.remove(done.search().player().getUUID());
            return done;
        }
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("copperline")
            .then(Commands.literal("rtp").executes(c -> travel(c.getSource().getPlayerOrException()))
                .then(Commands.literal("cancel").executes(c -> cancel(c.getSource().getPlayerOrException())))));
    }

    static int cancel(ServerPlayer player) {
        boolean removed = requests.remove(player);
        player.sendSystemMessage(Component.literal(removed?"Random teleport cancelled.":"No random teleport pending."));
        return removed?1:0;
    }

    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) requests.remove(player);
    }

    @SubscribeEvent static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && requests.remove(player))
            player.sendSystemMessage(Component.literal("Random teleport cancelled after changing worlds."));
    }

    @SubscribeEvent static void replaced(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer player) requests.remove(player);
    }

    static boolean supported(ServerLevel level) {
        return !HubContent.isHub(level) &&
            (level.dimension()==Level.OVERWORLD || HubContent.Home.of(level.dimension())!=null);
    }

    // WorldBorder.isWithinBounds(BlockPos) also accepts a block that only overlaps the border.
    static boolean inside(WorldBorder border, BlockPos column) {
        return column.getX() >= border.getMinX() && column.getX() + 1.0 <= border.getMaxX()
            && column.getZ() >= border.getMinZ() && column.getZ() + 1.0 <= border.getMaxZ();
    }

    static boolean inRange(BlockPos origin, int x, int z) {
        long dx = (long) x - origin.getX(), dz = (long) z - origin.getZ();
        long distance = dx * dx + dz * dz;
        return distance >= MIN_DISTANCE * MIN_DISTANCE && distance <= MAX_DISTANCE * MAX_DISTANCE;
    }

    static boolean safe(ServerLevel level, BlockPos feet) {
        if (feet.getY()<=level.getMinBuildHeight() || feet.getY()>=level.getMaxBuildHeight()-1
            || !inside(level.getWorldBorder(), feet)) return false;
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
        if (!inside(level.getWorldBorder(), column) || level.getChunkSource().getChunkNow(x>>4,z>>4)==null) return null;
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
        if (!supported(level) || !player.isAlive() || !player.mayBuild() || player.isSpectator() || player.isPassenger() || player.isSleeping()) {
            player.sendSystemMessage(Component.literal("Random teleport is unavailable here or in your current state."));
            return 0;
        }
        if (requests.pending.containsKey(player.getUUID())) {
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
        requests.add(new Search(player,level,origin,underground,0,level.getServer().getTickCount()));
        player.sendSystemMessage(Component.literal("Searching for a safe destination. Use /copperline rtp cancel to stop."));
        return 1;
    }

    // One outstanding vanilla chunk future globally. Never join or block the server tick.
    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        if (now % 20 == 0 && !requests.pending.isEmpty()) requests.expire(now);
        if (requests.loading != null) {
            var completed = requests.completed();
            if (completed == null) return;
            var search = completed.search();
            if (!valid(event, search)) return;
            if (now - search.started() >= TIMEOUT) {
                search.player().sendSystemMessage(Component.literal("Random teleport search timed out."));
                return;
            }
            if (!completed.future().isCompletedExceptionally() && land(search,completed.column())) return;
            retry(search);
            return;
        }
        if (now % 20 != 0 || requests.pending.isEmpty()) return;
        var search = requests.pending.firstEntry().getValue();
        if (!valid(event,search)) {
            requests.remove(search.player());
            return;
        }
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
                if (inRange(search.origin(), at.getX(), at.getZ()))
                    column=new BlockPos(at.getX(),search.origin().getY(),at.getZ());
            }
        }
        if (!inRange(search.origin(), column.getX(), column.getZ()) || !inside(level.getWorldBorder(), column)) {
            requests.remove(search.player());
            retry(search);
            return;
        }
        if (level.getChunkSource().getChunkNow(column.getX()>>4,column.getZ()>>4)!=null) {
            requests.remove(search.player());
            if (!land(search,column)) retry(search);
            return;
        }
        var future=level.getChunkSource().getChunkFuture(column.getX()>>4,column.getZ()>>4,
            net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
        requests.await(search,column,future);
    }

    private static boolean valid(ServerTickEvent.Post event, Search search) {
        var player=search.player();
        return event.getServer().getPlayerList().getPlayer(player.getUUID())==player
            && player.serverLevel()==search.level() && player.isAlive() && player.mayBuild() && !player.isSpectator()
            && !player.isPassenger() && !player.isSleeping();
    }

    private static boolean land(Search search, BlockPos column) {
        var level=search.level();
        var player=search.player();
        // Only inspect the completed chunk. Nearby columns improve the chance of a dry landing.
        for (int i=0;i<16;i++) {
            int x=i==0?column.getX():(column.getX()&~15)+level.random.nextInt(16);
            int z=i==0?column.getZ():(column.getZ()&~15)+level.random.nextInt(16);
            if (!inRange(search.origin(), x, z)) continue;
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
        if (search.attempts()+1<ATTEMPTS) requests.add(new Search(player,search.level(),search.origin(),search.underground(),search.attempts()+1, search.started()));
        else {
            Copperline.data(player).putLong("RandomTeleportAttempt",search.level().getGameTime());
            player.sendSystemMessage(Component.literal("No safe random destination found. Try again after 5 seconds."));
        }
    }

    @SubscribeEvent static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        requests.pending.clear();
        requests.loading=null;
    }
}
