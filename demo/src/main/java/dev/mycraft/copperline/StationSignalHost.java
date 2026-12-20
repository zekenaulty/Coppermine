package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Shared channel endpoint owner. A machine need not contain a workbench, drawers or control sockets. */
public interface StationSignalHost {
    Level getLevel();
    BlockPos getBlockPos();
    Direction front();
    boolean isRemoved();
    void setChanged();

    StationChannels channels();
    StationSignals signals();
    boolean offersSignal(StationSignals.Role role);
    boolean canViewChannels(Player player);

    default boolean portable() { return false; }
    default boolean drawerFull() { return false; }
    default StationControls controls() { return null; }

    /** Tables transfer the pause from block redstone to the selected channel. */
    default boolean pauseRequested(ServerLevel level, int endpoint) {
        if (endpoint == StationSignals.UNBOUND) return level.hasNeighborSignal(getBlockPos());
        return channels().observed(StationChannels.face(endpoint), endpoint & 15) > 0;
    }
}
