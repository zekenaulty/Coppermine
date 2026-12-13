package dev.mycraft.copperline.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mycraft.copperline.OmniAttachments;
import dev.mycraft.copperline.OmniTool;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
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
import org.lwjgl.glfw.GLFW;

/** One rebindable in-world action. Inventory sorting, JEI and ordinary Pick Block retain their own inputs. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class OmniControls {
    private static final IKeyConflictContext HELD_OMNI = new IKeyConflictContext() {
        @Override public boolean isActive() { return available(); }
        @Override public boolean conflicts(IKeyConflictContext other) {
            return other == this || other == KeyConflictContext.IN_GAME;
        }
    };
    public static final KeyMapping SELECTOR = new KeyMapping("key.mycraft.omni_functions", HELD_OMNI,
        KeyModifier.SHIFT, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "key.categories.mycraft.equipment");

    private OmniControls() {}

    private static boolean available() {
        var minecraft = Minecraft.getInstance();
        return minecraft.screen == null && minecraft.isWindowActive() && minecraft.player != null
            && minecraft.player.isAlive() && !minecraft.player.isSpectator()
            && OmniTool.is(minecraft.player.getMainHandItem());
    }

    @EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent static void keys(RegisterKeyMappingsEvent event) { event.register(SELECTOR); }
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
        while (SELECTOR.consumeClick()) {
            if (!available()) continue;
            var minecraft = Minecraft.getInstance();
            var id = OmniTool.id(minecraft.player.getMainHandItem());
            if (id != null) minecraft.setScreen(new OmniFunctionScreen(id));
            else minecraft.player.displayClientMessage(Component.translatable("message.mycraft.omni_tool.initializing"), true);
        }
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        var tool = event.getItemStack();
        if (!OmniTool.is(tool)) return;
        event.getToolTip().add(Component.translatable("item.mycraft.omni_tool.selector_hint", SELECTOR.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.GRAY));
        for (var type : OmniAttachments.Type.values()) if (OmniAttachments.has(tool, type))
            event.getToolTip().add(Component.translatable("item.mycraft.omni_tool.attachment", OmniAttachments.label(type))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
