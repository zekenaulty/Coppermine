package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.HorizontalAxisKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import com.simibubi.create.content.equipment.wrench.WrenchItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Both flat ends of the gearbox couple to Create shafts. Nothing occupies the flume below; sealed tiers need no flume. */
public final class CompactWaterMillBlock extends HorizontalAxisKineticBlock implements IBE<CompactWaterMillEntity>, ConduitConnectable {
    final WaterMillTier tier;
    final boolean heavy;
    /** A water dynamo: the same mill with a generator on its gear train, making FE beside its rotation. */
    public final boolean dynamo;
    CompactWaterMillBlock(Properties properties, WaterMillTier tier) {this(properties,tier,false);}
    CompactWaterMillBlock(Properties properties, WaterMillTier tier, boolean dynamo) {
        super(properties);
        this.tier=tier;
        this.dynamo=dynamo;
        this.heavy=tier.large;
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_AXIS,Direction.Axis.Z));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var axis=getPreferredHorizontalAxis(ctx);
        if(axis==null || ctx.isSecondaryUseActive()) axis=ctx.getHorizontalDirection().getAxis();
        return defaultBlockState().setValue(HORIZONTAL_AXIS,axis);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player p,BlockHitResult hit){
        // Vanilla may also offer this hook after a held item declines use-on-block.
        if(p.isShiftKeyDown()||!p.getMainHandItem().isEmpty()||p.getOffhandItem().getItem() instanceof BlockItem
                ||p.getOffhandItem().getItem() instanceof WrenchItem)return InteractionResult.PASS;
        if(level.isClientSide)return InteractionResult.SUCCESS;
        if(p instanceof ServerPlayer sp && sp.canInteractWithBlock(pos,0) && Copperline.canUse(sp,pos,InteractionHand.MAIN_HAND)
                && level.getBlockEntity(pos) instanceof CompactWaterMillEntity mill){
            if(mill.dynamo()&&mill.lastFe()>0)
                PowerQuests.witness(sp,PowerQuests.DYNAMO_RUNNING,"Dynamo running · The river turns your shaft and fills the wire at once.");
            sp.openMenu(new SimpleMenuProvider((id,inv,user)->new CompactWaterMillMenu(id,inv,mill),state.getBlock().getName()),pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
    @Override public BlockState updateShape(BlockState state,Direction face,BlockState neighbour,LevelAccessor level,BlockPos pos,BlockPos other) {
        if(face==Direction.DOWN&&!level.isClientSide())level.scheduleTick(pos,this,1);
        return super.updateShape(state,face,neighbour,level,pos,other);
    }
    @Override public void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        super.onPlace(state,level,pos,old,moving);
        if(dynamo)FeNetwork.invalidate(level);
        if(!level.isClientSide)level.scheduleTick(pos,this,1);
    }
    @Override public void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource rng) {
        withBlockEntityDo(level,pos,CompactWaterMillEntity::checkDrive);
    }
    /** A dynamo's FE leaves through its top and the two sides beside the shaft. */
    @Override public boolean canConnectConduit(net.minecraft.world.level.BlockGetter level,BlockPos pos,BlockState state,Direction side,ConduitDomain domain){
        return dynamo&&domain==ConduitDomain.ENERGY&&side!=Direction.DOWN&&side.getAxis()!=state.getValue(HORIZONTAL_AXIS);
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        super.onRemove(state,level,pos,next,moving);
        if(dynamo&&!state.is(next.getBlock()))FeNetwork.invalidate(level);
    }
    @Override public Class<CompactWaterMillEntity> getBlockEntityClass(){return CompactWaterMillEntity.class;}
    @Override public BlockEntityType<? extends CompactWaterMillEntity> getBlockEntityType(){return WaterMillContent.ENTITY.get();}
}
