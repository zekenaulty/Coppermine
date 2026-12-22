package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.stats.Stat;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A chest or barrel presenting the shared {@link TieredStorageEntity} (#392). The entity owns capacity, saving, openers
 * and automation; the block owns its shape, placement and how it looks and sounds when opened.
 */
interface TieredStorageBlock {
    StorageTier tier();

    /** The first viewer opened it, or the last one left. */
    void opened(Level level, BlockPos pos, BlockState state, boolean open);

    /** Opens the storage screen, honouring a lock, as vanilla chests and barrels do. */
    static InteractionResult open(Level level, BlockPos pos, Player player, Stat<?> stat) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof TieredStorageEntity storage) {
            player.openMenu(storage, buffer -> buffer.writeVarInt(storage.getContainerSize()));
            if (player.containerMenu instanceof TieredStorageMenu) {
                player.awardStat(stat);
                PiglinAi.angerNearbyPiglins(player, true);
            }
        }
        return InteractionResult.CONSUME;
    }

    /** Breaking drops the contents as vanilla containers do. An in-place upgrade empties the old block first. */
    static void dropContents(BlockState state, BlockState next, Level level, BlockPos pos) {
        Containers.dropContentsOnDestroy(state, next, level, pos);
    }

    static int signal(Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
