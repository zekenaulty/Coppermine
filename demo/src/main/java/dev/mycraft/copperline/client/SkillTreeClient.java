package dev.mycraft.copperline.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The same permission-free server command serves chat, the inventory button and the rebindable key. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class SkillTreeClient {
    public static final KeyMapping OPEN = new KeyMapping("key.mycraft.skills", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.mycraft.progression");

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
    }

    @SubscribeEvent public static void position(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen)) return;
        for (var child : event.getScreen().children()) if (child instanceof InventoryButton button) button.updatePlacement();
    }
}
