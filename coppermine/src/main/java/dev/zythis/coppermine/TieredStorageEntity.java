package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The storage core shared by tiered chests and barrels (#392): capacity from the block's tier, saving, the lock and
 * name of any container block, viewer counting and the item handler every side exposes. Presentation stays in the blocks.
 */
public final class TieredStorageEntity extends RandomizableContainerBlockEntity implements LidBlockEntity {
    private NonNullList<ItemStack> items;
    private final ChestLidController lid = new ChestLidController();
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override protected void onOpen(Level level, BlockPos pos, BlockState state) {
            if (state.getBlock() instanceof TieredStorageBlock block) block.opened(level, pos, state, true);
        }
        @Override protected void onClose(Level level, BlockPos pos, BlockState state) {
            if (state.getBlock() instanceof TieredStorageBlock block) block.opened(level, pos, state, false);
        }
        @Override protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int before, int now) {
            level.blockEvent(pos, state.getBlock(), 1, now);
        }
        @Override protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof TieredStorageMenu menu && menu.storage() == TieredStorageEntity.this;
        }
    };

    public TieredStorageEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        items = NonNullList.withSize(tier().slots(), ItemStack.EMPTY);
    }

    public StorageTier tier() {
        return getBlockState().getBlock() instanceof TieredStorageBlock block ? block.tier() : StorageTier.COPPER;
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }

    /** Keeps this tier's size whatever list arrives, so contents can never land past the last slot. */
    @Override protected void setItems(NonNullList<ItemStack> next) {
        for (int i = 0; i < items.size(); i++) items.set(i, i < next.size() ? next.get(i) : ItemStack.EMPTY);
    }

    @Override protected Component getDefaultName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new TieredStorageMenu(id, inventory, this);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(tier().slots(), ItemStack.EMPTY);
        if (!tryLoadLootTable(tag)) ContainerHelper.loadAllItems(tag, items, registries);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!trySaveLootTable(tag)) ContainerHelper.saveAllItems(tag, items, registries);
    }

    @Override public void startOpen(Player player) {
        if (!remove && !player.isSpectator()) openers.incrementOpeners(player, level, worldPosition, getBlockState());
    }

    @Override public void stopOpen(Player player) {
        if (!remove && !player.isSpectator()) openers.decrementOpeners(player, level, worldPosition, getBlockState());
    }

    /** The scheduled check that closes the lid once every viewer has left or walked away. */
    void recheckOpen() {
        if (!remove) openers.recheckOpeners(level, worldPosition, getBlockState());
    }

    int viewers() { return openers.getOpenerCount(); }

    @Override public boolean triggerEvent(int id, int type) {
        if (id == 1) {
            lid.shouldBeOpen(type > 0);
            return true;
        }
        return super.triggerEvent(id, type);
    }

    static void lidTick(Level level, BlockPos pos, BlockState state, TieredStorageEntity storage) {
        storage.lid.tickLid();
    }

    @Override public float getOpenNess(float partialTicks) { return lid.getOpenness(partialTicks); }
}
