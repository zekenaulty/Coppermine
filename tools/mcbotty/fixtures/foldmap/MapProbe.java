package mapprobe;

import com.google.gson.Gson;
import dev.architectury.event.CompoundEventResult;
import dev.ftb.mods.ftbchunks.api.ClaimResult;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observe native entry points with no tickets of our own. Only the QA stand-in refuses direct loads. */
@Mod(value = "mapprobe", dist = Dist.DEDICATED_SERVER)
public final class MapProbe {
    static final List<Integer> X = List.of(24, 26, 56, 88);
    static final Gson JSON = new Gson();
    final Map<Integer, Integer> before = new TreeMap<>(), after = new TreeMap<>();
    int rejected, otherSources, ticks;
    String first, settled;
    boolean seenPlayer;

    public MapProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-map396") || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readString(here.resolve(".mapprobe")).strip().equals("map396")
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        NeoForge.EVENT_BUS.addListener(this::register);
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    static ChunkDimPos at(int x) {
        return new ChunkDimPos(Level.OVERWORLD, x, 24);
    }

    void register(ServerAboutToStartEvent event) {
        ClaimedChunkEvent.BEFORE_LOAD.register((source, claim) -> {
            for (int x : X) {
                if (!claim.getPos().equals(at(x))) continue;
                before.merge(x, 1, Integer::sum);
                if (source == null || source.getPlayer() == null || source.hasPermission(2)
                        || !source.getPlayer().getGameProfile().getName().equals("MapKeeper")) otherSources++;
                if (x == 88) {
                    rejected++;
                    return CompoundEventResult.interruptFalse(ClaimResult.customProblem("mapprobe.workshop"));
                }
            }
            return CompoundEventResult.pass();
        });
        ClaimedChunkEvent.AFTER_LOAD.register((source, claim) -> {
            for (int x : X) if (claim.getPos().equals(at(x))) after.merge(x, 1, Integer::sum);
        });
    }

    static int count(Object block, boolean hopper) {
        if (block == null) return -1;
        if (!(block instanceof RandomizableContainerBlockEntity container) || container.getLootTable() != null
                || !(hopper ? container instanceof HopperBlockEntity : container instanceof BarrelBlockEntity)) return -2;
        int n = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            var stack = container.getItem(i);
            if (!stack.isEmpty() && !stack.is(Items.COBBLESTONE)) return -2;
            n += stack.getCount();
        }
        return n;
    }

    record Site(boolean present, boolean ticking, int top, int hopper, int out,
                int ownTicket, int otherTicket, int plainTicket, boolean sameTeam, boolean flagged,
                boolean actual, boolean expired, long since) {}

    static Site site(ServerLevel level, CompoundTag data, int x, UUID expected, ClaimedChunk claim) {
        var pos = at(x).chunkPos();
        int own = 0, other = 0, plain = 0;
        for (var controller : data.getList("ModForced", Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag) controller;
            if (!tag.getString("Controller").equals("ftbchunks:default")) continue;
            for (var row : tag.getList("ModForced", Tag.TAG_COMPOUND)) {
                var chunk = (CompoundTag) row;
                if (chunk.getLong("Chunk") != pos.toLong()) continue;
                for (var id : chunk.getList("TickingEntities", Tag.TAG_INT_ARRAY)) {
                    if (NbtUtils.loadUUID(id).equals(expected)) own++;
                    else other++;
                }
                plain += chunk.getList("Entities", Tag.TAG_INT_ARRAY).size();
            }
        }
        var source = level.getChunkSource();
        var chunk = source.getChunkNow(x, 24);
        int top = -1, hopper = -1, out = -1;
        if (chunk != null) {
            var blocks = chunk.getBlockEntities();
            var p = new BlockPos(16 * x + 8, -59, 392);
            top = count(blocks.get(p.above()), false);
            hopper = count(blocks.get(p), true);
            out = count(blocks.get(p.below()), false);
        }
        return new Site(chunk != null, source.isPositionTicking(pos.toLong()), top, hopper, out, own, other, plain,
                claim != null && claim.getTeamData().getTeam().getId().equals(expected),
                claim != null && claim.isForceLoaded(), claim != null && claim.isActuallyForceLoaded(),
                claim != null && claim.hasForceLoadExpired(System.currentTimeMillis()),
                claim == null ? 0 : claim.getForceLoadedTime());
    }

    String read(ServerLevel level) {
        var server = level.getServer();
        var player = server.getPlayerList().getPlayerByName("MapKeeper");
        var api = FTBChunksAPI.api();
        var result = new TreeMap<String, Object>();
        result.put("tick", level.getGameTime());
        result.put("players", server.getPlayerCount());
        result.put("seenPlayer", seenPlayer);
        result.put("before", before);
        result.put("after", after);
        result.put("otherSources", otherSources);
        result.put("rejected", rejected);
        result.put("ready", api.isManagerLoaded());
        if (player != null) {
            result.put("actor", player.getUUID());
            result.put("op", player.hasPermissions(2));
            result.put("chunk", List.of(player.chunkPosition().x, player.chunkPosition().z));
        }
        if (!api.isManagerLoaded()) return JSON.toJson(result);
        var manager = api.getManager();
        var claims = manager.getAllClaimedChunks();
        result.put("claims", claims.size());
        result.put("flags", claims.stream().filter(ClaimedChunk::isForceLoaded).count());
        var firstClaim = manager.getChunk(at(24));
        UUID id = null;
        if (firstClaim != null) {
            var data = firstClaim.getTeamData();
            var team = data.getTeam();
            id = team.getId();
            result.put("id", id);
            result.put("owner", team.getOwner());
            result.put("member", player != null && team.getOnlineMembers().contains(player));
            result.put("valid", team.isValid() && team.isPlayerTeam());
            result.put("offline", data.canDoOfflineForceLoading());
            result.put("reservations", data.getForceLoadedChunks().size());
            result.put("maxFlags", data.getMaxForceLoadChunks());
            result.put("maxClaims", data.getMaxClaimChunks());
        }
        var forced = level.getDataStorage().get(ForcedChunksSavedData.factory(), ForcedChunksSavedData.FILE_ID);
        var tag = forced == null ? new CompoundTag() : forced.save(new CompoundTag(), level.registryAccess());
        for (int x : X) result.put(String.valueOf(x), site(level, tag, x, id, manager.getChunk(at(x))));
        return JSON.toJson(result);
    }

    void tick(ServerTickEvent.Post event) {
        seenPlayer |= event.getServer().getPlayerCount() != 0;
        if (++ticks == 1) first = read(event.getServer().overworld());
        if (ticks == 41) settled = read(event.getServer().overworld());
    }

    void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("mapprobe").requires(s -> s.hasPermission(4) && s.getEntity() == null);
        for (var action : List.of("first", "settled", "now")) {
            root.then(Commands.literal(action).executes(ctx -> {
                String reply = switch (action) {
                    case "first" -> first;
                    case "settled" -> settled;
                    default -> read(ctx.getSource().getServer().overworld());
                };
                if (reply == null) return 0;
                ctx.getSource().sendSuccess(() -> Component.literal(reply), false);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }
}
