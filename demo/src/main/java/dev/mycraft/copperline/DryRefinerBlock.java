package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;

public abstract class DryRefinerBlock<T extends com.simibubi.create.content.kinetics.base.KineticBlockEntity & DryRefinerControls> extends HorizontalKineticBlock implements IBE<T>{
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE=BooleanProperty.create("active");
    protected DryRefinerBlock(Properties p){super(p);registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(ACTIVE,false));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){super.createBlockStateDefinition(b);b.add(ACTIVE);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override public Direction.Axis getRotationAxis(BlockState s){return s.getValue(FACING).getClockWise().getAxis();}
    @Override public boolean hasShaftTowards(LevelReader l,BlockPos p,BlockState s,Direction d){return d.getAxis()==getRotationAxis(s);}
    @Override public InteractionResult onSneakWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){
        var p=context.getPlayer();
        if(p!=null && p.isCreative()){
            // Create omits drops for creative wrench dismantling. Regular creative mining packs the column once.
            if(p instanceof ServerPlayer sp)sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Mine the column to recover its contents and settings."),true);
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return super.onSneakWrenched(state,context);
    }
    // A pickaxe is faster, but a completed survival break always returns the machine and its stock.
    @Override public boolean canHarvestBlock(BlockState state,net.minecraft.world.level.BlockGetter view,BlockPos pos,Player player){return true;}
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player){
        T be=getBlockEntity(level,pos);
        if(!level.isClientSide && player.isCreative() && be!=null){
            var item=new ItemStack(this);item.applyComponents(be.collectComponents());
            if(item.has(FanModuleContent.CARGO.get()))Block.popResource(level,pos,item);
        }
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(p.isShiftKeyDown() || stack.isEmpty() || hit.getDirection()!=state.getValue(FACING))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var be=getBlockEntity(l,pos);
        if(be==null || !be.acceptsManual(stack))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(p instanceof ServerPlayer sp)||!IntegrationContent.mayModify(sp,pos,hand))return ItemInteractionResult.FAIL;
        return be.onHeldItem(sp,hand)?ItemInteractionResult.CONSUME:ItemInteractionResult.FAIL;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(!p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty())return InteractionResult.PASS;
        if(l.isClientSide)return InteractionResult.SUCCESS;
        if(p instanceof ServerPlayer sp && IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))
            withBlockEntityDo(l,pos,be->{if(sp.isShiftKeyDown())be.onConfigure(sp);else be.onEmptyHand(sp);});
        return InteractionResult.CONSUME;
    }
}
