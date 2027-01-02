package dev.zythis.coppermine.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** Edit a scratch copy only. The server recomputes the drawing and bill before any commitment. */
final class WorkshopDriveControls extends Screen {
    private static final int WIDTH = 312, HEIGHT = 230;
    private final Screen parent;
    private final ListTag rows;
    private final StringBuilder codes;
    private final Consumer<String> review;
    private int left, top, line;

    WorkshopDriveControls(Screen parent, CompoundTag data, Consumer<String> review) {
        super(Component.literal("Drive choices"));
        this.parent = parent;
        this.review = review;
        rows = data.getList("Drives", Tag.TAG_COMPOUND);
        codes = new StringBuilder(data.getString("DriveCodes"));
    }

    private CompoundTag row() { return rows.getCompound(line); }
    private ListTag options() { return row().getList("Options", Tag.TAG_COMPOUND); }
    private boolean current(CompoundTag part) { return part.getString("Code").charAt(0) == codes.charAt(line); }

    private Button button(String label, int x, int y, int w, Runnable task) {
        return addRenderableWidget(StationUi.button(Component.literal(label), b -> task.run())
            .bounds(left + x, top + y, w, 18).build());
    }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        int w = 294 / rows.size();
        for (int i = 0; i < rows.size(); i++) {
            int selected = i;
            var button = button(rows.getCompound(i).getString("Line"), 10 + w * i, 28, w - 2,
                () -> { line = selected; rebuildWidgets(); });
            StationUi.select(button, i == line);
        }
        var options = options();
        w = 294 / options.size();
        for (int i = 0; i < options.size(); i++) {
            var part = options.getCompound(i);
            String label = part.getString("Label");
            var button = button(label, 10 + w * i, 78, w - 2, () -> {
                codes.setCharAt(line, part.getString("Code").charAt(0));
                rebuildWidgets();
            });
            StationUi.select(button, current(part));
        }
        button("Discard", 10, 203, 89, this::onClose);
        button("Review bill", 174, 203, 128, () -> {
            minecraft.setScreen(parent);
            review.accept(codes.toString());
        });
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float tick) {
        super.renderBackground(g, mx, my, tick);
        StationUi.frame(g, left, top, WIDTH, HEIGHT, StationArt.WATERMILL);
        StationUi.panel(g, left + 7, top + 6, 298, 18);
        g.drawString(font, getTitle(), left + 13, top + 11, StationUi.WARNING, false);
        String note = "Preview only";
        g.drawString(font, note, left + 298 - font.width(note), top + 11, StationUi.PANEL_TEXT, false);
        StationUi.paper(g, left + 10, top + 49, 292, 26);
        text(g, "Hub  " + row().getString("Hub"), 53, 1, StationUi.MUTED);
        text(g, row().getString("Now"), 64, 1, StationUi.INK);
        StationUi.paper(g, left + 10, top + 100, 292, 99);
        for (var value : options()) {
            var part = (CompoundTag) value;
            if (!current(part)) continue;
            text(g, part.getString("Part"), 105, 1, StationUi.INK);
            text(g, part.getString("Power"), 117, 2, StationUi.INK);
            text(g, part.getString("How"), 140, 3, StationUi.INK);
            text(g, row().getString("Limit"), 173, 2, StationUi.MUTED);
        }
    }

    private void text(GuiGraphics g, String line, int y, int count, int color) {
        StationUi.status(g, font, Component.literal(line), left + 15, top + y, 282, count, color);
    }
}
