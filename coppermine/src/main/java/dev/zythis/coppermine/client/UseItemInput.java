package dev.zythis.coppermine.client;

import dev.zythis.coppermine.GeneralSkills;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class UseItemInput {
    private UseItemInput() {}

    /** LocalPlayer applies its 20% use multiplier immediately after this event. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void using(MovementInputUpdateEvent event) {
        float scale = GeneralSkills.useInputScale(event.getEntity());
        var input = event.getInput();
        input.leftImpulse *= scale;
        input.forwardImpulse *= scale;
    }
}
