package dev.mycraft.copperline;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

/** Explicit Link mode leaves ordinary wrench, placement and inventory interactions alone. */
public final class GolemLink {
    static InteractionResult use(UseOnContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();
        return use(ctx.getPlayer(),ctx.getItemInHand(),level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity d?d:null,pos,ctx.getClickedFace());
    }
    static InteractionResult use(Player actor,ItemStack tool,AbstractMechanicalGolemEntity dock,BlockPos pos,Direction face){
        if(actor==null)return InteractionResult.PASS;
        if(actor.level().isClientSide){
            return dock!=null||pos!=null&&DriveBattery.data(tool).contains("GolemLink")?InteractionResult.SUCCESS:InteractionResult.PASS;
        }
        if(!(actor instanceof ServerPlayer player))return InteractionResult.PASS;
        if(dock!=null){
            if(!IntegrationContent.mayModify(player,dock.getBlockPos(),InteractionHand.MAIN_HAND))return InteractionResult.FAIL;
            if(actor.isShiftKeyDown()){GolemMobilityMenu.open(player,dock);return InteractionResult.CONSUME;}
            var link=new CompoundTag();link.putUUID("Worker",dock.workerId());link.putLong("Dock",dock.getBlockPos().asLong());link.putString("Dimension",dock.getLevel().dimension().location().toString());
            CustomData.update(DataComponents.CUSTOM_DATA,tool,t->t.put("GolemLink",link));dock.mobility.owner(player);
            player.displayClientMessage(Component.literal("Linked "+dock.getName().getString()+" · use on storage or a fluid port to toggle registration"),true);return InteractionResult.CONSUME;
        }
        if(pos==null)return inspect(player,tool);
        var worker=linked(player,tool);
        if(worker==null)return InteractionResult.PASS;
        if(!IntegrationContent.mayModify(player,pos,InteractionHand.MAIN_HAND)||!IntegrationContent.mayModify(player,worker.getBlockPos(),InteractionHand.MAIN_HAND))return InteractionResult.FAIL;
        boolean ok=worker.mobility.register(player,pos,face);
        player.displayClientMessage(Component.literal(ok?"Ports updated · "+worker.mobility.ports().size()+"/8 · "+pos.toShortString():"Cannot register · worker away, range exceeded, port full or access denied"),true);
        return InteractionResult.CONSUME;
    }
    private static AbstractMechanicalGolemEntity linked(ServerPlayer player,ItemStack tool){
        var link=DriveBattery.data(tool).getCompound("GolemLink");
        if(!link.hasUUID("Worker")||!link.getString("Dimension").equals(player.level().dimension().location().toString()))return null;
        var pos=BlockPos.of(link.getLong("Dock"));
        return player.level().isLoaded(pos)&&player.level().getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity dock&&dock.workerId().equals(link.getUUID("Worker"))?dock:null;
    }
    static InteractionResult inspect(ServerPlayer player,ItemStack tool){
        var worker=linked(player,tool);if(worker==null){player.displayClientMessage(Component.literal("No loaded linked golem in this dimension"),true);return InteractionResult.CONSUME;}
        if(!IntegrationContent.mayModify(player,worker.getBlockPos(),InteractionHand.MAIN_HAND))return InteractionResult.FAIL;
        player.sendSystemMessage(Component.literal(worker.getName().getString()+" · "+worker.mobility.status()+" · "+worker.mobility.charge()+" drive units"));
        for(var port:worker.mobility.ports())player.sendSystemMessage(Component.literal(port.pos().toShortString()+" · "+port.face().getName()));
        return InteractionResult.CONSUME;
    }
    private GolemLink(){}
}
