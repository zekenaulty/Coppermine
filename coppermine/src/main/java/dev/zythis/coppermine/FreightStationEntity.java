package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The physical 27 cargo slots are the ones exposed by the menu, hoppers and the freight service. */
public final class FreightStationEntity extends RandomizableContainerBlockEntity {
    private NonNullList<ItemStack> cargo=NonNullList.withSize(27,ItemStack.EMPTY);
    public FreightStationEntity(BlockPos pos,BlockState state){super(IntegrationContent.STATION_ENTITY.get(),pos,state);}
    @Override public int getContainerSize(){return 27;}
    @Override protected NonNullList<ItemStack> getItems(){return cargo;}
    @Override protected void setItems(NonNullList<ItemStack> value){cargo=value;}
    @Override protected Component getDefaultName(){return Component.translatable("block.coppermine.freight_station");}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inventory){return ChestMenu.threeRows(id,inventory,this);}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider access){
        super.saveAdditional(tag,access);if(!trySaveLootTable(tag))ContainerHelper.saveAllItems(tag,cargo,access);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider access){
        super.loadAdditional(tag,access);cargo=NonNullList.withSize(27,ItemStack.EMPTY);
        if(!tryLoadLootTable(tag))ContainerHelper.loadAllItems(tag,cargo,access);
    }
}
