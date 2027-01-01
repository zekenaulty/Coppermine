package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.infrastructure.config.AllConfigs;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.items.IItemHandler;

/** Four water currents cross one stationary batch. Stored products are physical stacks, never a roll to replay. */
public final class HydraulicWashingChamberEntity extends FanModuleEntity {
    private ItemStack intake=ItemStack.EMPTY, batch=ItemStack.EMPTY;
    private final Deque<ItemStack> discharge=new ArrayDeque<>();
    private int workLeft;
    private final IItemHandler inPort=new Port(true), outPort=new Port(false);
    public HydraulicWashingChamberEntity(BlockPos pos,BlockState state){
        super(FanModuleContent.WASHING_ENTITY.get(),pos,state,Fluids.WATER,4);
    }
    public IItemHandler itemPort(Direction side){return side==Direction.UP?inPort:side==Direction.DOWN?outPort:null;}
    private boolean current(){return !isRemoved() && level!=null && level.getBlockEntity(worldPosition)==this;}
    @Override public boolean acceptsManual(ItemStack s){return !s.isEmpty() && level!=null && AllFanProcessingTypes.SPLASHING.canProcess(s,level);}
    private void inventoryChanged(){setChanged();sendData();}
    public static int requiredExposures(int count){
        long time=(long)AllConfigs.server().kinetics.fanProcessingTime.get() * (1L+(Math.max(count,1)-1)/16);
        // FanProcessing.applyProcessing initializes the depot stack, then decrements through zero.
        return (int)Math.min(Integer.MAX_VALUE,time+3);
    }
    public int remainingExposures(){return workLeft;}
    public ItemStack workingStack(){return batch.copy();}
    private ItemStack enter(ItemStack s,boolean simulate){
        if(!current() || !acceptsManual(s) || (!intake.isEmpty() && !ItemStack.isSameItemSameComponents(intake,s)))return s;
        int put=Math.min(s.getCount(),s.getMaxStackSize()-intake.getCount());
        if(put<=0)return s;
        if(!simulate){if(intake.isEmpty())intake=s.copyWithCount(put);else intake.grow(put);inventoryChanged();}
        return s.copyWithCount(s.getCount()-put);
    }
    private ItemStack take(int amount,boolean simulate){
        if(!current() || amount<=0 || discharge.isEmpty())return ItemStack.EMPTY;
        ItemStack head=discharge.getFirst();int n=Math.min(amount,head.getCount());
        ItemStack out=head.copyWithCount(n);
        if(!simulate){head.shrink(n);if(head.isEmpty())discharge.removeFirst();inventoryChanged();}
        return out;
    }
    /** The live top slot and the chamber agree before either can notify its neighbors. */
    void drawCharge(HopperBlockEntity hopper, int slot) {
        var source = hopper.getItem(slot);
        int count = source.getCount() - enter(source, true).getCount();
        if (count <= 0) return;
        var paid = source.split(count);
        if (intake.isEmpty()) intake = paid;
        else intake.grow(count);
        if (!hopper.isOnCustomCooldown()) hopper.setCooldown(HopperBlockEntity.MOVE_ITEM_SPEED);
        hopper.setChanged();
        inventoryChanged();
    }

    /** Both slots change before either block notifies its neighbors. The down-port view
     * includes any discharge reservation. Only its exact head stack may be taken. */
    boolean dischargeInto(HopperBlockEntity hopper, int slot) {
        var sample = outPort.getStackInSlot(0);
        if (!WorkshopSpecialists.washed(sample)) return false;
        var old = hopper.getItem(slot);
        if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, sample)) return false;
        int count = Math.min(sample.getCount(), hopper.getMaxStackSize(sample) - old.getCount());
        if (count <= 0 || !hopper.canPlaceItem(slot, sample)) return false;
        var head = discharge.getFirst();
        head.shrink(count);
        if (head.isEmpty()) discharge.removeFirst();
        hopper.setItem(slot, sample.copyWithCount(count + old.getCount()));
        hopper.setChanged();
        inventoryChanged();
        return true;
    }

    // Downward automation cannot take sorted stock, even when stopped. A player
    // can still recover the same saved head using an empty hand.
    private boolean reserved() {
        return !discharge.isEmpty() && AssayRecovery.holds(this, WorkshopSpecialists.assayLot(this), discharge.peekFirst());
    }

    boolean washPending() { return !batch.isEmpty() || !intake.isEmpty() || !discharge.isEmpty(); }

    String washWait() {
        return discharge.isEmpty() ? "" : AssayRecovery.waiting(this, WorkshopSpecialists.assayLot(this), discharge.peekFirst());
    }

    int offerCatch(CopperlineConduitEntity split, ConduitPort port, ConduitObservation.Pulse pulse,
                   int batchSize, ConduitRoutes.Known routes) {
        if (!current()) return 0;
        int moved = WashAssay.move(this, discharge, split, port, pulse, batchSize, routes);
        if (moved > 0) inventoryChanged();
        return moved;
    }

    private final class Port implements IItemHandler {
        final boolean inlet;
        Port(boolean inlet){this.inlet=inlet;}
        public int getSlots(){return 1;}
        public ItemStack getStackInSlot(int i){return i!=0||!current()?ItemStack.EMPTY:inlet?intake.copy():discharge.isEmpty()||reserved()?ItemStack.EMPTY:discharge.getFirst().copy();}
        public ItemStack insertItem(int i,ItemStack s,boolean simulate){return inlet&&i==0?enter(s,simulate):s;}
        public ItemStack extractItem(int i,int n,boolean simulate){return !inlet&&i==0&&current()&&!reserved()?take(n,simulate):ItemStack.EMPTY;}
        public int getSlotLimit(int i){return i==0?64:0;}
        public boolean isItemValid(int i,ItemStack s){return inlet&&i==0&&current()&&acceptsManual(s);}
    }
    @Override public boolean onHeldItem(ServerPlayer p,InteractionHand h){
        var held=p.getItemInHand(h);if(!acceptsManual(held))return false;
        var left=enter(held,false);
        if(left.getCount()==held.getCount())p.displayClientMessage(Component.literal("The intake is full or holds a different item."),true);
        else p.setItemInHand(h,left);
        return true;
    }
    @Override public void onEmptyHand(ServerPlayer p){
        if(!p.getMainHandItem().isEmpty())return;
        var s=take(Integer.MAX_VALUE,false);
        if(!s.isEmpty()){p.setItemInHand(InteractionHand.MAIN_HAND,s);return;}
        super.onEmptyHand(p);
        if(!batch.isEmpty() || !intake.isEmpty())p.sendSystemMessage(Component.literal("Wash batch: "+describe(batch)+". Queued: "+describe(intake)+"."));
    }
    private static String describe(ItemStack s){return s.isEmpty()?"empty":s.getCount()+" × "+s.getHoverName().getString();}
    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide)return;
        if (!discharge.isEmpty() && level.getBlockEntity(worldPosition.below()) instanceof HopperBlockEntity
                && AssayRecovery.collect(this, WorkshopSpecialists.assayLot(this), discharge)) {
            inventoryChanged();
            if (!current()) return;
        }
        if (batch.isEmpty() && discharge.isEmpty() && workingDrive()) {
            AssayRecovery.feed(this, WorkshopSpecialists.assayLot(this));
            if (!current()) return;
        }
        // A blocked discharge holds the actual finished products and prevents starting another lot.
        if(!workingDrive() || !discharge.isEmpty() || (batch.isEmpty()&&intake.isEmpty())){setActive(false);return;}
        if(batch.isEmpty()){
            batch=intake;intake=ItemStack.EMPTY;
            if(!acceptsManual(batch)){finish(null);return;} // a datapack removed the previously accepted recipe
            workLeft=requiredExposures(batch.getCount());
        }
        // The raised head race accelerates real fan work. No water or no drive still stops it.
        setActive(true);
        if (!current() || !workingDrive()) return;
        boolean specialist = WorkshopSpecialists.active(this);
        int currents = specialist ? Math.clamp(Math.round(Math.abs(getSpeed()) * 0.625f), 4, 160) : 4;
        workLeft=Math.max(0,workLeft-currents);
        if(workLeft>0){setChanged();return;}
        var products = AllFanProcessingTypes.SPLASHING.process(batch,level);
        if (specialist && products != null) {
            var extra = WorkshopSpecialists.recovery(level, batch, products);
            if (!extra.isEmpty()) {
                products = new java.util.ArrayList<>(products);
                for (var stack : products) if (ItemStack.isSameItemSameComponents(stack, extra)) {
                    int fit = Math.min(extra.getCount(), stack.getMaxStackSize() - stack.getCount());
                    if (fit > 0) { stack.grow(fit); extra.shrink(fit); }
                }
                if (!extra.isEmpty()) products.add(extra);
            }
        }
        finish(products);
    }
    private void finish(java.util.List<ItemStack> rolled){
        if(rolled==null)discharge.addLast(batch.copy()); // recipe disappeared while processing
        else for(var s:rolled)if(!s.isEmpty()){
            VillageSchematics.produced(this, "washing", s.getCount());
            for(int remaining=s.getCount();remaining>0;){
                int n=Math.min(remaining,s.getMaxStackSize());discharge.addLast(s.copyWithCount(n));remaining-=n;
            }
        }
        batch=ItemStack.EMPTY;workLeft=0;setActive(false);inventoryChanged();
    }
    @Override protected void writeModule(CompoundTag t,HolderLookup.Provider r){
        if(!intake.isEmpty())t.put("Intake",intake.save(r));
        if(!batch.isEmpty()){t.put("Batch",batch.save(r));t.putInt("Remaining",workLeft);}
        var items=new ListTag();for(var s:discharge)items.add(s.save(r));if(!items.isEmpty())t.put("Products",items);
    }
    @Override protected void readModule(CompoundTag t,HolderLookup.Provider r){
        intake=ItemStack.parseOptional(r,t.getCompound("Intake"));batch=ItemStack.parseOptional(r,t.getCompound("Batch"));
        workLeft=batch.isEmpty()?0:Math.max(0,t.getInt("Remaining"));
        discharge.clear();var items=t.getList("Products",Tag.TAG_COMPOUND);
        for(var v:items){var s=ItemStack.parseOptional(r,(CompoundTag)v);if(!s.isEmpty())discharge.addLast(s);}
    }
}
