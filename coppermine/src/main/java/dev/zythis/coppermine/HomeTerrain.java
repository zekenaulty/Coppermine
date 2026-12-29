package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Gravity can carry part of a pasted column outside the snapshot before undo restores it. */
final class HomeTerrain {
    private static final int SUPPORT_DEPTH = 16;

    private HomeTerrain() {}

    static Optional<String> refusal(ServerLevel level, HomeRelocation.Record record, boolean undo) {
        if (!record.source.min().equals(record.min) || !record.source.max().equals(record.max)
                || !record.target.min().equals(record.targetMin()) || !record.target.max().equals(record.targetMax()))
            return Optional.of("the saved terrain bounds do not match the move");
        if (undo && java.util.stream.Stream.concat(record.sourceEntities.stream(), record.targetEntities.stream())
                .anyMatch(tag -> tag.getString("id").equals("minecraft:falling_block")))
            return Optional.of("the saved move contains a block in midair. The undo was kept for operator help");
        var reason = site(level, record.source, record.target, undo)
            .or(() -> site(level, record.target, record.source, undo));
        return undo ? reason.map(message -> message + ". Your undo is still available") : reason;
    }

    // At each site check both the proposed paste and the eventual return. Recheck the return
    // against today's footing on undo. The two snapshots use the same local y, z, x indices.
    private static Optional<String> site(ServerLevel level, HomeRelocation.Region original,
            HomeRelocation.Region swapped, boolean undo) {
        var min = original.min();
        var max = original.max();
        var area = HomeRelocation.box(min, max).expandTowards(0, 1, 0);
        var falling = new ArrayList<FallingBlockEntity>(1);
        level.getEntities(EntityTypeTest.forClass(FallingBlockEntity.class), area, entity -> true, falling, 1);
        if (!falling.isEmpty())
            return Optional.of("blocks are falling at " + falling.getFirst().blockPosition().toShortString()
                + ". Wait for them to settle and retry");

        int width = max.getX() - min.getX() + 1;
        int layer = width * (max.getZ() - min.getZ() + 1);
        var pos = new BlockPos.MutableBlockPos();
        for (int column = 0; column < layer; column++) {
            pos.set(min.getX() + column % width, min.getY(), min.getZ() + column / width);
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return Optional.of("terrain at " + pos.toShortString() + " is not loaded. Try again");
            if (undo && missingGravityBlock(chunk, pos, swapped.states(), column, layer))
                return Optional.of("a falling block is missing from the column at " + pos.toShortString()
                    + ". Check for blocks below the site and restore the missing material before retrying");
            if ((!undo && suspended(chunk, pos, swapped.states(), column, layer))
                    || suspended(chunk, pos, original.states(), column, layer))
                return Optional.of("terrain would be unsupported at " + pos.toShortString()
                    + ". Check the support under falling blocks before retrying");
        }
        return Optional.empty();
    }

    // Fallable also includes hanging dripstone, which needs support above it.
    private static boolean needsFloor(Block block) {
        return block instanceof FallingBlock || block instanceof BrushableBlock;
    }

    // On failure leave pos at the obstruction for the player. Otherwise restore the floor position.
    private static boolean suspended(LevelChunk chunk, BlockPos.MutableBlockPos pos,
            BlockState[] states, int column, int layer) {
        int floor = pos.getY();
        if (needsFloor(states[column].getBlock())) {
            // Gravel under the paste might itself be suspended. Never guess at a deeper stack.
            for (int d = 1; ; d++) {
                if (d > SUPPORT_DEPTH || floor - d < chunk.getMinBuildHeight()) return true;
                var below = chunk.getBlockState(pos.setY(floor - d));
                if (FallingBlock.isFree(below)) return true;
                if (!needsFloor(below.getBlock())) break;
            }
            pos.setY(floor);
        }
        for (int i = column + layer; i < states.length; i += layer) {
            if (needsFloor(states[i].getBlock()) && FallingBlock.isFree(states[i - layer])) {
                pos.setY(floor + i / layer);
                return true;
            }
        }
        // The paste can also remove the support of a block just outside its top.
        if (FallingBlock.isFree(states[states.length - layer + column])
                && needsFloor(chunk.getBlockState(pos.setY(floor + states.length / layer)).getBlock()))
            return true;
        pos.setY(floor);
        return false;
    }

    // Older moves can already have settled below the floor. A sound return footing alone
    // cannot detect that. Allow rearrangement within a column and ignore unrelated edits.
    private static boolean missingGravityBlock(LevelChunk chunk, BlockPos.MutableBlockPos pos,
            BlockState[] expected, int column, int layer) {
        int floor = pos.getY();
        var balance = new IdentityHashMap<Block, Integer>();
        for (int i = column; i < expected.length; i += layer) {
            var before = expected[i].getBlock();
            var now = chunk.getBlockState(pos.setY(floor + i / layer)).getBlock();
            if (before == now) continue;
            if (needsFloor(before)) balance.merge(before, 1, Integer::sum);
            if (needsFloor(now)) balance.merge(now, -1, Integer::sum);
        }
        pos.setY(floor);
        for (int missing : balance.values()) if (missing > 0) return true;
        return false;
    }
}
