package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** A charged process medium stays in the reservoir while the coupled shaft does the work. */
public abstract class FanModuleEntity extends KineticBlockEntity {
    public static final int CAPACITY=1000;
    private final FluidTank reservoir;
    private final int fanCount;
    private final Fluid medium;
    protected FanModuleEntity(BlockEntityType<?> type,BlockPos pos,BlockState state,Fluid medium,int fans){
        super(type,pos,state);this.fanCount=fans;this.medium=medium;
        reservoir=new FluidTank(CAPACITY,s->s.is(medium)){
            @Override protected void onContentsChanged(){
                setChanged();
                if(level!=null&&!level.isClientSide){sendData();if(!mediumReady())setActive(false);}
            }
        };
    }
    public FluidTank tank(){return reservoir;}
    // Capability users may cache a handler until invalidation. A stale face must never drain
    // a moved module or insert a second copy of its contents into the old block entity.
    public net.neoforged.neoforge.fluids.capability.IFluidHandler fluidPort(net.minecraft.core.Direction side){
        if(side==null || side!=getBlockState().getValue(FanModuleBlock.FACING))return null;
        return new net.neoforged.neoforge.fluids.capability.IFluidHandler(){
            private boolean connected(){return !isRemoved() && level!=null && level.hasChunkAt(worldPosition)
                && level.getBlockEntity(worldPosition)==FanModuleEntity.this && side==getBlockState().getValue(FanModuleBlock.FACING);}
            public int getTanks(){return 1;}
            public FluidStack getFluidInTank(int i){return i==0 && connected()?reservoir.getFluid().copy():FluidStack.EMPTY;}
            public int getTankCapacity(int i){return i==0 && connected()?CAPACITY:0;}
            public boolean isFluidValid(int i,FluidStack fluid){return i==0 && connected() && reservoir.isFluidValid(fluid);}
            public int fill(FluidStack fluid,FluidAction action){return connected()?reservoir.fill(fluid,action):0;}
            public FluidStack drain(FluidStack fluid,FluidAction action){return connected()?reservoir.drain(fluid,action):FluidStack.EMPTY;}
            public FluidStack drain(int amount,FluidAction action){return connected()?reservoir.drain(amount,action):FluidStack.EMPTY;}
        };
    }
    public boolean mediumReady(){return reservoir.getFluidAmount()==CAPACITY && reservoir.getFluid().is(medium);}
    public boolean workingDrive(){return mediumReady() && getSpeed()!=0;}
    @Override public float calculateStressApplied(){return lastStressApplied=(float)(fanCount*BlockStressValues.getImpact(AllBlocks.ENCASED_FAN.get()));}
    public void setActive(boolean active){
        if(level==null || level.isClientSide || isRemoved())return;
        var s=getBlockState();
        if(s.hasProperty(FanModuleBlock.ACTIVE) && s.getValue(FanModuleBlock.ACTIVE)!=active)
            level.setBlock(worldPosition,s.setValue(FanModuleBlock.ACTIVE,active),3);
    }
    protected Component statusText(){
        return Component.translatable("fan_module.coppermine.status",new FluidStack(medium,1).getHoverName(),reservoir.getFluidAmount(),
                (int)Math.abs(getSpeed()),Component.translatable("fan_module.coppermine."+(!mediumReady()?"fill":getSpeed()==0?"stopped":getBlockState().getValue(FanModuleBlock.ACTIVE)?"active":"ready")));
    }
    public boolean acceptsManual(ItemStack held){return false;}
    public boolean onHeldItem(ServerPlayer p,InteractionHand hand){return false;}
    public void onEmptyHand(ServerPlayer p){p.displayClientMessage(statusText(),true);}
    @Override public boolean addToGoggleTooltip(List<Component> info,boolean sneaking){
        super.addToGoggleTooltip(info,sneaking);info.add(statusText());return true;
    }
    protected void writeModule(CompoundTag tag,HolderLookup.Provider regs){}
    protected void readModule(CompoundTag tag,HolderLookup.Provider regs){}
    private CompoundTag payload(HolderLookup.Provider regs){
        var out=new CompoundTag();
        if(!reservoir.isEmpty())out.put("Reservoir",reservoir.writeToNBT(regs,new CompoundTag()));
        writeModule(out,regs);return out;
    }
    private void restore(CompoundTag tag,HolderLookup.Provider regs){
        var stored=new FluidTank(CAPACITY).readFromNBT(regs,tag.getCompound("Reservoir")).getFluid();
        reservoir.setFluid(stored.is(medium)?stored.copyWithAmount(Math.min(CAPACITY,stored.getAmount())):FluidStack.EMPTY);
        readModule(tag,regs);
    }
    @Override protected void write(CompoundTag tag,HolderLookup.Provider regs,boolean packet){
        super.write(tag,regs,packet);tag.put("CopperlineModule",payload(regs));
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider regs,boolean packet){
        super.read(tag,regs,packet);restore(tag.getCompound("CopperlineModule"),regs);
    }
    // Only stock, held batches and fluid move with the item. Never carry a Create network, source, or speed.
    @Override protected void collectImplicitComponents(DataComponentMap.Builder b){
        super.collectImplicitComponents(b);if(level==null)return;
        var data=payload(level.registryAccess());
        if(!data.isEmpty())b.set(FanModuleContent.CARGO.get(),CustomData.of(data));
    }
    @Override protected void applyImplicitComponents(DataComponentInput in){
        super.applyImplicitComponents(in);
        var data=in.get(FanModuleContent.CARGO.get());
        if(data!=null && level!=null){restore(data.copyTag(),level.registryAccess());setChanged();}
    }
}
