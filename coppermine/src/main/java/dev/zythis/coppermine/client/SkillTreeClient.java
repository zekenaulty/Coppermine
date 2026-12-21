package dev.zythis.coppermine.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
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

/** Skill entry points and safe inventory shortcuts for the source table, skills and the equipped Work Belt. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class SkillTreeClient {
    public static final KeyMapping OPEN = new KeyMapping("key.coppermine.skills", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.coppermine.progression");
    private record InventoryGesture(AbstractContainerScreen<?> screen, boolean startedInInventory) {}
    private static final Map<Integer, InventoryGesture> GESTURES = new HashMap<>();

    private SkillTreeClient() {}

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(OPEN); }
    }

    public static void open() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || !mc.player.isAlive() || mc.player.isSpectator()) return;
        if (mc.screen != null && mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        mc.getConnection().sendCommand("coppermine skills");
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        while (OPEN.consumeClick()) {
            var mc = Minecraft.getInstance();
            if (mc.screen == null && mc.isWindowActive()) open();
        }
    }

    @SubscribeEvent public static void inventory(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)
                || !ProjectTableInventoryClient.inventoryScreen(screen)) return;
        event.addListener(new InventoryButton(screen, Shortcut.BACK));
        if (screen instanceof InventoryScreen) {
            event.addListener(new InventoryButton(screen, Shortcut.BELT));
            event.addListener(new InventoryButton(screen, Shortcut.SKILLS));
        }
    }

    private enum Shortcut { BACK, BELT, SKILLS }
    private static final class InventoryButton extends StationUi.StationButton {
        private final AbstractContainerScreen<?> screen;
        private final Shortcut shortcut;
        InventoryButton(AbstractContainerScreen<?> screen, Shortcut shortcut) {
            super(0, 0, shortcut == Shortcut.BACK ? 40 : 60, 18, switch (shortcut) {
                case BACK -> Component.translatableWithFallback("gui.coppermine.project_table.inventory_back", "Back");
                case BELT -> Component.translatableWithFallback("gui.coppermine.belt.open", "Belt");
                case SKILLS -> Component.translatableWithFallback("gui.coppermine.skills.open", "Skills");
            }, button -> {
                switch (shortcut) {
                    case BACK -> ProjectTableInventoryClient.back(screen);
                    case BELT -> BeltInventoryKey.openWornBelt();
                    case SKILLS -> open();
                }
            });
            this.screen = screen;
            this.shortcut = shortcut;
            setTooltip(Tooltip.create(switch (shortcut) {
                case BACK -> Component.translatableWithFallback("gui.coppermine.project_table.inventory_back_hint",
                    "Return to the Project Table you opened Inventory from. Shortcut: Backspace.");
                case BELT -> Component.translatableWithFallback("gui.coppermine.belt.open_hint", "Open your equipped Work Belt.");
                case SKILLS -> Component.translatableWithFallback("gui.coppermine.skills.open_hint",
                    "Spend practice XP on talents or Minecraft XP on General abilities. Shortcut: %s", OPEN.getTranslatedKeyMessage());
            }));
            updatePlacement();
        }
        void updatePlacement() {
            // The recipe book repositions the native inventory without rerunning screen initialization.
            // Curios owns a cosmetics toggle above the left edge; its Back uses the otherwise empty belt position.
            setPosition(screen.getGuiLeft() + switch (shortcut) {
                case BACK -> screen instanceof InventoryScreen ? 4 : 48;
                case BELT -> 48;
                case SKILLS -> 112;
            },
                Math.max(2, screen.getGuiTop() - 21));
            visible = (shortcut != Shortcut.BACK || ProjectTableInventoryClient.available(screen))
                    && (shortcut != Shortcut.BELT || BeltInventoryKey.wearingBelt())
                    && !(screen.width < 379 && screen instanceof RecipeUpdateListener recipes
                        && recipes.getRecipeBookComponent().isVisible());
            active = visible && screen.getMenu().getCarried().isEmpty();
        }
        boolean covers(double x, double y) {
            // Disabled widgets normally decline clicks. This external control must still protect the cursor stack.
            updatePlacement();
            return visible && x >= getX() && x < getX() + getWidth() && y >= getY() && y < getY() + getHeight();
        }
    }

    private static InventoryButton inventoryButton(Screen screen, double x, double y) {
        if (!ProjectTableInventoryClient.inventoryScreen(screen)) return null;
        for (var child : screen.children())
            if (child instanceof InventoryButton button && button.covers(x, y)) return button;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre event) {
        GESTURES.remove(event.getButton()); // A fresh press also retires a release lost during a screen transition.
        var button = inventoryButton(event.getScreen(), event.getMouseX(), event.getMouseY());
        if (button == null) return;
        GESTURES.put(event.getButton(), new InventoryGesture(button.screen, false));
        event.setCanceled(true);
        // The widget retains its normal sound, left-button rule and disabled behavior; the inventory never sees this press.
        button.mouseClicked(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void dragged(ScreenEvent.MouseDragged.Pre event) {
        if (GESTURES.containsKey(event.getMouseButton())) { event.setCanceled(true); return; }
        var button = inventoryButton(event.getScreen(), event.getMouseX(), event.getMouseY());
        if (button == null) return;
        GESTURES.put(event.getMouseButton(), new InventoryGesture(button.screen, true));
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void released(ScreenEvent.MouseButtonReleased.Pre event) {
        var gesture = GESTURES.remove(event.getButton());
        var button = inventoryButton(event.getScreen(), event.getMouseX(), event.getMouseY());
        if (gesture == null && button == null) return;
        event.setCanceled(true);
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)
                || gesture != null && gesture.screen != screen) return;
        if (gesture == null || gesture.startedInInventory) {
            // Finish an existing native drag over the inert inside border. Canceling its release alone leaves
            // private quick-craft state latched; the real button lies outside and would use the item-drop slot.
            screen.mouseReleased(screen.getGuiLeft() + 1, screen.getGuiTop() + 1, event.getButton());
        }
        screen.setDragging(false);
        screen.clearDraggingState();
    }

    @SubscribeEvent public static void mouseFinished(InputEvent.MouseButton.Post event) {
        // An active shortcut can close the inventory before the server opens the requested screen.
        if (event.getAction() == GLFW.GLFW_RELEASE) GESTURES.remove(event.getButton());
    }

    @SubscribeEvent public static void position(ScreenEvent.Render.Pre event) {
        if (!ProjectTableInventoryClient.inventoryScreen(event.getScreen())) return;
        for (var child : event.getScreen().children()) if (child instanceof InventoryButton button) button.updatePlacement();
    }
}
