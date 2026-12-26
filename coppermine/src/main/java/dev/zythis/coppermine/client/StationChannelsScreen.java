package dev.zythis.coppermine.client;

import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.StationChannels;
import dev.zythis.coppermine.StationChannelsMenu;
import dev.zythis.coppermine.StationSignals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Channels view. <b>Panel</b> (#213) operates the station's installed controls by name: each shows its state, and
 * levers, buttons and latches have a button. <b>Wiring</b> (#171) edits: six face tabs show which faces reach a conduit
 * network, the grid shows the selected face's sixteen channels (lit when the network carries the channel, a gold
 * corner when this station drives it), and below it are the selected channel's levels, what is bound to it (#162,
 * #212), a timed part's period and the channel's label. Nothing is operated from Wiring, so editing never sets off a
 * machine.
 */
public final class StationChannelsScreen extends StationInventoryScreen<StationChannelsMenu> {
    private static final Face[] TABS = {Face.FRONT, Face.BACK, Face.LEFT, Face.RIGHT, Face.TOP, Face.BOTTOM};
    private static final int TAB_X = 8, TAB_Y = 21, TAB_W = 36, TAB_H = 14;
    // In a 320-wide reactor screen the two-row toolbar occupies the first 50 pixels.
    private static final int TOOLBAR_BOTTOM = 35, HEADING_Y = 6;
    // Keep the right edge and give Front and Bottom extra room for their labels.
    private static final int[] COMPACT_TAB_WIDTHS = {34, 28, 30, 26, 23, 36};
    private static final int GRID_X = 8, GRID_Y = 38, CELL_W = 54, CELL_H = 15;
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private EditBox labelBox;
    private Button saveLabel, signalButton, periodDown, periodUp, modeButton, pagePrev, pageNext;
    /** Panel rows: two columns of seven. */
    private static final int ROWS = 7, PER_PAGE = ROWS * 2, ROW_Y = 38, ROW_H = 15, COL_W = 111;
    private final Button[] rowButtons = new Button[PER_PAGE];
    /** The panel is the default once a station has controls; the choice lasts while the game runs. */
    private static Boolean panelChoice;
    private Face face = Face.FRONT;
    private int channel, page, shownEndpoint = -1;
    private String shownLabel;

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.station_channels." + key, args);
    }
    private static Component colour(int channel) {
        return Component.translatable("color.minecraft." + DyeColor.byId(channel).getName());
    }

    public StationChannelsScreen(StationChannelsMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 236;
        imageHeight = 246;
        inventoryLabelX = 38;
        inventoryLabelY = 152;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        positionStationInventory();
        // The reactor has no navigation rail. Center the page and worn gear together before
        // placing any widgets, so the real slots, their backgrounds and JEI agree at 320 px.
        if (menu.reactor()) leftPos = Math.max(0, (width - imageWidth - 4 - StationPlayerInventoryUi.WIDTH) / 2);
        initStationInventory();
        rail = menu.reactor() ? null : StationNavigation.forStation(leftPos - StationNavigation.WIDTH - StationNavigation.GAP, topPos,
            this::addRenderableWidget, () -> menu.getCarried().isEmpty(), menu.navigation(), this::send);
        signalButton = addRenderableWidget(StationUi.button(text("signal_none"), b -> cycle(1)).bounds(leftPos + 9, topPos + 116, 112, 14).build());
        modeButton = addRenderableWidget(StationUi.button(text("mode.wiring"), b -> {
            if (menu.reactor()) {
                send(StationChannelsMenu.RETURN_TO_REACTOR);
                return;
            }
            panelChoice = !panel();
            labelBox.setFocused(false);
            setFocused(null);
            sync();
        }).bounds(leftPos + 168, topPos + 4, 62, 12).build());
        pagePrev = addRenderableWidget(StationUi.button(Component.literal("<"), b -> { page--; sync(); }).bounds(leftPos + 178, topPos + 21, 14, 13).build());
        pageNext = addRenderableWidget(StationUi.button(Component.literal(">"), b -> { page++; sync(); }).bounds(leftPos + 216, topPos + 21, 14, 13).build());
        for (int i = 0; i < PER_PAGE; i++) {
            int row = i;
            rowButtons[i] = addRenderableWidget(StationUi.button(text("operate.press"), b -> {
                var control = panelControl(row);
                if (control != null) PacketDistributor.sendToServer(new StationChannelsMenu.Operate(menu.containerId, control.id()));
            }).bounds(leftPos + rowX(i) + 64, topPos + rowY(i), 44, 14).build());
        }
        periodDown = addRenderableWidget(StationUi.button(Component.literal("-"), b -> adjustPeriod(-1)).bounds(leftPos + 126, topPos + 116, 14, 14).build());
        periodUp = addRenderableWidget(StationUi.button(Component.literal("+"), b -> adjustPeriod(1)).bounds(leftPos + 172, topPos + 116, 14, 14).build());
        labelBox = addRenderableWidget(new EditBox(font, leftPos + 9, topPos + 134, 150, 12, text("label_field")));
        labelBox.setMaxLength(StationChannels.LABEL_LENGTH);
        labelBox.setHint(text("label_hint"));
        saveLabel = addRenderableWidget(StationUi.button(text("save"), b -> commit()).bounds(leftPos + 163, topPos + 133, 66, 14).build());
        shownEndpoint = -1;
        sync();
    }

    private int endpoint() { return StationChannels.index(face, channel); }

    private boolean panel() { return !menu.reactor() && (panelChoice != null ? panelChoice : !menu.controls().isEmpty()); }
    private static int rowX(int i) { return 9 + i / ROWS * COL_W; }
    private static int rowY(int i) { return ROW_Y + i % ROWS * ROW_H; }
    /** The installed controls in panel order: by kind, then by number. */
    private List<StationChannelsMenu.ControlView> panelControls() {
        var all = new ArrayList<>(menu.controls());
        all.sort(java.util.Comparator.comparing((StationChannelsMenu.ControlView c) -> c.kind().ordinal())
            .thenComparingInt(StationChannelsMenu.ControlView::number));
        return all;
    }
    private int pages() { return Math.max(1, (menu.controls().size() + PER_PAGE - 1) / PER_PAGE); }
    private StationChannelsMenu.ControlView panelControl(int row) {
        var all = panelControls();
        int i = page * PER_PAGE + row;
        return i < all.size() ? all.get(i) : null;
    }
    /** A control's name on the panel: its output channel's label, or its kind and number. */
    private Component panelName(StationChannelsMenu.ControlView control) {
        if (control.firstOutput() != StationSignals.UNBOUND) {
            var label = menu.label(StationChannels.face(control.firstOutput()), control.firstOutput() & 15);
            if (!label.isEmpty()) return Component.literal(label);
        }
        return controlName(control);
    }
    /** Where a control drives, as face and colour, or that it is not on a channel. */
    private Component place(StationChannelsMenu.ControlView control) {
        int at = control.firstOutput();
        return at == StationSignals.UNBOUND ? text("panel.unbound")
            : text("panel.at", MachineItemSidePanel.faceName(StationChannels.face(at)), colour(at & 15));
    }
    private static Component operateLabel(StationChannelsMenu.ControlView control) {
        return text(switch (control.kind()) {
            case BUTTON -> "operate.press";
            case LEVER -> control.on() ? "operate.off" : "operate.on";
            default -> "operate.flip";
        });
    }

    private void commit() {
        var typed = labelBox.getValue();
        if (typed.strip().equals(menu.label(face, channel))) return;
        PacketDistributor.sendToServer(new StationChannelsMenu.Label(menu.containerId, endpoint(), typed));
        labelBox.setFocused(false);
        setFocused(null);
    }

    /** The control on the selected endpoint, by its output or one of its inputs, or null. */
    private StationChannelsMenu.ControlView part() {
        var control = menu.control(endpoint());
        if (control != null) return control;
        var in = menu.input(endpoint());
        return in == null ? null : in.control();
    }
    /** The timed part on the selected endpoint, by its output or an input, or null. */
    private StationChannelsMenu.ControlView timer() {
        var part = part();
        return part != null && (part.timed() || part.kind().circuit != null) ? part : null;
    }
    /** Steps the selected part's period: finer below a second, coarser above. Shift steps ten times as far. */
    private void adjustPeriod(int direction) {
        var timer = timer();
        if (timer == null) return;
        int period = timer.period();
        int step = period < 20 || period == 20 && direction < 0 ? 1 : period < 200 || period == 200 && direction < 0 ? 5
            : period < 1200 || period == 1200 && direction < 0 ? 20 : 200;
        if (timer.kind().circuit != null) step = 1;
        if (hasShiftDown() && timer.kind().maximumSetting() >= 20) step *= 10;
        if (hasControlDown() && timer.kind().maximumSetting() >= 100) step *= 100;
        int next = Math.clamp(period + direction * step, timer.kind().minimumSetting(), timer.kind().maximumSetting());
        if (next != period) PacketDistributor.sendToServer(new StationChannelsMenu.Configure(menu.containerId, endpoint(), next, timer.id()));
    }
    /** A period as ticks under a second, then seconds, then minutes. */
    static String period(int ticks) {
        if (ticks < 20) return ticks + "t";
        if (ticks < 1200) return ticks % 20 == 0 ? ticks / 20 + "s" : String.format(java.util.Locale.ROOT, "%.1fs", ticks / 20f);
        int seconds = ticks / 20;
        return seconds % 60 == 0 ? seconds / 60 + "m" : seconds / 60 + "m" + seconds % 60 + "s";
    }

    /** Steps the selected endpoint through nothing, the built-in signals this station offers and its installed controls. */
    private void cycle(int step) {
        var codes = new ArrayList<Integer>();
        codes.add(-1);
        // Cycling through candidates must not silently pull another pin off its wire.
        java.util.function.IntPredicate available = addr -> addr == StationSignals.UNBOUND || addr == endpoint() || hasShiftDown();
        for (var role : StationSignals.Role.values()) if (menu.offers(role) && available.test(menu.endpoint(role))) codes.add(role.ordinal());
        var controls = menu.controls();
        for (var control : controls) for (int pin = 0; pin < control.kind().outputs(); pin++)
            if (available.test(control.output(pin))) codes.add(control.outputCode(pin));
        for (var control : controls) for (int slot = 0; slot < control.kind().inputs; slot++)
            if (available.test(control.input(slot))) codes.add(control.inputCode(slot));
        int at = codes.indexOf(menu.codeAt(endpoint()));
        PacketDistributor.sendToServer(menu.pendingBinding(endpoint(), codes.get(Math.floorMod(at + step, codes.size()))));
    }

    private static Component controlName(StationChannelsMenu.ControlView control) {
        return text("control." + control.kind().key(), control.number());
    }
    /** The lang key of one input: a timer's hold, a latch's set or reset, or another part's input. */
    private static String inputKey(StationChannelsMenu.InputView in) {
        return "control." + switch (in.control().kind()) {
            case TIMER -> "timer_hold";
            case LATCH -> in.slot() == 0 ? "latch_set" : "latch_reset";
            default -> in.control().kind().key() + (in.slot() == 0 ? "_in" : "_b");
        };
    }
    private static Component outputName(StationChannelsMenu.ControlView control, int at) {
        if (control.kind().outputs() == 1) return controlName(control);
        int pin = control.outputPin(at);
        String suffix = control.kind() == dev.zythis.coppermine.StationControls.Kind.CELL
            ? (pin == 0 ? "run" : "done") : String.valueOf((char)('A' + pin));
        return controlName(control).copy().append(" " + suffix);
    }
    private static Component inputName(StationChannelsMenu.InputView in) {
        return text(inputKey(in), in.control().number());
    }
    /** The short name shown on a cell that has no label. */
    private Component shortName(int endpoint) {
        var role = menu.signal(endpoint);
        if (role != null) return text("role." + role.key());
        var control = menu.control(endpoint);
        if (control != null) {
            // Leave room for the pin in the 36-pixel grid, even with sixteen parts installed.
            int n = control.number();
            int pin = control.outputPin(endpoint);
            return switch (control.kind()) {
                case SEQUENCER -> Component.literal("S" + n + " " + (char) ('A' + pin));
                case CELL -> Component.literal("C" + n + (pin == 0 ? " Go" : " OK"));
                case GATE -> Component.literal("Gate" + n);
                case FORMER -> Component.literal("Edge" + n);
                case COUNTER -> Component.literal("Cnt" + n);
                default -> outputName(control, endpoint);
            };
        }
        var in = menu.input(endpoint);
        if (in == null) return null;
        int n = in.control().number();
        boolean first = in.slot() == 0;
        return switch (in.control().kind()) {
            case SEQUENCER -> Component.literal("S" + n + (first ? " H" : " R"));
            case CELL -> Component.literal("C" + n + (first ? " In" : " R"));
            case GATE -> Component.literal("G" + n + (first ? " A" : " B"));
            case FORMER -> Component.literal("E" + n + " In");
            case COUNTER -> Component.literal("#" + n + (first ? " In" : " R"));
            default -> inputName(in);
        };
    }
    private Component signalName(int endpoint) {
        var role = menu.signal(endpoint);
        if (role != null) return text(role.input ? "signal_in" : "signal_out", text("role." + role.key()));
        var control = menu.control(endpoint);
        if (control != null) return text("signal_control", outputName(control, endpoint));
        var in = menu.input(endpoint);
        return in == null ? text("signal_none") : text("signal_in", inputName(in));
    }

    private void sync() {
        if (rail != null) rail.sync();
        boolean panel = panel();
        modeButton.setMessage(text(menu.reactor() ? "reactor.back" : panel ? "mode.wiring" : "mode.panel"));
        modeButton.active = !menu.reactor() || menu.getCarried().isEmpty();
        page = Math.clamp(page, 0, pages() - 1);
        pagePrev.visible = pageNext.visible = panel && pages() > 1;
        pagePrev.active = page > 0;
        pageNext.active = page < pages() - 1;
        for (int i = 0; i < PER_PAGE; i++) {
            var control = panel ? panelControl(i) : null;
            var b = rowButtons[i];
            b.visible = control != null && control.kind().operable();
            if (!b.visible) continue;
            b.setMessage(operateLabel(control));
            b.active = !menu.portable() && (control.kind() != dev.zythis.coppermine.StationControls.Kind.BUTTON || !control.on());
        }
        signalButton.visible = labelBox.visible = saveLabel.visible = !panel;
        signalButton.setMessage(signalName(endpoint()));
        var timer = timer();
        periodDown.visible = periodUp.visible = !panel && timer != null;
        if (timer != null) {
            periodDown.active = timer.period() > timer.kind().minimumSetting();
            periodUp.active = timer.period() < timer.kind().maximumSetting();
        }
        // Keep what the player is typing; follow the selection and the server's label otherwise.
        var label = menu.label(face, channel);
        if (shownEndpoint != endpoint() || !labelBox.isFocused() && !label.equals(shownLabel)) {
            shownEndpoint = endpoint();
            shownLabel = label;
            labelBox.setValue(label);
        }
        saveLabel.active = !labelBox.getValue().strip().equals(label);
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }
    @Override public List<Rect2i> capabilityAreas() {
        return withStationInventoryArea(rail == null ? List.of() : rail.areas());
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (labelBox != null && labelBox.visible && labelBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { commit(); return true; }
            if (key != GLFW.GLFW_KEY_ESCAPE && (labelBox.keyPressed(key, scan, mods) || labelBox.canConsumeInput())) return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (panel()) return super.mouseClicked(x, y, button);
        if (button == 1 && signalButton.isMouseOver(x, y)) {
            signalButton.playDownSound(minecraft.getSoundManager());
            cycle(-1);
            return true;
        }
        if (button == 0) {
            int tab = tabAt(x, y), cell = cellAt(x, y);
            if (tab >= 0 || cell >= 0) {
                if (tab >= 0) face = TABS[tab];
                if (cell >= 0) channel = cell;
                labelBox.setFocused(false);
                setFocused(null);
                sync();
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    private int tabWidth(int i) {
        return menu.reactor() && topPos + TAB_Y < TOOLBAR_BOTTOM && leftPos + TAB_X < 53
            ? COMPACT_TAB_WIDTHS[i] : TAB_W;
    }

    private int tabX(int i) {
        int x = TAB_X + TABS.length * (TAB_W + 1);
        for (int j = i; j < TABS.length; j++) x -= tabWidth(j) + 1;
        return x;
    }

    private int tabAt(double x, double y) {
        for (int i = 0; i < TABS.length; i++) {
            int tx = leftPos + tabX(i), ty = topPos + TAB_Y, w = tabWidth(i);
            if (x >= tx && x < tx + w && y >= ty && y < ty + TAB_H) return i;
        }
        return -1;
    }

    /** The panel row under the mouse, or -1. */
    private int rowAt(double x, double y) {
        for (int i = 0; i < PER_PAGE; i++) {
            int rx = leftPos + rowX(i), ry = topPos + rowY(i);
            if (x >= rx && x < rx + COL_W - 3 && y >= ry && y < ry + ROW_H - 1) return panelControl(i) == null ? -1 : i;
        }
        return -1;
    }

    private int cellAt(double x, double y) {
        double dx = x - leftPos - GRID_X, dy = y - topPos - GRID_Y;
        if (dx < 0 || dy < 0) return -1;
        int col = (int) (dx / (CELL_W + 1)), row = (int) (dy / (CELL_H + 1));
        if (col > 3 || row > 3 || dx - col * (CELL_W + 1) >= CELL_W || dy - row * (CELL_H + 1) >= CELL_H) return -1;
        return row * 4 + col;
    }

    @Override
    protected void renderBg(GuiGraphics g, float dt, int mx, int my) {
        sync();
        stationFrame(g, StationArt.PORTS);
        if (rail != null) rail.render(g, font);
        StationUi.panel(g, leftPos + 5, topPos + 19, 226, 130);
        if (panel()) {
            renderPanelBg(g);
        } else renderWiringBg(g);
        for (var slot : menu.slots) {
            if (slot.isActive() && !isStationInventorySlot(slot)) StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        }
        renderStationInventory(g);
    }

    /** One row per control: a lamp, lit while it drives, gold while a timer is held. */
    private void renderPanelBg(GuiGraphics g) {
        g.hLine(leftPos + 9, leftPos + 226, topPos + 35, 0xff52776c);
        for (int i = 0; i < PER_PAGE; i++) {
            var control = panelControl(i);
            if (control == null) break;
            int x = leftPos + rowX(i), y = topPos + rowY(i);
            g.fill(x, y, x + COL_W - 3, y + ROW_H - 1, 0xff142d2b);
            int lamp = control.held() ? StationUi.WARNING : control.on() ? 0xffff4a3a : 0xff3a3a36;
            g.fill(x + 3, y + 4, x + 9, y + 10, lamp);
            g.renderOutline(x + 2, y + 3, 8, 8, control.firstOutput() == StationSignals.UNBOUND ? 0xff4a4a44 : 0xff52776c);
        }
    }

    private void renderWiringBg(GuiGraphics g) {
        for (int i = 0; i < TABS.length; i++) {
            var tab = TABS[i];
            int tx = leftPos + tabX(i), ty = topPos + TAB_Y, w = tabWidth(i);
            g.fill(tx, ty, tx + w, ty + TAB_H, tab == face ? 0xff226559 : 0xff142d2b);
            g.renderOutline(tx, ty, w, TAB_H, tab == face ? StationUi.WARNING : 0xff52776c);
            g.fill(tx + 2, ty + TAB_H - 3, tx + w - 2, ty + TAB_H - 1, menu.linked(tab) ? StationUi.SUCCESS : 0xff4a4a44);
        }
        boolean linked = menu.linked(face);
        for (int ch = 0; ch < 16; ch++) {
            int cx = leftPos + GRID_X + ch % 4 * (CELL_W + 1), cy = topPos + GRID_Y + ch / 4 * (CELL_H + 1);
            int driven = menu.driven(face, ch), seen = menu.observed(face, ch);
            boolean on = Math.max(driven, seen) > 0;
            g.fill(cx, cy, cx + CELL_W, cy + CELL_H, on ? 0xff2f5642 : 0xff142d2b);
            g.renderOutline(cx, cy, CELL_W, CELL_H, ch == channel ? StationUi.WARNING : 0xff52776c);
            int dye = DyeColor.byId(ch).getTextureDiffuseColor() | 0xff000000;
            g.fill(cx + 3, cy + 3, cx + 12, cy + 12, linked ? dye : dye & 0x60ffffff);
            g.renderOutline(cx + 2, cy + 2, 11, 11, on ? 0xffff4a3a : 0xff3a3a36);
            if (driven > 0) {
                g.hLine(cx + CELL_W - 6, cx + CELL_W - 2, cy + 1, StationUi.WARNING);
                g.vLine(cx + CELL_W - 2, cy + 1, cy + 6, StationUi.WARNING);
            }
            // A foot under the name: blue for an input, copper for a station output, green for an installed control.
            int at = StationChannels.index(face, ch);
            var signal = menu.signal(at);
            int foot = signal != null ? signal.input ? 0xff6fb7e0 : StationUi.COPPER : menu.control(at) != null ? StationUi.SUCCESS
                : menu.input(at) != null ? 0xff6fb7e0 : 0;
            if (foot != 0) g.fill(cx + 15, cy + CELL_H - 2, cx + CELL_W - 2, cy + CELL_H - 1, foot);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        // On a taller window the tabs can clear the toolbar before the title does.
        int headingX = menu.reactor() && topPos + HEADING_Y < TOOLBAR_BOTTOM
                ? Math.max(7, StationNavigation.WIDTH - leftPos) : 7;
        StationUi.line(g, font, menu.reactor() ? text("reactor.heading") : text("heading"),
                headingX, HEADING_Y, 162 - headingX, StationUi.INK);
        if (panel()) renderPanelLabels(g);
        else renderWiringLabels(g);
    }

    private void renderPanelLabels(GuiGraphics g) {
        var all = menu.controls();
        boolean carried = menu.portable();
        StationUi.line(g, font, text(carried ? "panel.heading_portable" : "panel.heading", all.size()), 9, 24, 166,
            carried ? StationUi.WARNING : StationUi.PANEL_TEXT);
        if (pages() > 1) g.drawCenteredString(font, (page + 1) + "/" + pages(), 204, 24, StationUi.PANEL_TEXT);
        if (all.isEmpty()) {
            g.drawCenteredString(font, text("panel.empty"), 118, 72, StationUi.PANEL_TEXT);
            StationUi.line(g, font, text("panel.empty_hint"), 14, 86, 208, 0xff8fa39a);
            return;
        }
        for (int i = 0; i < PER_PAGE; i++) {
            var control = panelControl(i);
            if (control == null) break;
            int x = rowX(i), y = rowY(i);
            boolean bound = control.firstOutput() != StationSignals.UNBOUND;
            StationUi.line(g, font, panelName(control), x + 12, y + 3, control.kind().operable() ? 50 : 60,
                bound ? StationUi.PANEL_TEXT : 0xff8fa39a);
            if (control.kind().circuit != null) {
                String value = switch (control.kind()) {
                    case COUNTER -> control.count() + "/" + control.period();
                    case SEQUENCER -> control.mask() == 0 ? "Hold" : String.valueOf((char)('A' + Integer.numberOfTrailingZeros(control.mask())));
                    case CELL -> control.mask() == 2 ? "Done" : control.on() ? "Run" : "Idle";
                    default -> control.setting();
                };
                StationUi.line(g, font, Component.literal(value), x + 74, y + 3, 34, StationUi.PANEL_TEXT);
            } else if (control.timed())
                StationUi.line(g, font, control.held() ? text("short_held") : Component.literal(period(control.period())), x + 74, y + 3, 34,
                    control.held() ? StationUi.WARNING : StationUi.PANEL_TEXT);
        }
    }

    private void renderWiringLabels(GuiGraphics g) {
        for (int i = 0; i < TABS.length; i++) {
            var name = MachineItemSidePanel.faceName(TABS[i]);
            int color = TABS[i] == face ? StationUi.WARNING : StationUi.PANEL_TEXT;
            int x = tabX(i), w = tabWidth(i);
            if (font.width(name) <= w - 2) g.drawCenteredString(font, name, x + w / 2, TAB_Y + 2, color);
            else StationUi.line(g, font, name, x + 1, TAB_Y + 2, w - 2, color);
        }
        boolean linked = menu.linked(face);
        for (int ch = 0; ch < 16; ch++) {
            int cx = GRID_X + ch % 4 * (CELL_W + 1), cy = GRID_Y + ch / 4 * (CELL_H + 1);
            var label = menu.label(face, ch);
            var named = shortName(StationChannels.index(face, ch));
            Component name = !label.isEmpty() ? Component.literal(label) : named != null ? named : colour(ch);
            StationUi.line(g, font, name, cx + 15, cy + 3, CELL_W - 18,
                !linked ? 0xff8fa39a : label.isEmpty() ? StationUi.PANEL_TEXT : StationUi.WARNING);
        }
        Component status = menu.portable() ? text("portable_short") : !linked ? text("unlinked", MachineItemSidePanel.faceName(face))
            : text("status", colour(channel), menu.observed(face, channel), menu.driven(face, channel));
        StationUi.line(g, font, status, 9, 104, 218, linked && !menu.portable() ? StationUi.PANEL_TEXT : StationUi.WARNING);
        var timer = timer();
        var control = part();
        if (control != null) {
            if (timer != null) {
                String value = timer.kind().circuit == null ? period(timer.period()) : timer.setting();
                float scale = Math.min(1f, 29f / font.width(value));
                g.pose().pushPose();
                g.pose().translate(156, 123, 0);
                g.pose().scale(scale, scale, 1);
                g.drawCenteredString(font, value, 0, -4, StationUi.PANEL_TEXT);
                g.pose().popPose();
            }
            boolean held = timer != null && timer.held();
            int pin = control.outputPin(endpoint());
            boolean active = pin < 0 || control.kind().circuit == null ? control.on() : (control.mask() & (1 << pin)) != 0;
            StationUi.line(g, font, text(held ? "short_held" : active ? "short_on" : "short_off"), 191, 119, 36,
                held ? StationUi.WARNING : active ? StationUi.SUCCESS : StationUi.PANEL_TEXT);
        } else StationUi.line(g, font, signalState(), 126, 119, 101, StationUi.PANEL_TEXT);
    }

    /** Beside the signal button: the selected signal's state, or where the pause reads from. */
    private Component signalState() {
        var role = menu.signal(endpoint());
        if (role == StationSignals.Role.PAUSE) return text(menu.paused() ? "state_pausing" : "state_clear");
        if (role != null) return text(menu.lit(role) ? "state_on" : "state_off");
        int pause = menu.endpoint(StationSignals.Role.PAUSE);
        return pause == StationSignals.UNBOUND ? text("pause_block")
            : text("pause_at", MachineItemSidePanel.faceName(StationChannels.face(pause)), colour(pause & 15));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        renderTooltip(g, mx, my);
        var lines = new ArrayList<Component>();
        int tab = panel() ? -1 : tabAt(mx, my), cell = panel() ? -1 : cellAt(mx, my), row = panel() ? rowAt(mx, my) : -1;
        var hovered = row >= 0 ? panelControl(row) : null;
        if (modeButton.isMouseOver(mx, my)) {
            if (menu.reactor()) lines.add(text("reactor.back_tip"));
            else {
                lines.add(text(panel() ? "mode.wiring" : "mode.panel"));
                lines.add(text(panel() ? "mode.wiring_tip" : "mode.panel_tip"));
            }
        } else if (hovered != null) {
            lines.add(panelName(hovered));
            if (!panelName(hovered).getString().equals(controlName(hovered).getString())) lines.add(controlName(hovered));
            if (hovered.kind().outputs() == 1 || hovered.firstOutput() < 0) lines.add(place(hovered));
            lines.add(text("control." + hovered.kind().key() + ".tip"));
            if (hovered.kind().circuit != null) {
                lines.add(Component.literal("Setting · " + hovered.setting()));
                if (hovered.kind() == dev.zythis.coppermine.StationControls.Kind.COUNTER)
                    lines.add(Component.literal("Count · " + hovered.count()));
                for (int pin = 0; pin < hovered.kind().outputs() && hovered.kind().outputs() > 1; pin++) {
                    int at = hovered.output(pin);
                    if (at >= 0) lines.add(outputName(hovered, at).copy().append(" · ").append(
                            text("panel.at", MachineItemSidePanel.faceName(StationChannels.face(at)), colour(at & 15))));
                }
            }
            if (hovered.timed()) lines.add(text(switch (hovered.kind()) {
                case EXTENDER -> "period_extend"; case REPEATER -> "period_delay"; default -> "period"; },
                period(hovered.period()), hovered.period()));
            if (menu.portable()) lines.add(text("portable"));
            else if (!hovered.kind().operable()) lines.add(text("panel.automatic"));
            else lines.add(text(hovered.endpoint() == StationSignals.UNBOUND ? "panel.bind_hint" : "operate_tip"));
        } else if (tab >= 0) {
            var f = TABS[tab];
            lines.add(MachineItemSidePanel.faceName(f));
            lines.add(text(menu.linked(f) ? "tab_linked" : "tab_unlinked"));
        } else if (cell >= 0) {
            var label = menu.label(face, cell);
            lines.add(label.isEmpty() ? colour(cell) : Component.literal(label).append(" · ").append(colour(cell)));
            int at = StationChannels.index(face, cell);
            if (menu.codeAt(at) != -1) lines.add(text("cell_signal", signalName(at)));
            if (!menu.linked(face)) lines.add(text("unlinked", MachineItemSidePanel.faceName(face)));
            else {
                int driven = menu.driven(face, cell), seen = menu.observed(face, cell);
                lines.add(text("network", Math.max(driven, seen)));
                lines.add(text("observed", seen));
                lines.add(text("driven", driven));
            }
            lines.add(text("select"));
        } else if (signalButton.isMouseOver(mx, my)) {
            var signal = menu.signal(endpoint());
            var control = menu.control(endpoint());
            var in = menu.input(endpoint());
            lines.add(signalName(endpoint()));
            lines.add(signal != null ? text((menu.reactor() ? "reactor." : "role.") + signal.key() + ".tip")
                : control != null ? text("control." + control.kind().key() + ".tip")
                : in != null ? text(inputKey(in) + ".tip", in.control().number()) : text("signal_tip"));
            lines.add(text("signal_cycle"));
            if (menu.reactor()) lines.add(text("reactor.block_stop"));
            else if (menu.controls().isEmpty()) lines.add(text("controls_hint"));
        } else if (periodDown.visible && (periodDown.isMouseOver(mx, my) || periodUp.isMouseOver(mx, my))) {
            var t = timer();
            if (t != null && t.kind().circuit != null) {
                lines.add(Component.literal("Setting · " + t.setting()));
                lines.add(text("control." + t.kind().key() + ".tip"));
            } else if (t != null) lines.add(text(switch (t.kind()) { case EXTENDER -> "period_extend"; case REPEATER -> "period_delay"; default -> "period"; },
                period(t.period()), t.period()));
            lines.add(text("period_tip"));
        } else if (saveLabel.isMouseOver(mx, my)) lines.add(text("save_tip"));
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mx, my);
    }
}
