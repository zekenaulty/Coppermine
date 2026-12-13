package dev.mycraft.copperline.client;

import dev.mycraft.copperline.OmniActionPayload;
import dev.mycraft.copperline.BeltContent;
import dev.mycraft.copperline.EquipmentContent;
import dev.mycraft.copperline.OmniMaintenance;
import dev.mycraft.copperline.OmniTool;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Direct, labelled choices; opening or cancelling this screen never changes a tool or its resources. */
public final class OmniFunctionScreen extends Screen {
    private final UUID toolId;
    private final Map<OmniTool.Mode, Button> choices = new LinkedHashMap<>();
    private Button openBelt, linkBelt;
    private Boolean shownBelt;
    private int left, top, panelWidth, panelHeight;
    private int workspaceY;

    public OmniFunctionScreen(UUID toolId) {
        super(Component.translatable("gui.mycraft.omni.functions"));
        this.toolId = toolId;
    }

    ItemStack tool() {
        if (minecraft == null || minecraft.player == null) return ItemStack.EMPTY;
        var tool = minecraft.player.getMainHandItem();
        return OmniTool.is(tool) && toolId.equals(OmniTool.id(tool)) ? tool : ItemStack.EMPTY;
    }

    private boolean beltEquipped() {
        return minecraft != null && minecraft.player != null
            && !EquipmentContent.accessory(minecraft.player, BeltContent.BELT.get()).isEmpty();
    }

    @Override protected void init() {
        var tool = tool();
        if (tool.isEmpty()) { onClose(); return; }
        choices.clear();
        shownBelt = null;
        var modes = Arrays.stream(OmniTool.Mode.values()).filter(mode -> OmniTool.modeAvailable(tool, mode)).toList();
        panelWidth = Math.min(340, width - 16);
        int columns = panelWidth >= 280 ? 3 : 2;
        int rows = (modes.size() + columns - 1) / columns;
        boolean maintenance = OmniMaintenance.installed(tool);
        workspaceY = 84 + rows * 22;
        panelHeight = workspaceY + 62 + (maintenance ? 24 : 0);
        left = (width - panelWidth) / 2;
        top = Math.max(4, (height - panelHeight) / 2);
        int inner = panelWidth - 16, buttonWidth = (inner - (columns - 1) * 4) / columns;
        for (int index = 0; index < modes.size(); index++) {
            var mode = modes.get(index);
            var button = StationUi.button(Component.translatable("omni.mycraft.mode." + mode.getSerializedName()),
                ignored -> send(OmniActionPayload.select(toolId, mode)))
                .bounds(left + 8 + (index % columns) * (buttonWidth + 4), top + 80 + (index / columns) * 22, buttonWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.mycraft.omni.mode_help." + mode.getSerializedName()))).build();
            StationUi.select(button, OmniTool.mode(tool) == mode);
            choices.put(mode, addRenderableWidget(button));
        }
        int y = top + workspaceY + 12;
        openBelt = addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.open_belt"),
            ignored -> send(OmniActionPayload.utility(toolId, OmniActionPayload.OPEN_BELT)))
            .bounds(left + 8, y, (inner - 4) / 2, 20).primary().build());
        linkBelt = addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.link_belt"),
            ignored -> send(OmniActionPayload.utility(toolId, OmniActionPayload.LINK_BELT)))
            .bounds(left + 12 + (inner - 4) / 2, y, (inner - 4) / 2, 20).build());
        y += 24;
        if (maintenance) {
            addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.maintenance"),
                ignored -> minecraft.setScreen(new OmniMaintenanceScreen(this, toolId)))
                .bounds(left + 8, y, inner, 20)
                .tooltip(Tooltip.create(label("maintenance_help", "Choose repair materials and protect your XP with a floor and a finite budget."))).build());
            y += 24;
        }
        addRenderableWidget(StationUi.button(Component.translatable("gui.done"), ignored -> onClose())
            .bounds(left + 8, y, inner, 20).build());
        sync();
    }

    private static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.mycraft.omni." + key, fallback, args);
    }

    private void sync() {
        var tool = tool();
        choices.forEach((mode, button) -> StationUi.select(button, OmniTool.mode(tool) == mode));
        boolean equipped = beltEquipped();
        openBelt.active = linkBelt.active = equipped;
        if (shownBelt != null && shownBelt == equipped) return;
        shownBelt = equipped;
        openBelt.setTooltip(Tooltip.create(equipped
            ? label("open_belt_help", "Open your worn belt's supplies and fitted workshop. Every Omni can do this.")
            : label("equip_belt_help", "Wear a Work Belt in your belt slot or offhand first.")));
        linkBelt.setTooltip(Tooltip.create(equipped
            ? Component.translatable("gui.mycraft.omni.link_belt_help")
            : label("equip_belt_help", "Wear a Work Belt in your belt slot or offhand first.")));
    }

    private void send(OmniActionPayload packet) {
        if (tool().isEmpty()) { onClose(); return; }
        onClose();
        PacketDistributor.sendToServer(packet);
    }

    @Override public void tick() { if (tool().isEmpty()) onClose(); else sync(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render draws its background before widgets. Put the panel here so vanilla's
        // backdrop blur runs once, before our frame and text, rather than blurring them again.
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        StationUi.frame(graphics, left, top, panelWidth, panelHeight);
        StationUi.line(graphics, font, title, left + 8, top + 7, panelWidth - 16, StationUi.INK);
        var tool = tool();
        StationUi.panel(graphics, left + 6, top + 22, panelWidth - 12, 42);
        StationUi.slot(graphics, left + 15, top + 34);
        graphics.renderFakeItem(tool, left + 15, top + 34);
        StationUi.line(graphics, font, tool.getHoverName(), left + 42, top + 28, panelWidth - 52, StationUi.PANEL_TEXT);
        var mode = Component.translatable("omni.mycraft.mode." + OmniTool.mode(tool).getSerializedName());
        int remaining = Math.max(0, tool.getMaxDamage() - tool.getDamageValue());
        int percentage = tool.getMaxDamage() > 0 ? (int)(100L * remaining / tool.getMaxDamage()) : 100;
        StationUi.line(graphics, font, OmniTool.broken(tool)
            ? label("condition_broken", "%s · Repair needed", mode)
            : label("condition", "%s · %s%% condition", mode, percentage),
            left + 42, top + 40, panelWidth - 52, OmniTool.broken(tool) ? StationUi.WARNING : StationUi.SUCCESS);
        StationUi.progress(graphics, left + 42, top + 54, panelWidth - 52, 3, percentage / 100.0,
            percentage < 20 ? StationUi.WARNING : StationUi.COPPER);
        StationUi.line(graphics, font, label("tool_modes", "Tool modes"), left + 8, top + 69, panelWidth - 16, StationUi.INK);
        StationUi.line(graphics, font, label("belt_workspace", "Belt & maintenance"),
            left + 8, top + workspaceY, panelWidth - 16, StationUi.INK);
    }
}
