package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BuildingSession;
import dev.zythis.coppermine.ConstructionPlan;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The same relative drawing as the printed hologram, with the street at the bottom. */
final class WorkshopDesignScreen extends Screen {
    private static final int W = 312, H = 232, ROWS = 8;
    private final CompoundTag data;
    private final List<String> bill = new ArrayList<>(), fittings = new ArrayList<>();
    private final List<ConstructionPlan.Cell> cells;
    private final boolean[] manual;
    private EditBox name;
    private Button save, lower, higher, more, tab;
    private int left, top, layer, highest, page;
    private boolean byHand;

    WorkshopDesignScreen(CompoundTag data) {
        super(Component.literal("Personal design"));
        this.data = data;
        cells = ConstructionPlan.read(Minecraft.getInstance().level, data.getCompound("Drawing")).cells();
        manual = new boolean[cells.size()];
        for (var tag : data.getList("Bill", 8)) bill.add(tag.getAsString());
        for (var cell : cells) highest = Math.max(highest, cell.offset().getY());
        for (int i : data.getIntArray("Manual")) {
            manual[i] = true;
            var cell = cells.get(i);
            if (cell.cover() != null) layer = cell.offset().getY();
            fittings.add(position(cell) + "  " + cell.instruction());
        }
    }

    private static String position(ConstructionPlan.Cell cell) {
        var p = cell.offset();
        return -p.getX() + "," + p.getY() + "," + p.getZ();
    }

    private void send(BuildingSession.Action action) {
        onClose();
        PacketDistributor.sendToServer(new BuildingSession.Request(action, data.getUUID("Session"),
            data.getBoolean("Markers") ? 0 : 1, name.getValue()));
    }

    private Button button(String label, int x, int y, int width, Runnable action) {
        return addRenderableWidget(StationUi.button(Component.literal(label), b -> action.run())
            .bounds(left + x, top + y, width, 18).build());
    }

    @Override protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        lower = button("<", 9, 29, 22, () -> { layer--; update(); });
        higher = button(">", 99, 29, 22, () -> { layer++; update(); });
        tab = button("", 128, 29, 88, () -> { byHand = !byHand; page = 0; update(); });
        more = button("", 220, 29, 83, () -> { page = (page + 1) % pages(); update(); });
        var marker = button(data.getBoolean("Markers") ? "Auto frame" : "Use markers", 9, 177, 106,
            () -> send(BuildingSession.Action.DESIGN));
        marker.setTooltip(Tooltip.create(Component.literal("Link Survey Markers just outside the drawing at ground +1. "
            + "Use Down 1 and auto height or set the height. Keep the workshop inside the frame and the frame inside the lot.")));
        String draft = name == null ? data.getString("Draft") : name.getValue();
        name = new EditBox(font, left + 128, top + 177, 174, 18, Component.literal("Design name"));
        name.setMaxLength(BuildingSession.NAME_LIMIT);
        name.setHint(Component.literal("Name this design"));
        name.setValue(draft);
        addRenderableWidget(name);
        button("Cancel", 9, 204, 65, this::onClose);
        save = button("", 184, 204, 119, () -> send(BuildingSession.Action.SAVE_DESIGN));
        name.setResponder(value -> update());
        update();
    }

    private List<String> lines() { return byHand ? fittings : bill; }
    private int pages() { return Math.max(1, (lines().size() + ROWS - 1) / ROWS); }

    private void update() {
        lower.active = layer > 0;
        higher.active = layer < highest;
        tab.setMessage(Component.literal(byHand ? "Show bill" : "Hand fittings"));
        more.setMessage(Component.literal("More " + (page + 1) + "/" + pages()));
        more.active = pages() > 1;
        int revision = data.getCompound("Revisions").getInt(name.getValue().strip()) + 1;
        save.setMessage(Component.literal(revision == 1 ? "Save privately" : "Save revision " + revision));
        save.active = !name.getValue().isBlank();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        StationUi.frame(g, left, top, W, H, StationArt.WATERMILL);
        StationUi.panel(g, left + 7, top + 6, 298, 18);
        StationUi.paper(g, left + 9, top + 50, 112, 112);
        StationUi.paper(g, left + 127, top + 50, 176, 112);
    }

    private void line(GuiGraphics g, String value, int x, int y, int w, int color) {
        StationUi.line(g, font, Component.literal(value), left + x, top + y, w, color);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        line(g, data.getString("Type") + (data.getBoolean("Markers") ? " · Survey Markers" : " · Auto frame"),
            12, 11, 286, StationUi.PANEL_TEXT);
        line(g, "Layer " + layer, 41, 34, 56, StationUi.INK);
        line(g, "Street · front", 32, 165, 86, StationUi.INK);
        line(g, byHand ? "By hand · right, up, depth" : "Full material bill", 132, 55, 163, StationUi.INK);
        line(g, "Orange · hand     Blue · utility", 130, 165, 172, StationUi.INK);
        line(g, "New site · no stock", 80, 209, 101, StationUi.MUTED);
        String tip = null;
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            var p = cell.offset();
            if (p.getY() != layer) continue;
            int x = left + 12 + (2 - p.getX()) * 12, y = top + 53 + (8 - p.getZ()) * 12;
            int color = cell.clearance() ? 0xffb9ab96 : cell.cover() != null ? 0xff266a99
                : manual[i] ? 0xffb55821 : StationUi.PANEL;
            g.fill(x, y, x + 10, y + 10, color);
            if (cell.cover() != null && !cell.cover().isAir()) g.fill(x + 3, y + 3, x + 7, y + 7, StationUi.PAPER_LIGHT);
            if (mx >= x && mx < x + 12 && my >= y && my < y + 12)
                tip = position(cell) + " · " + cell.instruction() + (manual[i] ? " · by hand" : "");
        }
        for (int i = 0; i < ROWS && page * ROWS + i < lines().size(); i++) {
            var text = lines().get(page * ROWS + i);
            int y = 69 + 11 * i;
            line(g, text, 132, y, 165, StationUi.INK);
            if (mx >= left + 130 && mx < left + 301 && my >= top + y && my < top + y + 11) tip = text;
        }
        if (tip != null) g.renderTooltip(font, font.split(Component.literal(tip), 218), mx, my);
    }
}
