package dev.mycraft.copperline.client;

import dev.mycraft.copperline.OmniActionPayload;
import dev.mycraft.copperline.OmniMaintenance;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** One explicit save; untouched XP allowance always preserves the server's remaining budget. */
final class OmniMaintenanceScreen extends Screen {
    private final OmniFunctionScreen parent;
    private final UUID toolId;
    private final List<Button> modes = new ArrayList<>();
    private OmniMaintenance.Mode selected;
    private EditBox floor, allowance, reserve;
    private boolean allowanceEdited;
    private Button save;
    private int left, top, panelWidth;

    OmniMaintenanceScreen(OmniFunctionScreen parent, UUID toolId) {
        super(Component.translatable("gui.mycraft.omni.maintenance"));
        this.parent = parent;
        this.toolId = toolId;
    }

    @Override protected void init() {
        var tool = parent.tool();
        if (!OmniMaintenance.installed(tool)) { onClose(); return; }
        var settings = OmniMaintenance.settings(tool);
        // Screen.init runs again after a window/GUI-scale change. Keep the user's unsaved choices,
        // especially whether editing the budget explicitly authorized a fresh allowance.
        String floorDraft = floor == null ? Integer.toString(settings.xpFloor()) : floor.getValue();
        String allowanceDraft = allowance == null ? Integer.toString(settings.xpAllowance()) : allowance.getValue();
        String reserveDraft = reserve == null ? Integer.toString(settings.materialReserve()) : reserve.getValue();
        if (selected == null) selected = settings.mode();
        modes.clear();
        panelWidth = Math.min(340, width - 16);
        left = (width - panelWidth) / 2;
        top = Math.max(4, (height - 204) / 2);
        int half = (panelWidth - 20) / 2;
        for (var mode : OmniMaintenance.Mode.values()) {
            int ordinal = mode.ordinal();
            var button = StationUi.button(Component.literal(mode.label()), ignored -> { selected = mode; sync(); })
                .bounds(left + 8 + (ordinal % 2) * (half + 4), top + 30 + (ordinal / 2) * 22, half, 20).build();
            modes.add(addRenderableWidget(button));
        }
        floor = field("xp_floor", 96, settings.xpFloor(), 7);
        allowance = field("xp_allowance", 119, settings.xpAllowance(), 5);
        reserve = field("material_reserve", 142, settings.materialReserve(), 4);
        floor.setValue(floorDraft);
        allowance.setValue(allowanceDraft);
        reserve.setValue(reserveDraft);
        allowance.setResponder(value -> allowanceEdited = true);
        save = addRenderableWidget(StationUi.button(Component.translatable("gui.mycraft.omni.save"), ignored -> save())
            .bounds(left + 8, top + 182, half, 20).primary().build());
        addRenderableWidget(StationUi.button(Component.translatable("gui.cancel"), ignored -> onClose())
            .bounds(left + 12 + half, top + 182, half, 20).build());
        sync();
    }

    private EditBox field(String name, int y, int value, int length) {
        var field = new EditBox(font, left + panelWidth - 124, top + y, 116, 18,
            Component.translatable("gui.mycraft.omni." + name));
        field.setMaxLength(length);
        field.setFilter(text -> text.matches("[0-9]*"));
        field.setValue(Integer.toString(value));
        field.setTooltip(Tooltip.create(Component.translatable("gui.mycraft.omni." + name + "_help")));
        return addRenderableWidget(field);
    }

    private static int number(EditBox field) {
        try { return Integer.parseInt(field.getValue()); }
        catch (NumberFormatException exception) { return -1; }
    }

    private void sync() {
        for (int index = 0; index < modes.size(); index++) StationUi.select(modes.get(index), index == selected.ordinal());
        if (save != null) save.active = number(floor) >= 0 && number(floor) <= OmniMaintenance.MAX_XP_FLOOR
            && number(allowance) >= 0 && number(allowance) <= OmniMaintenance.MAX_XP_ALLOWANCE
            && number(reserve) >= 0 && number(reserve) <= OmniMaintenance.MAX_MATERIAL_RESERVE;
    }

    private void save() {
        if (!save.active || !OmniMaintenance.installed(parent.tool())) return;
        PacketDistributor.sendToServer(new OmniActionPayload(toolId, OmniActionPayload.MAINTENANCE, selected.ordinal(),
            number(floor), allowanceEdited ? number(allowance) : -1, number(reserve)));
        minecraft.setScreen(null);
    }

    @Override public void onClose() { if (minecraft != null) minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        if (!OmniMaintenance.installed(parent.tool())) { minecraft.setScreen(null); return; }
        sync();
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // The inherited render pass calls this once, then draws the controls over the crisp panel.
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        StationUi.frame(graphics, left, top, panelWidth, 204);
        StationUi.line(graphics, font, title, left + 8, top + 7, panelWidth - 16, StationUi.INK);
        StationUi.line(graphics, font, Component.translatable("gui.mycraft.omni.repair_source"),
            left + 8, top + 19, panelWidth - 16, StationUi.MUTED);
        StationUi.line(graphics, font, Component.translatable("gui.mycraft.omni.link_required"),
            left + 8, top + 78, panelWidth - 16, StationUi.MUTED);
        if (minecraft.player != null && !OmniMaintenance.hasMending(parent.tool(), minecraft.player.registryAccess()))
            StationUi.line(graphics, font, Component.translatable("gui.mycraft.omni.mending_required"),
                left + 8, top + 87, panelWidth - 16, StationUi.ERROR);
        else if (minecraft.player != null && OmniMaintenance.settings(parent.tool()).xpAllowance() > 0
                && !OmniMaintenance.xpAuthorized(parent.tool(), minecraft.player.getUUID()))
            StationUi.line(graphics, font, Component.translatableWithFallback("gui.mycraft.omni.xp_authorization_required",
                "Edit the XP budget to authorize your own XP."), left + 8, top + 87, panelWidth - 16, StationUi.ERROR);
        for (int index = 0; index < 3; index++) {
            String key = new String[]{"xp_floor", "xp_allowance", "material_reserve"}[index];
            StationUi.line(graphics, font, Component.translatable("gui.mycraft.omni." + key),
                left + 8, top + 101 + index * 23, panelWidth - 140, StationUi.INK);
        }
        StationUi.line(graphics, font, Component.translatable("gui.mycraft.omni.allowance_hint"),
            left + 8, top + 166, panelWidth - 16, StationUi.MUTED);
    }
}
