package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import dev.zythis.coppermine.HomePortals;
import java.util.Optional;
import net.minecraft.BlockUtil;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sends a Nether portal's travellers back to the world it belongs to. {@link HomePortals} keeps the records. */
@Mixin(NetherPortalBlock.class)
abstract class HomePortalRouteMixin {
    @WrapOperation(method="getPortalDestination",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel coppermine$world(MinecraftServer server,ResourceKey<Level> vanilla,Operation<ServerLevel> get,
                                         @Local(argsOnly=true) ServerLevel level,@Local(argsOnly=true) Entity entity,@Local(argsOnly=true) BlockPos pos){
        if(level.dimension()!=Level.NETHER){HomePortals.departing(level,entity);return get.call(server,vanilla);}
        var world=HomePortals.leaving(level,entity,pos);
        return world==null?null:get.call(server,world);
    }
    @WrapOperation(method="getExitPortal",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/level/portal/PortalForcer;findClosestPortalPosition(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/level/border/WorldBorder;)Ljava/util/Optional;"))
    private Optional<BlockPos> coppermine$find(PortalForcer forcer,BlockPos target,boolean nether,WorldBorder border,Operation<Optional<BlockPos>> find,
                                               @Local(argsOnly=true) ServerLevel to,@Local(argsOnly=true) Entity entity,@Local(argsOnly=true,ordinal=0) BlockPos entry){
        if(HomePortals.handles(entity.level(),to))return HomePortals.arrival((ServerLevel)entity.level(),entry,to,target,border);
        var found=find.call(forcer,target,nether,border);
        return found.isEmpty()&&entity.level() instanceof ServerLevel from&&from.dimension()==Level.NETHER?HomePortals.partner(from,entry,to,border):found;
    }
    @WrapOperation(method="getExitPortal",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/level/portal/PortalForcer;createPortal(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction$Axis;)Ljava/util/Optional;"))
    private Optional<BlockUtil.FoundRectangle> coppermine$open(PortalForcer forcer,BlockPos target,Direction.Axis axis,Operation<Optional<BlockUtil.FoundRectangle>> create,
                                               @Local(argsOnly=true) ServerLevel to,@Local(argsOnly=true) Entity entity,@Local(argsOnly=true,ordinal=0) BlockPos entry){
        if(!HomePortals.handles(entity.level(),to))return create.call(forcer,target,axis);
        var made=create.call(forcer,HomePortals.aside(to,target),axis);
        made.ifPresent(shape->HomePortals.opened((ServerLevel)entity.level(),entry,to,shape.minCorner));
        return made;
    }
}
