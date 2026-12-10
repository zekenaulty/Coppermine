package dev.mycraft.copperline;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A coarse hand assay in a stream supplies only the two minerals required by the first Millstone. */
final class HandSifting {
    private HandSifting(){}
    // Minecraft may try the second hand after a missed item use or during the mesh cooldown.
    // Reserve the cobble on both sides so prediction cannot place a block in the stream.
    static void guardOffhandPlacement(PlayerInteractEvent.RightClickBlock event){
        if(event.getHand()!=InteractionHand.OFF_HAND || event.getEntity().isSpectator()
                || !event.getItemStack().is(Items.COBBLESTONE)
                || RefineryMesh.of(event.getEntity().getMainHandItem())!=RefineryMesh.FIBER)return;
        event.setCancellationResult(InteractionResult.FAIL);
        event.setCanceled(true);
    }
    static InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var tool=player.getItemInHand(hand);
        if(hand!=InteractionHand.MAIN_HAND||!player.getOffhandItem().is(Items.COBBLESTONE)||player.isSpectator())
            return InteractionResultHolder.pass(tool);
        var eye=player.getEyePosition();var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit=level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player));
        var pos=hit.getBlockPos();var water=level.getFluidState(pos);
        if(hit.getType()!=HitResult.Type.BLOCK||!water.is(FluidTags.WATER)||water.isSource()||water.getFlow(level,pos).horizontalDistanceSqr()<0.01){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.mycraft.sifting.running_water"),true);
            return InteractionResultHolder.fail(tool);
        }
        if(player.getOffhandItem().getCount()<4){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.mycraft.sifting.four_cobble"),true);
            return InteractionResultHolder.fail(tool);
        }
        if(!level.isClientSide){
            if(!(player instanceof ServerPlayer sp)||!IntegrationContent.mayModify(sp,pos,hand)||player.getCooldowns().isOnCooldown(tool.getItem()))
                return InteractionResultHolder.fail(tool);
            player.getOffhandItem().shrink(4);
            sp.getInventory().placeItemBackInInventory(new ItemStack(Items.ANDESITE));
            sp.getInventory().placeItemBackInInventory(new ItemStack(Items.IRON_NUGGET));
            sp.getCooldowns().addCooldown(tool.getItem(),40);
            boolean firstSift=!Copperline.has(sp,"quarry/first_hand_sift");
            if(firstSift)Copperline.record(sp,"quarry/first_hand_sift");
            sp.displayClientMessage(Component.translatable("message.mycraft.sifting.hand_yield"),true);
            MiningSkill.onHandSift(sp,pos);
        }
        return InteractionResultHolder.sidedSuccess(tool,level.isClientSide);
    }
}
