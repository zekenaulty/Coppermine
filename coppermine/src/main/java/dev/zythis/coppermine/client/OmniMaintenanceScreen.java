package dev.zythis.coppermine.client;

import dev.zythis.coppermine.OmniActionPayload;
import dev.zythis.coppermine.OmniMaintenance;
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
        super(Component.translatable("gui.coppermine.omni.maintenance"));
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
        top = Math.max(4, (height - 236) / 2);
        int half = (panelWidth - 20) / 2;
        for (var mode : OmniMaintenance.Mode.values()) {
            int ordinal = mode.ordinal();
            var button = StationUi.button(Component.literal(mode.label()), ignored -> { selected = mode; sync(); })
                .bounds(left + 8 + (ordinal % 2) * (half + 4), top + 47 + (ordinal / 2) * 22, half, 20)
                .tooltip(Tooltip.create(modeHelp(mode))).build();
            modes.add(addRenderableWidget(button));
        }
        floor = field("xp_floor", 101, settings.xpFloor(), 7);
        allowance = field("xp_allowance", 126, settings.xpAllowance(), 5);
        reserve = field("material_reserve", 151, settings.materialReserve(), 4);
        floor.setValue(floorDraft);
        allowance.setValue(allowanceDraft);
        reserve.setValue(reserveDraft);
        allowance.setResponder(value -> allowanceEdited = true);
        save = addRenderableWidget(StationUi.button(Component.translatable("gui.coppermine.omni.save"), ignored -> save())
            .bounds(left + 8, top + 208, half, 20).primary().build());
        addRenderableWidget(StationUi.button(Component.translatable("gui.cancel"), ignored -> onClose())
            .bounds(left + 12 + half, top + 208, half, 20).build());
        sync();
    }

    private static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.omni." + key, fallback, args);
    }

    private static Component modeHelp(OmniMaintenance.Mode mode) {
        return switch (mode) {
            case OFF -> label("repair_off_help", "Pause automatic repairs. Your material reserves and XP budget stay saved.");
            case MATERIALS -> label("repair_materials_help", "Repair with the correct core material from your equipped belt, keeping the reserve below.");
            case XP -> label("repair_xp_help", "Use Mending and your authorized XP budget, always protecting the XP floor below.");
            case MATERIALS_THEN_XP -> label("repair_fallback_help", "Use belt materials first. Mending can use your finite XP budget when material repair is unavailable.");
        };
    }

    private EditBox field(String name, int y, int value, int length) {
        var field = new EditBox(font, left + panelWidth - 124, top + y, 116, 18,
            Component.translatable("gui.coppermine.omni." + name));
        field.setMaxLength(length);
        field.setFilter(text -> text.matches("[0-9]*"));
        field.setValue(Integer.toString(value));
        int maximum = switch (name) {
            case "xp_floor" -> OmniMaintenance.MAX_XP_FLOOR;
            case "xp_allowance" -> OmniMaintenance.MAX_XP_ALLOWANCE;
            default -> OmniMaintenance.MAX_MATERIAL_RESERVE;
        };
        field.setTooltip(Tooltip.create(Component.translatable("gui.coppermine.omni." + name + "_help")
            .append(Component.literal("\n")).append(label("field_range", "Range: 0–%s", maximum))));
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
        StationUi.frame(graphics, left, top, panelWidth, 236, StationArt.TOOLING);
        StationUi.line(graphics, font, title, left + 8, top + 7, panelWidth - 16, StationUi.INK);
        StationUi.line(graphics, font, Component.translatable("gui.coppermine.omni.link_required"),
            left + 8, top + 19, panelWidth - 16, StationUi.MUTED);
        StationUi.panel(graphics, left + 6, top + 32, panelWidth - 12, 61);
        StationUi.line(graphics, font, Component.translatable("gui.coppermine.omni.repair_source"),
            left + 10, top + 36, panelWidth - 20, StationUi.PANEL_TEXT);
        graphics.fill(left + 6, top + 98, left + panelWidth - 6, top + 173, StationUi.PAPER_LIGHT);
        for (int index = 0; index < 3; index++) {
            String key = new String[]{"xp_floor", "xp_allowance", "material_reserve"}[index];
            StationUi.line(graphics, font, Component.translatable("gui.coppermine.omni." + key),
                left + 10, top + 106 + index * 25, panelWidth - 142, StationUi.INK);
        }
        Component status = label("budget_preserved", "Untouched budget keeps its live remainder.");
        int color = StationUi.MUTED;
        boolean xp = selected == OmniMaintenance.Mode.XP || selected == OmniMaintenance.Mode.MATERIALS_THEN_XP;
        if (!save.active) {
            status = label("invalid_limits", "Enter valid whole numbers within each field's limits.");
            color = StationUi.ERROR;
        } else if (xp && minecraft.player != null && !OmniMaintenance.hasMending(parent.tool(), minecraft.player.registryAccess())) {
            status = Component.translatable("gui.coppermine.omni.mending_required");
            color = StationUi.ERROR;
        } else if (xp && minecraft.player != null && number(allowance) > 0 && !allowanceEdited
                && !OmniMaintenance.xpAuthorized(parent.tool(), minecraft.player.getUUID())) {
            status = Component.translatable("gui.coppermine.omni.xp_authorization_required");
            color = StationUi.ERROR;
        } else if (allowanceEdited) {
            status = number(allowance) > 0
                ? label("budget_replaced", "Saving authorizes this new, finite XP budget.")
                : label("budget_disabled", "Saving clears your XP spending authorization.");
        }
        StationUi.status(graphics, font, status, left + 8, top + 178, panelWidth - 16, 2, color);
    }
}
