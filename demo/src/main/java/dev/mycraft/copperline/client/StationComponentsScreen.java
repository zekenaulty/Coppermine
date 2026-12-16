package dev.mycraft.copperline.client;

import dev.mycraft.copperline.RefineryComponents;
import dev.mycraft.copperline.StationComponentsMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Unified Install/Eject component rack across Project Tables, placed Refineries and portable workshops. */
public final class StationComponentsScreen extends StationInventoryScreen<StationComponentsMenu> {
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private Button categoryButton, prevPage, nextPage, installButton;
    private final Button[] ejectButtons = new Button[StationComponentsMenu.ROWS];

    public StationComponentsScreen(StationComponentsMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 236;
        imageHeight = 230;
        inventoryLabelX = 38;
        inventoryLabelY = 136;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        positionStationInventory();
        initStationInventory();
        rail = StationNavigation.forStation(leftPos - StationNavigation.WIDTH - StationNavigation.GAP, topPos,
            this::addRenderableWidget, () -> menu.getCarried().isEmpty(), menu.navigation(), this::send);
        categoryButton = addRenderableWidget(StationUi.button(Component.literal("All"),
            b -> send(StationComponentsMenu.CYCLE_CATEGORY)).bounds(leftPos + 74, topPos + 3, 66, 14).build());
        prevPage = addRenderableWidget(StationUi.button(Component.literal("<"),
            b -> send(StationComponentsMenu.PREVIOUS_PAGE)).bounds(leftPos + 142, topPos + 3, 16, 14).build());
        nextPage = addRenderableWidget(StationUi.button(Component.literal(">"),
            b -> send(StationComponentsMenu.NEXT_PAGE)).bounds(leftPos + 160, topPos + 3, 16, 14).build());
        installButton = addRenderableWidget(StationUi.button(Component.literal("Install"),
            b -> send(Screen.hasShiftDown() ? StationComponentsMenu.INSTALL_BULK : StationComponentsMenu.INSTALL_ONE))
            .bounds(leftPos + 178, topPos + 3, 52, 14).build());
        for (int i = 0; i < StationComponentsMenu.ROWS; i++) {
            final int row = i;
            ejectButtons[i] = addRenderableWidget(StationUi.button(Component.literal("Eject"),
                b -> send(StationComponentsMenu.EJECT_ROW_BASE + row))
                .bounds(leftPos + 190, topPos + 23 + i * 24, 40, 16).build());
        }
        sync();
    }

    private CompoundTag rowData(int row) {
        var list = menu.snapshot.getList("Rows", Tag.TAG_COMPOUND);
        return row >= 0 && row < list.size() ? list.getCompound(row) : null;
    }

    private void sync() {
        rail.sync();
        var cat = menu.category();
        categoryButton.setMessage(Component.literal(cat.label));
        categoryButton.active = menu.getCarried().isEmpty();
        prevPage.active = menu.getCarried().isEmpty() && menu.page() > 0;
        nextPage.active = menu.getCarried().isEmpty() && menu.page() + 1 < menu.pages();
        boolean holding = !menu.getCarried().isEmpty();
        installButton.active = holding && menu.snapshot.getBoolean("CanInstall");
        for (int i = 0; i < StationComponentsMenu.ROWS; i++) {
            var entry = rowData(i);
            ejectButtons[i].visible = entry != null;
            ejectButtons[i].active = entry != null && menu.getCarried().isEmpty()
                && entry.getInt("Installed") > 0 && !entry.contains("EjectBlock", Tag.TAG_STRING);
        }
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }
    @Override public List<Rect2i> capabilityAreas() {
        return withStationInventoryArea(rail == null ? List.of() : rail.areas());
    }

    @Override
    protected void renderBg(GuiGraphics g, float dt, int mx, int my) {
        sync();
        stationFrame(g, StationArt.PLANT);
        rail.render(g, font);
        StationUi.panel(g, leftPos + 5, topPos + 19, 226, 100);
        for (int i = 0; i < StationComponentsMenu.ROWS; i++) {
            var entry = rowData(i);
            if (entry != null) StationUi.slot(g, leftPos + 8, topPos + 23 + i * 24);
        }
        for (var slot : menu.slots) {
            if (slot.isActive() && slot.index >= StationComponentsMenu.PLAYER_FIRST && !isStationInventorySlot(slot))
                StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        }
        renderStationInventory(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        StationUi.line(g, font, Component.literal("Components"), 7, 6, 65, StationUi.INK);
        for (int i = 0; i < StationComponentsMenu.ROWS; i++) {
            var entry = rowData(i);
            if (entry == null) continue;
            int y = 22 + i * 24;
            String occ = entry.getString("Occupancy");
            int occW = font.width(occ);
            g.drawString(font, occ, 186 - occW, y, entry.getInt("Installed") > 0 ? StationUi.SUCCESS : StationUi.MUTED, false);
            StationUi.line(g, font, Component.literal(entry.getString("Title")), 29, y, Math.max(40, 152 - occW), StationUi.PANEL_TEXT);
            boolean blocked = entry.contains("EjectBlock", Tag.TAG_STRING);
            StationUi.line(g, font, Component.literal(entry.getString("Detail")), 29, y + 10, 157,
                blocked ? StationUi.WARNING : 0xffb9e2d3);
        }
        String hint = !menu.getCarried().isEmpty()
            ? menu.snapshot.getString("InstallHint")
            : "Page " + (menu.page() + 1) + "/" + menu.pages() + " · Pick up or Shift-click a component to install";
        StationUi.line(g, font, Component.literal(hint), 8, 123, 220,
            !menu.getCarried().isEmpty() && !menu.snapshot.getBoolean("CanInstall") ? StationUi.WARNING : StationUi.MUTED);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        renderTooltip(g, mx, my);
        if (installButton.isMouseOver(mx, my)) {
            var lines = new ArrayList<Component>();
            String hint = menu.snapshot.getString("InstallHint");
            lines.add(Component.literal(hint.isEmpty() ? "Pick up a compatible component and click Install." : hint));
            lines.add(Component.literal("Hold Shift while clicking Install to fit an entire stack."));
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        }
        if (my >= topPos + 21 && my < topPos + 117 && mx >= leftPos + 27 && mx < leftPos + 230) {
            int row = (my - (topPos + 21)) / 24;
            var entry = rowData(row);
            if (entry != null) {
                var lines = new ArrayList<Component>();
                lines.add(Component.literal(entry.getString("Title") + " (" + entry.getString("Occupancy") + ")"));
                lines.add(Component.literal(entry.getString("Detail")));
                if (entry.contains("EjectBlock", Tag.TAG_STRING))
                    lines.add(Component.literal("Cannot eject: " + entry.getString("EjectBlock")));
                else if (entry.getInt("Installed") > 0 && ejectButtons[row].isMouseOver(mx, my))
                    lines.add(Component.literal("Return one installed component to your inventory."));
                g.renderComponentTooltip(font, lines, mx, my);
            }
        }
    }
}
