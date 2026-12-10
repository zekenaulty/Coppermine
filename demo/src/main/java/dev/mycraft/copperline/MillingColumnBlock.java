package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class MillingColumnBlock extends DryRefinerBlock<MillingColumnEntity> {
    public MillingColumnBlock(Properties p){super(p);}
    @Override public Class<MillingColumnEntity> getBlockEntityClass(){return MillingColumnEntity.class;}
    @Override public BlockEntityType<? extends MillingColumnEntity> getBlockEntityType(){return RefinerContent.COLUMN_ENTITY.get();}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos at,Player p,BlockHitResult hit){
        boolean collectionFace=hit.getDirection()==state.getValue(FACING)&&hit.getLocation().y-at.getY()<0.75;
        if(collectionFace||p.isShiftKeyDown()||!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty())
            return super.useWithoutItem(state,level,at,p,hit);
        if(level.isClientSide)return InteractionResult.SUCCESS;
        if(p instanceof ServerPlayer sp&&sp.canInteractWithBlock(at,0)&&Copperline.canUse(sp,at,InteractionHand.MAIN_HAND)
                &&level.getBlockEntity(at) instanceof MillingColumnEntity mill){
            sp.openMenu(new SimpleMenuProvider((id,inv,user)->new MillingOutletMenu(id,inv,mill),Component.literal("Milling Column")),at);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
