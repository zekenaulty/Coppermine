package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BuildingSession;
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
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** A builder's field manual. The server owns the surveyed cells, attempt and available actions. */
public final class MillUpgradeScreen extends Screen {
    private static final int WIDTH = 312, HEIGHT = 236, GRID_X = 10, GRID_Y = 70, STEP = 12;
    private static final int RIGHT = 129, BILL_Y = 112, ROWS = 7, LINES = 11;
    private static final int ITEM_WIDTH = 140;

    private enum Mark {
        KEEP("Keep", "=", 0xffa3dfcb, 0xff24453f),
        ADD("Add", "+", 0xffa5deff, 0xff204c6c),
        SWAP("Swap", "/", 0xffffd597, 0xff684429),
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
            String action = mark == Mark.SWAP && item.isBlank() ? "Set" : mark.label;
            String text = action + "  ·  " + side + "  ·  Depth " + z + "  ·  Y " + (ground + y)
                + "\nNow  " + have + "\nPlan  " + need;
            if (mark != Mark.KEEP && !item.isBlank() && !item.equalsIgnoreCase(need)) text += "\nMaterial  " + item;
            if (mark == Mark.BLOCKED) text += "\nCheck this spot. Nothing is cleared automatically.";
            return text;
        }
    }

    private record Line(int number, FormattedCharSequence text) {}

    private final CompoundTag data;
    private final MillUpgradeScreen parent;
    private BuildingScreen previewParent;
    private final int layers;
    private final List<Cell> cells = new ArrayList<>();
    private final Map<Mark, Integer> counts = new EnumMap<>(Mark.class);
    private final List<List<Line>> steps = new ArrayList<>();
    private List<Map.Entry<String, Integer>> bill;
    private List<FormattedCharSequence> status;
    private int left, top, layer, page;
    private boolean layerOnly, help, island = true, tune, swap;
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
                case "swap", "tune" -> Mark.SWAP;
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
                item, local, data.getBoolean("FullBill") ? "Unknown" : Component.translatable(row.getString("Have")).getString(), need);
            cells.add(cell);
            if (mark != Mark.KEEP) first = Math.min(first, cell.y);
        }
        layer = first == layers ? 1 : first;
    }

    public static void open(CompoundTag data) {
        if (data.hasUUID("Session")) {
            Minecraft.getInstance().setScreen(data.getBoolean("Servicing") ? new WorkshopServiceScreen(data) : data.contains("Drawing")
                ? new WorkshopDesignScreen(data) : new BuildingScreen(data));
            return;
        }
        var screen = new MillUpgradeScreen(data, null);
        if (data.getBoolean("Preview")) {
            if (!(Minecraft.getInstance().screen instanceof BuildingScreen building)
                    || !building.showing(data.getUUID("PreviewSession"))) return;
            screen.previewParent = building;
        }
        Minecraft.getInstance().setScreen(screen);
    }

    @Override public void onClose() {
        if (previewParent != null) minecraft.setScreen(previewParent);
        else super.onClose();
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
            fitting = button("Fit 2 funnels", RIGHT, 48, 116, "See the cost of a pair for your next workshop.",
                () -> minecraft.setScreen(new FittingScreen()));
        prev = button("Prev", RIGHT, 189, 43, "Previous page", () -> turn(page - 1));
        next = button("Next", 261, 189, 43, "Next page", () -> turn(page + 1));
        var alternate = data.getString("Alternative");
        if (!alternate.isBlank())
            button(fit(alternate, 104), 8, 189, 112, "View the other plan for this site.\n" + alternate, () -> choose(22));
        if (data.contains("Bench"))
            button("Clockmaker", 8, 189, 112, "View the optional Precision Mechanism line. This opens its bill and guide.", () ->
                minecraft.setScreen(new MillUpgradeScreen(data.getCompound("Bench"), this)));
        if (data.hasUUID("Estimate")) {
            button("Drives", 8, 189, 112, "Compare power, speed and parts for each line.", () ->
                minecraft.setScreen(new WorkshopDriveControls(this, data, codes -> {
                    minecraft.setScreen(previewParent);
                    driveRequest(BuildingSession.Action.DRIVES, codes);
                })));
            primary(data.getBoolean("Refit") ? "Start refit" : "Start selected", 8, 211, 112,
                "Start a guide with the drives in this bill. Assign an Artisan or build by hand.", () -> {
                    minecraft.setScreen(null);
                    driveRequest(BuildingSession.Action.START_DRIVES, "");
                }).active = data.getBoolean("CanOrder");
        }
        if (data.contains("KeepDrive"))
            button("Keep " + data.getString("KeepDrive"), 8, 189, 112, data.getString("KeepHint"),
                () -> choose(MillUpgrade.KEEP_DRIVE));
        if (data.getBoolean("ReadOnly")) {
            if (parent != null) button("Workshop", 8, 211, 82, "Return to the workshop.", () -> minecraft.setScreen(parent));
            button("Back", 250, 211, 54, "Close the upgrade guide.", this::onClose);
            show(layer);
            return;
        }
        boolean active = data.getBoolean("Active");
        if (!active) {
            primary("Start upgrade", 8, 211, 120, "Start this branch and project all layers.", () -> choose(-1));
            button("Back", 257, 211, 47, "Close without starting.", this::onClose);
            show(layer);
            return;
        }
        primary("Guide all", 8, 211, 61, "Project all layers. Build them, or use plain paper on a stocked Artisan.", () -> choose(-1));
        button("Guide layer", 72, 211, 75, "Project just this layer.", () -> choose(layer));
        button("Cancel", 150, 211, 52, "Discard the guide. All physical work stays in place.",
            () -> choose(20)).active = active;
        primary("Finish", 205, 211, 49, data.getBoolean("Refit") ? "Verify the refitted drives." : "Check the live workshop and record this tier.",
            () -> choose(21)).active = active && data.getBoolean("Ready");
        button("Back", 257, 211, 47, "Close without changing your guide.", this::onClose);
        show(layer);
    }

    private Button button(String label, int x, int y, int w, String hint, Runnable action) {
        return addRenderableWidget(control(label, x, y, w, hint, action).build());
    }

    private Button primary(String label, int x, int y, int w, String hint, Runnable action) {
        return addRenderableWidget(control(label, x, y, w, hint, action).primary().build());
    }

    private StationUi.Builder control(String label, int x, int y, int w, String hint, Runnable action) {
        return StationUi.button(Component.literal(label), b -> action.run())
            .bounds(left + x, top + y, w, 18).tooltip(Tooltip.create(Component.literal(hint)));
    }

    /** The bill comes from the same offer as the token. No or Escape returns to the open instructions. */
    private final class FittingScreen extends Screen {
        private final Component bill = Component.literal("Spend " + data.getString("Parts")
            + " from your inventory or worn Work Belt. The installed pair stays in place.");

        FittingScreen() { super(Component.literal("Fit two Precision Funnels?")); }

        @Override public Component getNarrationMessage() {
            return CommonComponents.joinForNarration(getTitle(), bill);
        }

        @Override protected void init() {
            addRenderableWidget(StationUi.button(CommonComponents.GUI_YES, b -> {
                MillUpgradeScreen.this.onClose();
                PacketDistributor.sendToServer(new MillUpgrade.Choice(data.getUUID("Fitting"), MillUpgrade.FIT_PAIR));
            }).bounds(width / 2 - 135, height / 2 + 24, 132, 18).primary().build());
            addRenderableWidget(StationUi.button(CommonComponents.GUI_NO, b -> onClose())
                .bounds(width / 2 + 3, height / 2 + 24, 132, 18).build());
        }

        @Override public void onClose() { minecraft.setScreen(MillUpgradeScreen.this); }

        @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float tick) {
            super.renderBackground(g, mouseX, mouseY, tick);
            int x = width / 2 - 144, y = height / 2 - 51;
            StationUi.frame(g, x, y, 288, 102, StationArt.FUNNEL);
            StationUi.panel(g, x + 8, y + 8, 272, 18);
            g.drawCenteredString(font, getTitle(), width / 2, y + 13, StationUi.PANEL_TEXT);
            StationUi.status(g, font, bill, x + 11, y + 31, 266, 4, StationUi.INK);
        }
    }

    private void driveRequest(BuildingSession.Action action, String codes) {
        PacketDistributor.sendToServer(new BuildingSession.Request(action, data.getUUID("Estimate"), 0, codes));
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
        tune = swap = false;
        var remaining = new LinkedHashMap<String, Integer>();
        for (var cell : cells) {
            if (layerOnly && cell.y != layer) continue;
            counts.merge(cell.mark, 1, Integer::sum);
            if (cell.mark == Mark.SWAP) {
                if (cell.item.isBlank()) tune = true;
                else swap = true;
            }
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
        StationUi.frame(g, x, y, WIDTH, HEIGHT, StationArt.WATERMILL);
        StationUi.panel(g, x + 6, y + 5, 300, 18);
        g.drawCenteredString(font, "Tier " + data.getInt("Stage"), x + 27, y + 10, StationUi.WARNING);
        StationUi.line(g, font, getTitle(), x + 51, y + 10, 129, StationUi.PANEL_TEXT);
        StationUi.line(g, font, Component.literal(data.getString("Mill")), x + 185, y + 10, 54, StationUi.PANEL_TEXT);
        String mode = data.getBoolean("Preview") ? "Preview" : parent != null ? "Side bench" : data.getBoolean("ReadOnly") ? data.getBoolean("Working") ? "Working" : "Paused"
            : data.getBoolean("Ready") ? "Ready"
            : data.getBoolean("Active") ? "Building" : "Preview";
        g.drawString(font, mode, x + 301 - font.width(mode), y + 10, StationUi.PANEL_TEXT, false);
        for (int i = 0; i < Math.min(status.size(), 2); i++)
            g.drawString(font, status.get(i), x + 10, y + 26 + 10 * i, StationUi.INK, false);
        StationUi.rule(g, x + 124, y + 48, 1, 158);
        StationUi.rule(g, x + 8, y + 208, 296, 1);
        diagram(g);
        if (help) instructions(g);
        else materials(g);
        centered(g, pages() > 1 ? (page + 1) + " / " + pages() : "Hover a square for details", 216, 193);
    }

    private void centered(GuiGraphics g, String label, int x, int y) {
        g.drawString(font, label, left + x - font.width(label) / 2, top + y, StationUi.INK, false);
    }

    private void diagram(GuiGraphics g) {
        centered(g, "Layer " + layer, 64, 48);
        centered(g, "Y " + (data.getInt("GroundY") + layer), 64, 58);
        int x = left + GRID_X, y = top + GRID_Y;
        StationUi.well(g, x - 2, y - 2, 111, 111);
        for (int i = 0; i < 9; i++) for (int j = 0; j < 9; j++) {
            int cx = x + i * STEP + 5, cy = y + j * STEP + 5;
            g.fill(cx, cy, cx + 1, cy + 1, StationUi.COPPER);
        }
        for (var cell : cells) {
            if (cell.y != layer) continue;
            int cx = left + cell.left(), cy = top + cell.top();
            g.fill(cx, cy, cx + STEP - 1, cy + STEP - 1, cell.mark.fill);
            g.drawCenteredString(font, cell.mark.symbol, cx + 5, cy + 2, cell.mark.ink);
        }
        centered(g, "Front", 64, 180);
        if (data.getString("Alternative").isBlank() && !data.contains("Bench")
                && !data.hasUUID("Estimate") && !data.contains("KeepDrive"))
            centered(g, "Scroll for layers", 64, 193);
    }

    private void materials(GuiGraphics g) {
        int x = left + RIGHT;
        if (!palette.visible) g.drawString(font, "Bill", x + 2, top + 53, StationUi.INK, false);
        StationUi.panel(g, x, top + 68, 175, 27);
        for (Mark mark : Mark.values()) {
            int n = mark.ordinal();
            String label = mark == Mark.KEEP && data.getBoolean("FullBill") ? "Clear" : mark.label;
            if (mark == Mark.SWAP && tune) label = swap ? "Change" : "Set";
            g.drawString(font, mark.symbol + " " + label + " " + counts.getOrDefault(mark, 0),
                x + 5 + 79 * (n % 2), top + 72 + 11 * (n / 2), mark.ink);
        }
        String billName = palette.visible ? island ? "Island" : "Style" : "Needed";
        g.drawString(font, billName + (layerOnly ? " · Layer " + layer : " · All layers"), x + 3, top + 99, StationUi.INK, false);
        StationUi.paper(g, x, top + BILL_Y - 2, 175, ROWS * 10 + 4);
        if (bill.isEmpty()) {
            g.drawString(font, "No materials missing", x + 5, top + BILL_Y + 3, StationUi.MUTED, false);
            return;
        }
        for (int i = 0; i < ROWS && page * ROWS + i < bill.size(); i++) {
            var entry = bill.get(page * ROWS + i);
            int y = top + BILL_Y + 10 * i;
            if (i % 2 == 0) StationUi.wash(g, x + 2, y, 171, 10);
            String qty = String.valueOf(entry.getValue());
            g.drawString(font, qty, x + 24 - font.width(qty), y + 1, StationUi.INK, false);
            StationUi.line(g, font, Component.literal(entry.getKey()), x + 30, y + 1, ITEM_WIDTH, StationUi.INK);
        }
        StationUi.rule(g, x + 26, top + BILL_Y, 1, ROWS * 10);
    }

    private void instructions(GuiGraphics g) {
        if (fitting == null) g.drawString(font, data.getBoolean("ReadOnly") && parent == null ? "Upkeep" : "Build steps",
            left + RIGHT + 3, top + 53, StationUi.INK, false);
        if (steps.isEmpty()) return;
        StationUi.paper(g, left + RIGHT, top + 68, 175, 118);
        StationUi.rule(g, left + RIGHT + 16, top + 71, 1, 112);
        int y = top + 73, previous = 0;
        for (var line : steps.get(page)) {
            if (line.number != previous) {
                g.drawString(font, Integer.toString(line.number), left + RIGHT + 3, y, StationUi.MUTED, false);
                previous = line.number;
            }
            g.drawString(font, line.text, left + RIGHT + 19, y, StationUi.INK, false);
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
                g.renderOutline(left + cell.left(), top + cell.top(), STEP - 1, STEP - 1, StationUi.PANEL_TEXT);
                tip = cell.detail(data.getInt("GroundY"));
                break;
            }
        } else if (!help && x >= RIGHT && x < 304 && y >= BILL_Y && y < BILL_Y + ROWS * 10) {
            int i = page * ROWS + (y - BILL_Y) / 10;
            if (i < bill.size() && font.width(bill.get(i).getKey()) > ITEM_WIDTH)
                tip = bill.get(i).getValue() + " × " + bill.get(i).getKey();
        } else if (x >= 8 && x < 304 && y >= 6 && y < 46 && (font.width(getTitle()) > 129 || status.size() > 2)) {
            tip = getTitle().getString() + "\n" + data.getString("Status");
        }
        if (tip != null)
            g.renderTooltip(font, font.split(Component.literal(tip), Math.min(208, Math.max(mouseX, width - mouseX) - 23)),
                mouseX, mouseY);
    }
}
