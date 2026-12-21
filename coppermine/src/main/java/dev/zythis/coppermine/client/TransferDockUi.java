package dev.zythis.coppermine.client;

import dev.zythis.coppermine.TransferDock;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;

/** One compact, shared card for moving supplies between a station and a packed storage item. */
public final class TransferDockUi {
    public static final int WIDTH = 66, MIN_WIDTH = 56, HEIGHT = 88;
    private final int x, y, width, slotX, slotY;
    private final TransferDock dock;
    private final BooleanSupplier emptyCursor;
    private final Button direction, transfer;
    private String shownStatus = "";
    private boolean shownExport;

    public TransferDockUi(int left, int top, int screenWidth, TransferDock dock, BooleanSupplier emptyCursor,
                          Consumer<Button> add, IntConsumer send) {
        this.dock = dock; this.emptyCursor = emptyCursor;
        // Let the native slot position the artwork and controls, even after a layout change.
        slotX = left + dock.slot().x;
        slotY = top + dock.slot().y;
        x = slotX - TransferDock.SLOT_INSET;
        y = top;
        width = Math.clamp(screenWidth - x - 2, MIN_WIDTH, WIDTH);
        direction = StationUi.button(label("import", "Import"), b -> send.accept(TransferDock.TOGGLE_DIRECTION))
            .bounds(x + 3, y + 44, width - 6, 16).build();
        transfer = StationUi.button(label("move", "Transfer"), b -> send.accept(TransferDock.TRANSFER))
            .bounds(x + 3, y + 64, width - 6, 16).primary().build();
        add.accept(direction); add.accept(transfer);
        sync();
    }

    static Component label(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.transfer." + key, fallback, args);
    }

    public void sync() {
        boolean visible = visible(), exporting = dock.exporting();
        direction.visible = transfer.visible = visible;
        direction.active = dock.available() && emptyCursor.getAsBoolean();
        transfer.active = direction.active && dock.canTransfer();
        StationUi.select(direction, exporting);
        direction.setMessage(exporting ? label("export", "Export") : label("import", "Import"));
        String status = dock.status().getString();
        if (shownExport != exporting || !shownStatus.equals(status)) {
            shownExport = exporting; shownStatus = status;
            direction.setTooltip(Tooltip.create(exporting
                ? label("export_help", "Export: move this station's stored supplies into the item in the slot. Click to switch to Import.")
                : label("import_help", "Import: move stored supplies out of the item in the slot into this station. Click to switch to Export.")));
            var help = label("move_help", "Move only what fits. Any remainder stays at its source.").copy()
                .append("\n").append(dock.status());
            transfer.setTooltip(Tooltip.create(help));
        }
    }

    public boolean visible() { return dock.available() || dock.slot().hasItem(); }
    public Rect2i area() { return new Rect2i(x, y, width, HEIGHT); }
    public boolean contains(double mouseX, double mouseY) {
        return visible() && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + HEIGHT;
    }
    boolean overSlot(double mouseX, double mouseY) {
        return dock.slot().isActive() && mouseX >= slotX - 1 && mouseX < slotX + 17
            && mouseY >= slotY - 1 && mouseY < slotY + 17;
    }
    public Button controlAt(double mouseX, double mouseY) {
        for (var button : List.of(direction, transfer)) if (button.visible
            && mouseX >= button.getX() && mouseX < button.getX() + button.getWidth()
            && mouseY >= button.getY() && mouseY < button.getY() + button.getHeight()) return button;
        return null;
    }

    public void render(GuiGraphics graphics, Font font) {
        if (!visible()) return;
        StationUi.frame(graphics, x, y, width, HEIGHT, StationArt.FUNNEL);
        StationUi.line(graphics, font, label("title", "Transfer"), x + 5, y + 6, width - 10, StationUi.INK);
        StationUi.slot(graphics, slotX, slotY);
        // The arrow reinforces the words without relying on a colour-only direction indicator.
        int ax = x + 32, ay = slotY + 7;
        int sign = dock.exporting() ? 1 : -1;
        graphics.fill(ax - 5, ay, ax + 6, ay + 2, StationUi.MUTED);
        for (int i = 0; i < 4; i++) {
            int px = ax + sign * (5 - i);
            graphics.fill(px, ay - i, px + 1, ay + i + 2, StationUi.MUTED);
        }
    }

    public void renderTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY, boolean emptySlot) {
        if (!contains(mouseX, mouseY)) return;
        if (mouseY < y + 18 || emptySlot && overSlot(mouseX, mouseY))
            graphics.renderComponentTooltip(font, List.of(
                label("slot_help", "Insert a packed Project Table, refinery, upgraded Work Belt or golem."),
                label("slot_hint", "Choose a direction, then click Transfer. The item itself stays in the slot.")), mouseX, mouseY);
    }
}
