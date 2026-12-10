package dev.mycraft.copperline.mixin.client;

import invtweaks.events.ClientEvents;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

// Use the pinned mod's own eligibility decision and sort request, including its slot and count checks.
@Mixin(value = ClientEvents.class, remap = false)
public interface RefoxedSortAccess {
    @Accessor("screensWithExtSort")
    static Set<Screen> copperline$externalScreens() { throw new AssertionError(); }

    @Invoker("requestSortFromInput")
    static void copperline$sort(boolean player, String screenClass) { throw new AssertionError(); }
}
