package dev.mycraft.copperline.worldedit.server.undo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.annotation.Nullable;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Collects intended writes, then applies them the way vanilla /fill and /clone do. Containers are cleared
 * before replacement so nothing spills; block entities are captured for undo and restored from data.
 * Copies (paste, move, stack, undo) place without shape updates so attached blocks survive intermediate
 * states; pattern fills keep shape updates so fences and panes connect. Neighbours are notified last.
 * Create kinetic blocks keep their own data but not their old network: their saved network id and source
 * point at the place they were copied from, so they rejoin by propagation as Create's schematics do, and
 * generators re-derive their own speed (a wheel against its neighbours pops, as when a player places it).
 */
public final class EditSession {
    private final ServerLevel level;
    private final boolean copy;
    private final Map<BlockPos, Target> targets = new LinkedHashMap<>();

    private record Target(BlockState state, @Nullable CompoundTag data) {
    }

    private EditSession(ServerLevel level, boolean copy) {
        this.level = Objects.requireNonNull(level, "level");
        this.copy = copy;
    }

    /** A pattern fill: blocks connect to their new neighbours. */
    public static EditSession fill(ServerLevel level) {
        return new EditSession(level, false);
    }

    /** A copy of existing states and data: the states already describe their neighbours. */
    public static EditSession copy(ServerLevel level) {
        return new EditSession(level, true);
    }

    public ServerLevel level() {
        return level;
    }

    public void set(BlockPos pos, BlockState state) {
        set(pos, state, null);
    }

    /** Later writes to one position replace earlier ones; the position keeps its first queued order. */
    public void set(BlockPos pos, BlockState state, @Nullable CompoundTag data) {
        targets.put(pos.immutable(), new Target(state, data == null ? null : stripPosition(data)));
    }

    public int size() {
        return targets.size();
    }

    public EditOperation commit() {
        int flags = copy ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_CLIENTS;
        List<BlockChange> changes = new ArrayList<>();
        for (Map.Entry<BlockPos, Target> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            Target target = entry.getValue();
            BlockState before = level.getBlockState(pos);
            BlockEntity existing = level.getBlockEntity(pos);
            CompoundTag beforeData = existing == null ? null : capture(existing);
            if (before == target.state() && (target.data() == null || target.data().equals(beforeData))) {
                continue;
            }
            Clearable.tryClear(existing);
            if (!level.setBlock(pos, target.state(), flags) && before != target.state()) {
                continue;
            }
            CompoundTag afterData = target.data();
            if (afterData != null) {
                BlockEntity placed = level.getBlockEntity(pos);
                if (placed != null) {
                    if (placed instanceof KineticBlockEntity kinetic) {
                        kinetic.warnOfMovement();
                    }
                    placed.loadWithComponents(withPosition(afterData, pos), level.registryAccess());
                    if (placed instanceof GeneratingKineticBlockEntity generator) {
                        // A water wheel keeps its flow score, so its flow check sees no change: restart it here.
                        generator.reActivateSource = true;
                    }
                    placed.setChanged();
                    level.sendBlockUpdated(pos, target.state(), target.state(), Block.UPDATE_CLIENTS);
                } else {
                    afterData = null;
                }
            }
            changes.add(new BlockChange(pos, before, target.state(), beforeData, afterData));
        }
        for (BlockChange change : changes) {
            level.blockUpdated(change.pos(), change.afterState().getBlock());
        }
        targets.clear();
        return new EditOperation(level.dimension(), changes);
    }

    /** The block entity's full data without its coordinates, for clipboards, templates and undo. */
    public static CompoundTag capture(BlockEntity blockEntity) {
        return stripPosition(blockEntity.saveWithFullMetadata(blockEntity.getLevel().registryAccess()));
    }

    private static CompoundTag stripPosition(CompoundTag data) {
        CompoundTag copy = data.copy();
        copy.remove("x");
        copy.remove("y");
        copy.remove("z");
        return copy;
    }

    private static CompoundTag withPosition(CompoundTag data, BlockPos pos) {
        CompoundTag copy = data.copy();
        copy.putInt("x", pos.getX());
        copy.putInt("y", pos.getY());
        copy.putInt("z", pos.getZ());
        return copy;
    }
}
