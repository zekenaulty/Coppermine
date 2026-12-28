package dev.zythis.coppermine;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * A chest or barrel presenting the shared {@link TieredStorageEntity} (#392). The entity owns capacity, saving, openers
 * and automation; the block owns its shape, placement and how it looks and sounds when opened.
 */
abstract class TieredStorageBlock extends BaseEntityBlock {
    TieredStorageBlock(Properties properties) { super(properties); }

    public abstract StorageTier tier();

    /** The first viewer opened it, or the last one left. */
    public abstract void opened(Level level, BlockPos pos, BlockState state, boolean open);

    /** Opens the storage screen, honouring a lock, as vanilla chests and barrels do. */
    static InteractionResult open(Level level, BlockPos pos, Player player, Stat<?> stat) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof TieredStorageEntity storage) {
            if (StorageUpgrade.changing(level, pos)) return InteractionResult.CONSUME;
            if (storage.protectedStock()) {
                if (storage.stock() == null) {
                    TieredStorageMovement.recoveryHint(player);
                    return InteractionResult.CONSUME;
                }
                if (!(player instanceof ServerPlayer server) || !TieredStorageGuard.canUse(server, storage))
                    return InteractionResult.CONSUME;
            }
            player.openMenu(storage, buffer -> buffer.writeVarInt(storage.slots()));
            if (player.containerMenu instanceof TieredStorageMenu) {
                player.awardStat(stat);
                PiglinAi.angerNearbyPiglins(player, true);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
            boolean harvest, FluidState fluid) {
        return !TieredStorageMovement.blocked(level, pos)
                && super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !TieredStorageMovement.blocked(level, pos) && super.canEntityDestroy(state, level, pos, entity);
    }

    /** Refuse before either explosion loot or removal runs. */
    @Override protected void onExplosionHit(BlockState state, Level level, BlockPos pos, Explosion explosion,
            BiConsumer<ItemStack, BlockPos> drops) {
        if (!TieredStorageMovement.blocked(level, pos)) super.onExplosionHit(state, level, pos, explosion, drops);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!StorageUpgrade.changing(level, pos))
            Containers.dropContentsOnDestroy(state, next, level, pos);
        super.onRemove(state, level, pos, next, moved);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        var block = level.getBlockEntity(pos);
        return block instanceof TieredStorageEntity storage && storage.protectedStock()
                ? storage.signal() : AbstractContainerMenu.getRedstoneSignalFromBlockEntity(block);
    }
}
