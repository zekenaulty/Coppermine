package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/** Three independent native milling cycles in series on one shaft. Each stone owns its input or its rolled products. */
public final class MillingColumnEntity extends DryRefinerEntity {
    private static final int STONES=3;
    public static final int SAND=4, GRAVEL=5;
    private int order=3, lastDisplay=-1;
    private net.minecraft.world.item.Item bottomItem;
    private final java.util.EnumMap<Direction,Port> ports=new java.util.EnumMap<>(Direction.class);
    private final Stone[] line={new Stone(),new Stone(),new Stone()};
    private final NonNullList<ItemStack> output=NonNullList.withSize(9,ItemStack.EMPTY);
    

    private record Product(ItemStack stack,boolean forward){}
    private static final class Stone {
        ItemStack waiting=ItemStack.EMPTY, working=ItemStack.EMPTY;
        int waitingGoal,goal,remaining,duration;
        ResourceLocation recipe;
        final Deque<Product> finished=new ArrayDeque<>();
    }

    public MillingColumnEntity(BlockPos pos,BlockState state){super(RefinerContent.COLUMN_ENTITY.get(),pos,state);for(Direction d:Direction.values())ports.put(d,new Port(d));}
    @Override public float calculateStressApplied(){return lastStressApplied=(float)(STONES*BlockStressValues.getImpact(AllBlocks.MILLSTONE.get()));}
    public int passes(){return Math.min(order,STONES);}
    public int productionOrder(){return order;}
    private static net.minecraft.world.item.Item grade(int job){return switch(job){case 1,SAND->net.minecraft.world.item.Items.SAND;case 2,GRAVEL->net.minecraft.world.item.Items.GRAVEL;default->null;};}
    private net.minecraft.world.item.Item outletItem(){return grade(order)!=null?grade(order):bottomItem;}
    int bottomItemId(){return outletItem()==null?0:net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(outletItem());}
    public ItemStack bottomSample(){return bottomItem==null?ItemStack.EMPTY:new ItemStack(bottomItem);}
    public boolean setOrder(int next){
        if(next<1||next>GRAVEL||next==order)return false;
        order=next;setChanged();sendData();notifyPorts();return true;
    }
    public boolean setBottomSample(ItemStack sample){
        // Store only the item ID. A sampled full machine, enchanted book, etc. never copies its cargo or components.
        if(grade(order)!=null)return false;
        var next=sample.isEmpty()?null:sample.getItem();if(next==bottomItem)return false;
        bottomItem=next;setChanged();sendData();notifyPorts();return true;
    }
    private void notifyPorts(){
        if(level instanceof net.minecraft.server.level.ServerLevel sl){
            sl.invalidateCapabilities(worldPosition);sl.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        }
    }
    @Override public void setBlockState(BlockState state){
        var was=getBlockState();super.setBlockState(state);
        if(was.hasProperty(DryRefinerBlock.FACING)&&state.hasProperty(DryRefinerBlock.FACING)
                &&was.getValue(DryRefinerBlock.FACING)!=state.getValue(DryRefinerBlock.FACING))notifyPorts();
    }
    private static boolean atEndpoint(int job,ItemStack s){
        return grade(job)!=null&&s.is(grade(job));
    }
    public int stageWork(int i){return line[i].remaining;}
    public ItemStack stageStock(int i){return line[i].working.copy();}
    public int occupiedStones(){int n=0;for(Stone s:line)if(!s.working.isEmpty())n++;return n;}
    private boolean live(){return level!=null&&!isRemoved()&&level.getBlockEntity(worldPosition)==this;}
    private RecipeHolder<MillingRecipe> milling(ItemStack s){
        if(level==null || s.isEmpty())return null;
        return AllRecipeTypes.MILLING.<RecipeInput,MillingRecipe>find(new SingleRecipeInput(s),level).filter(v->v.value().getProcessingDuration()>0).orElse(null);
    }
    private static boolean acceptsGrade(int order,ItemStack s){
        var target=grade(order);return target==null||s.is(target)||s.is(net.minecraft.world.item.Items.COBBLESTONE)
                ||target==net.minecraft.world.item.Items.GRAVEL&&s.is(net.minecraft.world.item.Items.SAND);
    }
    @Override public boolean acceptsManual(ItemStack s){return acceptsGrade(order,s)&&(atEndpoint(order,s)||milling(s)!=null);}
    private Direction rear(){return getBlockState().getValue(DryRefinerBlock.FACING).getOpposite();}
    public IItemHandler itemPort(Direction side){return side!=null&&(side==Direction.UP||side==Direction.DOWN||side==rear()&&outletItem()!=null)?ports.get(side):null;}
    private boolean visible(Direction side,ItemStack s){
        return !s.isEmpty()&&(side==Direction.DOWN?(outletItem()==null||s.is(outletItem())):side==rear()&&outletItem()!=null&&!s.is(outletItem()));
    }
    private ItemStack take(int n,int amount,boolean simulate){
        if(n<0||n>=output.size()||amount<=0)return ItemStack.EMPTY;var s=output.get(n);if(s.isEmpty())return ItemStack.EMPTY;
        int k=Math.min(s.getCount(),amount);var result=s.copyWithCount(k);
        if(!simulate){s.shrink(k);if(s.isEmpty())output.set(n,ItemStack.EMPTY);setChanged();}return result;
    }
    private final class Port implements IItemHandler {
        final Direction side;final boolean input;
        Port(Direction side){this.side=side;input=side==Direction.UP;}
        public int getSlots(){return !live()||itemPort(side)!=this?0:input?1:output.size();}
        public ItemStack getStackInSlot(int n){return n>=0&&n<getSlots()?(input?line[0].waiting.copy():visible(side,output.get(n))?output.get(n).copy():ItemStack.EMPTY):ItemStack.EMPTY;}
        public int getSlotLimit(int n){return n>=0 && n<getSlots()?64:0;}
        public boolean isItemValid(int n,ItemStack s){return input && n==0 && live() && acceptsManual(s);}
        public ItemStack insertItem(int n,ItemStack s,boolean simulate){
            if(!isItemValid(n,s))return s;
            var dest=line[0].waiting;
            int k=room(dest,s);if(k==0)return s;
            if(!simulate){if(dest.isEmpty())line[0].waiting=s.copyWithCount(k);else dest.grow(k);setChanged();}
            return s.copyWithCount(s.getCount()-k);
        }
        public ItemStack extractItem(int n,int amount,boolean simulate){
            if(input || n<0 || n>=getSlots() || amount<=0)return ItemStack.EMPTY;
            return visible(side,output.get(n))?take(n,amount,simulate):ItemStack.EMPTY;
        }
    }
    private static int room(ItemStack there,ItemStack s){
        if(!there.isEmpty()&&!ItemStack.isSameItemSameComponents(there,s))return 0;
        return Math.max(0,Math.min(s.getCount(),Math.min(64,s.getMaxStackSize())-there.getCount()));
    }
    @Override public boolean onHeldItem(ServerPlayer p,InteractionHand hand){
        var src=p.getItemInHand(hand);if(!acceptsManual(src))return false;
        var rem=ports.get(Direction.UP).insertItem(0,src,false);
        if(rem.getCount()==src.getCount())p.displayClientMessage(Component.literal("The milling intake is full or holds another material."),true);
        else p.setItemInHand(hand,rem);
        return true;
    }
    @Override public void onConfigure(ServerPlayer p){
        setOrder(passes()%3+1);p.displayClientMessage(orderMessage(),true);
    }
    private String orderName(){return order==SAND?"stop at sand":order==GRAVEL?"stop at gravel":order+(order==1?" pass":" passes");}
    private Component orderMessage(){return Component.literal("New milling work: "+orderName()+". Use an empty hand on a side to set the endpoint and outlets.");}
    @Override public void onEmptyHand(ServerPlayer p){
        if(!p.getMainHandItem().isEmpty())return;
        // The hatch gives priority to old off-grade stock so it can be cleared while the target line runs.
        for(int i=0;i<output.size();i++)if(visible(rear(),output.get(i))){p.setItemInHand(InteractionHand.MAIN_HAND,take(i,64,false));return;}
        for(int i=0;i<output.size();i++){var s=take(i,64,false);if(!s.isEmpty()){p.setItemInHand(InteractionHand.MAIN_HAND,s);return;}}
        p.displayClientMessage(status(),true);
        p.sendSystemMessage(orderMessage());
    }
    private boolean blocked(){for(var s:line)if(!s.finished.isEmpty())return true;return false;}
    private void syncDisplay(){
        int value=occupiedStones()+(blocked()?4:0);
        if(value!=lastDisplay){lastDisplay=value;sendData();}
    }
    private Component status(){
        boolean held=blocked();
        var rpm=Math.abs(getSpeed());String condition=isOverStressed()?"shaft overstressed":rpm==0?"shaft stopped":held?"products waiting for space":occupiedStones()>0?"milling":"ready";
        return Component.literal("Milling Column • "+orderName()+" • "+(int)rpm+" RPM • "+(int)(Math.abs(getTheoreticalSpeed())*calculateStressApplied())+" SU • "+occupiedStones()+"/3 stones occupied • "+condition);
    }
    @Override public boolean addToGoggleTooltip(java.util.List<Component> lines,boolean sneaking){
        super.addToGoggleTooltip(lines,sneaking);lines.add(status());return true;
    }
    @Override public void tick(){
        super.tick();if(level==null || level.isClientSide)return;
        if(!isRunning()){
            // The internal chutes can still release already-paid stock by gravity.
            for(int i=STONES-1;i>=0;i--)if(!line[i].finished.isEmpty() && flush(i,line[i]))setChanged();
            setActive(false);syncDisplay();return;
        }
        boolean active=false;
        int rate=Mth.clamp((int)Math.abs(getSpeed()/16f),1,512);
        // Downstream first: a product cannot also complete another cycle on the tick it was made.
        for(int i=STONES-1;i>=0;i--){
            var s=line[i];
            if(!s.finished.isEmpty()){if(flush(i,s))setChanged();if(!s.finished.isEmpty())continue;}
            if(s.working.isEmpty()){
                if(s.waiting.isEmpty())continue;
                int goal=i==0?order:s.waitingGoal;
                s.goal=goal;s.working=s.waiting.split(1);
                var r=atEndpoint(goal,s.working)||!acceptsGrade(goal,s.working)?null:milling(s.working);
                if(r==null){s.finished.add(new Product(s.working,false));s.working=ItemStack.EMPTY;flush(i,s);}
                else {s.recipe=r.id();s.duration=r.value().getProcessingDuration();s.remaining=s.duration;active=true;}
                setChanged();continue; // Native Millstone initializes the timer on its own tick.
            }
            active=true;s.remaining=Math.max(0,s.remaining-rate);setChanged();
            if(s.remaining>0)continue;
            var r=milling(s.working);
            if(r==null || !r.id().equals(s.recipe) || r.value().getProcessingDuration()!=s.duration){
                s.finished.add(new Product(s.working,false)); // recipe changed while the unpaid input was locked
            }else{
                VillageSchematics.produced(this, "milling", 1);
                var remainder=s.working.getCraftingRemainingItem();
                for(var product:r.value().rollResults(level.random))if(!product.isEmpty())
                    s.finished.add(new Product(product.copy(),i+1<Math.min(STONES,s.goal) && !atEndpoint(s.goal,product) && milling(product)!=null));
                if(!remainder.isEmpty())s.finished.add(new Product(remainder.copy(),false));
            }
            s.working=ItemStack.EMPTY;s.recipe=null;s.duration=0;flush(i,s);
        }
        setActive(active);syncDisplay();
    }
    private boolean flush(int i,Stone s){
        boolean changed=false;
        // A blocked byproduct does not hide another paid product that already has a place to go.
        for(var it=s.finished.iterator();it.hasNext();){
            var lot=it.next();var src=lot.stack();int before=src.getCount();
            if(lot.forward() && i+1<STONES){
                var next=line[i+1];int n=next.waiting.isEmpty()||next.waitingGoal==s.goal?room(next.waiting,src):0;
                if(n>0){if(next.waiting.isEmpty()){next.waiting=src.copyWithCount(n);next.waitingGoal=s.goal;}else next.waiting.grow(n);src.shrink(n);}
            }else{
                // Merge first. A filtered chute can reach every distinct product in the nine real output slots.
                for(int phase=0;phase<=1&&!src.isEmpty();phase++)for(int j=0;j<output.size()&&!src.isEmpty();j++){
                    var dest=output.get(j);if(dest.isEmpty()!=(phase==1))continue;int n=room(dest,src);
                    if(n>0){if(dest.isEmpty())output.set(j,src.copyWithCount(n));else dest.grow(n);src.shrink(n);}
                }
            }
            if(src.getCount()!=before)changed=true;
            if(src.isEmpty())it.remove();
        }
        return changed;
    }
    @Override protected void writeModule(CompoundTag t,HolderLookup.Provider r){
        if(order<=3&&order!=3)t.putInt("Passes",order);
        if(order>3)t.putString("Endpoint",order==SAND?"sand":"gravel");
        if(bottomItem!=null)t.putString("BottomItem",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(bottomItem).toString());
        ContainerHelper.saveAllItems(t,output,false,r);
        for(int i=0;i<STONES;i++){var s=line[i];if(s.waiting.isEmpty()&&s.working.isEmpty()&&s.finished.isEmpty())continue;
            var n=new CompoundTag();
            if(!s.waiting.isEmpty()){n.put("Waiting",s.waiting.save(r));if(i!=0)n.putInt("WaitingGoal",s.waitingGoal);}
            if(!s.working.isEmpty()){n.put("Working",s.working.save(r));if(s.recipe!=null)n.putString("Recipe",s.recipe.toString());n.putInt("Remaining",s.remaining);n.putInt("Duration",s.duration);}
            n.putInt("Goal",s.goal);
            if(!s.finished.isEmpty()){var products=new ListTag();for(var p:s.finished){var tag=new CompoundTag();tag.put("Stack",p.stack().save(r));tag.putBoolean("Forward",p.forward());products.add(tag);}n.put("Products",products);}
            t.put("Stone"+i,n);
        }
    }
    @Override protected void readModule(CompoundTag t,HolderLookup.Provider r){
        order=switch(t.getString("Endpoint")){case "sand"->SAND;case "gravel"->GRAVEL;default->t.contains("Passes")?Mth.clamp(t.getInt("Passes"),1,3):3;};
        var key=ResourceLocation.tryParse(t.getString("BottomItem"));bottomItem=key==null?null:net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).filter(it->it!=net.minecraft.world.item.Items.AIR).orElse(null);
        output.clear();ContainerHelper.loadAllItems(t,output,r);
        for(int i=0;i<STONES;i++){var n=t.getCompound("Stone"+i);var s=line[i];
            s.waiting=ItemStack.parseOptional(r,n.getCompound("Waiting"));s.waitingGoal=Mth.clamp(n.getInt("WaitingGoal"),1,GRAVEL);
            s.working=ItemStack.parseOptional(r,n.getCompound("Working"));s.goal=Mth.clamp(n.getInt("Goal"),1,GRAVEL);
            s.duration=n.getInt("Duration");s.remaining=n.getInt("Remaining");
            s.recipe=ResourceLocation.tryParse(n.getString("Recipe"));s.finished.clear();
            for(var v:n.getList("Products",Tag.TAG_COMPOUND)){var tag=(CompoundTag)v;var stack=ItemStack.parseOptional(r,tag.getCompound("Stack"));if(!stack.isEmpty())s.finished.add(new Product(stack,tag.getBoolean("Forward")));}
        }
    }
}
