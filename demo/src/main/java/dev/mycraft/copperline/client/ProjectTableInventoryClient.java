package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ProjectTableReturnPayload;
import invtweaks.events.ClientEvents;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Keep Back attached to one inventory visit, never to a later inventory opened from elsewhere. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class ProjectTableInventoryClient {
    private record Visit(InventoryScreen screen, UUID ticket) { }
    private static Visit visit;
    private static boolean openingInventory;

    private ProjectTableInventoryClient() { }

    static boolean prepare(ProjectTableScreen source, InventoryScreen destination) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || !source.getMenu().getCarried().isEmpty()) return false;
        clear(true);
        visit = new Visit(destination, UUID.randomUUID()); openingInventory = true;
        PacketDistributor.sendToServer(new ProjectTableReturnPayload(ProjectTableReturnPayload.REMEMBER,
            source.getMenu().containerId, visit.ticket()));
        return true;
    }

    static void completedInventoryHop() {
        openingInventory = false;
        if (visit != null && Minecraft.getInstance().screen != visit.screen()) clear(true);
    }

    static boolean available(InventoryScreen screen) { return visit != null && visit.screen() == screen; }

    static void back(InventoryScreen screen) {
        var mc = Minecraft.getInstance();
        if (!available(screen) || mc.screen != screen || mc.player == null || mc.getConnection() == null
                || !screen.getMenu().getCarried().isEmpty()) return;
        // The server checks the cursor and destination before closing this screen.
        PacketDistributor.sendToServer(new ProjectTableReturnPayload(ProjectTableReturnPayload.RETURN, 0, visit.ticket()));
    }

    public static void unavailable(UUID ticket) {
        if (visit != null && visit.ticket().equals(ticket)) clear(false);
    }

    private static void clear(boolean notifyServer) {
        var old = visit; visit = null;
        if (old != null && notifyServer && Minecraft.getInstance().getConnection() != null)
            PacketDistributor.sendToServer(new ProjectTableReturnPayload(ProjectTableReturnPayload.CANCEL, 0, old.ticket()));
    }

    @SubscribeEvent public static void opening(ScreenEvent.Opening event) {
        if (!openingInventory && visit != null && event.getNewScreen() != visit.screen()) clear(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void key(ScreenEvent.KeyPressed.Post event) {
        if (event.getKeyCode() != GLFW.GLFW_KEY_BACKSPACE || !(event.getScreen() instanceof InventoryScreen screen)
                || !available(screen) || ClientEvents.isJEIKeyboardActive()) return;
        // Post runs only after vanilla/recipe-book handling declines the key. Nested editors and JEI also keep it.
        for (var focus = screen.getFocused(); focus != null;) {
            if (focus instanceof EditBox) return;
            focus = focus instanceof ContainerEventHandler nested ? nested.getFocused() : null;
        }
        event.setCanceled(true); back(screen);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        visit = null; openingInventory = false;
    }
}
