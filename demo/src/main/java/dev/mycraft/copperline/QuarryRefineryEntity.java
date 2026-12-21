package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

/** Two metered millstones feed individual gravel charges into a pair of rolls on one axle. */
public final class QuarryRefineryEntity extends DryRefinerEntity {
    private static final String[] NAMES={"Cobble mill","Sand mill","Gravel rolls"};
    private static final int OUTPUTS=9, MAX_PRODUCTS=32;
    public static final int SAND=1,GRAVEL=2,FULL=3;
    private record Product(ItemStack stack,boolean forward,int order,boolean refund) {
        Product(ItemStack stack,boolean forward,int order){this(stack,forward,order,false);}
        static Product refund(ItemStack stack){return new Product(stack,false,FULL,true);}
        Product(ItemStack stack,boolean forward){this(stack,forward,FULL);}
    }
    private static final class Stage {
        ItemStack waiting=ItemStack.EMPTY, working=ItemStack.EMPTY;
        ResourceLocation recipe;
        String meshOrder="",siftDefinition="";
        ResourceLocation siftRecipe;
        int duration;
        int waitingOrder=FULL,job=FULL;
        float remaining;
        boolean rolled;
        final ArrayDeque<Product> products=new ArrayDeque<>();
    }
    private final Stage[] stages={new Stage(),new Stage(),new Stage()};
    private final NonNullList<ItemStack> output=NonNullList.withSize(OUTPUTS,ItemStack.EMPTY);
    private final java.util.EnumMap<Direction,Port> ports=new java.util.EnumMap<>(Direction.class);
    private int order=FULL;
    final RefineryOverflow overflow=new RefineryOverflow();
    final WorksCommission commission = new WorksCommission(this, IntegrationPlan.Mastery.QUARRY_FINES);
    boolean setOverflow(RefineryOverflow.Mode mode){
        if(mode==null||mode==overflow.mode||!live()||level.isClientSide)return false;
        overflow.mode=mode;setChanged();sendData();return true;
    }
    // The Works has no disposal log. Only an idle, otherwise pristine Quarry may erase its own log.
    private boolean canClearLog(){
        if(order!=FULL||overflow.mode!=RefineryOverflow.Mode.EXCESS||overflow.last==null||overflow.credited!=0
                ||!mesh.isEmpty()||output.stream().anyMatch(stack->!stack.isEmpty()))return false;
        for(var stage:stages)
            if(!stage.waiting.isEmpty()||!stage.working.isEmpty()||stage.rolled||!stage.products.isEmpty())return false;
        return true;
    }
    boolean clearLog(){
        if(!live()||level.isClientSide||!canClearLog())return false;
        overflow.reset();setChanged();sendData();return true;
    }
    CompoundTag overflowView(){
        var view=overflow.view(false,false);
        if(canClearLog())view.putBoolean("CanClearLog",true);
        for(int i=0;i<stages.length;i++){
            var stage=stages[i];
            if(stage.rolled||stage.products.isEmpty())continue;
            var first=stage.products.peek();
            var item=first.stack();
            if(first.forward()&&i<2){
                var waiting=stages[i+1].waiting;
                RefineryOverflow.blocked(view,NAMES[i]+" feed",item,waiting.getCount(),item.getMaxStackSize(),1);
            }else{
                int count=0,capacity=0;
                for(var stack:output)if(CountedTableDrawer.same(stack,item)){
                    count+=stack.getCount();capacity+=Math.min(64,item.getMaxStackSize());
                }
                RefineryOverflow.blocked(view,NAMES[i],item,count,capacity,OUTPUTS);
            }
        }
        return view;
    }
    private ItemStack mesh=ItemStack.EMPTY;
    private int lastDisplay=-1;

    public QuarryRefineryEntity(BlockPos pos,BlockState state){super(RefinerContent.REFINERY_ENTITY.get(),pos,state);for(var side:Direction.values())ports.put(side,new Port(side));}
    @Override public float calculateStressApplied(){
        return lastStressApplied=(float)(2*BlockStressValues.getImpact(AllBlocks.MILLSTONE.get())
                +2*BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get()));
    }
    public float workRemaining(int stage){return stages[stage].remaining;}
    public ItemStack stageInput(int stage){return stages[stage].working.copy();}
    public ItemStack installedMesh(){return mesh.copy();}
    public int productionOrder(){return order;}
    /** Only unpaid intake and delivered output trays belong to the manual storage-transfer dock. */
    ItemStack[] transferStock(){
        var items=new ItemStack[OUTPUTS+1];
        items[0]=stages[0].waiting.copy();
        for(int i=0;i<OUTPUTS;i++)items[i+1]=output.get(i).copy();
        return items;
    }
    /** Publish a validated dock transaction without notifying observers until its other side is committed. */
    void applyTransferStock(ItemStack[] items){
        if(items.length!=OUTPUTS+1)throw new IllegalArgumentException("Invalid refinery stock transfer");
        stages[0].waiting=items[0].copy();
        for(int i=0;i<OUTPUTS;i++)output.set(i,items[i+1].copy());
    }
    public static String orderName(int job){return switch(job){case SAND->"Sand";case GRAVEL->"Gravel";default->"Full line";};}
    public boolean setOrder(int job){
        if(job<SAND||job>FULL||job==order||!live()||level.isClientSide)return false;
        order=job;portsChanged();setChanged();sendData();return true;
    }
    private boolean selected(ItemStack stock){return !stock.isEmpty()&&(order==FULL||stock.is(order==SAND?Items.SAND:Items.GRAVEL));}
    private void portsChanged(){
        if(level instanceof net.minecraft.server.level.ServerLevel sl){
            sl.invalidateCapabilities(worldPosition);sl.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        }
    }
    @Override public void setBlockState(BlockState state){
        var was=getBlockState();super.setBlockState(state);
        if(was.hasProperty(DryRefinerBlock.FACING)&&state.hasProperty(DryRefinerBlock.FACING)
                &&was.getValue(DryRefinerBlock.FACING)!=state.getValue(DryRefinerBlock.FACING))portsChanged();
    }
    private void showInstalledMesh(){
        var state=getBlockState();var kind=RefineryMesh.of(mesh);
        if(state.getValue(QuarryRefineryBlock.MESH)!=kind)
            level.setBlock(worldPosition,state.setValue(QuarryRefineryBlock.MESH,kind),net.minecraft.world.level.block.Block.UPDATE_CLIENTS|net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
    }
    /** Exchange the actual one-item part with the active hand, including in creative or with a full pack. */
    boolean exchangeMesh(ServerPlayer p,InteractionHand hand,boolean remove){
        if(!live()||p.level()!=level||!p.canInteractWithBlock(worldPosition,0)||!IntegrationContent.mayModify(p,worldPosition,hand))return false;
        var held=p.getItemInHand(hand);
        if(remove){
            if(!p.isShiftKeyDown()||!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty()||mesh.isEmpty())return false;
        }else{
            if(p.isShiftKeyDown()||held.getCount()!=1||RefineryMesh.of(held)==RefineryMesh.NONE)return false;
            if(RefineryMesh.of(held)==RefineryMesh.of(mesh)){
                p.displayClientMessage(Component.literal("That weave is already installed."),true);return true;
            }
        }
        var previous=mesh;
        mesh=remove?ItemStack.EMPTY:held.copyWithCount(1);
        p.setItemInHand(hand,previous);
        showInstalledMesh();setChanged();sendData();
        p.displayClientMessage(toolLine(),true);
        return true;
    }
    public boolean isPaused(){return level!=null&&level.hasNeighborSignal(worldPosition);}
    public IItemHandler itemPort(Direction side){
        return side!=null&&(side==Direction.UP||side==Direction.DOWN||order!=FULL&&side==getBlockState().getValue(DryRefinerBlock.FACING).getOpposite())?ports.get(side):null;
    }
    private boolean live(){
        return level!=null&&!isRemoved()&&level.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4)!=null
                &&level.getBlockEntity(worldPosition)==this;
    }
    private RecipeHolder<? extends StandardProcessingRecipe<?>> recipe(int stage,ItemStack stack){
        if(level==null||stack.isEmpty())return null;
        RecipeHolder<? extends StandardProcessingRecipe<?>> chosen;
        if(stage==2){
            if(!stack.is(Items.GRAVEL))return null;
            var slot=new ItemStackHandler(1);slot.setStackInSlot(0,stack);
            chosen=AllRecipeTypes.CRUSHING.<RecipeWrapper,StandardProcessingRecipe<RecipeWrapper>>find(new RecipeWrapper(slot),level).orElse(null);
        }else{
            if(!stack.is(stage==0?Items.COBBLESTONE:Items.SAND))return null;
            chosen=AllRecipeTypes.MILLING.<RecipeInput,MillingRecipe>find(new SingleRecipeInput(stack),level).orElse(null);
        }
        // A station holds at most one native payout plus the stack's crafting remainder.
        return chosen!=null&&chosen.value().getProcessingDuration()>0&&chosen.value().getRollableResults().size()<MAX_PRODUCTS?chosen:null;
    }
    @Override public boolean acceptsManual(ItemStack s){return s.is(Items.COBBLESTONE)&&recipe(0,s)!=null;}
    private static int room(ItemStack dest,ItemStack src){
        if(!dest.isEmpty()&&!ItemStack.isSameItemSameComponents(dest,src))return 0;
        return Math.max(0,Math.min(src.getCount(),Math.min(64,src.getMaxStackSize())-dest.getCount()));
    }
    private final class Port implements IItemHandler {
        private final boolean input;
        private final Direction side;
        Port(Direction side){this.side=side;input=side==Direction.UP;}
        public int getSlots(){return live()&&itemPort(side)==this?(input?1:OUTPUTS):0;}
        public int getSlotLimit(int slot){return slot>=0&&slot<getSlots()?64:0;}
        public ItemStack getStackInSlot(int slot){
            if(slot<0||slot>=getSlots())return ItemStack.EMPTY;
            if(input)return stages[0].waiting.copy();
            var stock=output.get(slot);
            return !stock.isEmpty()&&(side==Direction.DOWN)==selected(stock)?stock.copy():ItemStack.EMPTY;
        }
        public boolean isItemValid(int slot,ItemStack s){return input&&slot==0&&live()&&acceptsManual(s);}
        public ItemStack insertItem(int slot,ItemStack s,boolean simulate){
            if(!isItemValid(slot,s)||(!simulate&&level.isClientSide))return s;
            Stage first=stages[0];int n=room(first.waiting,s);
            if(n>0&&!simulate){if(first.waiting.isEmpty())first.waiting=s.copyWithCount(n);else first.waiting.grow(n);setChanged();}
            return n==0?s:s.copyWithCount(s.getCount()-n);
        }
        public ItemStack extractItem(int slot,int amount,boolean simulate){
            if(input||slot<0||slot>=getSlots()||amount<=0||(!simulate&&level.isClientSide))return ItemStack.EMPTY;
            if((side==Direction.DOWN)!=selected(output.get(slot)))return ItemStack.EMPTY;
            return take(slot,amount,simulate);
        }
    }
    private ItemStack take(int slot,int amount,boolean simulate){
        var stock=output.get(slot);var result=stock.copyWithCount(Math.min(stock.getCount(),amount));
        if(!simulate&&!result.isEmpty()){stock.shrink(result.getCount());if(stock.isEmpty())output.set(slot,ItemStack.EMPTY);setChanged();}
        return result;
    }
    @Override public boolean onHeldItem(ServerPlayer p,InteractionHand hand){
        var held=p.getItemInHand(hand);if(!acceptsManual(held))return false;
        var rest=ports.get(Direction.UP).insertItem(0,held,false);
        if(rest.getCount()==held.getCount())p.displayClientMessage(Component.literal("The refinery intake is full or holds a different cobblestone stack."),true);
        else {
            p.setItemInHand(hand,rest);
            if(order == FULL && mesh.isEmpty()) commission.watch(p,false);
        }
        return true;
    }
    @Override public void onEmptyHand(ServerPlayer p){
        if(!p.getMainHandItem().isEmpty())return;
        // Help clear the old order even if fresh selected material keeps arriving.
        for(int pass=0;pass<2;pass++)for(int i=0;i<OUTPUTS;i++){
            if(selected(output.get(i))!=(pass==1))continue;
            var s=take(i,64,false);
            if(!s.isEmpty()){p.setItemInHand(InteractionHand.MAIN_HAND,s);return;}
        }
        onConfigure(p);
    }
    private String condition(){
        if(isPaused())return "paused by redstone";
        if(isOverStressed())return "shaft overstressed";
        if(!isRunning())return "shaft stopped";
        for(var stage:stages)if(!stage.products.isEmpty()&&!stage.rolled)return "products waiting for space";
        for(var stage:stages)if(!stage.working.isEmpty()||stage.rolled)return "running";
        return "ready";
    }
    private Component status(){
        int demand=Math.round(Math.abs(getTheoreticalSpeed())*calculateStressApplied());
        return Component.literal("Quarry Refinery · "+orderName(order)+" · "+condition()+" · "+Math.round(Math.abs(getSpeed()))+" RPM · "+demand+" SU");
    }
    private String progress(int i){
        Stage s=stages[i];
        if(s.rolled)return "ejecting";
        if(!s.products.isEmpty())return "output held";
        if(!s.working.isEmpty()&&s.duration>0)return Mth.clamp(Math.round((1-s.remaining/s.duration)*100),0,100)+"%";
        return s.waiting.isEmpty()?"idle":"queued";
    }
    private Component workLine(int i){
        var s=stages[i];var line=Component.literal(NAMES[i]+" · "+progress(i));
        if(i==2&&!s.working.isEmpty()){
            var part=RefineryMesh.fromName(s.meshOrder).sample();
            line.append(" · ").append(part.isEmpty()?Component.literal("ordinary crushing"):part.getHoverName());
        }
        if(!s.waiting.isEmpty())line.append(" · "+s.waiting.getCount()+" queued");
        return line;
    }
    private Component toolLine(){return mesh.isEmpty()?Component.literal("Gravel rolls · no mesh"):Component.literal("Installed mesh · ").append(mesh.getHoverName());}
    @Override public void onConfigure(ServerPlayer p){
        p.displayClientMessage(status(),true);
        p.sendSystemMessage(toolLine());
        p.sendSystemMessage(Component.literal("Overflow · ").append(overflow.mode.label()));
        for(int i=0;i<3;i++)p.sendSystemMessage(workLine(i));
        p.sendSystemMessage(Component.literal("Feed cobblestone above. Collect mixed products below. A redstone signal pauses the line."));
        p.sendSystemMessage(Component.literal("Use a mesh on the front to fit it. Crouch-use the front with empty hands to remove it. Gravel already in the rolls keeps its order."));
        p.sendSystemMessage(Component.literal("Use the upper front or a side with empty hands to set the output order and overflow."));
    }
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean sneaking){
        super.addToGoggleTooltip(lines,sneaking);lines.add(status());
        lines.add(toolLine());
        for(int i=0;i<3;i++)lines.add(workLine(i));
        return true;
    }
    @Override public void tick(){
        super.tick();
        if(level==null||level.isClientSide||isRemoved())return;
        showInstalledMesh();
        boolean active=false,changed=false;
        boolean powered=isRunning()&&!isPaused();
        for(int i=2;i>=0;i--){
            var s=stages[i];
            // A completed crusher roll still owes its ejection stroke. Never roll it twice.
            if(s.rolled){
                if(!powered)continue;
                s.rolled=false;active=true;changed=true;flush(i,s);continue;
            }
            // Gravity can release finished material even if the shaft stops or the redstone brake is on.
            if(!s.products.isEmpty()){
                changed|=flush(i,s);if(!s.products.isEmpty())continue;
            }
            if(!powered)continue;
            if(s.working.isEmpty()){
                if(s.waiting.isEmpty())continue;
                s.job=i==0?order:s.waitingOrder;s.working=s.waiting.split(1);changed=true;
                var chosen=recipe(i,s.working);
                if(chosen==null){s.products.add(Product.refund(s.working));clearWork(s);flush(i,s);continue;}
                s.recipe=chosen.id();s.duration=chosen.value().getProcessingDuration();s.remaining=s.duration;
                if(i==2&&!mesh.isEmpty()){
                    s.meshOrder=RefineryMesh.of(mesh).getSerializedName();
                    var draw=SiftingRecipe.find(level,s.working,mesh);
                    draw.ifPresent(profile->{s.siftRecipe=profile.id();s.siftDefinition=profile.value().definitionKey();});
                }
                active=true;
                if(i<2)continue; // Native mills initialize the timer on a separate tick.
            }
            active=true;changed=true;
            if(i<2){
                s.remaining=Math.max(0,s.remaining-Mth.clamp((int)Math.abs(getSpeed()/16f),1,512));
                if(s.remaining>0)continue;
            }else{
                // Create clamps RPM / log2(batch size) to 20 for every single-item wheel charge.
                s.remaining-=20f;
                if(s.remaining>=20f)continue;
            }
            var chosen=recipe(i,s.working);
            boolean valid = chosen != null && chosen.id().equals(s.recipe)
                    && chosen.value().getProcessingDuration() == s.duration;
            if(i==2) commission.finalRoll(valid && s.meshOrder.isEmpty() && s.job==FULL);
            if(!valid){
                s.products.add(Product.refund(s.working)); // changed datapack: return the still unpaid item
            }else if(i==2&&!s.meshOrder.isEmpty()){
                var sample=RefineryMesh.fromName(s.meshOrder).sample();
                var draw=s.siftRecipe==null||sample.isEmpty()?null:
                        SiftingRecipe.find(level,s.working,sample).filter(r->r.id().equals(s.siftRecipe)&&r.value().definitionKey().equals(s.siftDefinition)).orElse(null);
                if(draw==null)s.products.add(Product.refund(s.working)); // never substitute an ordinary crushing payout
                else {
                    for(var result:draw.value().roll(level.random))if(!result.isEmpty())s.products.add(new Product(result,false));
                    var remainder=s.working.getCraftingRemainingItem();if(!remainder.isEmpty())s.products.add(Product.refund(remainder.copy()));
                }
            }else{
                if (i == 2) VillageSchematics.produced(this, "refining", 1);
                for(var result:chosen.value().rollResults(level.random))if(!result.isEmpty()){
                    boolean forward=i+1<s.job&&((i==0&&result.is(Items.SAND))||(i==1&&result.is(Items.GRAVEL)));
                    s.products.add(new Product(result.copy(),forward,s.job));
                }
                var remainder=s.working.getCraftingRemainingItem();
                if(!remainder.isEmpty())s.products.add(Product.refund(remainder.copy()));
            }
            clearWork(s);
            if(i==2)s.rolled=true;
            else flush(i,s);
        }
        if(changed)setChanged();
        setActive(active);
        // Sync coarse progress for goggles instead of sending a stock packet on every processing tick.
        int display=0;
        for(var s:stages){
            int band=s.rolled?13:!s.products.isEmpty()?12:s.duration>0?1+Mth.clamp((int)(10*(1-s.remaining/s.duration)),0,10):0;
            display=display*14+band;
        }
        if(display!=lastDisplay&&(lastDisplay<0||display==0||(level.getGameTime()+worldPosition.asLong())%10==0)){
            lastDisplay=display;sendData();
        }
    }
    private static void clearWork(Stage s){s.working=ItemStack.EMPTY;s.recipe=null;s.duration=0;s.remaining=0;s.meshOrder="";s.siftRecipe=null;s.siftDefinition="";}
    private boolean flush(int i,Stage s){
        // Stage both destinations together. A blocked feed is never classified as output.
        var planned=output.stream().map(ItemStack::copy).toArray(ItemStack[]::new);
        var next=i<2?stages[i+1]:null;
        var waiting=next==null?ItemStack.EMPTY:next.waiting.copy();
        int order=next==null?FULL:next.waitingOrder;
        var retained=new ArrayDeque<Product>();
        var lost=new ArrayList<ItemStack>();
        boolean changed=false;
        int delivered=0;
        for(var lot:s.products){
            if(overflow.mode==RefineryOverflow.Mode.STOP&&!retained.isEmpty()){retained.add(lot);continue;}
            var src=lot.stack().copy();
            if(next!=null&&lot.forward()){
                int n=waiting.isEmpty()||order==lot.order()?room(waiting,src):0;
                if(n>0){
                    if(waiting.isEmpty()){waiting=src.copyWithCount(n);order=lot.order();}
                    else waiting.grow(n);
                    src.shrink(n);
                }
            }else{
                boolean represented=false;
                for(int pass=0;pass<2&&!src.isEmpty();pass++)for(int j=0;j<OUTPUTS&&!src.isEmpty();j++){
                    var dest=planned[j];
                    if(dest.isEmpty()!=(pass==1))continue;
                    if(CountedTableDrawer.same(dest,src))represented=true;
                    int n=room(dest,src);
                    if(n==0)continue;
                    if(dest.isEmpty())planned[j]=src.copyWithCount(n);else dest.grow(n);
                    if(i==2 && !lot.refund()) delivered |= commission.fraction(src);
                    src.shrink(n);represented=true;
                }
                if(!src.isEmpty()&&!lot.refund()&&overflow.mode.discards(represented)){
                    lost.add(src);src=ItemStack.EMPTY;
                }
            }
            changed|=src.getCount()!=lot.stack().getCount();
            if(!src.isEmpty())retained.add(new Product(src,lot.forward(),lot.order(),lot.refund()));
        }
        if(!changed)return false;
        for(int j=0;j<OUTPUTS;j++)output.set(j,planned[j]);
        if(next!=null){next.waiting=waiting;next.waitingOrder=order;}
        s.products.clear();s.products.addAll(retained);
        commission.delivered(delivered);
        if(overflow.record(lost)>0){
            overflow.lastStored=overflow.lastCapacity=0;
            for(var stack:output)if(CountedTableDrawer.same(stack,lost.getLast())){
                overflow.lastStored+=stack.getCount();overflow.lastCapacity+=Math.min(64,stack.getMaxStackSize());
            }
        }
        return true;
    }
    @Override protected void writeModule(CompoundTag t,HolderLookup.Provider regs){
        overflow.save(t);
        if(!mesh.isEmpty())t.put("Mesh",mesh.save(regs));
        if(order!=FULL)t.putInt("Order",order);
        ContainerHelper.saveAllItems(t,output,false,regs);
        for(int i=0;i<3;i++){
            var s=stages[i];var n=new CompoundTag();
            if(!s.waiting.isEmpty())n.put("Waiting",s.waiting.save(regs));
            if(i>0&&!s.waiting.isEmpty()&&s.waitingOrder!=FULL)n.putInt("WaitingOrder",s.waitingOrder);
            if(!s.working.isEmpty()){
                n.put("Working",s.working.save(regs));if(s.recipe!=null)n.putString("Recipe",s.recipe.toString());
                if(s.job!=FULL)n.putInt("Job",s.job);
                n.putInt("Duration",s.duration);n.putFloat("Remaining",s.remaining);
                if(i==2&&!s.meshOrder.isEmpty()){
                    n.putString("MeshOrder",s.meshOrder);
                    if(s.siftRecipe!=null){n.putString("SiftRecipe",s.siftRecipe.toString());n.putString("SiftDefinition",s.siftDefinition);}
                }
            }
            if(s.rolled)n.putBoolean("Rolled",true);
            if(!s.products.isEmpty()){
                var list=new ListTag();
                for(var prod:s.products){var tag=new CompoundTag();tag.put("Stack",prod.stack().save(regs));if(prod.refund())tag.putBoolean("Refund",true);if(prod.forward()){tag.putBoolean("Forward",true);if(prod.order()!=FULL)tag.putInt("Order",prod.order());}list.add(tag);}
                n.put("Products",list);
            }
            if(!n.isEmpty())t.put("Stage"+i,n);
        }
    }
    private static int readOrder(CompoundTag tag,String key){int value=tag.getInt(key);return value==SAND||value==GRAVEL?value:FULL;}
    @Override protected void readModule(CompoundTag t,HolderLookup.Provider regs){
        overflow.load(t);
        mesh=ItemStack.parseOptional(regs,t.getCompound("Mesh"));
        if(RefineryMesh.of(mesh)==RefineryMesh.NONE)mesh=ItemStack.EMPTY;
        else mesh.setCount(1);
        order=readOrder(t,"Order");output.clear();ContainerHelper.loadAllItems(t,output,regs);
        for(int i=0;i<3;i++){
            var n=t.getCompound("Stage"+i);var s=stages[i];
            s.waiting=ItemStack.parseOptional(regs,n.getCompound("Waiting"));
            s.working=ItemStack.parseOptional(regs,n.getCompound("Working"));
            s.waitingOrder=readOrder(n,"WaitingOrder");s.job=readOrder(n,"Job");
            s.recipe=n.contains("Recipe")?ResourceLocation.tryParse(n.getString("Recipe")):null;
            s.meshOrder=i==2&&!s.working.isEmpty()?n.getString("MeshOrder"):"";
            s.siftRecipe=s.meshOrder.isEmpty()?null:ResourceLocation.tryParse(n.getString("SiftRecipe"));
            s.siftDefinition=s.meshOrder.isEmpty()?"":n.getString("SiftDefinition");
            s.duration=Math.max(0,n.getInt("Duration"));s.remaining=Mth.clamp(n.getFloat("Remaining"),0,s.duration);
            s.rolled=i==2&&n.getBoolean("Rolled");s.products.clear();
            var products=n.getList("Products",Tag.TAG_COMPOUND);
            for(int j=0;j<Math.min(MAX_PRODUCTS,products.size());j++){
                var v=products.getCompound(j);var stack=ItemStack.parseOptional(regs,v.getCompound("Stack"));
                if(!stack.isEmpty())s.products.add(new Product(stack,v.getBoolean("Forward"),readOrder(v,"Order"),v.getBoolean("Refund")));
            }
        }
    }
}
