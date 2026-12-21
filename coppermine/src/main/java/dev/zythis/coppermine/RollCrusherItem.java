package dev.zythis.coppermine;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class RollCrusherItem extends BlockItem {
    public RollCrusherItem(Block block,Properties p){super(block,p);}
    @Override public int getMaxStackSize(ItemStack s){return s.has(FanModuleContent.CARGO.get())?1:super.getMaxStackSize(s);}
    @Override public void appendHoverText(ItemStack s,TooltipContext c,java.util.List<Component> tips,TooltipFlag flag){
        super.appendHoverText(s,c,tips,flag);tips.add(Component.literal("Two rolls in one block. Drive either side shaft in either direction. Feed from above and collect below."));
        tips.add(Component.translatable("integration.coppermine.mastery.crusher_grit"));
        tips.add(Component.translatable("item.coppermine.works.observe"));
        if(s.has(FanModuleContent.CARGO.get()))tips.add(Component.translatable("item.coppermine.workshop.packed"));
    }
    private boolean space(BlockPlaceContext ctx,BlockPos pos,BlockState next){
        var l=ctx.getLevel();var p=ctx.getPlayer();if(!RollCrusherEntity.ready(l,pos)||l.isOutsideBuildHeight(pos)||!l.getWorldBorder().isWithinBounds(pos))return false;
        var old=l.getBlockState(pos);
        return !old.hasBlockEntity()&&old.canBeReplaced(ctx)&&l.isUnobstructed(next,pos,p==null?CollisionContext.empty():CollisionContext.of(p))
            &&(!(p instanceof ServerPlayer sp)||IntegrationContent.mayModify(sp,pos,ctx.getHand())&&sp.mayUseItemAt(pos,ctx.getClickedFace(),ctx.getItemInHand()));
    }
    @Override protected boolean placeBlock(BlockPlaceContext ctx,BlockState housing){
        // The second bearing belongs to this block. Placement never reads, edits, or reserves the neighbouring parcel.
        if(!space(ctx,ctx.getClickedPos(),housing))return false;
        return super.placeBlock(ctx,housing);
    }
}
