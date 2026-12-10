package dev.mycraft.copperline;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;

/** Both shaft ends drive the same two stones and opposed rolls. */
public final class QuarryRefineryBlock extends DryRefinerBlock<QuarryRefineryEntity> {
    public static final EnumProperty<RefineryMesh> MESH=EnumProperty.create("mesh",RefineryMesh.class);
    public QuarryRefineryBlock(Properties properties) { super(properties);registerDefaultState(defaultBlockState().setValue(MESH,RefineryMesh.NONE)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){super.createBlockStateDefinition(builder);builder.add(MESH);}
    @Override public Class<QuarryRefineryEntity> getBlockEntityClass() { return QuarryRefineryEntity.class; }
    @Override public BlockEntityType<? extends QuarryRefineryEntity> getBlockEntityType() { return RefinerContent.REFINERY_ENTITY.get(); }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos at,Player p,InteractionHand hand,BlockHitResult hit){
        if(p.isShiftKeyDown()||hit.getDirection()!=state.getValue(FACING)||RefineryMesh.of(stack)==RefineryMesh.NONE)
            return super.useItemOn(stack,state,level,at,p,hand,hit);
        if(level.isClientSide)return ItemInteractionResult.SUCCESS;
        return p instanceof ServerPlayer sp&&level.getBlockEntity(at) instanceof QuarryRefineryEntity refinery&&refinery.exchangeMesh(sp,hand,false)
                ? ItemInteractionResult.CONSUME : ItemInteractionResult.FAIL;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos at,Player p,BlockHitResult hit){
        if(p.isShiftKeyDown()&&p.getMainHandItem().isEmpty()&&p.getOffhandItem().isEmpty()
                &&hit.getDirection()==state.getValue(FACING)&&level.getBlockEntity(at) instanceof QuarryRefineryEntity refinery
                &&!refinery.installedMesh().isEmpty()){
            if(level.isClientSide)return InteractionResult.SUCCESS;
            return p instanceof ServerPlayer sp&&refinery.exchangeMesh(sp,InteractionHand.MAIN_HAND,true)
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if(!p.isShiftKeyDown()&&p.getMainHandItem().isEmpty()&&p.getOffhandItem().isEmpty()
                &&(hit.getDirection()!=state.getValue(FACING)||hit.getLocation().y-at.getY()>=.75)){
            if(level.isClientSide)return InteractionResult.SUCCESS;
            if(p instanceof ServerPlayer sp&&sp.canInteractWithBlock(at,0)&&Copperline.canUse(sp,at,InteractionHand.MAIN_HAND)
                    &&level.getBlockEntity(at) instanceof QuarryRefineryEntity machine){
                sp.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,user)->new QuarryOrderMenu(id,inv,machine),
                        Component.literal("Quarry Refinery · Output order")),at);return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
        return super.useWithoutItem(state,level,at,p,hit);
    }
    @Override public InteractionResult onSneakWrenched(BlockState state,UseOnContext context){
        var player=context.getPlayer();
        if(player!=null&&player.isCreative()){
            if(player instanceof ServerPlayer sp)sp.displayClientMessage(Component.literal("Mine the refinery to recover the machine and its contents."),true);
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return super.onSneakWrenched(state,context);
    }
}
