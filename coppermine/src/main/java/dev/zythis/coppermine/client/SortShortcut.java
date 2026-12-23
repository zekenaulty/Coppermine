package dev.zythis.coppermine.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zythis.coppermine.mixin.client.RefoxedSortAccess;
import invtweaks.config.InvTweaksConfig;
import invtweaks.events.ClientEvents;
import invtweaks.events.KeyMappings;
import invtweaks.util.Utils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class SortShortcut {
    private SortShortcut() {}

    /** Unbound by default: R over a slot is JEI's Show Recipe, and Inventory Tweaks already sorts on middle click (#389). */
    static final KeyMapping SORT = new KeyMapping("key.coppermine.sort_hovered",
            KeyConflictContext.GUI, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.invtweaks");

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Bindings {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) { e.register(SORT); }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKey(ScreenEvent.KeyPressed.Pre e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> screen)
                || screen instanceof CreativeModeInventoryScreen
                || !screen.getMenu().getCarried().isEmpty()) return;
        for (var focus = screen.getFocused(); focus != null;) {
            if (focus instanceof EditBox) return;
            focus = focus instanceof ContainerEventHandler nested ? nested.getFocused() : null;
        }
        if (ClientEvents.isJEIKeyboardActive()) return;
        var slot = screen.getSlotUnderMouse();
        if (slot == null || !slot.isActive()) return; // JEI's ingredient panel is outside the menu slots.
        var key = InputConstants.getKey(e.getKeyCode(), e.getScanCode());
        int all = GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER;
        boolean modified = (e.getModifiers() & all) != 0;
        boolean ours = matches(SORT, key, modified);
        if (screen instanceof StationInventoryScreen<?> station && station.isStationInventorySlot(slot)) {
            if (ours || matches(KeyMappings.SORT_EITHER, key, modified) || matches(KeyMappings.SORT_INVENTORY, key, modified)) {
                if (station.isPersonalBeltSlot(slot) && InvTweaksConfig.isSortEnabled(false)) station.sortPersonalBelt();
                e.setCanceled(true); // Worn gear is never a bulk-sort destination.
            }
            return;
        }
        if (screen instanceof ProjectTableScreen table && ProjectTableScreen.isDrawer(slot)) {
            if (InvTweaksConfig.isSortEnabled(false) && (ours || matches(KeyMappings.SORT_EITHER, key, modified)
                    || matches(KeyMappings.SORT_INVENTORY, key, modified))) {
                table.sortDrawer();
                e.setCanceled(true);
            }
            return;
        }
        if (screen instanceof TieredStorageScreen storage && storage.isStorageSlot(slot)) {
            if (InvTweaksConfig.isSortEnabled(false) && (ours || matches(KeyMappings.SORT_EITHER, key, modified)
                    || matches(KeyMappings.SORT_INVENTORY, key, modified))) {
                storage.sortStorage(); // every row, not just those on screen (#392)
                e.setCanceled(true);
            }
            return;
        }
        if (screen instanceof BeltScreen belt && BeltScreen.isSupplies(slot)) {
            if (InvTweaksConfig.isSortEnabled(false) && (ours || matches(KeyMappings.SORT_EITHER, key, modified)
                    || matches(KeyMappings.SORT_INVENTORY, key, modified))) {
                belt.sortBelt();
                e.setCanceled(true);
            }
            return;
        }
        if (!ours) return;
        boolean player = Utils.isPlayerSlot(slot);
        if (!InvTweaksConfig.isSortEnabled(player) || (!player && !RefoxedSortAccess.copperline$externalScreens().contains(screen))) return;
        RefoxedSortAccess.copperline$sort(player, screen.getClass().getName());
        e.setCanceled(true); // One action per press.
    }

    private static boolean matches(KeyMapping mapping, InputConstants.Key key, boolean modified) {
        return mapping.isActiveAndMatches(key) && (mapping.getKeyModifier() != KeyModifier.NONE || !modified);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouse(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getScreen() instanceof StationInventoryScreen<?> station && station.getMenu().getCarried().isEmpty()
                && !ClientEvents.isJEIKeyboardActive() && station.getSlotUnderMouse() != null
                && station.getSlotUnderMouse().isActive() && station.isStationInventorySlot(station.getSlotUnderMouse())) {
            var key = InputConstants.Type.MOUSE.getOrCreate(e.getButton());
            boolean modified = !KeyModifier.getActiveModifiers().isEmpty();
            if (matches(KeyMappings.SORT_EITHER, key, modified) || matches(SORT, key, modified)
                    || matches(KeyMappings.SORT_INVENTORY, key, modified)) {
                if (station.isPersonalBeltSlot(station.getSlotUnderMouse()) && InvTweaksConfig.isSortEnabled(false)) station.sortPersonalBelt();
                e.setCanceled(true);
            }
            return;
        }
        if (e.getScreen() instanceof TieredStorageScreen storage && storage.getMenu().getCarried().isEmpty()
                && InvTweaksConfig.isSortEnabled(false) && !ClientEvents.isJEIKeyboardActive()
                && storage.isStorageSlot(storage.getSlotUnderMouse())) {
            var key = InputConstants.Type.MOUSE.getOrCreate(e.getButton());
            boolean modified = !KeyModifier.getActiveModifiers().isEmpty();
            if (matches(KeyMappings.SORT_EITHER, key, modified) || matches(SORT, key, modified)
                    || matches(KeyMappings.SORT_INVENTORY, key, modified)) {
                storage.sortStorage();
                e.setCanceled(true);
            }
            return;
        }
        if (e.getScreen() instanceof BeltScreen belt && belt.getMenu().getCarried().isEmpty()
                && InvTweaksConfig.isSortEnabled(false) && !ClientEvents.isJEIKeyboardActive()
                && BeltScreen.isSupplies(belt.getSlotUnderMouse())) {
            var key = InputConstants.Type.MOUSE.getOrCreate(e.getButton());
            boolean modified = !KeyModifier.getActiveModifiers().isEmpty();
            if (matches(KeyMappings.SORT_EITHER, key, modified) || matches(SORT, key, modified)
                    || matches(KeyMappings.SORT_INVENTORY, key, modified)) {
                belt.sortBelt();
                e.setCanceled(true);
            }
            return;
        }
        if (!(e.getScreen() instanceof ProjectTableScreen table) || !table.getMenu().getCarried().isEmpty()
                || !InvTweaksConfig.isSortEnabled(false) || ClientEvents.isJEIKeyboardActive()
                || table.drawerAt(e.getMouseX(), e.getMouseY()) == null) return;
        var key = InputConstants.Type.MOUSE.getOrCreate(e.getButton());
        boolean modified = !KeyModifier.getActiveModifiers().isEmpty();
        if (!matches(KeyMappings.SORT_EITHER, key, modified) && !matches(SORT, key, modified)
                && !matches(KeyMappings.SORT_INVENTORY, key, modified)) return;
        table.sortDrawer();
        e.setCanceled(true);
    }
}
