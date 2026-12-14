package dev.mycraft.copperline.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The same permission-free server command serves chat, the inventory button and the rebindable key. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class SkillTreeClient {
    public static final KeyMapping OPEN = new KeyMapping("key.mycraft.skills", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.mycraft.progression");
    private record InventoryGesture(InventoryScreen screen, boolean startedInInventory) {}
    private static final Map<Integer, InventoryGesture> GESTURES = new HashMap<>();

    private SkillTreeClient() {}

    @EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(OPEN); }
    }

    public static void open() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || !mc.player.isAlive() || mc.player.isSpectator()) return;
        if (mc.screen != null) mc.player.closeContainer();
        mc.getConnection().sendCommand("copperline skills");
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        while (OPEN.consumeClick()) {
            var mc = Minecraft.getInstance();
            if (mc.screen == null && mc.isWindowActive()) open();
        }
    }

    @SubscribeEvent public static void inventory(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) return;
        event.addListener(new InventoryButton(screen));
    }

    private static final class InventoryButton extends StationUi.StationButton {
        private final InventoryScreen screen;
        InventoryButton(InventoryScreen screen) {
            super(0, 0, 60, 18, Component.translatableWithFallback("gui.mycraft.skills.open", "Skills"), button -> open());
            this.screen = screen;
            setTooltip(Tooltip.create(Component.translatableWithFallback("gui.mycraft.skills.open_hint",
                    "Invest your skill experience in passive talents. Shortcut: %s", OPEN.getTranslatedKeyMessage())));
            updatePlacement();
        }
        void updatePlacement() {
            // The recipe book repositions the native inventory without rerunning screen initialization.
            setPosition(screen.getGuiLeft() + 112, Math.max(2, screen.getGuiTop() - 21));
            visible = !(screen.width < 379 && screen.getRecipeBookComponent().isVisible());
            active = visible && screen.getMenu().getCarried().isEmpty();
        }
        boolean covers(double x, double y) {
            // Disabled widgets normally decline clicks. This external control must still protect the cursor stack.
            updatePlacement();
            return visible && x >= getX() && x < getX() + getWidth() && y >= getY() && y < getY() + getHeight();
        }
    }

    private static InventoryButton inventoryButton(Screen screen) {
        if (!(screen instanceof InventoryScreen)) return null;
        for (var child : screen.children()) if (child instanceof InventoryButton button) return button;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre event) {
        GESTURES.remove(event.getButton()); // A fresh press also retires a release lost during a screen transition.
        var button = inventoryButton(event.getScreen());
        if (button == null || !button.covers(event.getMouseX(), event.getMouseY())) return;
        GESTURES.put(event.getButton(), new InventoryGesture(button.screen, false));
        event.setCanceled(true);
        // The widget retains its normal sound, left-button rule and disabled behavior; the inventory never sees this press.
        button.mouseClicked(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void dragged(ScreenEvent.MouseDragged.Pre event) {
        if (GESTURES.containsKey(event.getMouseButton())) { event.setCanceled(true); return; }
        var button = inventoryButton(event.getScreen());
        if (button == null || !button.covers(event.getMouseX(), event.getMouseY())) return;
        GESTURES.put(event.getMouseButton(), new InventoryGesture(button.screen, true));
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void released(ScreenEvent.MouseButtonReleased.Pre event) {
        var gesture = GESTURES.remove(event.getButton());
        var button = inventoryButton(event.getScreen());
        if (gesture == null && (button == null || !button.covers(event.getMouseX(), event.getMouseY()))) return;
        event.setCanceled(true);
        if (!(event.getScreen() instanceof InventoryScreen screen) || gesture != null && gesture.screen != screen) return;
        if (gesture == null || gesture.startedInInventory) {
            // Finish an existing native drag over the inert inside border. Canceling its release alone leaves
            // private quick-craft state latched; the real button lies outside and would use the item-drop slot.
            screen.mouseReleased(screen.getGuiLeft() + 1, screen.getGuiTop() + 1, event.getButton());
        }
        screen.setDragging(false);
        screen.clearDraggingState();
    }

    @SubscribeEvent public static void mouseFinished(InputEvent.MouseButton.Post event) {
        // An active Skills press can close the inventory before the server opens the skill screen.
        if (event.getAction() == GLFW.GLFW_RELEASE) GESTURES.remove(event.getButton());
    }

    @SubscribeEvent public static void position(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen)) return;
        for (var child : event.getScreen().children()) if (child instanceof InventoryButton button) button.updatePlacement();
    }
}
