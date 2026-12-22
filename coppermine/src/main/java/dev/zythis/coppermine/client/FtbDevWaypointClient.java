package dev.zythis.coppermine.client;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.client.waypoint.Waypoint;
import dev.ftb.mods.ftbchunks.client.map.MapManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * FTB Chunks adds a gray "Transient Dev-Mode Waypoint" beam at 0, 65, 0 in the Overworld whenever FTB Library
 * thinks the game is a development launch, and Coppermine's games count as one. It adds the marker again each time
 * it opens the Overworld map, so this keeps removing that one waypoint. Waypoints players make are never touched.
 */
@EventBusSubscriber(modid="coppermine", value=Dist.CLIENT)
public final class FtbDevWaypointClient {
    static final String NAME="Transient Dev-Mode Waypoint";
    static final BlockPos POS=new BlockPos(0,65,0);

    private FtbDevWaypointClient() { }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var level=Minecraft.getInstance().level;
        // Asking before FTB's map manager exists only logs a warning, so wait for it.
        if (level==null || !level.dimension().equals(Level.OVERWORLD) || MapManager.getInstance().isEmpty()) return;
        FTBChunksAPI.clientApi().getWaypointManager().ifPresent(manager->{
            for (Waypoint waypoint:manager.getAllWaypoints()) if (isDevMarker(waypoint)) {
                manager.removeWaypoint(waypoint);
                return;
            }
        });
    }

    static boolean isDevMarker(Waypoint waypoint) {
        return waypoint.isTransient() && NAME.equals(waypoint.getName()) && POS.equals(waypoint.getPos())
            && Level.OVERWORLD.equals(waypoint.getDimension());
    }
}
