package qa.walkingfoundry;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import static qa.walkingfoundry.WalkingPilot.SPAN;
import static qa.walkingfoundry.WalkingPilot.require;

/** The bounded player selection. The fixed test track is outside the membership list. */
record Deck(int x, int y, int z, ListTag members) {
    boolean validSize() {
        return x >= 1 && x <= 5 && y >= 1 && y <= 4 && z >= 1 && z <= 5;
    }

    private static boolean inert(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("minecraft") && !state.hasBlockEntity() && state.getFluidState().isEmpty()
                && !state.isRandomlyTicking() && (state.is(Blocks.STONE) || state.is(Blocks.IRON_BLOCK)
                || state.is(Blocks.WAXED_COPPER_BLOCK) || state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.GLASS)
                || id.getPath().matches("[a-z_]+_(planks|log|concrete|wool)"));
    }

    static BlockState read(ServerLevel level, BlockPos pos) {
        require(level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.areEntitiesLoaded(ChunkPos.asLong(pos))
                && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null, "unloaded track");
        return level.getBlockState(pos);
    }

    void bind(ServerPlayer p, BlockPos start) {
        inspect(p, start, 0, 0, null, false);
    }

    Map<BlockPos, BlockState> inspect(ServerPlayer p, BlockPos start, int pose, int next,
                                      GlowItemFrame tray, boolean down) {
        var level = p.serverLevel();
        var at = start.east(pose);
        require(validSize() && at.closerToCenterThan(p.position(), 48), "stand near the deck");
        require(read(level, start.below(2)).is(Blocks.LODESTONE)
                && read(level, start.east(SPAN).below(2)).is(Blocks.LODESTONE), "missing berth");
        int end = Math.max(pose, next) + x;
        var swept = new AABB(start.east(Math.min(pose, next))).expandTowards(end - Math.min(pose, next) - 1, y, z - 1);
        require(level.getEntities(tray, swept).isEmpty(), "occupied crossing");

        var live = new LinkedHashMap<BlockPos, BlockState>();
        var observed = new ListTag();
        // Require a clear way back, including the holes, air gap below and roof clearance.
        // The untouched future track is read only to detect another datum.
        for (var cursor : BlockPos.betweenClosed(start.below(), start.offset(SPAN + x - 1, y, z - 1))) {
            var pos = cursor.immutable();
            var state = read(level, pos);
            require(state.is(Blocks.GOLD_BLOCK) == pos.equals(at), "missing or ambiguous datum");
            int dx = pos.getX() - start.getX();
            if (dx >= end) continue;
            require(PilotAccess.permits(p, pos), "protected track");
            // The ram shifts between two otherwise empty cells. Compare it in its
            // raised position only after verifying both cells in the live world.
            if (down && pos.equals(at.offset(1, 2, 2))) {
                require(state.is(Blocks.IRON_BLOCK), "missing lowered head");
                live.put(pos, state);
                continue;
            }
            if (down && pos.equals(at.offset(1, 3, 2))) {
                require(state.is(Blocks.AIR), "blocked lift");
                state = Blocks.IRON_BLOCK.defaultBlockState();
            } else if (state.is(Blocks.AIR)) continue;
            else live.put(pos, state);
            int dy = pos.getY() - at.getY();
            require(dx >= pose && dx < pose + x && dy >= 0 && dy < y, "blocked track or contact");
            require(inert(state), "only inert blocks");
            CompoundTag entry = NbtUtils.writeBlockState(state);
            entry.putLong("Offset", pos.subtract(at).asLong());
            observed.add(entry);
        }
        // Suppressing shape updates is safe only on a bare test track. Reject signs,
        // torches and other neighbors that may rely on a side of the moving build.
        for (var pos : live.keySet()) {
            for (var face : Direction.values()) {
                checkNeighbor(level, pos.relative(face));
                if (next != pose) checkNeighbor(level, pos.east(next - pose).relative(face));
            }
        }
        checkConnected(at, live.keySet());
        if (members.isEmpty()) members.addAll(observed);
        else require(observed.equals(members), "live build differs from receipt");
        return live;
    }

    static void checkConnected(BlockPos at, Set<BlockPos> positions) {
        var unseen = new HashSet<>(positions);
        var queue = new ArrayDeque<BlockPos>();
        queue.add(at);
        while (!queue.isEmpty()) {
            var current = queue.remove();
            if (unseen.remove(current))
                for (var face : Direction.values()) queue.add(current.relative(face));
        }
        require(unseen.isEmpty(), "disconnected selection");
    }

    private static void checkNeighbor(ServerLevel level, BlockPos pos) {
        var state = read(level, pos);
        require(state.is(Blocks.AIR) || inert(state), "unsafe neighbor");
    }

    void translate(ServerPlayer p, BlockPos start, int pose, int next, GlowItemFrame tray) {
        var live = inspect(p, start, pose, next, tray, false);
        var level = p.serverLevel();
        // Snapshot the union before any write. A one-cell translation overlaps its own source.
        var before = new LinkedHashMap<>(live);
        var after = new LinkedHashMap<BlockPos, BlockState>();
        live.keySet().forEach(pos -> after.put(pos, Blocks.AIR.defaultBlockState()));
        live.forEach((pos, state) -> {
            var target = pos.east(next - pose);
            before.putIfAbsent(target, level.getBlockState(target));
            after.put(target, state);
        });
        replace(level, before, after);
    }

    static void stroke(ServerLevel level, BlockPos head, boolean down) {
        var from = down ? head : head.below();
        var to = down ? head.below() : head;
        var iron = Blocks.IRON_BLOCK.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        require(read(level, from) == iron && read(level, to) == air, "obstructed press");
        for (var face : Direction.values()) checkNeighbor(level, to.relative(face));
        replace(level, Map.of(from, iron, to, air), Map.of(from, air, to, iron));
    }

    private static void replace(ServerLevel level, Map<BlockPos, BlockState> before, Map<BlockPos, BlockState> after) {
        try {
            install(level, after);
        } catch (RuntimeException failure) {
            install(level, before);
            throw new IllegalStateException("step rolled back", failure);
        }
    }

    private static void install(ServerLevel level, Map<BlockPos, BlockState> states) {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        states.forEach((pos, state) -> {
            if (level.getBlockState(pos) != state)
                require(level.setBlock(pos, state, flags), "write refused");
        });
        states.forEach((pos, state) -> require(level.getBlockState(pos) == state, "incomplete step"));
    }
}
