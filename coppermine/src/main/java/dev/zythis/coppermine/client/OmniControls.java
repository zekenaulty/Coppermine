package dev.zythis.coppermine.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zythis.coppermine.GolemLink;
import dev.zythis.coppermine.OmniActionPayload;
import dev.zythis.coppermine.OmniAttachments;
import dev.zythis.coppermine.OmniModifierPayload;
import dev.zythis.coppermine.OmniTool;
import dev.zythis.coppermine.OmniWrench;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Held Omni-Tool controls: utility/survey popup, dedicated Golem Link keybind, and Ctrl wrench-override sync. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class OmniControls {
    static {
        OmniWrench.bindClientCtrl(Screen::hasControlDown);
    }

    private static final IKeyConflictContext HELD_OMNI = new IKeyConflictContext() {
        @Override public boolean isActive() { return available(); }
        @Override public boolean conflicts(IKeyConflictContext other) {
            return other == this || other == KeyConflictContext.IN_GAME;
        }
    };
    public static final KeyMapping SELECTOR = new KeyMapping("key.coppermine.omni_functions", HELD_OMNI,
        KeyModifier.SHIFT, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "key.categories.coppermine.equipment");
    public static final KeyMapping GOLEM_LINK = new KeyMapping("key.coppermine.omni_golem_link", HELD_OMNI,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.coppermine.equipment");
    private static boolean sentCtrl;

    private OmniControls() {}

    private static boolean available() {
        var minecraft = Minecraft.getInstance();
        return minecraft.screen == null && minecraft.isWindowActive() && minecraft.player != null
            && minecraft.player.isAlive() && !minecraft.player.isSpectator()
            && OmniTool.is(minecraft.player.getMainHandItem());
    }

    private static void syncCtrl(boolean desired) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) {
            sentCtrl = false;
            return;
        }
        if (desired != sentCtrl) {
            sentCtrl = desired;
            PacketDistributor.sendToServer(new OmniModifierPayload(desired));
        }
    }

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent static void keys(RegisterKeyMappingsEvent event) {
            OmniWrench.bindClientCtrl(Screen::hasControlDown);
            event.register(SELECTOR);
            event.register(GOLEM_LINK);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide && OmniTool.is(event.getItemStack())) {
            syncCtrl(Screen.hasControlDown());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pick(InputEvent.InteractionKeyMappingTriggered event) {
        var minecraft = Minecraft.getInstance();
        if (event.isPickBlock() && available() && SELECTOR.isActiveAndMatches(minecraft.options.keyPickItem.getKey())) {
            // The logical selector mapping is consumed in the client tick, including when looking into the air.
            // Cancel only the competing vanilla action, never mouse input belonging to another screen.
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        syncCtrl(available() && Screen.hasControlDown());
        while (SELECTOR.consumeClick()) {
            if (!available()) continue;
            var minecraft = Minecraft.getInstance();
            var id = OmniTool.id(minecraft.player.getMainHandItem());
            if (id != null) minecraft.setScreen(new OmniFunctionScreen(id));
            else minecraft.player.displayClientMessage(Component.translatable("message.coppermine.omni_tool.initializing"), true);
        }
        while (GOLEM_LINK.consumeClick()) {
            if (!available()) continue;
            var minecraft = Minecraft.getInstance();
            var id = OmniTool.id(minecraft.player.getMainHandItem());
            if (id != null) {
                PacketDistributor.sendToServer(OmniActionPayload.golemLink(id,
                    Screen.hasShiftDown() || minecraft.player.isShiftKeyDown()));
            } else {
                minecraft.player.displayClientMessage(Component.translatable("message.coppermine.omni_tool.initializing"), true);
            }
        }
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        var tool = event.getItemStack();
        if (!OmniTool.is(tool)) return;
        event.getToolTip().add(Component.translatable("item.coppermine.omni_tool.selector_hint", SELECTOR.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.GRAY));
        if (GolemLink.hasLink(tool)) {
            event.getToolTip().add(Component.translatable("item.coppermine.omni_tool.golem_linked",
                GOLEM_LINK.getTranslatedKeyMessage(), GolemLink.summary(tool)).withStyle(ChatFormatting.GRAY));
        } else {
            event.getToolTip().add(Component.translatable("item.coppermine.omni_tool.golem_link_hint",
                GOLEM_LINK.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_GRAY));
        }
        for (var type : OmniAttachments.Type.values()) if (OmniAttachments.has(tool, type))
            event.getToolTip().add(Component.translatable("item.coppermine.omni_tool.attachment", OmniAttachments.label(type))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
