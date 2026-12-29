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
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** A builder's field manual. The server owns the surveyed cells, attempt and available actions. */
public final class MillUpgradeScreen extends Screen {
    private static final int WIDTH = 312, HEIGHT = 236, GRID_X = 10, GRID_Y = 70, STEP = 12;
    private static final int RIGHT = 129, BILL_Y = 112, ROWS = 7, LINES = 11;
    private static final int COPPER = 0xffbe8051, GOLD = 0xffffd597, TEXT = 0xffedf5f8;
    private static final int MUTED = 0xffb3cfe4, NAVY = 0xff122837, INSET = 0xff0b1d29, RULE = 0xff385361;

    private enum Mark {
        KEEP("Keep", "=", 0xffa3dfcb, 0xff24453f),
        ADD("Add", "+", 0xffa5deff, 0xff204c6c),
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

    private record Cell(int x, int y, int z, Mark mark, String item, String local, String have, String need) {
        int left() { return GRID_X + (x + 2) * STEP; }
        int top() { return GRID_Y + (8 - z) * STEP; }

        String detail(int ground) {
            String side = x < 0 ? "Left " + -x : "Right " + x;
            String text = mark.label + "  ·  " + side + "  ·  Depth " + z + "  ·  Y " + (ground + y)
                + "\nNow  " + have + "\nPlan  " + need;
            if (mark != Mark.KEEP && !item.isBlank() && !item.equalsIgnoreCase(need)) text += "\nMaterial  " + item;
            if (mark == Mark.BLOCKED) text += "\nCheck this spot. Nothing is cleared automatically.";
            return text;
        }
    }

    private record Line(int number, FormattedCharSequence text) {}

    private final CompoundTag data;
    private final MillUpgradeScreen parent;
    private final int layers;
    private final List<Cell> cells = new ArrayList<>();
    private final Map<Mark, Integer> counts = new EnumMap<>(Mark.class);
    private final List<List<Line>> steps = new ArrayList<>();
    private List<Map.Entry<String, Integer>> bill;
    private List<FormattedCharSequence> status;
    private int left, top, layer, page;
    private boolean layerOnly, help, island = true;
    private Button lower, higher, scope, tips, prev, next, palette, fitting;

    private MillUpgradeScreen(CompoundTag data, MillUpgradeScreen parent) {
        super(Component.literal(data.getString("Title")));
        this.parent = parent;
        this.data = data;
        layers = data.getInt("Height") == 16 ? 16 : 9;
        var rows = data.getList("Cells", Tag.TAG_COMPOUND);
        int first = layers;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            var mark = switch (row.getString("State")) {
                case "keep" -> Mark.KEEP;
                case "add" -> Mark.ADD;
                case "swap" -> Mark.SWAP;
                default -> Mark.BLOCKED;
            };
            var key = row.getString("ItemKey");
            String item = key.isBlank() ? row.getString("Item") : Component.translatable(key).getString();
            String need = row.getString("Need");
            var localKey = row.getString("LocalKey");
            String local = localKey.isBlank() ? item : Component.translatable(localKey).getString();
            for (var alt : row.getList("Alternatives", Tag.TAG_STRING))
                need += "\nAlso fits  " + Component.translatable(alt.getAsString()).getString();
            var cell = new Cell(row.getInt("X"), row.getInt("Y"), row.getInt("Z"), mark,
                item, local, Component.translatable(row.getString("Have")).getString(), need);
            cells.add(cell);
            if (mark != Mark.KEEP) first = Math.min(first, cell.y);
        }
        layer = first == layers ? 1 : first;
    }

    public static void open(CompoundTag data) {
        Minecraft.getInstance().setScreen(new MillUpgradeScreen(data, null));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        status = font.split(Component.literal(data.getString("Status")), 292);
        paginateSteps();
        lower = button("<", 8, 48, 20, "Lower layer", () -> show(layer - 1));
        higher = button(">", 100, 48, 20, "Higher layer", () -> show(layer + 1));
        palette = button("", RIGHT, 48, 51, "Switch the bill between island supplies and the illustrated design. You can mix both.", () -> {
            island = !island;
            show(layer);
        });
        scope = button("", 183, 48, 65, "Change which layers count toward the bill.", () -> {
            layerOnly = !layerOnly;
            show(layer);
        });
        tips = button("", 251, 48, 53, "Switch between instructions and supplies.", () -> {
            help = !help;
            page = 0;
            show(layer);
        });
        if (data.hasUUID("Fitting"))
            fitting = button("Fit 2 funnels", RIGHT, 48, 116, "See the cost of a pair for your next workshop.", () ->
                minecraft.setScreen(new ConfirmScreen(yes -> {
                    if (!yes) minecraft.setScreen(this);
                    else {
                        onClose();
                        PacketDistributor.sendToServer(new MillUpgrade.Choice(data.getUUID("Fitting"), MillUpgrade.FIT_PAIR));
                    }
                }, Component.literal("Fit two Precision Funnels?"), Component.literal("Spend " + data.getString("Parts")
                    + " from your inventory or worn Work Belt. The installed pair stays in place."))));
        prev = button("Prev", RIGHT, 188, 43, "Previous page", () -> turn(page - 1));
        next = button("Next", 261, 188, 43, "Next page", () -> turn(page + 1));
        var alternate = data.getString("Alternative");
        if (!alternate.isBlank())
            button(fit(alternate, 104), 8, 188, 112, "View the other plan for this site.\n" + alternate, () -> choose(22));
        if (data.contains("Bench"))
            button("Clockmaker", 8, 188, 112, "Build the side bench for your first Precision Mechanism.", () ->
                minecraft.setScreen(new MillUpgradeScreen(data.getCompound("Bench"), this)));
        if (data.getBoolean("ReadOnly")) {
            if (parent != null) button("Workshop", 8, 211, 82, "Return to the workshop.", () -> minecraft.setScreen(parent));
            button("Back", 250, 211, 54, "Close the book.", this::onClose);
            show(layer);
            return;
        }
        boolean active = data.getBoolean("Active");
        boolean trial = !data.getBoolean("OriginalMill");
        button("Guide all", 8, 211, trial ? 54 : 61, "Project all layers. Build by hand.", () -> choose(-1));
        button("Guide layer", trial ? 65 : 72, 211, trial ? 68 : 75, "Project just this layer.", () -> choose(layer));
        button("Cancel", trial ? 136 : 150, 211, trial ? 46 : 52, "Discard the trial. All physical work stays in place.",
            () -> choose(20)).active = active;
        if (trial) button("Test", 185, 211, 36, data.getBoolean("Armed")
            ? "Restart this test with fresh inputs. Earlier trial credit will be lost."
            : "Complete the guide, then start a production test.", () -> choose(23)).active = data.getBoolean("CanTest");
        button("Finish", trial ? 224 : 205, 211, trial ? 43 : 49, "Check the live workshop and record this tier.",
            () -> choose(21)).active = active && data.getBoolean("Proven");
        button("Back", trial ? 270 : 257, 211, trial ? 34 : 47, "Close without changing your guide.", this::onClose);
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

    /** Keep each step together when it fits. Long steps can continue across a page break. */
    private void paginateSteps() {
        steps.clear();
        var source = data.getList("Steps", Tag.TAG_STRING);
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < source.size(); i++) {
            var wrapped = font.split(Component.literal(source.getString(i)), 151);
            if (!lines.isEmpty() && lines.size() + wrapped.size() > LINES) {
                steps.add(lines);
                lines = new ArrayList<>();
            }
            for (var text : wrapped) {
                if (lines.size() == LINES) {
                    steps.add(lines);
                    lines = new ArrayList<>();
                }
                lines.add(new Line(i + 1, text));
            }
        }
        if (!lines.isEmpty()) steps.add(lines);
    }

    private int pages() {
        return Math.max(1, help ? steps.size() : (bill.size() + ROWS - 1) / ROWS);
    }

    private void turn(int target) {
        page = Math.clamp(target, 0, pages() - 1);
        prev.visible = next.visible = pages() > 1;
        prev.active = page > 0;
        next.active = page + 1 < pages();
    }

    private void show(int target) {
        layer = Math.clamp(target, 0, layers - 1);
        lower.active = layer > 0;
        higher.active = layer + 1 < layers;
        palette.visible = !help && cells.stream().anyMatch(c -> !c.item.equals(c.local));
        palette.setMessage(Component.literal(island ? "Style" : "Island"));
        if (fitting != null) fitting.visible = help;
        scope.visible = !help;
        scope.setMessage(Component.literal(layerOnly ? "All layers" : "This layer"));
        tips.setMessage(Component.literal(help ? "Supplies" : "How to"));
        counts.clear();
        var remaining = new LinkedHashMap<String, Integer>();
        for (var cell : cells) {
            if (layerOnly && cell.y != layer) continue;
            counts.merge(cell.mark, 1, Integer::sum);
            if (cell.mark != Mark.KEEP && !cell.item.isBlank()) remaining.merge(island ? cell.local : cell.item, 1, Integer::sum);
        }
        bill = List.copyOf(remaining.entrySet());
        turn(help ? page : 0);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy == 0 || x < left + 8 || x >= left + 304 || y < top + 48 || y >= top + 206)
            return super.mouseScrolled(x, y, dx, dy);
        if (x < left + RIGHT) show(layer + (dy > 0 ? 1 : -1));
        else turn(page + (dy > 0 ? -1 : 1));
        return true;
    }

    private String fit(String value, int limit) {
        return font.width(value) <= limit ? value : font.plainSubstrByWidth(value, limit - font.width("...")) + "...";
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.renderBackground(g, mouseX, mouseY, tick);
        int x = left, y = top;
        g.fill(x, y, x + WIDTH, y + HEIGHT, COPPER);
        g.fill(x + 2, y + 2, x + WIDTH - 2, y + HEIGHT - 2, NAVY);
        g.fill(x + 3, y + 3, x + 309, y + 23, INSET);
        g.fill(x + 8, y + 6, x + 46, y + 20, 0xff684429);
        g.drawCenteredString(font, "Tier " + data.getInt("Stage"), x + 27, y + 9, GOLD);
        g.drawString(font, fit(getTitle().getString(), 129), x + 51, y + 9, TEXT);
        g.drawString(font, data.getString("Mill"), x + 185, y + 9, MUTED);
        String mode = parent != null ? "Side bench" : data.getBoolean("ReadOnly") ? data.getBoolean("Working") ? "Working" : "Paused"
            : data.getBoolean("Proven") ? "Proven" : data.getBoolean("Armed") ? "Testing"
            : data.getBoolean("Active") ? "Building" : "Preview";
        g.drawString(font, mode, x + 303 - font.width(mode), y + 9, Mark.KEEP.ink);
        for (int i = 0; i < Math.min(status.size(), 2); i++)
            g.drawString(font, status.get(i), x + 10, y + 26 + 10 * i, TEXT);
        g.fill(x + 124, y + 48, x + 125, y + 206, RULE);
        g.fill(x + 8, y + 208, x + 304, y + 209, COPPER);
        diagram(g);
        if (help) instructions(g);
        else materials(g);
        if (pages() > 1) g.drawCenteredString(font, (page + 1) + " / " + pages(), x + 216, y + 193, GOLD);
        else g.drawCenteredString(font, "Hover a square for details", x + 216, y + 193, MUTED);
    }

    private void diagram(GuiGraphics g) {
        g.drawCenteredString(font, "Layer " + layer, left + 64, top + 48, GOLD);
        g.drawCenteredString(font, "Y " + (data.getInt("GroundY") + layer), left + 64, top + 58, MUTED);
        int x = left + GRID_X, y = top + GRID_Y;
        g.fill(x - 2, y - 2, x + 109, y + 109, INSET);
        for (int i = 0; i < 9; i++) for (int j = 0; j < 9; j++) {
            int cx = x + i * STEP + 5, cy = y + j * STEP + 5;
            g.fill(cx, cy, cx + 1, cy + 1, RULE);
        }
        for (var cell : cells) {
            if (cell.y != layer) continue;
            int cx = left + cell.left(), cy = top + cell.top();
            g.fill(cx, cy, cx + STEP - 1, cy + STEP - 1, cell.mark.fill);
            g.drawCenteredString(font, cell.mark.symbol, cx + 5, cy + 2, cell.mark.ink);
        }
        g.drawCenteredString(font, "Front", left + 64, top + 179, GOLD);
        if (data.getString("Alternative").isBlank() && !data.contains("Bench"))
            g.drawCenteredString(font, "Scroll for layers", left + 64, top + 193, MUTED);
    }

    private void materials(GuiGraphics g) {
        int x = left + RIGHT;
        if (!palette.visible) g.drawString(font, layerOnly ? "Layer " + layer : "All layers", x, top + 53, GOLD);
        for (Mark mark : Mark.values()) {
            int n = mark.ordinal();
            g.drawString(font, mark.symbol + " " + mark.label + " " + counts.getOrDefault(mark, 0),
                x + 85 * (n % 2), top + 72 + 11 * (n / 2), mark.ink);
        }
        g.fill(x, top + 96, left + 304, top + 97, RULE);
        String billName = palette.visible ? island ? "Island" : "Style" : "Needed";
        g.drawString(font, billName + (layerOnly ? " · Layer " + layer : " · All layers"), x, top + 101, GOLD);
        if (bill.isEmpty()) g.drawString(font, "No materials missing", x, top + BILL_Y + 1, MUTED);
        for (int i = 0; i < ROWS && page * ROWS + i < bill.size(); i++) {
            var entry = bill.get(page * ROWS + i);
            int y = top + BILL_Y + 10 * i;
            if (i % 2 == 0) g.fill(x, y, left + 304, y + 10, INSET);
            String qty = String.valueOf(entry.getValue());
            g.drawString(font, qty, x + 24 - font.width(qty), y + 1, GOLD);
            g.drawString(font, fit(entry.getKey(), 143), x + 30, y + 1, TEXT);
        }
    }

    private void instructions(GuiGraphics g) {
        if (fitting == null) g.drawString(font, data.getBoolean("ReadOnly") && parent == null ? "Upkeep" : "Build steps", left + RIGHT, top + 53, GOLD);
        if (steps.isEmpty()) return;
        int y = top + 73, previous = 0;
        for (var line : steps.get(page)) {
            if (line.number != previous) {
                g.drawString(font, Integer.toString(line.number), left + RIGHT, y, GOLD);
                previous = line.number;
            }
            g.drawString(font, line.text, left + RIGHT + 19, y, TEXT);
            y += 10;
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float tick) {
        super.render(g, mouseX, mouseY, tick);
        int x = mouseX - left, y = mouseY - top;
        String tip = null;
        if (x >= GRID_X && x < GRID_X + 9 * STEP && y >= GRID_Y && y < GRID_Y + 9 * STEP) {
            for (var cell : cells) {
                if (cell.y != layer || x < cell.left() || x >= cell.left() + STEP
                    || y < cell.top() || y >= cell.top() + STEP) continue;
                g.renderOutline(left + cell.left(), top + cell.top(), STEP - 1, STEP - 1, TEXT);
                tip = cell.detail(data.getInt("GroundY"));
                break;
            }
        } else if (!help && x >= RIGHT && x < 304 && y >= BILL_Y && y < BILL_Y + ROWS * 10) {
            int i = page * ROWS + (y - BILL_Y) / 10;
            if (i < bill.size() && font.width(bill.get(i).getKey()) > 143)
                tip = bill.get(i).getValue() + " × " + bill.get(i).getKey();
        } else if (x >= 8 && x < 304 && y >= 6 && y < 46 && (font.width(getTitle()) > 129 || status.size() > 2)) {
            tip = getTitle().getString() + "\n" + data.getString("Status");
        }
        if (tip != null)
            g.renderTooltip(font, font.split(Component.literal(tip), Math.min(208, Math.max(mouseX, width - mouseX) - 23)),
                mouseX, mouseY);
    }
}
