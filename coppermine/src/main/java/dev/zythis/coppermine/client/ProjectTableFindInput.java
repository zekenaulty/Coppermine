package dev.zythis.coppermine.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Claim only Find text and genuine drawer-wheel gestures before other inventory shortcuts. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class ProjectTableFindInput {
    private ProjectTableFindInput(){}
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void key(ScreenEvent.KeyPressed.Pre e){
        if(e.getScreen() instanceof ProjectTableScreen t&&t.drawerKey(e.getKeyCode(),e.getScanCode(),e.getModifiers()))e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void character(ScreenEvent.CharacterTyped.Pre e){
        if(e.getScreen() instanceof ProjectTableScreen t&&t.drawerChar(e.getCodePoint(),e.getModifiers()))e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void scroll(ScreenEvent.MouseScrolled.Pre e){
        if(e.getScreen() instanceof ProjectTableScreen t&&t.drawerWheel(e.getMouseX(),e.getMouseY(),e.getScrollDeltaX(),e.getScrollDeltaY()))e.setCanceled(true);
    }
}
