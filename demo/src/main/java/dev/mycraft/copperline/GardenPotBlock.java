package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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

/** Crop Pot or Tree Pot. Use a seed or sapling to plant, bone meal to hurry it, an empty hand to harvest. */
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
        if(!(l.getBlockEntity(pos) instanceof GardenPotEntity pot))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(pot.accepts(s)&&!pot.planted()){
            if(!l.isClientSide){pot.plant(s);if(!p.getAbilities().instabuild)s.shrink(1);}
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        if(s.is(Items.BONE_MEAL)&&pot.planted()&&!pot.ready()){
            if(!l.isClientSide){pot.boneMeal();if(!p.getAbilities().instabuild)s.shrink(1);l.levelEvent(1505,pos,15);}
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(!(l.getBlockEntity(pos) instanceof GardenPotEntity pot)||!pot.planted())return InteractionResult.PASS;
        if(l instanceof ServerLevel sl){
            if(pot.ready()){for(var d:pot.rollHarvest(sl))p.getInventory().placeItemBackInInventory(d);pot.harvested();}
            else if(p.isShiftKeyDown())p.getInventory().placeItemBackInInventory(pot.unplant());
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void onRemove(BlockState state,Level l,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock())&&l.getBlockEntity(pos) instanceof GardenPotEntity pot&&pot.planted())
            Containers.dropItemStack(l,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,pot.plant());
        super.onRemove(state,l,pos,next,moving);
    }
}
