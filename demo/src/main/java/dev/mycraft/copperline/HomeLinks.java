package dev.mycraft.copperline;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Absolute addresses owned by Copperline. Never infer positions from arbitrary item or mod tags. */
final class HomeLinks {
    private HomeLinks() {}

    private static boolean inside(BlockPos pos, BlockPos min, BlockPos max) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
            && pos.getY() >= min.getY() && pos.getY() <= max.getY()
            && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    /** Check the live site before copying, releasing claims or overwriting a site during revert. */
    static Optional<String> refusal(ServerLevel level, BlockPos min, BlockPos max) {
        for (var pos : HomeRelocation.chunks(min, max)) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) return Optional.of("the site is no longer loaded");
            for (var at : chunk.getBlockEntitiesPos()) {
                if (!inside(at, min, max)) continue;
                var be = level.getBlockEntity(at);
                // Reject an external link before resolving it. Never load or edit the far end.
                var peer = RemotePair.target(be);
                if (peer != null && (!inside(peer, min, max) || !peer.equals(RemotePair.peer(be))))
                    return Optional.of("unlink the remote end at " + at.toShortString()
                        + " first. A complete pair must fit inside the base");
                if (be instanceof PrecisionExtractorEntity extractor && extractor.batchTarget() != null
                        && !inside(extractor.batchTarget(), min, max))
                    return Optional.of("finish or release the extractor route at " + at.toShortString() + " first");
            }
        }
        return Optional.empty();
    }

    /** Only transform a private paste copy. The source NBT and its undo snapshot stay in original coordinates. */
    static CompoundTag forPaste(BlockState state, CompoundTag original, BlockPos offset) {
        if (offset.equals(BlockPos.ZERO)) return original;
        String key = address(state);
        if (key == null || !original.contains(key, Tag.TAG_LONG)) return original;
        var copy = original.copy();
        copy.putLong(key, BlockPos.of(original.getLong(key)).offset(offset).asLong());
        return copy;
    }

    @Nullable private static String address(BlockState state) {
        if (state.is(SolarThermalContent.REMOTE.get()) || state.getBlock() instanceof RemoteCogBlock) return "RemotePeer";
        if (state.getBlock() instanceof PrecisionExtractorBlock) return "BatchTarget";
        return null;
    }
}
