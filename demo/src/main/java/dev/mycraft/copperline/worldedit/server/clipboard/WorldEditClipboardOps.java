package dev.mycraft.copperline.worldedit.server.clipboard;

import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.undo.EditSession;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditClipboardOps {
    private WorldEditClipboardOps() {
    }

    public static ClipboardData copy(ServerLevel level, SelectionState selection, BlockPos pivotOffset) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos maxOffset = new BlockPos(
                max.getX() - min.getX(),
                max.getY() - min.getY(),
                max.getZ() - min.getZ());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<ClipboardBlock> blocks = new ArrayList<>();

        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    BlockPos offset = new BlockPos(x - min.getX(), y - min.getY(), z - min.getZ());
                    var blockEntity = level.getBlockEntity(pos);
                    blocks.add(new ClipboardBlock(offset, state,
                            blockEntity == null ? null : EditSession.capture(blockEntity)));
                }
            }
        }

        return new ClipboardData(min, maxOffset, blocks, pivotOffset);
    }

    public static EditOperation paste(ServerLevel level, ClipboardData clipboard, BlockPos targetPos) {
        BlockPos pivotOffset = clipboard.getPivotOffset();
        EditSession session = EditSession.copy(level);
        for (ClipboardBlock block : clipboard.getBlocks()) {
            session.set(targetPos.offset(block.offset()).subtract(pivotOffset), block.state(), block.data());
        }
        return session.commit();
    }
}
