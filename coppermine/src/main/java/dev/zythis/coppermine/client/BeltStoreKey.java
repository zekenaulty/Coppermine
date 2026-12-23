package dev.zythis.coppermine.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zythis.coppermine.BeltStoreKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/**
 * The belt workbench's storage key in Controls (#482), under Coppermine Equipment. Held with Shift, a click stores a player
 * stack in supplies and a double-click stores every matching stack. It defaults to Left Control (Left Cmd on macOS), so
 * the gesture stays Ctrl+Shift-click. It is a GUI key, so it never conflicts with Sprint's Left Control, while Controls
 * still flags another screen key bound to the same key.
 */
public final class BeltStoreKey {
    private BeltStoreKey() {}

    static final KeyMapping STORE = new KeyMapping(BeltStoreKeys.BINDING_KEY, KeyConflictContext.GUI, InputConstants.Type.KEYSYM,
        Minecraft.ON_OSX ? GLFW.GLFW_KEY_LEFT_SUPER : GLFW.GLFW_KEY_LEFT_CONTROL, "key.categories.coppermine.equipment");

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Bindings {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) { e.register(STORE); }
    }

    /** Bound, and not to Shift or the left mouse button, which are already part of the gesture. */
    static boolean usable() {
        var key = STORE.getKey();
        if (STORE.isUnbound()) return false;
        if (key.getType() == InputConstants.Type.KEYSYM) return !BeltStoreKeys.isShift(key.getValue());
        return !(key.getType() == InputConstants.Type.MOUSE && key.getValue() == GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    /** The storage key and Shift are held, and no other Ctrl or Alt is. Either side's modifier key counts. */
    static boolean held() {
        if (!usable() || !Screen.hasShiftDown()) return false;
        var key = STORE.getKey();
        int code = key.getValue();
        long window = Minecraft.getInstance().getWindow().getWindow();
        boolean keysym = key.getType() == InputConstants.Type.KEYSYM;
        boolean down = keysym ? InputConstants.isKeyDown(window, code) || InputConstants.isKeyDown(window, BeltStoreKeys.partner(code))
            : GLFW.glfwGetMouseButton(window, code) == GLFW.GLFW_PRESS;
        var modifier = STORE.getKeyModifier();
        if (!down || modifier != KeyModifier.NONE && !modifier.isActive(KeyConflictContext.GUI)) return false;
        // Screen.hasControlDown reads Cmd on macOS, where Cmd is the default storage key.
        boolean ctrl = keysym && (BeltStoreKeys.isControl(code) || Minecraft.ON_OSX && BeltStoreKeys.isSuper(code))
            || modifier == KeyModifier.CONTROL;
        boolean alt = keysym && BeltStoreKeys.isAlt(code) || modifier == KeyModifier.ALT;
        return (ctrl || !Screen.hasControlDown()) && (alt || !Screen.hasAltDown());
    }

    /** How the hints name the key: Ctrl, Alt, Cmd or Win for a modifier key on its own, otherwise its name in Controls. */
    static Component label() {
        var key = STORE.getKey();
        String brief = key.getType() == InputConstants.Type.KEYSYM && STORE.getKeyModifier() == KeyModifier.NONE
            ? BeltStoreKeys.shortName(key.getValue(), Minecraft.ON_OSX) : null;
        return brief != null ? Component.literal(brief) : STORE.getTranslatedKeyMessage();
    }
}
