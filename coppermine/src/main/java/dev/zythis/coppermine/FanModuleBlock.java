package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

public abstract class FanModuleBlock<T extends FanModuleEntity> extends HorizontalKineticBlock implements IBE<T>{
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE=BooleanProperty.create("active");
    protected FanModuleBlock(Properties p){
        super(p);registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(ACTIVE,false));
    }
    @Override public void animateTick(BlockState state,Level level,BlockPos pos,net.minecraft.util.RandomSource random){
        super.animateTick(state,level,pos,random);
        if(!state.getValue(ACTIVE)||random.nextInt(3)!=0)return;
        var face=state.getValue(FACING);
        var vent=pos.relative(face);
        if(level.getBlockState(vent).isCollisionShapeFullBlock(level,vent))return;
        boolean hot=this instanceof ThermalExchangeBlock;
        double along=(random.nextDouble()-.5)*.55;
        double x=pos.getX()+.5+.53*face.getStepX()+along*face.getStepZ();
        double z=pos.getZ()+.5+.53*face.getStepZ()-along*face.getStepX();
        level.addParticle(hot?net.minecraft.core.particles.ParticleTypes.WHITE_SMOKE:net.minecraft.core.particles.ParticleTypes.FALLING_WATER,
                x,pos.getY()+(hot?.79:.58),z,.012*face.getStepX(),hot?.028:0,.012*face.getStepZ());
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){super.createBlockStateDefinition(b);b.add(ACTIVE);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override public void onBlockStateChange(LevelReader level,BlockPos pos,BlockState oldState,BlockState newState){
        super.onBlockStateChange(level,pos,oldState,newState);
        if(level instanceof net.minecraft.server.level.ServerLevel server && oldState.getBlock()==this && newState.getBlock()==this
                && oldState.getValue(FACING)!=newState.getValue(FACING))server.invalidateCapabilities(pos);
    }
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player){
        if(!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof FanModuleEntity be){
            var item=new ItemStack(this);
            item.applyComponents(be.collectComponents());
            if(item.has(FanModuleContent.CARGO.get()))Block.popResource(level,pos,item);
        }
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override public Direction.Axis getRotationAxis(BlockState s){return s.getValue(FACING).getClockWise().getAxis();}
    @Override public boolean hasShaftTowards(LevelReader l,BlockPos p,BlockState s,Direction face){return face.getAxis()==getRotationAxis(s);}
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(p.isShiftKeyDown()||stack.isEmpty())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        boolean container=stack.getItem() instanceof BucketItem || FluidUtil.getFluidHandler(stack).isPresent();
        var be=getBlockEntity(l,pos);
        boolean front=hit.getDirection()==s.getValue(FACING);
        if(!container && (!front || be==null || !be.acceptsManual(stack)))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(p instanceof ServerPlayer sp)||be==null||!IntegrationContent.mayModify(sp,pos,hand))return ItemInteractionResult.FAIL;
        if(container){
            if(!front || !FluidUtil.interactWithFluidHandler(p,hand,be.tank()))sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("fan_module.coppermine.bucket_hint"),true);
            return ItemInteractionResult.CONSUME;
        }
        return be.onHeldItem(sp,hand)?ItemInteractionResult.CONSUME:ItemInteractionResult.FAIL;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(p.isShiftKeyDown()||!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty())return InteractionResult.PASS;
        if(l.isClientSide)return InteractionResult.SUCCESS;
        if(p instanceof ServerPlayer sp && IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))
            withBlockEntityDo(l,pos,be->be.onEmptyHand(sp));
        return InteractionResult.CONSUME;
    }
}
