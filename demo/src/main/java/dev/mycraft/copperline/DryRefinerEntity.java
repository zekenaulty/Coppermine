package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Independent shafts are reattached by Create; only real cargo, work and controls move with the block. */
public abstract class DryRefinerEntity extends KineticBlockEntity {
    protected DryRefinerEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state);}
    public boolean isRunning(){return getSpeed()!=0;}
    public void setActive(boolean active){
        if(level==null || level.isClientSide || isRemoved())return;
        var state=getBlockState();
        if(state.hasProperty(DryRefinerBlock.ACTIVE) && state.getValue(DryRefinerBlock.ACTIVE)!=active)
            level.setBlock(worldPosition,state.setValue(DryRefinerBlock.ACTIVE,active),3);
    }
    public abstract boolean acceptsManual(ItemStack held);
    public abstract boolean onHeldItem(ServerPlayer p,InteractionHand hand);
    public abstract void onEmptyHand(ServerPlayer p);
    public abstract void onConfigure(ServerPlayer p);
    protected abstract void writeModule(CompoundTag tag,HolderLookup.Provider regs);
    protected abstract void readModule(CompoundTag tag,HolderLookup.Provider regs);
    private CompoundTag stock(HolderLookup.Provider regs){var tag=new CompoundTag();writeModule(tag,regs);return tag;}
    @Override protected void write(CompoundTag tag,HolderLookup.Provider regs,boolean packet){
        super.write(tag,regs,packet);tag.put("CopperlineRefiner",stock(regs));
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider regs,boolean packet){
        super.read(tag,regs,packet);readModule(tag.getCompound("CopperlineRefiner"),regs);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder){
        super.collectImplicitComponents(builder);if(level==null)return;
        var data=stock(level.registryAccess());
        if(!data.isEmpty())builder.set(FanModuleContent.CARGO.get(),CustomData.of(data));
    }
    @Override protected void applyImplicitComponents(DataComponentInput input){
        super.applyImplicitComponents(input);var data=input.get(FanModuleContent.CARGO.get());
        if(data!=null && level!=null){readModule(data.copyTag(),level.registryAccess());setChanged();}
    }
}
