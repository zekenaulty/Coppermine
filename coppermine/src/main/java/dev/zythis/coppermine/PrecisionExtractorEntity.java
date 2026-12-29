package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.*;

public final class PrecisionExtractorEntity extends BlockEntity implements MenuProvider,PackedWorkshop.Machine {
    public final ExtractionPolicy policy=new ExtractionPolicy();
    final List<ItemStack> buffer=new ArrayList<>();
    private boolean previousSignal, pulsePending;
    int targetCursor;
    private BlockPos lockedTarget;
    private String status="Ready";
    public PrecisionExtractorEntity(BlockPos p,BlockState s){super(PrecisionContent.ENTITY.get(),p,s);}
    public Direction output(){return getBlockState().getValue(PrecisionExtractorBlock.FACING);}
    public String status(){return status;}
    BlockPos batchTarget(){return lockedTarget;}
    public void releaseRoute(){lockedTarget=null;changed();}
    boolean enabledForFitting() {
        boolean signal = level.hasNeighborSignal(worldPosition);
        return switch (policy.redstone) {
            case ALWAYS -> true;
            case WITH_SIGNAL -> signal;
            case WITHOUT_SIGNAL -> !signal;
            case ONE_BATCH_PER_PULSE -> pulsePending || !buffer.isEmpty();
        };
    }

    public int buffered(){return buffer.stream().mapToInt(ItemStack::getCount).sum();}
    public void changed(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    public void tick(){
        if(!(level instanceof ServerLevel sl))return;
        boolean signal=level.hasNeighborSignal(worldPosition);
        if(signal&&!previousSignal&&policy.redstone==ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE){pulsePending=true;setChanged();}
        if(previousSignal!=signal){previousSignal=signal;setChanged();}
        if((level.getGameTime()+worldPosition.asLong())%8!=0)return;
        if(policy.redstone==ExtractionPolicy.Redstone.WITH_SIGNAL&&!signal||policy.redstone==ExtractionPolicy.Redstone.WITHOUT_SIGNAL&&signal){updateStatus("Paused by redstone");return;}
        var targets=targets(sl);
        if(targets.isEmpty()){updateStatus("No loaded output. Place a belt, depot or inventory at the outlet.");return;}
        if(buffer.isEmpty()){
            if(policy.redstone==ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE&&!pulsePending){updateStatus("Waiting for a pulse");return;}
            var sourcePos=worldPosition.relative(output().getOpposite());
            if(!level.hasChunkAt(sourcePos)){updateStatus("Source unloaded");return;}
            var source=level.getCapability(Capabilities.ItemHandler.BLOCK,sourcePos,output());
            if(source==null){updateStatus("No source behind inlet");return;}
            buffer.addAll(policy.reserve(source));
            if(buffer.isEmpty()){updateStatus(policy.mode==ExtractionPolicy.Mode.RECIPE_RATIO?"Waiting for recipe ingredients":"No matching extractable stock");return;}
            pulsePending=false;changed();
        }
        // A capped coal entry must not prevent flint in the same paid batch reaching the Basin.
        for(int entry=0;entry<buffer.size();entry++){
        var stack=buffer.get(entry);
        for(int n=0;n<targets.size();n++){
            int i=Math.floorMod(targetCursor+n,targets.size());var target=targets.get(i);
            if(lockedTarget!=null&&!lockedTarget.equals(target.pos()))continue;
            var t=target.handler();
            int count=stack.getCount();
            if(policy.stockLimit>0){
                long stock=0;
                for(int k=0;k<t.getSlots();k++){
                    var visible=t.getStackInSlot(k);
                    if(ExtractionPolicy.same(visible,stack))stock+=TieredStoragePort.quantity(t,k,visible);
                }
                count=(int)Math.min(count,Math.max(0,policy.stockLimit-stock));
            }
            if(count==0)continue;
            var piece=stack.copyWithCount(count);
            var simulated=ItemHandlerHelper.insertItemStacked(t,piece,true);
            int accepted=count-simulated.getCount();if(accepted<=0)continue;
            var rest=ItemHandlerHelper.insertItemStacked(t,stack.copyWithCount(accepted),false);
            int moved=accepted-rest.getCount();if(moved<=0)continue;
            var sample=stack.getItem();
            // The reservation can still stall. Only a real insertion into the adjacent receiver counts.
            if (getPersistentData().contains(WorkshopTrial.KEY) && target.pos().equals(worldPosition.relative(output()))) {
                var receiver = sl.getBlockEntity(target.pos());
                if (receiver instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity && WorkshopTrial.acceptedOutput(this, sample))
                    VillageSchematics.produced(this, "delivery", moved, sample);
                else if ((receiver instanceof com.simibubi.create.content.logistics.depot.DepotBlockEntity
                        || receiver instanceof com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity
                        || receiver instanceof com.simibubi.create.content.kinetics.saw.SawBlockEntity
                        || receiver instanceof com.simibubi.create.content.processing.basin.BasinBlockEntity)
                        && WorkshopTrial.acceptedInput(this, sample, moved))
                    VillageSchematics.produced(this, "intake", moved);
            }
            stack.shrink(moved);if(stack.isEmpty())buffer.remove(entry);
            if(buffer.isEmpty()){targetCursor=(i+1)%targets.size();lockedTarget=null;}else lockedTarget=target.pos();
            updateStatus(buffer.isEmpty()?"Delivered":"Delivering reserved batch");changed();
            ConduitTraffic.moved(sl,target.route(),output().getOpposite(),sample);return;
        }
        }
        updateStatus("Output full or at stock limit. Reserved items are safe.");
    }
    private void updateStatus(String s){if(!s.equals(status)){status=s;changed();}}
    private List<ConduitItemRouting.Target> targets(ServerLevel l){
        var front=worldPosition.relative(output());
        if(!l.hasChunkAt(front))return List.of();
        if(l.getBlockEntity(front) instanceof CopperlineConduitEntity)return ConduitItemRouting.targets(l,front,worldPosition,worldPosition.relative(output().getOpposite()));
        var t=l.getCapability(Capabilities.ItemHandler.BLOCK,front,output().getOpposite());
        if(t==null&&output().getAxis().isHorizontal()&&l.hasChunkAt(front.below()))t=l.getCapability(Capabilities.ItemHandler.BLOCK,front.below(),Direction.UP);
        return t==null?List.of():List.of(new ConduitItemRouting.Target(front,t));
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r){
        super.saveAdditional(t,r);t.put("Policy",policy.save(r));var b=new ListTag();for(var s:buffer)b.add(s.save(r));t.put("Buffer",b);
        if(lockedTarget!=null)t.putLong("BatchTarget",lockedTarget.asLong());
        t.putBoolean("Signal",previousSignal);t.putBoolean("Pulse",pulsePending);t.putInt("TargetCursor",targetCursor);t.putString("Status",status);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r){
        super.loadAdditional(t,r);policy.load(t.getCompound("Policy"),r);buffer.clear();
        for(var v:t.getList("Buffer",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)v);if(!s.isEmpty())buffer.add(s);}
        lockedTarget=t.contains("BatchTarget")?BlockPos.of(t.getLong("BatchTarget")):null;
        previousSignal=t.getBoolean("Signal");pulsePending=t.getBoolean("Pulse");targetCursor=t.getInt("TargetCursor");status=t.getString("Status");
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return saveWithoutMetadata(r);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public Component getDisplayName(){return Component.translatable(getBlockState().getBlock().getDescriptionId());}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new PrecisionMenu(id,inv,this);}
    @Override public boolean isFactoryDefault(){return buffer.isEmpty()&&level!=null&&policy.save(level.registryAccess()).equals(new ExtractionPolicy().save(level.registryAccess()));}
    @Override public void afterUnpacking(){lockedTarget=null;changed();}
    @Override public boolean canResetMachine(){return buffer.isEmpty();}
    @Override public void resetMachine(ServerPlayer p){policy.load(new CompoundTag(),level.registryAccess());previousSignal=false;pulsePending=false;changed();}
}
