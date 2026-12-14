package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Crop Pot or Tree Pot. Use soil, a seed or sapling, bone meal or a water bucket on it to fill it. An empty hand
 * collects the harvest, or opens the pot when there is nothing to collect (crouch to always open it).
 */
public final class GardenPotBlock extends BaseEntityBlock {
    private static final MapCodec<GardenPotBlock> CODEC=simpleCodec(p->new GardenPotBlock(p,false));
    private static final VoxelShape CROP=Block.box(3,0,3,13,7,13), TREE=Block.box(1,0,1,15,9,15);
    public final boolean tree;
    public GardenPotBlock(Properties p,boolean tree){super(p);this.tree=tree;}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return tree?TREE:CROP;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new GardenPotEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return level.isClientSide?null:createTickerHelper(type,GardenContent.POT_ENTITY.get(),GardenPotEntity::tick);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack s,BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(!(l.getBlockEntity(pos) instanceof GardenPotEntity pot)||p.isShiftKeyDown())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        boolean free=p.getAbilities().instabuild;
        if(s.is(Items.WATER_BUCKET)&&pot.waterRoom()>=1000){
            if(!l.isClientSide){pot.pour(1000);if(!free)p.setItemInHand(hand,ItemUtils.createFilledResult(s,p,new ItemStack(Items.BUCKET)));
                l.playSound(null,pos,SoundEvents.BUCKET_EMPTY,SoundSource.BLOCKS,1f,1f);}
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        if(GardenPotEntity.soilOf(s)!=null&&pot.soil().isEmpty()){
            if(!l.isClientSide){pot.setSoil(s);if(!free)s.shrink(1);l.playSound(null,pos,SoundEvents.ROOTED_DIRT_PLACE,SoundSource.BLOCKS,1f,1f);}
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        if(pot.accepts(s)&&!pot.planted()){
            if(!l.isClientSide){pot.plant(s);if(!free)s.shrink(1);l.playSound(null,pos,SoundEvents.CROP_PLANTED,SoundSource.BLOCKS,1f,1f);}
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        if(s.is(Items.BONE_MEAL)&&pot.canGrow()&&!pot.ready()){
            if(!l.isClientSide){pot.boneMeal();if(!free)s.shrink(1);l.levelEvent(1505,pos,15);}
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(!(l.getBlockEntity(pos) instanceof GardenPotEntity pot))return InteractionResult.PASS;
        if(l instanceof ServerLevel sl&&p instanceof ServerPlayer sp){
            if(!p.isShiftKeyDown()&&(pot.hasOutputs()||pot.ready())){
                var harvestedState=pot.harvestState();
                var drops=pot.takeOutputs();
                if(pot.ready()){drops.addAll(pot.rollHarvest(sl));pot.harvested();}
                boolean omni=OmniHarvest.collects(sp);
                for(var d:drops){
                    if(omni)RewardDelivery.give(sp,d);else p.getInventory().placeItemBackInInventory(d);
                }
                if(omni&&!drops.isEmpty())HarvestSkill.creditHarvest(sl,pos,harvestedState,sp);
                l.playSound(null,pos,SoundEvents.CROP_BREAK,SoundSource.BLOCKS,.8f,1f);
            }else sp.openMenu(new SimpleMenuProvider((id,inv,who)->new GardenPotMenu(id,inv,pot),getName()),pos);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void onRemove(BlockState state,Level l,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock())&&l.getBlockEntity(pos) instanceof GardenPotEntity pot){
            var inv=pot.inventory();
            for(int i=0;i<inv.getSlots();i++)Containers.dropItemStack(l,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,inv.getStackInSlot(i).copy());
        }
        super.onRemove(state,l,pos,next,moving);
    }
}
