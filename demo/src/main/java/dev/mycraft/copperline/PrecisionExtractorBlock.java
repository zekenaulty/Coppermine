package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

public final class PrecisionExtractorBlock extends BaseEntityBlock implements com.simibubi.create.content.equipment.wrench.IWrenchable {
    public static final DirectionProperty FACING=BlockStateProperties.FACING;
    private final boolean chute;
    public PrecisionExtractorBlock(Properties p,boolean chute){super(p);this.chute=chute;registerDefaultState(stateDefinition.any().setValue(FACING,chute?Direction.DOWN:Direction.NORTH));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new PrecisionExtractorBlock(p,chute));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,chute?Direction.DOWN:c.getHorizontalDirection().getOpposite());}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return Block.box(1,1,1,15,15,15);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new PrecisionExtractorEntity(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide?null:createTickerHelper(t,PrecisionContent.ENTITY.get(),(w,p,b,e)->e.tick());}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(player instanceof ServerPlayer sp&&l.getBlockEntity(p) instanceof PrecisionExtractorEntity e&&Copperline.canUse(sp,p,InteractionHand.MAIN_HAND))sp.openMenu(e,p);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected List<net.minecraft.world.item.ItemStack> getDrops(BlockState s,LootParams.Builder b){return PackedWorkshop.packDrops(super.getDrops(s,b),b);}
    @Override public boolean canHarvestBlock(BlockState s,BlockGetter l,BlockPos p,Player player){return true;}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity who,net.minecraft.world.item.ItemStack stack){
        super.setPlacedBy(l,p,s,who,stack);
        if(l.getBlockEntity(p) instanceof PrecisionExtractorEntity e)e.afterUnpacking();
    }
    @Override public BlockState playerWillDestroy(Level l,BlockPos p,BlockState s,Player player){
        if(!l.isClientSide&&player.isCreative()&&l.getBlockEntity(p) instanceof PrecisionExtractorEntity e&&!e.isFactoryDefault()){
            var item=new net.minecraft.world.item.ItemStack(this);e.saveToItem(item,l.registryAccess());Block.popResource(l,p,item);
        }
        return super.playerWillDestroy(l,p,s,player);
    }
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moved){
        if(!s.is(next.getBlock()))l.updateNeighbourForOutputSignal(p,this);
        super.onRemove(s,l,p,next,moved);
    }
}
