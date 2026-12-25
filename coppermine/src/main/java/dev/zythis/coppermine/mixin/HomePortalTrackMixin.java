package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.track.AllPortalTracks;
import dev.zythis.coppermine.HomePortals;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Create looks for the far track in the Overworld, whatever world the portal led to. */
@Mixin(AllPortalTracks.class)
abstract class HomePortalTrackMixin {
    @WrapOperation(method="fromPortal",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private static ServerLevel coppermine$farSide(MinecraftServer server,ResourceKey<Level> vanilla,Operation<ServerLevel> get,
                                                  @Local(argsOnly=true) ServerLevel level,@Local(argsOnly=true) BlockFace track){
        var at=track.getConnectedPos();
        if(level.dimension()!=Level.NETHER||!level.getBlockState(at).is(Blocks.NETHER_PORTAL))return get.call(server,vanilla);
        var world=HomePortals.leaving(level,null,at);
        return world==null?null:get.call(server,world);
    }
}
