package dev.mycraft.copperline;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Virtual outputs are visible only to the selected receiver, even when the adjacent space is occupied.
 * Index by the queried source so ordinary redstone queries never need to scan nearby blocks. */
public final class ConduitSignals {
    private record Output(BlockPos target, Direction face) {}
    private record Driver(BlockPos owner, BlockPos target) {}
    private record Power(int weak, int strong) {}
    private static final Map<ServerLevel, Map<BlockPos, Map<Driver, Power>>> LEVELS = new WeakHashMap<>();
    private final Map<Output, Power> active = new HashMap<>();

    public static int read(ServerLevel level, BlockPos source, Direction face, boolean direct, int vanilla) {
        var index = LEVELS.get(level);
        if (index == null || vanilla == 15) return vanilla;
        var sources = index.get(source);
        if (sources == null) return vanilla;
        var target = source.relative(face.getOpposite());
        for (var entry : sources.entrySet()) {
            if (!entry.getKey().target.equals(target)) continue;
            var power = entry.getValue();
            vanilla = Math.max(vanilla, direct ? power.strong : power.weak);
        }
        return vanilla;
    }

    void drive(ServerLevel level, CopperlineConduitEntity owner, BlockPos target, Direction face, int value, boolean strong) {
        var key = new Output(target, face);
        var next = new Power(value, strong ? value : 0);
        if (value == 0 ? active.remove(key) == null : next.equals(active.put(key, next))) return;
        var source = target.relative(face);
        var index = LEVELS.computeIfAbsent(level, k -> new HashMap<>());
        var sources = index.computeIfAbsent(source, k -> new HashMap<>());
        if (value == 0) {
            sources.remove(new Driver(owner.getBlockPos(), target));
            if (sources.isEmpty()) index.remove(source);
            if (index.isEmpty()) LEVELS.remove(level);
        } else sources.put(new Driver(owner.getBlockPos(), target), next);
        if (level.hasChunkAt(target)) {
            var block = owner.getBlockState().getBlock();
            level.neighborChanged(target, block, source);
            level.updateNeighborsAt(target, block);
        }
    }

    void prune(ServerLevel level, CopperlineConduitEntity owner) {
        for (var key : java.util.List.copyOf(active.keySet())) {
            var arm = Direction.fromDelta(key.target.getX() - owner.getBlockPos().getX(),
                    key.target.getY() - owner.getBlockPos().getY(), key.target.getZ() - owner.getBlockPos().getZ());
            if (owner.isSideClosed(arm) || !owner.rule(ConduitDomain.REDSTONE, arm, key.face, 0).insert)
                drive(level, owner, key.target, key.face, 0, false);
        }
    }

    void clear(ServerLevel level, CopperlineConduitEntity owner) {
        for (var key : java.util.List.copyOf(active.keySet())) drive(level, owner, key.target, key.face, 0, false);
    }
}
