package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Keep signal strength out of the already large multi-face blockstate. Wire stores no energy. */
public final class RedAlloyWireEntity extends BlockEntity {
    int signal;
    private boolean forwarding;

    public RedAlloyWireEntity(BlockPos pos, BlockState state) {
        super(LightingContent.WIRE_ENTITY.get(), pos, state);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            FeNetwork.invalidate(server);
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    IEnergyStorage input(Direction side) {
        if (side != null && !RedAlloyWireBlock.reaches(getBlockState(), side)) return null;
        return new IEnergyStorage() {
            @Override public int receiveEnergy(int amount, boolean simulate) {
                if (forwarding || isRemoved() || !(level instanceof ServerLevel server)) return 0;
                forwarding = true;
                try {
                    return FeNetwork.deliver(server, worldPosition, amount, false,
                            side == null ? null : worldPosition.relative(side), simulate);
                } finally {
                    forwarding = false;
                }
            }
            @Override public int extractEnergy(int amount, boolean simulate) { return 0; }
            @Override public int getEnergyStored() { return 0; }
            @Override public int getMaxEnergyStored() { return Integer.MAX_VALUE; }
            @Override public boolean canExtract() { return false; }
            @Override public boolean canReceive() { return true; }
        };
    }
}
