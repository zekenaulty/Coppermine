package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import java.util.List;

public final class RollCrusherBlock extends HorizontalKineticBlock implements IBE<RollCrusherEntity> {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty RIGHT=BooleanProperty.create("right_head"),ACTIVE=BooleanProperty.create("active"),
            INTEGRATED=BooleanProperty.create("integrated");
    public RollCrusherBlock(Properties p){super(p.pushReaction(PushReaction.BLOCK));registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(RIGHT,false).setValue(ACTIVE,false).setValue(INTEGRATED,false));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){super.createBlockStateDefinition(b);b.add(RIGHT,ACTIVE,INTEGRATED);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite()).setValue(INTEGRATED,true);}
    // State palettes from older worlds omit INTEGRATED and decode using the false default. Only a real kit placement installs the new housing.
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,ItemStack stack){
        super.setPlacedBy(level,pos,state,placer,stack);
        if(!(stack.getItem() instanceof RollCrusherItem))return;
        var placed=level.getBlockState(pos);if(!placed.is(this))return;
        if(!placed.getValue(INTEGRATED)||placed.getValue(RIGHT))level.setBlock(pos,placed.setValue(INTEGRATED,true).setValue(RIGHT,false),Block.UPDATE_ALL);
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof RollCrusherEntity unit){
            var cargo=stack.get(FanModuleContent.CARGO.get());
            if(cargo!=null)unit.restore(cargo.copyTag(),level.registryAccess());
            unit.setChanged();unit.sendData();
        }
    }
    @Override public Direction.Axis getRotationAxis(BlockState s){return s.getValue(FACING).getClockWise().getAxis();}
    @Override public boolean hasShaftTowards(LevelReader l,BlockPos p,BlockState s,Direction side){return s.getValue(INTEGRATED)?side.getAxis()==getRotationAxis(s):side==(s.getValue(RIGHT)?s.getValue(FACING).getCounterClockWise():s.getValue(FACING).getClockWise());}
    @Override public Class<RollCrusherEntity> getBlockEntityClass(){return RollCrusherEntity.class;}
    @Override public BlockEntityType<? extends RollCrusherEntity> getBlockEntityType(){return RefinerContent.CRUSHER_ENTITY.get();}
    @Override public boolean canHarvestBlock(BlockState s,BlockGetter l,BlockPos pos,Player p){return true;}
    @Override public InteractionResult onWrenched(BlockState s,UseOnContext c){return wrench(s,c);}
    @Override public InteractionResult onSneakWrenched(BlockState s,UseOnContext c){return wrench(s,c);}
    private InteractionResult wrench(BlockState state,UseOnContext c){
        if(c.getPlayer() instanceof ServerPlayer p)p.displayClientMessage(Component.literal(state.getValue(INTEGRATED)?"Mine the crusher to pack both rolls. Place it again to turn its Shaft to another axis.":"Mine either head to pack the pair. Placing the kit installs both rolls in one block."),true);
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }
    static boolean permitted(ServerPlayer p,RollCrusherEntity head,InteractionHand hand){
        return IntegrationContent.mayModify(p,head.getBlockPos(),hand) && (head.integrated() || RollCrusherEntity.ready(p.level(),head.peerPos())&&IntegrationContent.mayModify(p,head.peerPos(),hand));
    }
    @Override public boolean onDestroyedByPlayer(BlockState s,Level l,BlockPos pos,Player p,boolean harvest,FluidState fluid){
        if(p instanceof ServerPlayer sp&&l.getBlockEntity(pos) instanceof RollCrusherEntity e&&!permitted(sp,e,InteractionHand.MAIN_HAND)){
            sp.displayClientMessage(Component.literal(e.integrated()?"You need permission to pack this crusher.":"Load both heads and obtain permission at both before packing the rolls."),true);return false;
        }
        return super.onDestroyedByPlayer(s,l,pos,p,harvest,fluid);
    }
    @Override public BlockState playerWillDestroy(Level l,BlockPos pos,BlockState s,Player p){
        if(p instanceof ServerPlayer sp&&sp.isCreative()&&l.getBlockEntity(pos) instanceof RollCrusherEntity e&&permitted(sp,e,InteractionHand.MAIN_HAND)){
            var kit=e.kit();if(kit.has(FanModuleContent.CARGO.get()))Block.popResource(l,pos,kit);
        }
        return super.playerWillDestroy(l,pos,s,p);
    }
    // Loot is a projection, never a second live inventory. Vanilla playerDestroy queries it after onRemove.
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder ctx){
        if(ctx.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof RollCrusherEntity e){
            var k=e.retiring?e.removedKit:e.kit();if(!k.isEmpty())return List.of(k.copy());
        }
        return List.of();
    }
    @Override public void onRemove(BlockState s,Level l,BlockPos pos,BlockState next,boolean moving){
        if(!s.is(next.getBlock())&&!l.isClientSide&&l.getBlockEntity(pos) instanceof RollCrusherEntity e&&!e.retiring){
            var peer=e.peer();e.removedKit=e.kit();e.retiring=true;
            if(peer!=null){peer.retiring=true;l.removeBlock(peer.getBlockPos(),false);}
        }
        super.onRemove(s,l,pos,next,moving);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack s,BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(p.isShiftKeyDown()||s.isEmpty()||s.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem)return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var e=getBlockEntity(l,pos);
        if(e==null||!e.itemPort(Direction.UP).isItemValid(0,s))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(p instanceof ServerPlayer sp)||!permitted(sp,e,hand))return ItemInteractionResult.FAIL;
        var rest=e.itemPort(Direction.UP).insertItem(0,s,false);
        if(rest.getCount()==s.getCount())sp.displayClientMessage(e.readout(),true);
        else {
            if(s.is(net.minecraft.world.item.Items.COBBLED_DEEPSLATE)) e.watch(sp,false);
            p.setItemInHand(hand,rest);
        }
        return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty())return InteractionResult.PASS;
        if(l.isClientSide)return InteractionResult.SUCCESS;
        var e=getBlockEntity(l,pos);
        if(p instanceof ServerPlayer sp&&e!=null){
            var s=!p.isShiftKeyDown()&&permitted(sp,e,InteractionHand.MAIN_HAND)?e.itemPort(Direction.DOWN).extractItem(0,64,false):ItemStack.EMPTY;
            if(s.isEmpty())sp.displayClientMessage(e.readout(),true);else p.setItemInHand(InteractionHand.MAIN_HAND,s);
        }
        return InteractionResult.CONSUME;
    }
}
