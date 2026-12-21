package dev.zythis.coppermine;

import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Dedicated Golem Link action while holding an Omni-Tool: auto-detects a looked-at golem dock or walking worker,
 * registers/unregisters storage and fluid ports, opens mobility settings on crouch, or inspects status in air.
 */
public final class GolemLink {
    public static boolean hasLink(ItemStack tool){
        return OmniTool.is(tool)&&DriveBattery.data(tool).getCompound("GolemLink").hasUUID("Worker");
    }

    public static String summary(ItemStack tool){
        if(!hasLink(tool))return "";
        var link=DriveBattery.data(tool).getCompound("GolemLink");
        String pos=BlockPos.of(link.getLong("Dock")).toShortString();
        String name=link.getString("Name");
        return name.isEmpty()?pos:(name+" ("+pos+")");
    }

    /** Server-authoritative raycast triggered by the Golem Link keybind while holding {@code tool}. */
    public static boolean trigger(ServerPlayer player,ItemStack tool,boolean shift){
        if(player==null||!OmniTool.is(tool))return false;
        if(OmniTool.broken(tool)){
            player.displayClientMessage(Component.translatable("message.coppermine.omni_tool.worn",
                tool.getHoverName(),OmniTool.core(tool).getDescription()).withStyle(ChatFormatting.RED),true);
            return false;
        }
        double blockReach=player.blockInteractionRange();
        double entityReach=player.entityInteractionRange();
        Vec3 eye=player.getEyePosition();
        Vec3 view=player.getViewVector(1.0F);
        BlockHitResult blockHit=player.level().clip(new ClipContext(
            eye,eye.add(view.scale(blockReach)),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        double maxEntityDist=blockHit.getType()==HitResult.Type.MISS?entityReach:Math.min(entityReach,eye.distanceTo(blockHit.getLocation()));
        Vec3 entityEnd=eye.add(view.scale(maxEntityDist));
        EntityHitResult entityHit=ProjectileUtil.getEntityHitResult(
            player,eye,entityEnd,player.getBoundingBox().expandTowards(view.scale(maxEntityDist)).inflate(1.0),
            e->e instanceof MobileGolem m&&m.isAlive()&&m.dock()!=null,maxEntityDist*maxEntityDist);
        if(entityHit!=null&&entityHit.getEntity() instanceof MobileGolem mobile&&mobile.dock()!=null){
            return use(player,tool,mobile.dock(),null,null,shift).consumesAction();
        }
        if(blockHit.getType()==HitResult.Type.BLOCK){
            BlockPos pos=blockHit.getBlockPos();
            Direction face=blockHit.getDirection();
            if(player.level().getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity dock){
                return use(player,tool,dock,pos,face,shift).consumesAction();
            }
            var worker=linked(player,tool);
            if(worker==null){
                if(!hasLink(tool))player.displayClientMessage(Component.translatable("message.coppermine.omni_tool.golem_link_none"),true);
                else inspect(player,tool);
                return false;
            }
            if(shift){
                if(Container.stillValidBlockEntity(worker,player)&&IntegrationContent.mayModify(player,worker.getBlockPos(),InteractionHand.MAIN_HAND)){
                    GolemMobilityMenu.open(player,worker);
                }else{
                    inspect(player,tool);
                }
                return false;
            }
            if(portCandidate(player.level(),pos,face,worker)){
                return use(player,tool,null,pos,face,false).consumesAction();
            }
        }
        if(!hasLink(tool)){
            player.displayClientMessage(Component.translatable("message.coppermine.omni_tool.golem_link_none"),true);
            return false;
        }
        var worker=linked(player,tool);
        if(shift&&worker!=null&&Container.stillValidBlockEntity(worker,player)&&IntegrationContent.mayModify(player,worker.getBlockPos(),InteractionHand.MAIN_HAND)){
            GolemMobilityMenu.open(player,worker);
            return false;
        }
        inspect(player,tool);
        return false;
    }

    private static boolean portCandidate(Level level,BlockPos pos,Direction face,AbstractMechanicalGolemEntity worker){
        for(var existing:worker.mobility.ports())if(existing.pos().equals(pos))return true;
        var state=level.getBlockState(pos);
        if(state.is(GolemReach.STORAGE)||state.is(GolemReach.CONVEYORS)||state.is(GolemReach.FLUID_SOURCES)
                ||ProjectTableEntity.at(level,pos)!=null||level.getBlockEntity(pos) instanceof GardenPotEntity)return true;
        return level.getBlockEntity(pos)!=null&&(level.getCapability(Capabilities.ItemHandler.BLOCK,pos,face)!=null
                ||level.getCapability(Capabilities.FluidHandler.BLOCK,pos,face)!=null);
    }

    static InteractionResult use(UseOnContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();
        return use(ctx.getPlayer(),ctx.getItemInHand(),level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity d?d:null,pos,ctx.getClickedFace());
    }
    static InteractionResult use(Player actor,ItemStack tool,AbstractMechanicalGolemEntity dock,BlockPos pos,Direction face){
        return use(actor,tool,dock,pos,face,actor!=null&&actor.isShiftKeyDown());
    }
    static InteractionResult use(Player actor,ItemStack tool,AbstractMechanicalGolemEntity dock,BlockPos pos,Direction face,boolean shift){
        if(actor==null)return InteractionResult.PASS;
        if(actor.level().isClientSide){
            return dock!=null||pos!=null&&DriveBattery.data(tool).contains("GolemLink")?InteractionResult.SUCCESS:InteractionResult.PASS;
        }
        if(!(actor instanceof ServerPlayer player))return InteractionResult.PASS;
        if(dock!=null){
            if(!IntegrationContent.mayModify(player,dock.getBlockPos(),InteractionHand.MAIN_HAND))return InteractionResult.FAIL;
            if(shift){
                if(Container.stillValidBlockEntity(dock,player))GolemMobilityMenu.open(player,dock);
                else inspectDock(player,dock);
                return InteractionResult.CONSUME;
            }
            var link=new CompoundTag();
            link.putUUID("Worker",dock.workerId());
            link.putLong("Dock",dock.getBlockPos().asLong());
            link.putString("Dimension",dock.getLevel().dimension().location().toString());
            link.putString("Name",dock.getName().getString());
            CustomData.update(DataComponents.CUSTOM_DATA,tool,t->t.put("GolemLink",link));dock.mobility.owner(player);
            player.displayClientMessage(Component.literal("Linked "+dock.getName().getString()+" · use Golem Link on storage or a fluid port to toggle registration"),true);
            return InteractionResult.CONSUME;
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
        var worker=linked(player,tool);
        if(worker==null){player.displayClientMessage(Component.literal("No loaded linked golem in this dimension"),true);return InteractionResult.CONSUME;}
        return inspectDock(player,worker);
    }
    private static InteractionResult inspectDock(ServerPlayer player,AbstractMechanicalGolemEntity worker){
        if(!IntegrationContent.mayModify(player,worker.getBlockPos(),InteractionHand.MAIN_HAND))return InteractionResult.FAIL;
        player.sendSystemMessage(Component.literal(worker.getName().getString()+" · "+worker.mobility.status()+" · "+worker.mobility.charge()+" drive units"));
        for(var port:worker.mobility.ports())player.sendSystemMessage(Component.literal(port.pos().toShortString()+" · "+port.face().getName()));
        return InteractionResult.CONSUME;
    }
    private GolemLink(){}
}
