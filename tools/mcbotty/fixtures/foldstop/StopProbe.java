package stopprobe;

import static stopprobe.FoldRoomRegistry.*;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** One controlled departure, no tickets. A synthetic installed door never has proof of isolation. */
@Mod(value = "stopprobe", dist = Dist.DEDICATED_SERVER)
public final class StopProbe {
    static final BlockPos HALL = new BlockPos(40, -59, 38), BOX = new BlockPos(41, -59, 36);
    static final BlockPos A = new BlockPos(35, -58, 34), B = A.south(4), C = B.south(4), PUSH = C.east();
    static final ChunkPos CELL = new ChunkPos(HALL);
    static final String PRODUCT = "coppermine:copperline_conduit";
    static final int LIMIT = 1600;

    record Stock(int travel, int lot, int drawer, int box, int free, int out, int locked, int under,
                 int feeder, int receiver, int below, boolean pause, boolean pushing) {}
    record Sample(long tick, boolean ticking, Stock stock) {}
    static final class Trace {
        boolean pause;
        long armed, departed, unavailable = -1, unload = -1, end;
        int pending, unassigned;
        boolean producingBefore;
        Stock before, atUnload;
        final List<Sample> changes = new ArrayList<>();
    }

    final UUID roomId = UUID.randomUUID();
    final Trace trace = new Trace();
    String state = "idle";
    ServerLevel level;
    FoldRoomLatch latch;

    public StopProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-hall396")
                || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readString(here.resolve(".stopprobe")).strip().equals("hall396")
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::loaded);
        NeoForge.EVENT_BUS.addListener(this::unloaded);
    }

    static void check(boolean ok, String why) {
        if (!ok) throw new IllegalStateException(why);
    }

    static int count(LevelChunk chunk, BlockPos at, String item) {
        var inventory = (Container) chunk.getBlockEntities().get(at);
        int n = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            check(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(item), "unexpected stack");
            n += stack.getCount();
        }
        return n;
    }

    static int product(CompoundTag item, int n) {
        if (item.isEmpty()) return 0;
        check(PRODUCT.equals(item.getString("id")) && n > 0, "unexpected paid stock");
        return n;
    }

    static int travel(CompoundTag draw) {
        if (draw.isEmpty()) return 0;
        float n = draw.getFloat("Travel");
        check(draw.contains("Travel", Tag.TAG_FLOAT) && n >= 0 && n <= 4800 && n == (int) n, "travel");
        return (int) n;
    }

    Stock read(LevelChunk chunk) {
        var plant = chunk.getBlockEntities().get(HALL).saveWithoutMetadata(level.registryAccess());
        var module = plant.getCompound("CopperlineRefiner");
        var draw = module.getCompound("HallDraw");
        var lot = draw.getCompound("Lot");
        int drawer = 0;
        var table = module.getCompound("SharedTable");
        check(table.contains("Items", Tag.TAG_LIST) && table.getList("Items", Tag.TAG_COMPOUND).isEmpty(),
                "missing table or nonempty grid");
        for (var entry : table.getList("TableDrawerGroups", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            drawer += product(row.getCompound("Type"), row.getInt("Quantity"));
        }
        check(chunk.getBlockState(A).getValue(HopperBlock.ENABLED)
                && !chunk.getBlockState(B).getValue(HopperBlock.ENABLED)
                && !chunk.getBlockState(C).getValue(HopperBlock.ENABLED), "control power changed");
        return new Stock(travel(draw), product(lot, lot.getInt("count")), drawer,
                count(chunk, BOX, PRODUCT), count(chunk, A, "minecraft:cobblestone"),
                count(chunk, A.below(), "minecraft:cobblestone"), count(chunk, B, "minecraft:granite"),
                count(chunk, B.below(), "minecraft:granite"), count(chunk, PUSH, "minecraft:diorite"),
                count(chunk, C, "minecraft:diorite"), count(chunk, C.below(), "minecraft:diorite"),
                chunk.getBlockState(HALL.south()).is(Blocks.REDSTONE_BLOCK),
                chunk.getBlockState(PUSH).getValue(HopperBlock.ENABLED));
    }

    // The only modeled authority is an actual visit. Neither the planner nor this test adds a ticket.
    FoldRoomLoading.Plan plan(ServerPlayer player) {
        boolean ticking = level.getChunkSource().isPositionTicking(CELL.toLong());
        var site = new FoldRoomLoading.Interior(FoldRoomLoading.Binding.PLACED, Optional.empty(),
                ticking, Set.of(CELL.toLong()), List.of());
        List<FoldRoomLoading.Visit> visits = CELL.equals(player.chunkPosition())
                ? List.of(new FoldRoomLoading.Visit(player.getUUID(), roomId, true, ticking)) : List.of();
        return FoldRoomLoading.plan(visits, Map.of(), Map.of(roomId, site), 1, 8);
    }

    void depart(ServerPlayer player, LevelChunk chunk) {
        trace.producingBefore = plan(player).producing().contains(roomId);
        check(trace.producingBefore, "no authority before exit");
        trace.before = read(chunk);
        if (trace.pause) {
            check(level.setBlockAndUpdate(HALL.south(), Blocks.REDSTONE_BLOCK.defaultBlockState()), "pause");
            check(level.setBlockAndUpdate(PUSH.east(), Blocks.REDSTONE_BLOCK.defaultBlockState()), "lock");
        }
        player.closeContainer();
        player.teleportTo(level, 392.5, -60, 392.5, 0, 0);
        check(away(player), "departure");
        trace.departed = level.getGameTime();
        var grant = new Grant(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), player.getUUID(),
                roomId, 0, UUID.randomUUID());
        var door = new Entrance(GlobalPos.of(Level.OVERWORLD, player.blockPosition()), UUID.randomUUID(),
                new Key(grant.save(), grant.room(), 2, UUID.randomUUID()));
        var room = new Room(grant, Phase.ACTIVE, 0, Map.of(), Optional.of(door), Optional.empty());
        // Incomplete isolation throughout. Conservatively invalidate the generation every poll.
        latch = new FoldRoomLatch(LIMIT, () -> new FoldRoomLatch.Inspection(room, door, grant.room(),
                trace.pending, true, false, false, false, false, false, trace.unload >= 0));
    }

    static boolean away(ServerPlayer p) {
        return Math.abs(p.getX() - 392.5) < 1 && Math.abs(p.getZ() - 392.5) < 1;
    }

    void tick(ServerTickEvent.Post event) {
        if (!state.equals("armed")) return;
        try {
            sample();
        } catch (RuntimeException ex) {
            state = "failed " + ex;
        }
    }

    void sample() {
        long now = level.getGameTime();
        check(now - trace.armed < LIMIT, "no departure or unload");
        var player = level.getServer().getPlayerList().getPlayerByName("HallKeeper");
        check(player != null && player.level() == level && level.getServer().getPlayerCount() == 1, "visitor");
        var source = level.getChunkSource();
        var chunk = source.getChunkNow(CELL.x, CELL.z);
        if (latch == null) {
            check(CELL.equals(player.chunkPosition()), "left early");
            var module = chunk.getBlockEntities().get(HALL).saveWithoutMetadata(level.registryAccess())
                    .getCompound("CopperlineRefiner");
            int travel = travel(module.getCompound("HallDraw"));
            // Release both sources eight 64-RPM steps before departure. Let normal cooldowns run.
            if (travel == 4160) {
                check(level.removeBlock(A.west(), false) && level.removeBlock(PUSH.east(), false), "release");
            }
            if (travel < 4672) return;
            check(travel == 4672, "missed departure");
            depart(player, chunk);
        }
        check(away(player) && now == trace.departed + trace.pending, "visitor or clock changed");
        var empty = plan(player);
        check(empty.roomSources().isEmpty() && empty.chunks().isEmpty() && empty.producing().isEmpty(),
                "still sponsored");
        trace.unassigned++;
        var status = trace.pending == 0 ? latch.begin(player.getUUID(), now) : latch.poll(latch.attempt(), now);
        check(status == FoldRoomLatch.Status.STOPPING && latch.requested() == null, "unexpected clearance");
        trace.pending++;
        boolean ticking = source.isPositionTicking(CELL.toLong());
        var next = new Sample(now, ticking, chunk == null ? null : read(chunk));
        var previous = trace.changes.isEmpty() ? null : trace.changes.getLast();
        if (previous == null || !new Sample(now, previous.ticking, previous.stock).equals(next)) trace.changes.add(next);
        if (chunk == null && trace.unavailable < 0) trace.unavailable = now;
        check(chunk == null || trace.unavailable < 0, "reappeared");
        if (chunk == null && !ticking && trace.unload >= 0) {
            trace.end = now;
            state = "done";
        }
    }

    void loaded(ChunkEvent.Load event) {
        if (latch != null && event.getLevel() == level && CELL.equals(event.getChunk().getPos())) state = "reloaded";
    }

    void unloaded(ChunkEvent.Unload event) {
        if (latch == null || event.getLevel() != level || !CELL.equals(event.getChunk().getPos())) return;
        try {
            check(trace.unload < 0, "duplicate unload");
            trace.atUnload = read((LevelChunk) event.getChunk());
            trace.unload = level.getGameTime();
        } catch (RuntimeException ex) {
            state = "failed " + ex;
        }
    }

    void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("stopprobe").requires(s -> s.hasPermission(4) && s.getEntity() == null)
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(state), false);
                    return 1;
                });
        for (String action : List.of("pending", "pause", "save")) {
            root.then(Commands.literal(action).executes(ctx -> {
                if (action.equals("save") && state.equals("done")) {
                    try {
                        Files.writeString(Path.of("stop-trace.json"), new Gson().toJson(trace), StandardOpenOption.CREATE_NEW);
                    } catch (IOException ex) {
                        return 0;
                    }
                } else if (!action.equals("save") && state.equals("idle")) {
                    level = ctx.getSource().getServer().overworld();
                    trace.pause = action.equals("pause");
                    trace.armed = level.getGameTime();
                    state = "armed";
                } else return 0;
                ctx.getSource().sendSuccess(() -> Component.literal(action), false);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }
}
