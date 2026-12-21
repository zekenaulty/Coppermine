package dev.zythis.coppermine.client;

import dev.zythis.coppermine.GeneralSkills;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Clear Water changes only the current underwater fog distances, using the server-synchronized perk value. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class GeneralSkillsClient {
    private GeneralSkillsClient() {}

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void waterFog(ViewportEvent.RenderFog event) {
        if (event.getType() != FogType.WATER || event.getCamera().getFluidInCamera() != FogType.WATER
                || !(event.getCamera().getEntity() instanceof Player player)) return;
        double clarity = GeneralSkills.clarity(player);
        if (!Double.isFinite(clarity) || clarity <= 0) return;
        double factor = 1 + Math.clamp(clarity, 0, .7);
        float near = (float)(event.getNearPlaneDistance() * factor);
        float far = (float)(event.getFarPlaneDistance() * factor);
        if (!Float.isFinite(near) || !Float.isFinite(far)) return;
        // Native effects and earlier fog handlers supply the baseline; keep their color and fog shape.
        event.setNearPlaneDistance(near);
        event.setFarPlaneDistance(far);
        event.setCanceled(true);
    }
}
