package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** A 1:1 shaft in the same Create stress network, never an independent source of power. */
public final class RemoteCogEntity extends KineticBlockEntity {
    BlockPos peer;
    private boolean waiting;

    @Override public void tick() {
        super.tick();
        if (peer == null || level == null || level.isClientSide || isRemoved()) return;
        // Create normally keeps a shaft's last speed when its source chunk unloads.
        // A wireless output must stop even if the two ends are far apart.
        if (RemotePair.peer(this) == null) {
            waiting = true;
            if (peer.equals(source)) {
                removeSource();
                detachKinetics();
                sendData();
            }
        } else if (waiting) {
            waiting = false;
            attachKinetics();
        }
    }

    public RemoteCogEntity(BlockPos pos, BlockState state) { super(SolarThermalContent.COG_ENTITY.get(), pos, state); }

    @Override public List<BlockPos> addPropagationLocations(IRotate block, BlockState state, List<BlockPos> neighbours) {
        var positions = super.addPropagationLocations(block, state, neighbours);
        var other = RemotePair.peer(this);
        if (other != null && !positions.contains(other)) positions.add(other);
        return positions;
    }

    @Override public boolean isCustomConnection(KineticBlockEntity other, BlockState state, BlockState otherState) {
        return other.getBlockPos().equals(RemotePair.peer(this));
    }

    @Override public float propagateRotationTo(KineticBlockEntity other, BlockState state, BlockState otherState,
                                                BlockPos diff, boolean shaft, boolean cog) {
        return isCustomConnection(other, state, otherState) ? 1 : super.propagateRotationTo(other, state, otherState, diff, shaft, cog);
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
        super.write(tag, registries, packet);
        if (peer != null) tag.putLong("RemotePeer", peer.asLong());
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
        super.read(tag, registries, packet);
        peer = tag.contains("RemotePeer") ? BlockPos.of(tag.getLong("RemotePeer")) : null;
    }
}
