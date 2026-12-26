package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A paid handful uses the same loaded feed-and-weave recipe as the powered screens. */
final class HandSifting {
    static final int HANDFUL=4, COOLDOWN=40;
    private static final List<Item> FEEDS=List.of(Items.COBBLESTONE,Items.SAND,Items.GRAVEL);
    private HandSifting(){}
    // Minecraft may try the second hand after a missed item use or during the mesh cooldown.
    // Reserve all assay feed on both sides so prediction cannot place a block in the stream.
    static void guardOffhandPlacement(PlayerInteractEvent.RightClickBlock event){
        if(event.getHand()!=InteractionHand.OFF_HAND || event.getEntity().isSpectator()
                || !isFeed(event.getItemStack())
                || RefineryMesh.of(event.getEntity().getMainHandItem())==RefineryMesh.NONE)return;
        event.setCancellationResult(InteractionResult.FAIL);
        event.setCanceled(true);
    }
    static InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var tool=player.getItemInHand(hand);
        if(hand!=InteractionHand.MAIN_HAND||player.isSpectator()
                ||RefineryMesh.of(tool)==RefineryMesh.NONE
                ||!isFeed(player.getOffhandItem())&&BeltContent.equipped(player).isEmpty())
            return InteractionResultHolder.pass(tool);
        var eye=player.getEyePosition();var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit=level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player));
        var pos=hit.getBlockPos();var water=level.getFluidState(pos);
        if(hit.getType()!=HitResult.Type.BLOCK||!water.is(FluidTags.WATER)||water.isSource()||water.getFlow(level,pos).horizontalDistanceSqr()<0.01){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.coppermine.sifting.running_water"),true);
            return InteractionResultHolder.fail(tool);
        }
        Item material=selectedFeed(player);
        if(material==Items.AIR||!hasHandful(player,material)){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.coppermine.sifting.four_feed"),true);
            return InteractionResultHolder.fail(tool);
        }
        var recipe=SiftingRecipe.find(level,new ItemStack(material),tool);
        if(recipe.isEmpty()){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.coppermine.sifting.no_recipe",new ItemStack(material).getHoverName()),true);
            return InteractionResultHolder.fail(tool);
        }
        if(!level.isClientSide){
            if(!(player instanceof ServerPlayer sp)||!sp.isAlive()
                    ||!IntegrationContent.mayModify(sp,pos,hand)||player.getCooldowns().isOnCooldown(tool.getItem()))
                return InteractionResultHolder.fail(tool);
            boolean grain=!(sp instanceof FakePlayer)&&!sp.isCreative()&&!ProvingGround.inside(sp)&&!MonsterArena.inside(sp)
                    &&(!FoldstoneContent.discovered(sp)||material==Items.COBBLESTONE&&sp.isShiftKeyDown());
            if(!pay(sp,material,grain))return InteractionResultHolder.fail(tool);
            double bonus=PassiveSkillEffects.handSiftingYield(sp,false);
            for(var earned:recipe.get().value().roll(level.random)){
                RewardDelivery.give(sp,PassiveSkillEffects.richer(sp,earned,bonus));
                MiningProof.sifted(sp,earned);
            }
            // Switching to another material's mesh cannot skip the shared two-second rinse.
            for(var kind:RefineryMesh.values())if(kind!=RefineryMesh.NONE)
                sp.getCooldowns().addCooldown(kind.sample().getItem(),COOLDOWN);
            boolean firstSift=!Copperline.has(sp,"quarry/first_hand_sift");
            if(firstSift)Copperline.record(sp,"quarry/first_hand_sift");
            sp.displayClientMessage(Component.translatable("message.coppermine.sifting.hand_yield",HANDFUL,new ItemStack(material).getHoverName(),tool.getHoverName()),true);
            MiningSkill.onHandSift(sp,pos);
            if(grain)FoldstoneContent.delivered(sp);
        }
        return InteractionResultHolder.sidedSuccess(tool,level.isClientSide);
    }

    private static boolean isFeed(ItemStack stack){return FEEDS.contains(stack.getItem());}

    /** The offhand selects one material. With an empty/non-feed offhand, prefer cobble, then sand, then gravel. */
    private static Item selectedFeed(Player player){
        var offhand=player.getOffhandItem();
        if(isFeed(offhand))return offhand.getItem();
        var belt=BeltContent.equipped(player);
        if(!belt.isEmpty()){
            var stock=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
            for(var material:FEEDS)if(stock.typeCount(material)>=HANDFUL)return material;
        }
        return Items.AIR;
    }

    private static int fromHand(Player player,Item material){
        var offhand=player.getOffhandItem();
        return offhand.is(material)?Math.min(HANDFUL,offhand.getCount()):0;
    }

    private static boolean hasHandful(Player player,Item material){
        int needed=HANDFUL-fromHand(player,material);
        if(needed==0)return true;
        var belt=BeltContent.equipped(player);
        return !belt.isEmpty()&&BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(material)>=needed;
    }

    /** Plan the feed and the one guaranteed grain in the same detached drawer. Paying can free its last cell. */
    private static boolean pay(ServerPlayer player,Item material,boolean grain){
        int fromHand=fromHand(player,material);
        int needed=HANDFUL-fromHand;
        if(needed>0||grain){
            var belt=BeltContent.equipped(player);
            var data=BeltContent.read(belt);
            var stock=BeltContent.storage(data,player.registryAccess());
            boolean changed=needed>0;
            // Named or single-item groups pay only their actual withdrawn counts.
            for(int i=0;i<stock.size()&&needed>0;i++){
                while(needed>0&&stock.preview(i).is(material)){
                    var paid=stock.withdraw(i,needed,false);
                    if(paid.isEmpty())return false;
                    needed-=paid.getCount();
                }
            }
            if(needed!=0)return false;
            if(grain){
                var find=new ItemStack(FoldstoneContent.GRAIN.get());
                if(BeltContent.insert(stock,find).isEmpty())changed=true;
                else if(!BuilderSkill.giveToBackpack(player,find)){
                    // No fallback drop for a discovery. Discard the plan and keep the whole handful.
                    player.displayClientMessage(Component.translatable("message.coppermine.foldstone.no_room"),true);
                    return false;
                }
            }
            if(changed)BeltContent.saveStorage(belt,data,stock,player.registryAccess());
        }
        player.getOffhandItem().shrink(fromHand);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if(player.containerMenu!=player.inventoryMenu)player.containerMenu.broadcastChanges();
        return true;
    }
}
