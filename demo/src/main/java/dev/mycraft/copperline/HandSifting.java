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

/** A coarse hand assay supplies the first Millstone's minerals and can uncover mining finds. */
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
        if(hand!=InteractionHand.MAIN_HAND||player.isSpectator()
                ||!player.getOffhandItem().is(Items.COBBLESTONE)&&BeltContent.equipped(player).isEmpty())
            return InteractionResultHolder.pass(tool);
        var eye=player.getEyePosition();var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit=level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player));
        var pos=hit.getBlockPos();var water=level.getFluidState(pos);
        if(hit.getType()!=HitResult.Type.BLOCK||!water.is(FluidTags.WATER)||water.isSource()||water.getFlow(level,pos).horizontalDistanceSqr()<0.01){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.mycraft.sifting.running_water"),true);
            return InteractionResultHolder.fail(tool);
        }
        if(!cobblestone(player,false)){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.mycraft.sifting.four_cobble"),true);
            return InteractionResultHolder.fail(tool);
        }
        if(!level.isClientSide){
            if(!(player instanceof ServerPlayer sp)||!IntegrationContent.mayModify(sp,pos,hand)||player.getCooldowns().isOnCooldown(tool.getItem()))
                return InteractionResultHolder.fail(tool);
            if(!cobblestone(sp,true))return InteractionResultHolder.fail(tool);
            double bonus=PassiveSkillEffects.handSiftingYield(sp,false);
            var andesite=PassiveSkillEffects.richer(sp,new ItemStack(Items.ANDESITE),bonus);
            var nugget=PassiveSkillEffects.richer(sp,new ItemStack(Items.IRON_NUGGET),bonus);
            RewardDelivery.give(sp,andesite);
            RewardDelivery.give(sp,nugget);
            sp.getCooldowns().addCooldown(tool.getItem(),40);
            boolean firstSift=!Copperline.has(sp,"quarry/first_hand_sift");
            if(firstSift)Copperline.record(sp,"quarry/first_hand_sift");
            sp.displayClientMessage(Component.translatable("message.mycraft.sifting.hand_yield",andesite.getCount(),nugget.getCount()),true);
            MiningSkill.onHandSift(sp,pos);
        }
        return InteractionResultHolder.sidedSuccess(tool,level.isClientSide);
    }

    /** Plan the complete handful before spending either source; gathering settings do not gate materials. */
    private static boolean cobblestone(Player player,boolean consume){
        var offhand=player.getOffhandItem();
        int fromHand=offhand.is(Items.COBBLESTONE)?Math.min(4,offhand.getCount()):0;
        int needed=4-fromHand;
        if(needed>0){
            var belt=BeltContent.equipped(player);
            if(belt.isEmpty())return false;
            var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());
            if(stock.typeCount(Items.COBBLESTONE)<needed)return false;
            if(consume){
                // Storage is detached. Even component-distinct groups pay only their actual withdrawn counts.
                for(int i=0;i<stock.size()&&needed>0;i++){
                    while(needed>0&&stock.preview(i).is(Items.COBBLESTONE)){
                        var paid=stock.withdraw(i,needed,false);
                        if(paid.isEmpty())return false;
                        needed-=paid.getCount();
                    }
                }
                if(needed!=0)return false;
                BeltContent.saveStorage(belt,data,stock,player.registryAccess());
            }
        }
        if(consume){
            offhand.shrink(fromHand);
            player.getInventory().setChanged();
            if(player instanceof ServerPlayer sp){
                sp.inventoryMenu.broadcastChanges();
                if(sp.containerMenu!=sp.inventoryMenu)sp.containerMenu.broadcastChanges();
            }
        }
        return true;
    }
}
