package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class LogicBlockEntity extends BlockEntity {
    final LogicCircuit logic;
    private Direction lastFront;

    LogicBlockEntity(BlockPos pos, BlockState state) {
        super(LightingContent.LOGIC_ENTITY.get(), pos, state);
        logic = new LogicCircuit(((LogicBlock)state.getBlock()).type);
    }

    // A conductive neighbor can in turn ask for direct power from each of its neighbors.
    private static boolean available(Level level, BlockPos input) {
        if (!level.hasChunkAt(input)) return false;
        for (var side : Direction.Plane.HORIZONTAL) if (!level.hasChunkAt(input.relative(side))) return false;
        return true;
    }

    void step(Level level, BlockPos pos, BlockState state) {
        var front = state.getValue(LogicBlock.FACING);
        var rear = logic.type == LogicCircuit.Type.SEQUENCER ? Direction.UP : front.getOpposite();
        var second = switch (logic.type) {
            case SEQUENCER -> Direction.DOWN;
            case COUNTER -> front.getClockWise();
            default -> front.getCounterClockWise();
        };
        boolean loaded = available(level, pos.relative(rear))
                && (!logic.usesSecondInput() || available(level, pos.relative(second)));
        if (!loaded) {
            if (logic.rest()) level.blockEntityChanged(pos);
        } else {
            boolean a = level.getSignal(pos.relative(rear), rear) > 0;
            boolean b = logic.usesSecondInput() && level.getSignal(pos.relative(second), second) > 0;
            if (lastFront != front) logic.baseline(a);
            if (logic.step(a, b)) level.blockEntityChanged(pos);
        }
        boolean rerouted = lastFront != front;
        lastFront = loaded ? front : null;
        int active = logic.mask() == 0 ? 0 : Integer.numberOfTrailingZeros(logic.mask()) + 1;
        if (state.getValue(LogicBlock.OUTPUT) != active) {
            level.setBlock(pos, state.setValue(LogicBlock.OUTPUT, active), Block.UPDATE_CLIENTS);
            level.updateNeighborsAt(pos, state.getBlock());
        } else if (rerouted && active != 0) level.updateNeighborsAt(pos, state.getBlock());
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        logic.save(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        logic.load(tag);
        lastFront = null;
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (logic.packed() != 0) builder.set(LightingContent.LOGIC_SETTING.get(), logic.packed());
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        Integer value = input.get(LightingContent.LOGIC_SETTING.get());
        if (value != null) logic.unpack(value);
    }
    @Override public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Logic");
        tag.remove("Drive");
        tag.remove("Remaining");
    }
}
