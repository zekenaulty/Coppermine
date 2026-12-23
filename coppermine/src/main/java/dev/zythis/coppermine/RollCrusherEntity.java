package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.items.*;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

public final class RollCrusherEntity extends KineticBlockEntity {
    UUID pair;
    boolean retiring;
    ItemStack removedKit=ItemStack.EMPTY;
    private ItemStack intake=ItemStack.EMPTY, batch=ItemStack.EMPTY;
    private final ArrayDeque<ItemStack> products=new ArrayDeque<>();
    private float remaining;
    private boolean rolled;
    private String recipeId="";
    private final WorksCommission commission = new WorksCommission(this, IntegrationPlan.Mastery.CRUSHER_GRIT);
    void watch(net.minecraft.server.level.ServerPlayer player, boolean requested){
        var machine = owner();
        if(machine != null) machine.commission.watch(player, requested);
    }
    private final IItemHandler in=new Port(true),out=new Port(false);
    public RollCrusherEntity(BlockPos p,BlockState s){super(RefinerContent.CRUSHER_ENTITY.get(),p,s);}
    @Override public float calculateStressApplied(){return lastStressApplied=(integrated()?2f:1f)*(float)BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get());}
    public Direction front(){return getBlockState().getValue(RollCrusherBlock.FACING);}
    public boolean integrated(){return getBlockState().getValue(RollCrusherBlock.INTEGRATED);}
    public boolean right(){return !integrated()&&getBlockState().getValue(RollCrusherBlock.RIGHT);}
    public BlockPos peerPos(){return worldPosition.relative(right()?front().getClockWise():front().getCounterClockWise());}
    static boolean ready(Level l,BlockPos p){return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
    private boolean current(){return !retiring&&!isRemoved()&&level!=null&&ready(level,worldPosition)&&level.getBlockEntity(worldPosition)==this;}
    public RollCrusherEntity peer(){
        if(integrated()||pair==null||level==null||!ready(level,peerPos()))return null;
        if(level.getBlockEntity(peerPos()) instanceof RollCrusherEntity e&&!e.integrated()&&!e.isRemoved()&&!e.retiring&&pair.equals(e.pair)&&e.front()==front()&&e.right()!=right())return e;
        return null;
    }
    private RollCrusherEntity owner(){if(!current())return null;if(integrated())return this;var partner=peer();return partner==null?null:right()?partner:this;}
    static boolean ticking(Level l,BlockPos p){
        if(l.isClientSide)return true;var chunk=l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
        return chunk!=null&&chunk.getFullStatus().isOrAfter(net.minecraft.server.level.FullChunkStatus.BLOCK_TICKING);
    }
    public String drive(){
        if(integrated()){
            if(level==null||isRemoved()||!ticking(level,worldPosition))return "crusher not ticking";
            if(isOverStressed())return "shaft overstressed";
            return getSpeed()==0?"shaft stopped":"inward";
        }
        var r=peer();if(r==null||!ticking(level,worldPosition)||!ticking(level,peerPos()))return "partner not ticking";
        var left=right()?r:this;var right=right()?this:r;
        float a=left.getSpeed(),b=right.getSpeed();
        if(left.isOverStressed()||right.isOverStressed())return "shaft overstressed";
        if(a==0)return "left shaft stopped";if(b==0)return "right shaft stopped";
        if(a*b>0)return "shafts turn together";
        if(Math.abs(a)!=Math.abs(b))return "match both RPM";
        return a*front().getAxisDirection().getStep()<0?"inward":"both rims push up";
    }
    public Component readout(){
        var other=peer();float a=getSpeed(),b=other==null?0:other.getSpeed();float left=right()?b:a,right=right()?a:b;
        var own=owner();
        String cargo=own==null?"":!own.products.isEmpty()&&!own.rolled?" · Collect the output":!own.batch.isEmpty()||own.rolled?" · Batch underway":!own.intake.isEmpty()?" · Feed queued":" · Feed from above";
        float impact=(float)BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get());
        if(integrated()){
            int demand=Math.round(Math.abs(getTheoreticalSpeed())*2*impact);
            return Component.literal("Shaft "+(int)a+" RPM \u00b7 Both rolls "+demand+" SU \u00b7 "+drive()+cargo);
        }
        return Component.literal("Left "+(int)left+" RPM / "+(int)(Math.abs(left)*impact)+" SU · Right "+(int)right+" RPM / "+(int)(Math.abs(right)*impact)+" SU · "+drive()+cargo);
    }
    @Override public boolean addToGoggleTooltip(java.util.List<Component> lines,boolean sneaking){super.addToGoggleTooltip(lines,sneaking);lines.add(readout());return true;}
    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||retiring||isRemoved())return;
        if(right()){if(getBlockState().getValue(RollCrusherBlock.ACTIVE)&&peer()==null)active(false);return;}
        var r=peer();
        if(!integrated()&&r==null){active(false);return;}
        if(!drive().equals("inward")||(!rolled&&!products.isEmpty())||(batch.isEmpty()&&intake.isEmpty()&&!rolled)){
            setWorking(false,r);return;
        }
        if(!rolled&&batch.isEmpty()){
            var rec=recipe(intake);
            if(rec.isEmpty()){products.add(intake);intake=ItemStack.EMPTY;changed();setWorking(false,r);return;}
            batch=intake;intake=ItemStack.EMPTY;remaining=rec.get().value().getProcessingDuration();recipeId=rec.get().id().toString();changed();
        }
        setWorking(true,r);
        float step=Mth.clamp((Math.abs(getSpeed())/50f*4f)/(rolled?1f:(float)(Math.log(batch.getCount())/Math.log(2))),.25f,20f);
        remaining-=step;
        if(!rolled&&remaining<20){
            var chosen=recipe(batch);
            if(chosen.isPresent()&&chosen.get().id().toString().equals(recipeId)){
                for(int i=0;i<batch.getCount();i++)for(var s:chosen.get().value().rollResults(level.random))merge(s);
                VillageSchematics.produced(this, "crushing", batch.getCount());
                commission.crushed(batch, products);
                if(batch.hasCraftingRemainingItem())merge(batch.getCraftingRemainingItem()); // same one return per admitted stack as Create's controller
            }else merge(batch); // a datapack removed/replaced the admitted recipe; return the real, unpaid inputs
            batch=ItemStack.EMPTY;rolled=true;remaining=0;changed();return; // Create clears its ProcessingInventory timer when it rolls
        }
        if(rolled&&remaining<=0){rolled=false;remaining=0;recipeId="";setWorking(false,r);changed();}
        else level.blockEntityChanged(worldPosition);
    }
    private void setWorking(boolean value,RollCrusherEntity legacyPartner){
        active(value);if(legacyPartner!=null)legacyPartner.active(value);
    }
    void active(boolean value){var s=getBlockState();if(!isRemoved()&&s.getValue(RollCrusherBlock.ACTIVE)!=value)level.setBlock(worldPosition,s.setValue(RollCrusherBlock.ACTIVE,value),net.minecraft.world.level.block.Block.UPDATE_CLIENTS|net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);}
    private void changed(){setChanged();sendData();}
    private Optional<RecipeHolder<StandardProcessingRecipe<RecipeWrapper>>> recipe(ItemStack s){
        if(s.isEmpty()||level==null)return Optional.empty();
        var v=new ItemStackHandler(1);v.setStackInSlot(0,s);var wrapper=new RecipeWrapper(v);
        Optional<RecipeHolder<StandardProcessingRecipe<RecipeWrapper>>> recipe=AllRecipeTypes.CRUSHING.find(wrapper,level);
        return recipe.isPresent()?recipe:AllRecipeTypes.MILLING.find(wrapper,level);
    }
    private void merge(ItemStack s){
        if(s.isEmpty())return;int n=s.getCount();
        for(var old:products)if(ItemStack.isSameItemSameComponents(old,s)){int add=Math.min(n,old.getMaxStackSize()-old.getCount());if(add>0){old.grow(add);n-=add;}if(n==0)return;}
        while(n>0){int count=Math.min(n,s.getMaxStackSize());products.add(s.copyWithCount(count));n-=count;}
    }
    public IItemHandler itemPort(Direction side){return side==Direction.UP?in:side==Direction.DOWN?out:null;}
    private final class Port implements IItemHandler {
        final boolean input;Port(boolean input){this.input=input;}
        public int getSlots(){return 1;}
        public ItemStack getStackInSlot(int i){
            var o=owner();return i!=0||o==null?ItemStack.EMPTY:input?o.intake.copy():o.rolled||o.products.isEmpty()?ItemStack.EMPTY:o.products.getFirst().copy();
        }
        public ItemStack insertItem(int i,ItemStack s,boolean sim){
            var o=owner();if(!input||i!=0||o==null||!o.drive().equals("inward")||s.isEmpty()||(!o.intake.isEmpty()&&!ItemStack.isSameItemSameComponents(s,o.intake))||o.recipe(s).isEmpty())return s;
            int n=Math.min(s.getCount(),s.getMaxStackSize()-o.intake.getCount());if(n<=0)return s;
            if(!sim){o.intake=s.copyWithCount(o.intake.getCount()+n);o.changed();}
            return s.copyWithCount(s.getCount()-n);
        }
        public ItemStack extractItem(int i,int n,boolean sim){
            var o=owner();if(input||i!=0||n<=0||o==null||o.rolled||o.products.isEmpty())return ItemStack.EMPTY;
            var target=o.products.getFirst();int count=Math.min(n,target.getCount());var out=target.copyWithCount(count);
            if(!sim){target.shrink(count);if(target.isEmpty())o.products.removeFirst();o.changed();}return out;
        }
        public int getSlotLimit(int i){return i==0?64:0;}
        public boolean isItemValid(int i,ItemStack s){var o=owner();return input&&i==0&&o!=null&&o.recipe(s).isPresent();}
    }
    private CompoundTag payload(HolderLookup.Provider r){
        var t=new CompoundTag();if(!intake.isEmpty())t.put("Intake",intake.save(r));if(!batch.isEmpty())t.put("Batch",batch.save(r));
        if(!batch.isEmpty()||rolled){t.putFloat("Work",remaining);t.putString("Recipe",recipeId);t.putBoolean("Rolled",rolled);}
        var list=new ListTag();for(var s:products)list.add(s.save(r));if(!list.isEmpty())t.put("Products",list);return t;
    }
    void restore(CompoundTag t,HolderLookup.Provider r){
        intake=ItemStack.parseOptional(r,t.getCompound("Intake"));batch=ItemStack.parseOptional(r,t.getCompound("Batch"));
        remaining=t.getFloat("Work");rolled=t.getBoolean("Rolled");recipeId=t.getString("Recipe");products.clear();
        for(var v:t.getList("Products",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)v);if(!s.isEmpty())products.add(s);}
    }
    public ItemStack kit(){
        var o=right()?peer():this;if(o==null||(!o.integrated()&&o.pair==null)||level==null)return ItemStack.EMPTY;
        var item=new ItemStack(getBlockState().getBlock());var t=o.payload(level.registryAccess());
        if(!t.isEmpty())item.set(FanModuleContent.CARGO.get(),CustomData.of(t));return item;
    }
    @Override protected void write(CompoundTag t,HolderLookup.Provider r,boolean packet){
        super.write(t,r,packet);if(!integrated()&&pair!=null)t.putUUID("RollPair",pair);
        if(!right())t.put("RollStock",payload(r));
    }
    @Override protected void read(CompoundTag t,HolderLookup.Provider r,boolean packet){
        super.read(t,r,packet);pair=!integrated()&&t.hasUUID("RollPair")?t.getUUID("RollPair"):null;if(!right())restore(t.getCompound("RollStock"),r);
    }
}
