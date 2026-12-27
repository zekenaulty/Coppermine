package foldprobe;

import static foldprobe.FoldRoomLoading.*;

import com.google.gson.Gson;
import dev.architectury.event.CompoundEventResult;
import dev.ftb.mods.ftbchunks.api.*;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Standalone instrument for one small disposable loopback fixture. Never ship in the pack. */
@Mod(value = "foldprobe", dist = Dist.DEDICATED_SERVER)
public final class FoldProbe {
    static final UUID A = new UUID(396, 1), B = new UUID(396, 2), VISITOR = new UUID(396, 3);
    static final ChunkDimPos ROOT = at(24), PARENT = at(56), CHILD = at(88);
    static final TicketType<UUID> TICKET = TicketType.create("fold_probe", UUID::compareTo);
    static final Gson JSON = new Gson();
    final Map<UUID, Integer> held = new HashMap<>();
    Map<UUID, Integer> charges = Map.of();
    Map<String, Object> frame = Map.of();
    String mode = "idle";
    UUID owner;
    DrainTrace trace;
    boolean request;
    // Record changes on both sides of one server tick. Ignore a missing carrier on either
    // read and use the cold inventory reconciliation separately for those transitions.
    record Transfer(long tick, String mode, String site, int before, int after, boolean preTick, boolean postTick,
                    boolean parentTicket, boolean childTicket, boolean playerInB) {}
    final List<Transfer> residual = new ArrayList<>();
    int overflow;
    record Observed(long tick, String mode, boolean parentTicket, boolean childTicket, boolean playerInB,
                    Map<String, List<Integer>> inventories) {}
    Observed before;
    static final Map<String, ChunkDimPos> SITES = Map.of("A", PARENT, "B", CHILD, "eastA", at(57), "eastB", at(89));
    final Map<UUID, Integer> adds = new HashMap<>(), removals = new HashMap<>();

    public FoldProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-nest396")
                || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readString(here.resolve(".foldprobe")).strip().equals("nest396")
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::guard);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::afterTick);
        NeoForge.EVENT_BUS.addListener(this::stop);
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> chunkEvent(event));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> chunkEvent(event));
    }

    void chunkEvent(ChunkEvent event) {
        if (trace != null) trace.event(event);
    }

    static ChunkDimPos at(int x) {
        return new ChunkDimPos(Level.OVERWORLD, x, 24);
    }

    static UUID key(ChunkDimPos at) {
        return UUID.nameUUIDFromBytes((at.dimension().location() + ":" + at.chunkPos().toLong())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static boolean ticking(ServerLevel level, ChunkDimPos at) {
        return level.getChunkSource().isPositionTicking(at.chunkPos().toLong());
    }

    // Inspect NeoForge's live controller records. No chunk lookup, load or disk write.
    static boolean ticket(ServerLevel level, ChunkDimPos at, UUID team) {
        var data = level.getDataStorage().get(ForcedChunksSavedData.factory(), ForcedChunksSavedData.FILE_ID);
        if (data == null) return false;
        var controllers = data.save(new CompoundTag(), level.registryAccess());
        for (var record : controllers.getList("ModForced", Tag.TAG_COMPOUND)) {
            var controller = (CompoundTag) record;
            if (!"ftbchunks:default".equals(controller.getString("Controller"))) continue;
            for (var row : controller.getList("ModForced", Tag.TAG_COMPOUND)) {
                var chunk = (CompoundTag) row;
                if (chunk.getLong("Chunk") == at.chunkPos().toLong()
                        && chunk.getList("TickingEntities", Tag.TAG_INT_ARRAY).contains(NbtUtils.createUUID(team)))
                    return true;
            }
        }
        return false;
    }

    void guard(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        ClaimedChunkEvent.BEFORE_LOAD.register((source, claim) -> {
            var data = claim.getTeamData();
            if (Set.of(PARENT, CHILD).contains(claim.getPos()))
                return CompoundEventResult.interruptFalse(ClaimResult.customProblem("foldprobe.interior"));
            if ((long) data.getForceLoadedChunks().size() + charges.getOrDefault(data.getTeam().getId(), 0)
                    >= data.getMaxForceLoadChunks())
                return CompoundEventResult.interruptFalse(ClaimResult.customProblem("foldprobe.quota"));
            return CompoundEventResult.pass();
        });
    }

    void commands(RegisterCommandsEvent event) {
        var cmd = Commands.literal("foldprobe").requires(s -> s.hasPermission(4) && s.getEntity() == null)
                .executes(context -> {
                    context.getSource().sendSuccess(() -> Component.literal(JSON.toJson(frame)), false);
                    return 1;
                });
        cmd.then(Commands.literal("residual").executes(context -> {
            context.getSource().sendSuccess(() -> Component.literal(JSON.toJson(Map.of(
                    "transfers", residual, "overflow", overflow))), false);
            return 1;
        }));
        cmd.then(Commands.literal("trace").executes(context -> {
            context.getSource().sendSuccess(() -> Component.literal(JSON.toJson(trace)), false);
            return 1;
        }));
        cmd.then(Commands.literal("arm").executes(context -> {
            if (trace != null || !mode.equals("run") || held.size() != 2) return 0;
            trace = new DrainTrace();
            context.getSource().sendSuccess(() -> Component.literal("armed"), false);
            return 1;
        }));
        cmd.then(Commands.literal("pickup").executes(context -> {
            if (trace == null || request || !mode.equals("run")) return 0;
            request = true;
            context.getSource().sendSuccess(() -> Component.literal("requested"), false);
            return 1;
        }));
        for (var name : List.of("idle", "run", "resident", "revoked")) {
            cmd.then(Commands.literal(name).executes(context -> {
                if (trace != null && !name.equals("idle")) return 0;
                trace = null;
                request = false;
                mode = name;
                context.getSource().sendSuccess(() -> Component.literal("mode " + mode), false);
                return 1;
            }));
        }
        event.getDispatcher().register(cmd);
    }

    static int count(Object block) {
        if (!(block instanceof Container container)) return -1;
        int sum = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            var stack = container.getItem(i);
            if (!stack.isEmpty() && !stack.is(net.minecraft.world.item.Items.COBBLESTONE)) return -2;
            sum += stack.getCount();
        }
        return sum;
    }

    // Obtain only already-present block entities. The observation must never request a chunk.
    static List<Integer> read(ServerLevel level, ChunkDimPos pos) {
        var key = pos.chunkPos();
        var chunk = level.getChunkSource().getChunkNow(key.x, key.z);
        boolean ticks = ticking(level, pos);
        if (chunk == null) return List.of(0, ticks ? 1 : 0, -1, -1);
        return inventory(chunk, ticks);
    }

    static List<Integer> inventory(net.minecraft.world.level.chunk.LevelChunk chunk, boolean ticks) {
        var key = chunk.getPos();
        var blocks = chunk.getBlockEntities();
        var chest = new BlockPos(key.getMiddleBlockX(), -60, key.getMiddleBlockZ());
        return List.of(1, ticks ? 1 : 0, count(blocks.get(chest.above())), count(blocks.get(chest)));
    }

    void reconcile(ServerLevel level, UUID room, ChunkDimPos pos, int radius) {
        int old = held.getOrDefault(room, -1);
        if (old == radius) return;
        var cache = level.getChunkSource();
        if (old >= 0) {
            cache.removeRegionTicket(TICKET, pos.chunkPos(), old, room, true);
            if (trace != null) trace.ticket(room.equals(A) ? "A" : "B", false, true);
            held.remove(room);
            removals.merge(room, 1, Integer::sum);
        }
        if (radius >= 0) {
            cache.addRegionTicket(TICKET, pos.chunkPos(), radius, room, true);
            held.put(room, radius);
            adds.merge(room, 1, Integer::sum);
        }
    }

    void stop(ServerStoppingEvent event) {
        trace = null;
        reconcile(event.getServer().overworld(), B, CHILD, -1);
        reconcile(event.getServer().overworld(), A, PARENT, -1);
        charges = Map.of();
    }

    void tick(ServerTickEvent.Pre event) {
        var server = event.getServer();
        var level = server.overworld();
        var result = new LinkedHashMap<String, Object>();
        result.put("tick", level.getGameTime());
        if (trace != null) trace.begin(level.getGameTime());
        var roots = new ArrayList<Root>();
        var allowances = new HashMap<UUID, Allowance>();
        boolean run = mode.equals("run") || mode.equals("draining") || mode.equals("transit");
        var api = FTBChunksAPI.api();
        boolean authorized = false, member = false;
        var visitor = server.getPlayerList().getPlayerByName("SeatKeeper");
        if (api.isManagerLoaded()) {
            var manager = api.getManager();
            var c = manager.getChunk(ROOT);
            if (c != null) {
                var data = c.getTeamData();
                var team = data.getTeam();
                var id = team.getId();
                var cap = data.getMaxForceLoadChunks();
                member = visitor != null && !visitor.hasDisconnected() && team.getOnlineMembers().contains(visitor);
                if (owner == null && member) owner = id;
                authorized = id.equals(owner) && team.isValid()
                        && List.of(PARENT, CHILD).stream().map(manager::getChunk).allMatch(interior ->
                        interior != null && !interior.isForceLoaded()
                                && id.equals(interior.getTeamData().getTeam().getId()));
                result.put("owner", authorized);
                result.put("interiorFlags", List.of(PARENT, CHILD).stream().map(manager::getChunk)
                        .filter(Objects::nonNull).filter(ClaimedChunk::isForceLoaded).count());
                var online = team.getOnlineMembers().stream().anyMatch(p -> !p.hasDisconnected()
                        && server.getPlayerList().getPlayer(p.getUUID()) == p);
                boolean offline = data.canDoOfflineForceLoading();
                boolean actual = ticket(level, ROOT, id);
                boolean eligible = c.isForceLoaded() && !c.hasForceLoadExpired(System.currentTimeMillis())
                        && authorized && actual && (online || offline);
                var flags = data.getForceLoadedChunks().stream().map(x -> key(x.getPos())).collect(Collectors.toSet());
                var live = manager.getAllClaimedChunks().stream().filter(x -> x.isForceLoaded()
                        && x.getTeamData().getTeam().getId().equals(id)).map(x -> key(x.getPos())).collect(Collectors.toSet());
                result.put("online", online);
                result.put("offline", offline);
                result.put("native", flags.size());
                result.put("limit", cap);
                result.put("matched", flags.equals(live));
                result.put("claims", data.getClaimedChunks().size());
                result.put("flag", c.isForceLoaded());
                result.put("ticket", actual);
                result.put("rootTick", ticking(level, ROOT));
                if (run && flags.equals(live)) {
                    allowances.put(id, new Allowance(cap, flags, eligible));
                    roots.add(new Exterior(key(ROOT), Optional.of(id), true, ticking(level, ROOT), List.of(A, A)));
                }
            }
        }
        boolean inside = member && visitor.level() == level && visitor.chunkPosition().equals(CHILD.chunkPos());
        if (run && authorized && inside) {
            roots.add(new Visit(VISITOR, B, true, ticking(level, CHILD)));
        }
        var a = new Interior(mode.equals("transit") ? Binding.IN_TRANSIT : Binding.PLACED,
                Optional.empty(), ticking(level, PARENT), Set.of(PARENT.chunkPos().toLong()), List.of(B, B));
        var b = new Interior(Binding.PLACED, Optional.of(A), ticking(level, CHILD),
                Set.of(CHILD.chunkPos().toLong()), List.of(A)); // deliberately invalid upward edge
        var plan = plan(roots, allowances, Map.of(A, a, B, b), 1, 32);
        // Fixture only. There is one exterior and one possible independent visitor source.
        // Ask to move that exterior while it is still PLACED. A surviving visitor wins.
        if (trace != null) {
            boolean occupied = level.players().stream().anyMatch(player -> SITES.values().stream()
                    .anyMatch(pos -> pos.chunkPos().equals(player.chunkPosition())));
            boolean verified = authorized && member && allowances.values().stream().anyMatch(Allowance::policyAllows);
            if (request) {
                request = false;
                trace.requested = level.getGameTime();
                if (occupied) trace.pickup = "occupied";
                else if (!verified || !plan.producing().containsAll(Set.of(A, B))) trace.pickup = "unavailable";
                else {
                    trace.pickup = "waiting";
                    mode = "draining";
                }
            }
            if (mode.equals("draining")) {
                if (occupied || !verified || level.getGameTime() - trace.requested >= DrainTrace.TIMEOUT) {
                    trace.pickup = occupied ? "occupied" : verified ? "timeout" : "unavailable";
                    mode = "run";
                } else {
                    // Withhold the only door in this fixture. No carry until a subsequent
                    // Pre observes both unload callbacks and a cold cache for every site.
                    plan = plan(List.of(), allowances, Map.of(A, a, B, b), 1, 32);
                    if (held.isEmpty() && trace.settled() && SITES.values().stream().allMatch(pos -> {
                        var now = read(level, pos);
                        return now.get(0) == 0 && now.get(1) == 0;
                    })) {
                        trace.carried = level.getGameTime();
                        trace.pickup = "carried";
                        mode = "transit";
                    }
                }
            }
            result.put("pickup", trace.pickup);
            result.put("settled", trace.settled());
        }
        result.put("mode", mode);
        charges = plan.inheritedByTeam();
        boolean cold = mode.equals("resident") && authorized;
        int radiusA = cold ? 0 : plan.roomSources().containsKey(A) ? 1 : -1;
        int radiusB = cold ? 0 : plan.roomSources().containsKey(B) ? 1 : -1;
        reconcile(level, A, PARENT, radiusA);
        reconcile(level, B, CHILD, radiusB);
        result.put("charges", charges.values().stream().mapToInt(i -> i).sum());
        result.put("visits", plan.visitChunks());
        result.put("adds", List.of(adds.getOrDefault(A, 0), adds.getOrDefault(B, 0)));
        result.put("removes", List.of(removals.getOrDefault(A, 0), removals.getOrDefault(B, 0)));
        result.put("radii", List.of(radiusA, radiusB));
        result.put("producing", List.of(plan.producing().contains(A), plan.producing().contains(B)));
        result.put("stops", plan.stops());
        var sites = new TreeMap<String, List<Integer>>();
        SITES.forEach((name, pos) -> sites.put(name, read(level, pos)));
        if (trace != null) {
            trace.ticket("A", held.containsKey(A), false);
            trace.ticket("B", held.containsKey(B), false);
            sites.forEach((name, values) -> trace.observe(name, values, false));
        }
        result.putAll(sites);
        frame = result;
        before = new Observed(level.getGameTime(), mode, held.containsKey(A), held.containsKey(B), inside, sites);
    }

    // This counts work after release even if no RCON read landed on that tick. The
    // site under observation has lost its request or has only a radius-zero control.
    void afterTick(ServerTickEvent.Post event) {
        if (before == null || before.mode.equals("idle")) return;
        var level = event.getServer().overworld();
        if (trace != null) SITES.forEach((name, pos) -> trace.observe(name, read(level, pos), true));
        before.inventories.forEach((name, initial) -> {
            if (initial.get(3) < 0) return;
            boolean parent = name.endsWith("A");
            if (!before.mode.equals("resident") && (parent ? before.parentTicket : before.childTicket)) return;
            var end = read(level, SITES.get(name));
            int left = initial.get(3), right = end.get(3);
            if (right < 0 || left == right) return;
            if (residual.size() == 64) {
                overflow++;
                return;
            }
            residual.add(new Transfer(before.tick, before.mode, name, left, right,
                    initial.get(1) == 1, end.get(1) == 1, before.parentTicket, before.childTicket, before.playerInB));
        });
    }
}
