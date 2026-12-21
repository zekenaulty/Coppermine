package dev.zythis.coppermine.client;

import dev.zythis.coppermine.GeneralSkills;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class GeneralMealInput {
    private GeneralMealInput() {}

    /** LocalPlayer applies its 20% use multiplier immediately after this event. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void eating(MovementInputUpdateEvent event) {
        float scale = GeneralSkills.mealInputScale(event.getEntity());
        var input = event.getInput();
        input.leftImpulse *= scale;
        input.forwardImpulse *= scale;
    }
}
