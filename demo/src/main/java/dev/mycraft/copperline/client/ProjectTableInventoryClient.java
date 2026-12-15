package dev.mycraft.copperline.client;

import dev.mycraft.copperline.AdvancedRefineryMenu;
import dev.mycraft.copperline.BeltMenu;
import dev.mycraft.copperline.ProjectTableMenu;
import dev.mycraft.copperline.ProjectTableReturnPayload;
import invtweaks.events.ClientEvents;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** One inventory navigation visit can span accessories, recipes and the belt's fitted stations. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class ProjectTableInventoryClient {
    private record Visit(UUID ticket) { }
    private static Visit visit;
    private static boolean openingInventory;

    private ProjectTableInventoryClient() { }

    static boolean prepare(Screen source) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || !mc.player.containerMenu.getCarried().isEmpty()) return false;
        // A belt workbench visited along the way must not replace the original table destination.
        if (visit == null && source instanceof ProjectTableScreen table) {
            visit = new Visit(UUID.randomUUID());
            PacketDistributor.sendToServer(new ProjectTableReturnPayload(ProjectTableReturnPayload.REMEMBER,
                table.getMenu().containerId, visit.ticket()));
        }
        openingInventory = true;
        return true;
    }

    static void completedInventoryHop() {
        openingInventory = false;
        if (visit != null && !continues(Minecraft.getInstance().screen)) clear(true);
    }

    /** A server-authorized cursor handoff keeps any earlier physical-table return visit. */
    static void beginServerInventoryHop() { openingInventory = true; }

    static boolean inventoryScreen(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof AbstractContainerScreen<?>
            && ModList.get().isLoaded("curios") && Accessories.isInventory(screen);
    }

    private static boolean continues(Screen screen) {
        if (inventoryScreen(screen) || screen instanceof SkillTreeScreen) return true;
        if (screen instanceof AbstractContainerScreen<?> container) {
            var menu = container.getMenu();
            // The server also checks station provenance. Client menu data arrives after screen initialization.
            return menu instanceof BeltMenu || menu instanceof ProjectTableMenu || menu instanceof AdvancedRefineryMenu;
        }
        return screen != null && ModList.get().isLoaded("jei") && Recipes.isViewer(screen);
    }

    private static final class Accessories {
        static boolean isInventory(Screen screen) { return screen instanceof top.theillusivec4.curios.api.client.ICuriosScreen; }
    }

    private static final class Recipes {
        static boolean isViewer(Screen screen) { return screen instanceof mezz.jei.api.runtime.IRecipesGui; }
    }

    static boolean available(Screen screen) { return visit != null && inventoryScreen(screen); }

    static void back(AbstractContainerScreen<?> screen) {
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

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void opening(ScreenEvent.Opening event) {
        // A world -> inventory open is a new visit, even if it happens before the next client tick.
        if (!openingInventory && visit != null
                && (event.getCurrentScreen() == null || !continues(event.getNewScreen()))) clear(true);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        // NeoForge does not fire Opening for setScreen(null). Explicit inventory hops complete synchronously;
        // related server menu providers avoid a world-screen close packet between their views.
        if (!openingInventory && visit != null && Minecraft.getInstance().screen == null) clear(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void key(ScreenEvent.KeyPressed.Post event) {
        if (event.getKeyCode() != GLFW.GLFW_KEY_BACKSPACE || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)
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
