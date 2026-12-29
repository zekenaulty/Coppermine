package dev.zythis.coppermine.client;

import dev.zythis.coppermine.MillUpgrade;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** A snapshot of one inspected mill. Only the server can start a guide or sign off on a batch. */
public final class MillUpgradeScreen extends Screen {
    private static final int WIDTH = 308, HEIGHT = 230, STEP = 16, ROWS = 6;
    private static final int GOLD = 0xffffd597, TEXT = 0xffe8f3f5, MUTED = 0xffb3cfe4;

    private enum Mark {
        KEEP("Keep", "=", 0xffa3dfcb, 0xff254841),
        ADD("Add", "+", 0xff9fd7ff, 0xff204c6c),
        SWAP("Swap", "/", GOLD, 0xff684429),
        BLOCKED("Blocked", "!", 0xffffac9f, 0xff6f3133);

        final String label, symbol;
        final int ink, fill;

        Mark(String label, String symbol, int ink, int fill) {
            this.label = label;
            this.symbol = symbol;
            this.ink = ink;
            this.fill = fill;
        }
    }

    private record Cell(int x, int y, int z, Mark mark, String item, String have, String need) {}

    private final CompoundTag data;
    private final List<Cell> cells = new ArrayList<>();
    private final Map<Mark, Integer> counts = new EnumMap<>(Mark.class);
    private List<Map.Entry<String, Integer>> bill;
    private int left, top, layer = 1, page;
    private boolean layerOnly, help;
    private Button lower, higher, scope, tips, more;

    private MillUpgradeScreen(CompoundTag data) {
        super(Component.literal("Water mill upgrade"));
        this.data = data;
        var rows = data.getList("Cells", Tag.TAG_COMPOUND);
        int first = 5;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            var mark = switch (row.getString("State")) {
                case "keep" -> Mark.KEEP;
                case "add" -> Mark.ADD;
                case "swap" -> Mark.SWAP;
                default -> Mark.BLOCKED;
            };
            var cell = new Cell(row.getInt("X"), row.getInt("Y"), row.getInt("Z"), mark,
                row.getString("Item"), Component.translatable(row.getString("Have")).getString(), row.getString("Need"));
            cells.add(cell);
            if (mark != Mark.KEEP) first = Math.min(first, cell.y);
        }
        if (first < 5) layer = first;
    }

    public static void open(CompoundTag data) {
        Minecraft.getInstance().setScreen(new MillUpgradeScreen(data));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        lower = button("<", 10, 48, 19, "Lower layer", () -> show(layer - 1));
        higher = button(">", 78, 48, 19, "Higher layer", () -> show(layer + 1));
        scope = button("", 177, 48, 64, "Switch between the whole bill and this layer.", () -> {
            layerOnly = !layerOnly;
            show(layer);
        });
        tips = button("", 244, 48, 54, "Switch between steps and materials.", () -> {
            help = !help;
            show(layer);
        });
        more = button("More", 246, 180, 52, "Next page of materials", () -> page = (page + 1) % pages());

        boolean active = data.getBoolean("Active");
        button("Guide all", 10, 204, 61, "Show the whole upgrade in the world. Build it by hand.", () -> choose(-1));
        button("Guide layer", 74, 204, 73, "Show only the selected layer in the world.", () -> choose(layer));
        button("Cancel", 150, 204, 52, "Cancel this upgrade. Your blocks stay in place.", () -> choose(5)).active = active;
        button("Finish", 205, 204, 49, "Run a batch on water power, then have the mill checked.", () -> choose(6))
            .active = active && data.getBoolean("Proven");
        button("Back", 257, 204, 41, "Close without changing the guide.", this::onClose);
        show(layer);
    }

    private Button button(String label, int x, int y, int w, String hint, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
            .bounds(left + x, top + y, w, 18).tooltip(Tooltip.create(Component.literal(hint))).build());
    }

    private void choose(int action) {
        onClose();
        PacketDistributor.sendToServer(new MillUpgrade.Choice(data.getUUID("Token"), action));
    }

    private int pages() { return Math.max(1, (bill.size() + ROWS - 1) / ROWS); }

    private void show(int target) {
        layer = target;
        page = 0;
        lower.active = layer > 0;
        higher.active = layer < 4;
        scope.visible = !help;
        scope.setMessage(Component.literal(layerOnly ? "All layers" : "This layer"));
        tips.setMessage(Component.literal(help ? "Supplies" : "How to"));
        counts.clear();
        var remaining = new LinkedHashMap<String, Integer>();
        for (var cell : cells) {
            if (layerOnly && cell.y != layer) continue;
            counts.merge(cell.mark, 1, Integer::sum);
            // The server leaves the spill, clearances and other non-item work unpriced.
            if (cell.mark != Mark.KEEP && !cell.item.isBlank()) remaining.merge(cell.item, 1, Integer::sum);
        }
        bill = List.copyOf(remaining.entrySet());
        more.visible = !help && pages() > 1;
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.renderBackground(g, mouseX, mouseY, tick);
        int x = left, y = top;
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0xffb17744);
        g.fill(x + 2, y + 2, x + WIDTH - 2, y + HEIGHT - 2, 0xff132938);
        g.fill(x + 10, y + 23, x + 298, y + 24, 0xff957351);
        g.fill(x + 102, y + 49, x + 103, y + 199, 0xff395262);
        g.drawString(font, "WATER MILL   /   " + data.getString("Mill"), x + 11, y + 9, GOLD);
        var mode = !data.getBoolean("Active") ? "Preview" : data.getBoolean("Proven") ? "Batch proven" : "In progress";
        g.drawString(font, mode, x + 297 - font.width(mode), y + 9, Mark.KEEP.ink);
        int i = 0;
        for (var line : font.split(Component.literal(data.getString("Status")), 286)) {
            g.drawString(font, line, x + 11, y + 28 + 10 * i, TEXT);
            if (++i == 2) break;
        }
        g.drawCenteredString(font, "Layer " + layer, x + 53, y + 53, GOLD);
        g.drawCenteredString(font, "Y " + (data.getInt("GroundY") + layer), x + 53, y + 68, MUTED);
        g.fill(x + 20, y + 77, x + 85, y + 190, 0xff0b1c26);
        for (var cell : cells) {
            if (cell.y != layer) continue;
            int cx = x + 21 + STEP * cell.x, cy = y + 78 + STEP * (6 - cell.z);
            g.fill(cx, cy, cx + STEP - 1, cy + STEP - 1, cell.mark.fill);
            g.drawCenteredString(font, cell.mark.symbol, cx + 7, cy + 4, cell.mark.ink);
        }
        g.drawCenteredString(font, "Front", x + 53, y + 192, GOLD);
        if (help) instructions(g);
        else materials(g);
    }

    private void materials(GuiGraphics g) {
        int x = left + 110;
        g.drawString(font, layerOnly ? "Layer " + layer : "All layers", x, top + 53, GOLD);
        for (Mark mark : Mark.values()) {
            int n = mark.ordinal();
            g.drawString(font, mark.symbol + " " + mark.label + " " + counts.getOrDefault(mark, 0),
                x + 91 * (n % 2), top + 72 + 11 * (n / 2), mark.ink);
        }
        g.fill(x, top + 96, left + 298, top + 97, 0xff395262);
        g.drawString(font, "Still needed", x, top + 101, GOLD);
        if (bill.isEmpty()) g.drawString(font, "No materials missing", x, top + 113, MUTED);
        for (int i = 0; i < ROWS && page * ROWS + i < bill.size(); i++) {
            var entry = bill.get(page * ROWS + i);
            g.drawString(font, font.plainSubstrByWidth(entry.getValue() + " × " + entry.getKey(), 185),
                x, top + 113 + 11 * i, TEXT);
        }
        g.drawString(font, more.visible ? "Page " + (page + 1) + " / " + pages() : "Hover a cell for details.",
            x, top + 185, MUTED);
    }

    private void instructions(GuiGraphics g) {
        g.drawString(font, "Fitting the wheel", left + 110, top + 53, GOLD);
        int y = top + 72;
        for (var step : List.of(
            "1. Start a guide. Remove only the crank. Keep the millstone.",
            "2. Crouch-place cogs on the floor. Face the mill and fit a Vertical Gearbox on the rear cog.",
            "3. Extend the shaft. Seal the trough. Pour under the wheel site. Let it flow. Fit the wheel.",
            "4. Mill wheat. Crouch-use a book on the millstone to finish.")) {
            for (var line : font.split(Component.literal(step), 187)) {
                g.drawString(font, line, left + 110, y, TEXT);
                y += 10;
            }
            y += 3;
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.render(g, mouseX, mouseY, tick);
        for (var cell : cells) {
            if (cell.y != layer) continue;
            int x = left + 21 + STEP * cell.x, y = top + 78 + STEP * (6 - cell.z);
            if (mouseX < x || mouseX >= x + STEP || mouseY < y || mouseY >= y + STEP) continue;
            g.renderOutline(x, y, STEP - 1, STEP - 1, TEXT);
            var detail = cell.mark.label + "  ·  Right " + cell.x + "  ·  Depth " + cell.z
                + "\nNow  " + cell.have + "\nPlan  " + cell.need;
            if (cell.mark == Mark.BLOCKED) detail += "\nReview this spot. Nothing is cleared automatically.";
            g.renderTooltip(font, font.split(Component.literal(detail), 184), mouseX, mouseY);
            break;
        }
    }
}
