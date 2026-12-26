package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * The storage core shared by tiered chests and barrels (#392): capacity from the block's tier, saving, the lock and
 * name of any container block, viewer counting and the item handler every side exposes. Presentation stays in the blocks.
 */
public final class TieredStorageEntity extends RandomizableContainerBlockEntity implements LidBlockEntity {
    private NonNullList<ItemStack> items;
    private long galleryLifetime;
    long galleryLifetime() { return galleryLifetime; }

    @Override public void setRemoved() {
        galleryLifetime++;
        super.setRemoved();
    }

    /** The metal of the trim when it isn't the tier's anchor metal (#426); null for the tier's own look. */
    private StorageFinish finish;
    private static final String FINISH_TAG = "Finish";
    /** The finish a barrel's block model draws its hoops in (#426); absent for the tier's own look. */
    public static final ModelProperty<StorageFinish> FINISH_MODEL = new ModelProperty<>();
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

    public StorageFinish finish() { return finish; }

    /** For a chest drawn in hand: shows a finish without telling anyone, since the entity is in no level. */
    public void showFinish(StorageFinish next) { finish = StorageFinish.forTier(tier(), next); }

    /** Sets the trim's metal and tells watching clients, so the chest or barrel repaints. */
    public void setFinish(StorageFinish next) {
        next = StorageFinish.forTier(tier(), next);
        if (next == finish) return;
        finish = next;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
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
        galleryLifetime++;
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(tier().slots(), ItemStack.EMPTY);
        if (!tryLoadLootTable(tag)) ContainerHelper.loadAllItems(tag, items, registries);
        finish = readFinish(tag);
    }

    private static StorageFinish readFinish(CompoundTag tag) {
        return tag.contains(FINISH_TAG) ? StorageFinish.CODEC.byName(tag.getString(FINISH_TAG)) : null;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!trySaveLootTable(tag)) ContainerHelper.saveAllItems(tag, items, registries);
        if (finish != null) tag.putString(FINISH_TAG, finish.id());
    }

    // The finish travels as an item component: placing applies it, and breaking copies it into the drop (#426).
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        finish = StorageFinish.forTier(tier(), input.get(TieredStorageContent.FINISH.get()));
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (finish != null) components.set(TieredStorageContent.FINISH.get(), finish);
    }

    @SuppressWarnings("deprecation")
    @Override public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(FINISH_TAG);
    }

    // Clients see only the finish: contents stay on the server, as for vanilla chests.
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (finish != null) tag.putString(FINISH_TAG, finish.id());
        return tag;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        repaint(readFinish(tag));
    }

    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        repaint(readFinish(packet.getTag()));
    }

    /** A barrel's hoops come from its block model's data, so a new finish needs fresh data and the block redrawn. */
    private void repaint(StorageFinish next) {
        finish = StorageFinish.forTier(tier(), next);
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override public ModelData getModelData() {
        return finish == null ? ModelData.EMPTY : ModelData.builder().with(FINISH_MODEL, finish).build();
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
