package dev.mycraft.copperline.client;

import dev.mycraft.copperline.OmniActionPayload;
import dev.mycraft.copperline.OmniAttachments;
import dev.mycraft.copperline.OmniMaintenance;
import dev.mycraft.copperline.OmniTool;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Direct, labelled choices; opening or cancelling this screen never changes a tool or its resources. */
public final class OmniFunctionScreen extends Screen {
    private final UUID toolId;
    private int left, top, panelWidth, panelHeight;

    public OmniFunctionScreen(UUID toolId) {
        super(Component.translatable("gui.mycraft.omni.functions"));
        this.toolId = toolId;
    }

    ItemStack tool() {
        if (minecraft == null || minecraft.player == null) return ItemStack.EMPTY;
        var tool = minecraft.player.getMainHandItem();
        return OmniTool.is(tool) && toolId.equals(OmniTool.id(tool)) ? tool : ItemStack.EMPTY;
    }

    @Override protected void init() {
        var tool = tool();
        if (tool.isEmpty()) { onClose(); return; }
        var modes = Arrays.stream(OmniTool.Mode.values()).filter(mode -> OmniTool.modeAvailable(tool, mode)).toList();
        panelWidth = Math.min(340, width - 16);
        int columns = panelWidth >= 300 ? 3 : 2;
        int rows = (modes.size() + columns - 1) / columns;
        boolean terminal = OmniAttachments.has(tool, OmniAttachments.Type.BELT_TERMINAL);
        boolean maintenance = OmniMaintenance.installed(tool);
        panelHeight = 67 + rows * 22 + (terminal ? 24 : 0) + (maintenance ? 24 : 0);
        left = (width - panelWidth) / 2;
        top = Math.max(4, (height - panelHeight) / 2);
        int inner = panelWidth - 16, buttonWidth = (inner - (columns - 1) * 4) / columns;
        for (int index = 0; index < modes.size(); index++) {
            var mode = modes.get(index);
            var button = StationUi.button(Component.translatable("omni.mycraft.mode." + mode.getSerializedName()),
                ignored -> send(OmniActionPayload.select(toolId, mode)))
                .bounds(left + 8 + (index % columns) * (buttonWidth + 4), top + 29 + (index / columns) * 22, buttonWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.mycraft.omni.mode_help." + mode.getSerializedName()))).build();
            StationUi.select(button, OmniTool.mode(tool) == mode);
            addRenderableWidget(button);
        }
        int y = top + 31 + rows * 22;
        if (terminal) {
            addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.open_belt"),
                ignored -> send(OmniActionPayload.utility(toolId, OmniActionPayload.OPEN_BELT)))
                .bounds(left + 8, y, (inner - 4) / 2, 20).build());
            addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.link_belt"),
                ignored -> send(OmniActionPayload.utility(toolId, OmniActionPayload.LINK_BELT)))
                .bounds(left + 12 + (inner - 4) / 2, y, (inner - 4) / 2, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.mycraft.omni.link_belt_help"))).build());
            y += 24;
        }
        if (maintenance) {
            addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.maintenance"),
                ignored -> minecraft.setScreen(new OmniMaintenanceScreen(this, toolId)))
                .bounds(left + 8, y, inner, 20).build());
            y += 24;
        }
        addRenderableWidget(StationUi.button(Component.translatable("gui.cancel"), ignored -> onClose())
            .bounds(left + 8, y, inner, 20).build());
    }

    private void send(OmniActionPayload packet) {
        if (tool().isEmpty()) { onClose(); return; }
        onClose();
        PacketDistributor.sendToServer(packet);
    }

    @Override public void tick() { if (tool().isEmpty()) onClose(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render draws its background before widgets. Put the panel here so vanilla's
        // backdrop blur runs once, before our frame and text, rather than blurring them again.
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        StationUi.frame(graphics, left, top, panelWidth, panelHeight);
        StationUi.line(graphics, font, title, left + 8, top + 7, panelWidth - 16, StationUi.INK);
        StationUi.line(graphics, font, Component.translatable("gui.mycraft.omni.choose_hint"),
            left + 8, top + 18, panelWidth - 16, StationUi.MUTED);
    }
}
