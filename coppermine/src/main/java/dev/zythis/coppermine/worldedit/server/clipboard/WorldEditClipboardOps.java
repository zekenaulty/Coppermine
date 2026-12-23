package dev.zythis.coppermine.worldedit.server.clipboard;

import dev.zythis.coppermine.worldedit.common.selection.SelectionState;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditClipboardOps {
    private WorldEditClipboardOps() {
    }

    public static ClipboardData copy(ServerLevel level, SelectionState selection, BlockPos pivotOffset) {
        return copy(level, selection, pivotOffset, BlockMask.ANY);
    }

    /** Cells the mask rejects are copied as air, as upstream WorldEdit's {@code //copy -m} does. */
    public static ClipboardData copy(ServerLevel level, SelectionState selection, BlockPos pivotOffset, BlockMask mask) {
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
                    if (!mask.test(state)) {
                        blocks.add(new ClipboardBlock(offset, Blocks.AIR.defaultBlockState()));
                        continue;
                    }
                    var blockEntity = level.getBlockEntity(pos);
                    blocks.add(new ClipboardBlock(offset, state,
                            blockEntity == null ? null : EditSession.capture(blockEntity)));
                }
            }
        }

        return new ClipboardData(min, maxOffset, blocks, pivotOffset);
    }

    /**
     * Clears what a cut copied and fills it with {@code leave}, as one undo step. The removal runs like a paste,
     * without shape updates until every block is written, so a torch is not knocked off its support before its own
     * write: it would drop an item the clipboard already holds and be missing from the undo record. The leave
     * pattern then goes in as an ordinary fill over the same positions, so its fences and panes connect; for air
     * that second pass changes nothing.
     */
    public static EditOperation cut(ServerLevel level, SelectionState selection, BlockMask mask, BlockPattern leave,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BlockPos> taken = new ArrayList<>();
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (selection.contains(pos) && mask.test(level.getBlockState(pos))) {
                        taken.add(pos.immutable());
                    }
                }
            }
        }

        EditSession removal = EditSession.copy(level);
        BlockState air = Blocks.AIR.defaultBlockState();
        taken.forEach(cell -> removal.set(cell, air));
        EditOperation removed = removal.commit();

        EditSession fill = EditSession.fill(level);
        taken.forEach(cell -> fill.set(cell, leave.pick(random)));
        EditOperation filled = fill.commit();

        // Undo replays in reverse and keeps the last write to a position, so each block returns to its original.
        List<dev.zythis.coppermine.worldedit.server.undo.BlockChange> changes = new ArrayList<>(removed.changes());
        changes.addAll(filled.changes());
        return new EditOperation(level.dimension(), changes);
    }

    /**
     * The cells a paste writes. {@code skipAir} leaves the world's block wherever the clipboard holds air (upstream
     * {@code -a}); a mask pastes only clipboard blocks that match it (upstream {@code -m}, the source mask).
     */
    public static ClipboardData filter(ClipboardData clipboard, boolean skipAir, @Nullable BlockMask mask) {
        if (!skipAir && mask == null) {
            return clipboard;
        }
        return clipboard.keeping(block -> (!skipAir || !block.state().isAir()) && (mask == null || mask.test(block.state())));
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
