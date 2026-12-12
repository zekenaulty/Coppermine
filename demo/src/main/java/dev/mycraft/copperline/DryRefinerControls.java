package dev.mycraft.copperline;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

interface DryRefinerControls {
    boolean acceptsManual(ItemStack held);
    boolean onHeldItem(ServerPlayer player, InteractionHand hand);
    void onEmptyHand(ServerPlayer player);
    void onConfigure(ServerPlayer player);

    static void setActive(BlockEntity be,boolean active) {
        var level=be.getLevel();
        if (level==null || level.isClientSide || be.isRemoved()) return;
        var state=be.getBlockState();
        if(state.hasProperty(DryRefinerBlock.ACTIVE) && state.getValue(DryRefinerBlock.ACTIVE)!=active)
            level.setBlock(be.getBlockPos(),state.setValue(DryRefinerBlock.ACTIVE,active),3);
    }
}
