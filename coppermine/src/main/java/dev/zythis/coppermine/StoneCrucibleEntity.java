package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class StoneCrucibleEntity extends BlockEntity implements PackedWorkshop.Machine {
    static final int STONE=8, LOGS=4, TIME=1200;
    // Escrow individual raw pieces until ignition so cancelling returns their original components.
    private final NonNullList<ItemStack> stock=NonNullList.withSize(STONE+LOGS,ItemStack.EMPTY);
    private int remaining;
    private boolean ready;
    StoneCrucibleEntity(BlockPos pos,BlockState state){super(FirstLavaContent.ENTITY.get(),pos,state);}
    int phase(){return ready?2:remaining>0?1:0;}
    int remaining(){return remaining;}
    private int count(int a,int b){int n=0;for(int i=a;i<b;i++)if(!stock.get(i).isEmpty())n++;return n;}
    private void insert(ServerPlayer p,ItemStack held,int a,int b){
        int n=0, available=held.getCount();
        for(int i=a;i<b&&n<available;i++)if(stock.get(i).isEmpty()){stock.set(i,held.copyWithCount(1));n++;}
        held.consume(n,p);setChanged();
    }
    private void cue(ServerPlayer p,String key,Object... args){p.displayClientMessage(Component.translatable("message.coppermine.crucible."+key,args),true);}
    void inspect(ServerPlayer p,boolean withdraw){
        if(ready){cue(p,"ready");return;}
        if(remaining>0){cue(p,"firing",(remaining+19)/20);return;}
        if(withdraw&&!isFactoryDefault()){
            for(int i=0;i<stock.size();i++){var part=stock.get(i);stock.set(i,ItemStack.EMPTY);if(!part.isEmpty())p.getInventory().placeItemBackInInventory(part);}
            setChanged();cue(p,"withdrawn");return;
        }
        var rock=count(0,STONE);var wood=count(STONE,stock.size());
        if(rock==STONE&&wood==LOGS)cue(p,"kindle");else cue(p,"load",rock,wood);
    }
    void use(ServerPlayer p,InteractionHand hand){
        var held=p.getItemInHand(hand);
        if(held.is(Items.BUCKET)&&ready){
            ready=false;publish();
            p.setItemInHand(hand,ItemUtils.createFilledResult(held,p,new ItemStack(Items.LAVA_BUCKET)));
            level.playSound(null,worldPosition,SoundEvents.BUCKET_FILL_LAVA,SoundSource.BLOCKS,1,1);
            if(!p.getAbilities().instabuild&&!Copperline.has(p,"field/first_lava")) Copperline.record(p,"field/first_lava");
            cue(p,"drawn");return;
        }
        if(ready||remaining>0){inspect(p,false);return;}
        if(held.is(Items.COBBLESTONE))insert(p,held,0,STONE);
        else if(held.is(ItemTags.LOGS_THAT_BURN))insert(p,held,STONE,stock.size());
        else if(held.is(FirstLavaContent.STARTER.get())&&count(0,STONE)==STONE&&count(STONE,stock.size())==LOGS){
            held.consume(1,p);stock.clear();remaining=TIME;publish();
            level.playSound(null,worldPosition,SoundEvents.FIRECHARGE_USE,SoundSource.BLOCKS,.65f,1.25f);cue(p,"firing",60);return;
        }
        inspect(p,false);
    }
    void publish(){
        setChanged();var s=getBlockState();
        if(level!=null&&!level.isClientSide&&s.hasProperty(StoneCrucibleBlock.PHASE)&&s.getValue(StoneCrucibleBlock.PHASE)!=phase())
            level.setBlock(worldPosition,s.setValue(StoneCrucibleBlock.PHASE,phase()),Block.UPDATE_ALL);
    }
    void advance(){
        if(remaining<=0){publish();return;}
        --remaining;
        if(remaining==0){ready=true;publish();level.playSound(null,worldPosition,SoundEvents.LAVA_POP,SoundSource.BLOCKS,.7f,.8f);}
        else if((remaining%20)==0)setChanged();
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r){
        super.saveAdditional(t,r);ContainerHelper.saveAllItems(t,stock,r);
        t.putInt("FiringRemaining",remaining);t.putBoolean("ReadyToDraw",ready);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r){
        super.loadAdditional(t,r);stock.clear();ContainerHelper.loadAllItems(t,stock,r);
        for(int i=0;i<stock.size();i++){var s=stock.get(i);if(i<STONE?!s.is(Items.COBBLESTONE):!s.is(ItemTags.LOGS_THAT_BURN))stock.set(i,ItemStack.EMPTY);else if(s.getCount()>1)s.setCount(1);}
        ready=t.getBoolean("ReadyToDraw");remaining=ready?0:Math.clamp(t.getInt("FiringRemaining"),0,TIME);
        if(phase()!=0)stock.clear();
    }
    @Override public boolean isFactoryDefault(){return phase()==0&&count(0,stock.size())==0;}
    @Override public boolean canResetMachine(){return isFactoryDefault();}
    @Override public void resetMachine(ServerPlayer p){}
}
